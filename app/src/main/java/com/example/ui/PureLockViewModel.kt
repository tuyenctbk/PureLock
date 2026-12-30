package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PureLockDatabase
import com.example.data.PureLockPreferences
import com.example.data.PureLockRepository
import com.example.data.UserSettingsManager
import com.example.data.model.EncryptedVaultEntity
import com.example.data.model.IntruderSelfieEntity
import com.example.data.model.LockedAppEntity
import com.example.data.model.ScheduleRuleEntity
import com.example.data.model.SecurityLogEntity
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class PureLockViewModel(application: Application) : AndroidViewModel(application) {

    val repository: PureLockRepository
    val userSettings: UserSettingsManager

    private val donationBillingManager: com.example.service.DonationBillingManager

    init {
        val db = PureLockDatabase.getDatabase(application)
        val prefs = PureLockPreferences(application)
        userSettings = prefs.userSettings
        repository = PureLockRepository(
            application,
            db.appLockDao(),
            db.intruderDao(),
            db.logDao(),
            db.scheduleRuleDao(),
            db.encryptedVaultDao(),
            db.userSettingDao(),
            prefs
        )

        donationBillingManager = com.example.service.DonationBillingManager(
            context = application,
            coroutineScope = viewModelScope,
            onSupporterVerified = { tierId ->
                viewModelScope.launch {
                    userSettings.activateSupporterStatus(tierId)
                    repository.logSecurityEvent(
                        "SUPPORTER_ACTIVATED",
                        "Voluntary Google Play support verified ($tierId). Active Supporter badge unlocked."
                    )
                }
            }
        )

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                repository.initializeDefaultAppsIfNeeded()
                repository.clearOldLogsAndCache()
                repository.preferences.trashPurgeDays.first().let { days ->
                    repository.purgeTrashVault(days)
                }
                com.example.service.DatabaseChecksumManager(application).validateChecksumAndLog()
                com.example.service.BackupHealthService(application).checkBackupHealth()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Immediately lock in-app session whenever Quick Settings Tile, Widget, or Screen-Off broadcasts lockdown
        viewModelScope.launch {
            com.example.service.LockdownSignalBus.lockdownEvents.collect {
                lockApp()
            }
        }
    }

    override fun onCleared() {
        donationBillingManager.release()
        super.onCleared()
    }

    val encryptedVaultItems: StateFlow<List<EncryptedVaultEntity>> = repository.encryptedVaultItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val trashVaultItems: StateFlow<List<EncryptedVaultEntity>> = repository.trashVaultItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun saveEncryptedVaultItem(
        title: String,
        secretContent: String,
        category: String = "NOTE",
        username: String = "",
        websiteOrApp: String = "",
        notes: String = "",
        isPinned: Boolean = false,
        isFavorite: Boolean = false
    ) {
        viewModelScope.launch {
            repository.saveEncryptedVaultItem(
                title = title,
                secretContent = secretContent,
                category = category,
                username = username,
                websiteOrApp = websiteOrApp,
                notes = notes,
                isPinned = isPinned,
                isFavorite = isFavorite
            )
            recordSuccessfulOperation()
        }
    }

    val vaultPasswordHistory: StateFlow<Map<Long, List<com.example.service.PasswordHistoryEntry>>> =
        repository.vaultPasswordHistoryFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    fun updateEncryptedVaultItem(item: EncryptedVaultEntity) {
        viewModelScope.launch {
            repository.updateEncryptedVaultItem(item)
            recordSuccessfulOperation()
        }
    }

    fun rollbackVaultItemSecret(item: EncryptedVaultEntity, entry: com.example.service.PasswordHistoryEntry) {
        viewModelScope.launch {
            repository.rollbackVaultItemSecret(item, entry)
            recordSuccessfulOperation()
        }
    }

    fun clearVaultPasswordHistory(itemId: Long) {
        viewModelScope.launch {
            repository.clearVaultPasswordHistory(itemId)
        }
    }

    fun toggleVaultItemPin(id: Long, isPinned: Boolean) {
        viewModelScope.launch {
            repository.toggleVaultItemPin(id, isPinned)
        }
    }

    fun toggleVaultItemFavorite(id: Long, isFavorite: Boolean) {
        viewModelScope.launch {
            repository.toggleVaultItemFavorite(id, isFavorite)
        }
    }

    fun moveVaultItemToTrash(id: Long) {
        if (_activeCopiedItemId.value == id) {
            clearClipboardNow()
        }
        viewModelScope.launch {
            repository.moveVaultItemToTrash(id)
        }
    }

    fun restoreVaultItemFromTrash(id: Long) {
        viewModelScope.launch {
            repository.restoreVaultItemFromTrash(id)
        }
    }

    fun emptyTrashVault() {
        clearClipboardNow()
        viewModelScope.launch {
            repository.emptyTrashVault()
        }
    }

    fun deleteEncryptedVaultItem(id: Long) {
        if (_activeCopiedItemId.value == id) {
            clearClipboardNow()
        }
        viewModelScope.launch {
            repository.deleteEncryptedVaultItem(id)
        }
    }

    fun bulkSetVaultPinned(ids: Set<Long>, isPinned: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.bulkSetVaultPinned(ids, isPinned)
        }
    }

    fun bulkSetVaultFavorite(ids: Set<Long>, isFavorite: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.bulkSetVaultFavorite(ids, isFavorite)
        }
    }

    fun bulkMoveVaultItemsToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (_activeCopiedItemId.value in ids) {
            clearClipboardNow()
        }
        viewModelScope.launch {
            repository.bulkMoveVaultItemsToTrash(ids)
        }
    }

    fun bulkRestoreVaultItemsFromTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.bulkRestoreVaultItemsFromTrash(ids)
        }
    }

    fun bulkDeleteVaultItemsPermanently(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (_activeCopiedItemId.value in ids) {
            clearClipboardNow()
        }
        viewModelScope.launch {
            repository.bulkDeleteVaultItemsPermanently(ids)
        }
    }

    // --- Zero-Permission AES-256-GCM Private Photo Vault ---
    private val photoVaultManager by lazy { com.example.service.EncryptedPhotoVaultManager(getApplication()) }

    private val _privatePhotos = MutableStateFlow<List<com.example.service.PrivatePhotoEntry>>(emptyList())
    val privatePhotos: StateFlow<List<com.example.service.PrivatePhotoEntry>> = _privatePhotos.asStateFlow()

    private val _isImportingPhotos = MutableStateFlow(false)
    val isImportingPhotos: StateFlow<Boolean> = _isImportingPhotos.asStateFlow()

    fun refreshPrivatePhotos() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _privatePhotos.value = photoVaultManager.listPhotos()
        }
    }

    fun importPrivatePhotos(uris: List<android.net.Uri>, onComplete: (Int) -> Unit = {}) {
        if (uris.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isImportingPhotos.value = true
            var importedCount = 0
            try {
                for (uri in uris) {
                    if (photoVaultManager.importFromUri(getApplication(), uri) != null) {
                        importedCount++
                    }
                }
                _privatePhotos.value = photoVaultManager.listPhotos()
                if (importedCount > 0) {
                    repository.logSecurityEvent(
                        "PRIVATE_PHOTO_IMPORTED",
                        "Encrypted and stored $importedCount private photo(s) with AES-256-GCM."
                    )
                    recordSuccessfulOperation()
                }
            } finally {
                _isImportingPhotos.value = false
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onComplete(importedCount)
                }
            }
        }
    }

    suspend fun loadDecryptedPhotoThumbnail(photoId: String): ByteArray? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            photoVaultManager.decryptThumbnailBytes(photoId)
        }

    suspend fun loadDecryptedPhotoFull(photoId: String): ByteArray? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            photoVaultManager.decryptFullImageBytes(photoId)
        }

    suspend fun exportPrivatePhotoToUri(photoId: String, destinationUri: android.net.Uri): Boolean =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val ok = photoVaultManager.exportPhotoToUri(getApplication(), photoId, destinationUri)
            if (ok) {
                repository.logSecurityEvent("PRIVATE_PHOTO_EXPORTED", "Decrypted copy of a private photo exported via Storage Access Framework.")
            }
            ok
        }

    fun deletePrivatePhoto(photoId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            photoVaultManager.deletePhoto(photoId)
            _privatePhotos.value = photoVaultManager.listPhotos()
            repository.logSecurityEvent("PRIVATE_PHOTO_DELETED", "Encrypted private photo permanently deleted.")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onDeleted()
            }
        }
    }

    fun clearAllPrivatePhotos() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            photoVaultManager.clearAllPhotos()
            _privatePhotos.value = emptyList()
            repository.logSecurityEvent("PRIVATE_PHOTOS_CLEARED", "All encrypted private photos permanently erased.")
        }
    }

    private val _isSyncingApps = MutableStateFlow(false)
    val isSyncingApps: StateFlow<Boolean> = _isSyncingApps.asStateFlow()

    fun syncInstalledApps(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            _isSyncingApps.value = true
            try {
                val removed = repository.syncInstalledAppsWithDevice()
                onComplete(removed)
            } finally {
                _isSyncingApps.value = false
            }
        }
    }

    // --- Centralized Clipboard Security with EXTRA_IS_SENSITIVE and Auto-Wipe ---
    private val _activeCopiedItemId = MutableStateFlow<Long?>(null)
    val activeCopiedItemId: StateFlow<Long?> = _activeCopiedItemId.asStateFlow()

    val clipboardCountdown: StateFlow<Int> = com.example.util.ClipboardSecurityManager.clipboardClearCountdown
    val isSensitiveClipActive: StateFlow<Boolean> = com.example.util.ClipboardSecurityManager.isSensitiveClipActive

    fun copyVaultItemToClipboard(item: EncryptedVaultEntity) {
        copySensitiveTextToClipboard(
            itemId = item.id,
            label = item.title,
            sensitiveText = item.secretContent
        )
    }

    fun copySensitiveTextToClipboard(itemId: Long, label: String, sensitiveText: String) {
        val duration = clipboardAutoClearSec.value
        _activeCopiedItemId.value = itemId
        com.example.util.ClipboardSecurityManager.copySensitive(
            context = getApplication(),
            label = label,
            sensitiveText = sensitiveText,
            autoClearDurationSec = duration
        )
    }

    fun clearClipboardNow() {
        _activeCopiedItemId.value = null
        com.example.util.ClipboardSecurityManager.clearClipboard(getApplication(), showNotification = false)
    }

    fun clearSensitiveState() {
        // Only purge system clipboard when PureLock holds an active sensitive clip
        if (isSensitiveClipActive.value) {
            clearClipboardNow()
            viewModelScope.launch {
                repository.logSecurityEvent("SENSITIVE_STATE_CLEARED", "Screen lock / app background transition executed: sensitive state and clipboard purged.")
            }
        }
    }

    fun triggerEmergencySessionLockdown() {
        viewModelScope.launch {
            repository.resetAllUnlockedSessions()
        }
    }

    val scheduleRules = repository.scheduleRules
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allApps: StateFlow<List<LockedAppEntity>> = repository.allLockedApps
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeLockedAppsCount: StateFlow<Int> = repository.activeLockedApps
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val intruderSelfies: StateFlow<List<IntruderSelfieEntity>> = repository.intruderSelfies
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val securityLogs: StateFlow<List<SecurityLogEntity>> = repository.securityLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val isOnboardingCompleted: StateFlow<Boolean?> = repository.preferences.isOnboardingCompleted
        .map { it as Boolean? }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val hasSharedApp: StateFlow<Boolean> = repository.preferences.hasSharedApp
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = false)

    val sharePromptCount: StateFlow<Int> = repository.preferences.sharePromptCount
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = 0)

    val lastSharePromptTimestamp: StateFlow<Long> = repository.preferences.lastSharePromptTimestamp
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = 0L)

    val hasRatedApp: StateFlow<Boolean> = repository.preferences.hasRatedApp
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = false)

    val ratePromptCount: StateFlow<Int> = repository.preferences.ratePromptCount
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = 0)

    val lastRatePromptTimestamp: StateFlow<Long> = repository.preferences.lastRatePromptTimestamp
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = 0L)

    val totalVaultUnlocks: StateFlow<Int> = repository.preferences.totalVaultUnlocks
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = 0)

    fun completeOnboarding(pin: String, securityType: String, pattern: String = "") {
        viewModelScope.launch {
            repository.preferences.setMasterPin(pin)
            if (pattern.isNotBlank()) {
                repository.preferences.setMasterPattern(pattern)
            }
            repository.preferences.setSecurityType(securityType)
            repository.preferences.setOnboardingCompleted(true)
            com.example.util.FirebaseManager.logEvent("onboarding_complete", mapOf("security_type" to securityType))
        }
    }

    fun recordSharePromptShown(hasShared: Boolean = false) {
        viewModelScope.launch {
            repository.preferences.recordSharePromptShown(hasShared)
        }
    }

    fun recordRatePromptShown(hasRated: Boolean = false) {
        viewModelScope.launch {
            repository.preferences.recordRatePromptShown(hasRated)
        }
    }

    fun recordVaultUnlock() {
        viewModelScope.launch {
            val count = repository.preferences.incrementVaultUnlocks()
            com.example.util.FirebaseManager.logEvent("vault_unlocked", mapOf("total_unlocks" to count.toString()))
        }
    }

    // --- Non-Intrusive Multi-Channel Donation Engagement & Billing ---
    private var launchRecordedThisProcess = false
    private var postOpPromptShownThisSession = false

    val donationEngagementState: StateFlow<com.example.util.DonationEngagementState> =
        userSettings.donationEngagementState
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = com.example.util.DonationEngagementState()
            )

    val shouldShowHomeDonationBanner: StateFlow<Boolean> = donationEngagementState
        .map { com.example.util.DonationEngagementManager.shouldShowHomeBanner(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val donationBillingState: StateFlow<com.example.service.DonationBillingUiState>
        get() = donationBillingManager.uiState

    private val _pendingPostOpSupportMilestone = MutableStateFlow<Int?>(null)
    val pendingPostOpSupportMilestone: StateFlow<Int?> = _pendingPostOpSupportMilestone.asStateFlow()

    fun recordAppLaunch() {
        if (launchRecordedThisProcess) return
        launchRecordedThisProcess = true
        viewModelScope.launch {
            userSettings.recordAppLaunch()
        }
    }

    fun recordSuccessfulOperation() {
        viewModelScope.launch {
            val (prevCount, updatedState) = userSettings.recordSuccessfulOperation()
            if (com.example.util.DonationEngagementManager.shouldShowPostOperationPrompt(
                    state = updatedState,
                    sessionAlreadyPrompted = postOpPromptShownThisSession
                )
            ) {
                val milestone = com.example.util.DonationEngagementManager.getMilestoneReached(
                    previousCount = prevCount,
                    newCount = updatedState.successfulOperationsCount
                ) ?: updatedState.successfulOperationsCount
                postOpPromptShownThisSession = true
                userSettings.recordDonationPromptShown()
                _pendingPostOpSupportMilestone.value = milestone
            }
        }
    }

    fun dismissDonationBanner() {
        viewModelScope.launch {
            userSettings.dismissDonationBanner()
        }
    }

    fun dismissPostOpSupportPrompt() {
        _pendingPostOpSupportMilestone.value = null
    }

    fun bindBillingSession(activity: androidx.fragment.app.FragmentActivity) {
        donationBillingManager.bindActivitySession(activity)
    }

    fun bindBillingSession(fragment: androidx.fragment.app.Fragment) {
        donationBillingManager.bindFragmentSession(fragment)
    }

    fun launchGooglePlayDonation(tier: com.example.service.DonationTier) {
        donationBillingManager.launchDonationFlow(tier)
    }

    fun launchGooglePlayDonation(context: Context, tier: com.example.service.DonationTier) {
        donationBillingManager.launchDonationFlow(context, tier)
    }

    fun refreshDonationBilling() {
        donationBillingManager.refreshPurchases()
    }

    fun clearDonationBillingStatus() {
        donationBillingManager.clearStatusMessage()
    }

    // Preference States from UserSettingsManager & Room
    val duressPin: StateFlow<String> = userSettings.duressPin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val masterPin: StateFlow<String> = userSettings.masterPin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val masterPattern: StateFlow<String> = userSettings.masterPattern
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val securityType: StateFlow<String> = userSettings.securityType
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "PIN")

    val biometricEnabled: StateFlow<Boolean> = userSettings.biometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val dynamicColorEnabled: StateFlow<Boolean> = userSettings.dynamicColorEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val hapticFeedbackEnabled: StateFlow<Boolean> = userSettings.hapticFeedbackEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val soundFeedbackEnabled: StateFlow<Boolean> = userSettings.soundFeedbackEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val gracePeriodMs: StateFlow<Long> = userSettings.gracePeriodMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30000L)

    val randomKeyboard: StateFlow<Boolean> = userSettings.randomKeyboard
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val stealthDecoy: StateFlow<Boolean> = userSettings.stealthDecoy
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val decoyType: StateFlow<String> = userSettings.decoyType
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "NONE")

    val masterKnock: StateFlow<String> = userSettings.masterKnock
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val hidePatternPath: StateFlow<Boolean> = userSettings.hidePatternPath
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val intruderCapture: StateFlow<Boolean> = userSettings.intruderCapture
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val tvMode: StateFlow<Boolean> = userSettings.tvMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val themeMode: StateFlow<String> = combine(
        userSettings.themeMode,
        repository.roomThemeMode
    ) { dsTheme, roomTheme ->
        roomTheme ?: dsTheme
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "SYSTEM")

    val inactivityTimeoutSec: StateFlow<Int> = combine(
        userSettings.autoLockInactivitySec,
        repository.roomInactivityTimeoutSec
    ) { dsTimeout, roomTimeout ->
        roomTimeout ?: dsTimeout
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 60)

    val dashboardCardOrder: StateFlow<List<String>> = userSettings.dashboardCardOrder
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("TIP", "TREND", "STATS", "BATTERY", "TRANSPARENCY", "APPS"))

    val stealthModeActive: StateFlow<Boolean> = userSettings.stealthModeActive
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val biometricSettingsSecured: StateFlow<Boolean> = userSettings.biometricSettingsSecured
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val shakeToLock: StateFlow<Boolean> = userSettings.shakeToLock
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val shakeToLockEnabled: StateFlow<Boolean> get() = shakeToLock

    val shakeSensitivity: StateFlow<String> = userSettings.shakeSensitivity
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "MEDIUM")

    val trashPurgeDays: StateFlow<Int> = userSettings.trashPurgeDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)

    val appLanguage: StateFlow<String> = userSettings.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "SYSTEM")

    val clipboardAutoClearSec: StateFlow<Int> = userSettings.clipboardAutoClearSec
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)

    val lastBackupTimestamp: StateFlow<Long> = userSettings.lastBackupTimestamp
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun setClipboardAutoClearSec(sec: Int) {
        viewModelScope.launch {
            userSettings.setClipboardAutoClearSec(sec)
            repository.logSecurityEvent("CLIPBOARD_SETTINGS_CHANGED", "Clipboard auto-clear delay set to $sec seconds.")
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setBiometricEnabled(enabled)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Biometric authentication status set to $enabled.")
        }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setDynamicColorEnabled(enabled)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Dynamic colors (Material You) set to $enabled.")
        }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setHapticFeedbackEnabled(enabled)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Tactile haptic feedback set to $enabled.")
        }
    }

    fun setSoundFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setSoundFeedbackEnabled(enabled)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Audio feedback set to $enabled.")
        }
    }

    fun setShakeToLock(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setShakeToLock(enabled)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Shake to Lock gesture set to $enabled.")
        }
    }

    fun toggleShakeToLock(enabled: Boolean) = setShakeToLock(enabled)

    fun setShakeSensitivity(level: String) {
        val normalized = com.example.service.ShakeSensitivity.fromKey(level).key
        viewModelScope.launch {
            userSettings.setShakeSensitivity(normalized)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Shake to Lock sensitivity set to $normalized.")
        }
    }

    fun setTrashPurgeDays(days: Int) {
        viewModelScope.launch {
            userSettings.setTrashPurgeDays(days)
            repository.purgeTrashVault(days)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Trash auto-purge period updated to $days days.")
        }
    }

    fun updateTrashPurgeDays(days: Int) = setTrashPurgeDays(days)

    fun setAppLanguage(langCode: String) {
        viewModelScope.launch {
            userSettings.setAppLanguage(langCode)
            repository.logSecurityEvent("SETTINGS_CHANGED", "Application display language updated to $langCode.")
        }
    }

    fun setDashboardCardOrder(order: List<String>) {
        viewModelScope.launch {
            userSettings.setDashboardCardOrder(order)
            repository.logSecurityEvent("DASHBOARD_REORDERED", "Dashboard card layout customized.")
        }
    }

    fun toggleStealthMode(active: Boolean) {
        viewModelScope.launch {
            userSettings.setStealthModeActive(active)
            if (active) {
                clearClipboardNow()
                repository.logSecurityEvent("STEALTH_MODE_ENABLED", "Stealth Mode activated: Network traffic restricted & clipboard history purged.")
            } else {
                repository.logSecurityEvent("STEALTH_MODE_DISABLED", "Stealth Mode deactivated.")
            }
        }
    }

    fun toggleAppLock(packageName: String, currentIsLocked: Boolean) {
        viewModelScope.launch {
            repository.toggleLockState(packageName, currentIsLocked)
        }
    }

    fun toggleLockState(packageName: String, currentIsLocked: Boolean) {
        toggleAppLock(packageName, currentIsLocked)
    }

    fun setAllAppsLockState(isLocked: Boolean) {
        viewModelScope.launch {
            repository.setAllAppsLockState(isLocked)
        }
    }

    fun applyAppLockProfile(
        profile: com.example.service.AppLockProfile,
        onApplied: (com.example.service.AppLockProfilePlan, Map<String, Boolean>) -> Unit = { _, _ -> }
    ) {
        val currentApps = allApps.value
        val previousSnapshot = com.example.service.AppLockProfileEngine.captureLockSnapshot(currentApps)
        val plan = com.example.service.AppLockProfileEngine.computeProfilePlan(profile, currentApps)
        viewModelScope.launch {
            repository.applyAppLockStates(
                targetLockMap = plan.targetLockMap,
                auditAction = "APP_LOCK_PROFILE_${profile.name}",
                auditDetails = "Applied ${profile.name} profile (${plan.totalLockedAfter} apps locked, +${plan.newlyLockedCount}/-${plan.newlyUnlockedCount})."
            )
            onApplied(plan, previousSnapshot)
        }
    }

    fun restoreAppLockSnapshot(snapshot: Map<String, Boolean>) {
        if (snapshot.isEmpty()) return
        viewModelScope.launch {
            repository.applyAppLockStates(
                targetLockMap = snapshot,
                auditAction = "APP_LOCK_PROFILE_UNDO",
                auditDetails = "Restored previous app lock selection (${snapshot.count { it.value }} apps locked)."
            )
        }
    }

    fun updateMasterPin(newPin: String) {
        viewModelScope.launch {
            userSettings.setMasterPin(newPin)
        }
    }
    fun setMasterPin(pin: String) = updateMasterPin(pin)

    fun updateMasterPattern(newPattern: String) {
        viewModelScope.launch {
            userSettings.setMasterPattern(newPattern)
        }
    }
    fun setMasterPattern(pattern: String) = updateMasterPattern(pattern)

    fun updateSecurityType(type: String) {
        viewModelScope.launch {
            userSettings.setSecurityType(type)
        }
    }
    fun setSecurityType(type: String) = updateSecurityType(type)

    fun setDuressPin(pin: String) {
        viewModelScope.launch {
            userSettings.setDuressPin(pin)
        }
    }
    fun updateDuressPin(pin: String) = setDuressPin(pin)

    fun setInactivityTimeout(sec: Int) = setInactivityTimeoutSec(sec)

    fun updateGracePeriodMs(ms: Long) {
        viewModelScope.launch {
            userSettings.setGracePeriodMs(ms)
        }
    }

    fun setRandomKeyboard(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setRandomKeyboard(enabled)
        }
    }

    fun setStealthDecoy(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setStealthDecoy(enabled)
        }
    }

    fun setDecoyType(type: String) {
        viewModelScope.launch {
            userSettings.setDecoyType(type)
            repository.logSecurityEvent("DECOY_MODE_CHANGED", "Camouflage decoy set to $type.")
        }
    }

    fun setMasterKnock(knock: String) {
        viewModelScope.launch {
            userSettings.setMasterKnock(knock)
            repository.logSecurityEvent("CREDENTIAL_CHANGED", "Directional Knock code updated.")
        }
    }

    fun setHidePatternPath(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setHidePatternPath(enabled)
        }
    }

    fun setIntruderCapture(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setIntruderCapture(enabled)
        }
    }

    fun setTvMode(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setTvMode(enabled)
        }
    }

    fun deleteIntruderSelfie(id: Long) {
        viewModelScope.launch {
            repository.deleteIntruderSelfie(id)
        }
    }

    fun clearAllIntruders() {
        viewModelScope.launch {
            repository.clearAllIntruders()
        }
    }

    fun logSecurityEvent(action: String, details: String) {
        viewModelScope.launch {
            repository.logSecurityEvent(action, details)
        }
    }

    fun clearAllSecurityLogs() {
        viewModelScope.launch {
            repository.clearSecurityLogs()
        }
    }

    suspend fun runVaultIntegrityCheck(): com.example.data.VaultIntegrityResult {
        val result = repository.runVaultIntegrityCheck()
        if (result.isIntact) {
            recordSuccessfulOperation()
        }
        return result
    }

    private fun csvEscape(raw: String): String {
        val safe = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        return "\"${safe.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")}\""
    }

    fun exportConfigToCsv(): String {
        viewModelScope.launch {
            repository.logSecurityEvent("EXPORT_TRIGGERED", "Export triggered: Human-readable CSV config exported.")
        }
        val apps = allApps.value
        val sb = StringBuilder()
        sb.append("PackageName,AppName,Category,IsLocked\n")
        apps.forEach { app ->
            sb.append("${csvEscape(app.packageName)},${csvEscape(app.appName)},${csvEscape(app.category)},${app.isLocked}\n")
        }
        return sb.toString()
    }

    fun exportHumanReadableCsv(): String {
        viewModelScope.launch {
            repository.logSecurityEvent("EXPORT_TRIGGERED", "Export triggered: Full Human-Readable CSV Vault & Settings export generated.")
        }
        val apps = allApps.value
        val vault = encryptedVaultItems.value
        val trash = trashVaultItems.value
        val sb = StringBuilder()
        sb.append("RecordType,ID,Title/Name,Category/Package,Content/Locked,Timestamp\n")

        apps.forEach { app ->
            sb.append("APP,${app.packageName.hashCode()},${csvEscape(app.appName)},${csvEscape(app.packageName)},Locked=${app.isLocked},${app.lastUnlockedTimestamp}\n")
        }
        vault.forEach { item ->
            sb.append("VAULT_SECRET,${item.id},${csvEscape(item.title)},${csvEscape(item.category)},${csvEscape(item.secretContent)},${item.timestamp}\n")
        }
        trash.forEach { item ->
            sb.append("TRASH_SECRET,${item.id},${csvEscape(item.title)},${csvEscape(item.category)},${csvEscape(item.secretContent)},${item.deletedTimestamp}\n")
        }
        return sb.toString()
    }

    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        result.add(current.toString().trim())
                        current.clear()
                    }
                    else -> current.append(ch)
                }
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    fun importConfigFromCsv(csvData: String): Boolean {
        return try {
            val lines = csvData.lines().filter { it.isNotBlank() }
            if (lines.size <= 1) return false
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val header = lines.first()
                if (header.startsWith("RecordType")) {
                    // Full Human-Readable CSV format
                    lines.drop(1).forEach { line ->
                        val parts = parseCsvRow(line)
                        if (parts.size >= 5 && parts[0] == "APP") {
                            val pkg = parts[3]
                            val lockedPart = parts[4]
                            val isLocked = lockedPart.contains("true", ignoreCase = true)
                            repository.setAppLockState(pkg, isLocked)
                        }
                    }
                } else {
                    // Standard config CSV format
                    lines.drop(1).forEach { line ->
                        val parts = parseCsvRow(line)
                        if (parts.size >= 4) {
                            val pkg = parts[0]
                            val isLocked = parts[3].toBooleanStrictOrNull() ?: false
                            repository.setAppLockState(pkg, isLocked)
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun triggerImmediateLockAll() {
        viewModelScope.launch {
            repository.setAllAppsLockState(true)
            repository.logSecurityEvent("IMMEDIATE_LOCK_TRIGGERED", "Immediate Lock executed for all apps")
        }
    }

    fun addScheduleRule(rule: com.example.data.model.ScheduleRuleEntity) {
        viewModelScope.launch {
            repository.addScheduleRule(rule)
        }
    }

    fun deleteScheduleRule(id: Long) {
        viewModelScope.launch {
            repository.deleteScheduleRule(id)
        }
    }

    fun toggleScheduleRule(id: Long, isEnabled: Boolean) {
        viewModelScope.launch {
            repository.toggleScheduleRule(id, isEnabled)
        }
    }

    fun resetUnlockStats() {
        viewModelScope.launch {
            repository.resetUnlockCounts()
        }
    }

    private val backupManager by lazy { com.example.service.OfflineBackupManager(getApplication()) }

    suspend fun exportEncryptedBackup(passphrase: String, includePrivatePhotos: Boolean = true): String {
        val result = backupManager.exportEncryptedBackup(passphrase, includePrivatePhotos)
        recordSuccessfulOperation()
        return result
    }

    suspend fun importEncryptedBackup(backupJson: String, passphrase: String): Boolean {
        val ok = backupManager.importEncryptedBackup(backupJson, passphrase)
        if (ok) {
            refreshPrivatePhotos()
        }
        return ok
    }

    suspend fun exportEncryptedNotesJson(passphrase: String): String {
        val result = backupManager.exportEncryptedNotesJson(passphrase)
        recordSuccessfulOperation()
        return result
    }

    suspend fun importEncryptedNotesJson(jsonPackageStr: String, passphrase: String): Boolean {
        return backupManager.importEncryptedNotesJson(jsonPackageStr, passphrase)
    }

    suspend fun exportEncryptedNotesToFile(passphrase: String): java.io.File {
        val file = backupManager.exportEncryptedNotesToFile(passphrase)
        recordSuccessfulOperation()
        return file
    }

    suspend fun importEncryptedNotesFromFile(file: java.io.File, passphrase: String): Boolean {
        return backupManager.importEncryptedNotesFromFile(file, passphrase)
    }

    suspend fun exportEncryptedBackupToUri(
        uri: android.net.Uri,
        passphrase: String,
        includePrivatePhotos: Boolean = true
    ): Boolean {
        val ok = backupManager.exportEncryptedBackupToUri(uri, passphrase, includePrivatePhotos)
        if (ok) {
            val detail = if (includePrivatePhotos) {
                "AES-256-GCM encrypted .plk vault + private photos backup exported."
            } else {
                "AES-256-GCM encrypted .plk vault backup exported."
            }
            repository.logSecurityEvent("ENCRYPTED_BACKUP_EXPORTED", detail)
            recordSuccessfulOperation()
        }
        return ok
    }

    suspend fun exportPortableVaultToUri(
        uri: android.net.Uri,
        format: com.example.service.VaultExportFormat
    ): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val result = com.example.service.VaultPortableExporter.exportVault(
                items = encryptedVaultItems.value,
                format = format
            )
            val context = getApplication<android.app.Application>()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(result.content.toByteArray(java.nio.charset.StandardCharsets.UTF_8))
                out.flush()
            } ?: return@withContext -1
            repository.logSecurityEvent(
                "VAULT_PORTABLE_EXPORTED",
                "Exported ${result.exportedCount} vault item(s) as ${format.name}."
            )
            recordSuccessfulOperation()
            result.exportedCount
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun exportSecurityLogsCsvToUri(
        uri: android.net.Uri,
        logs: List<com.example.data.model.SecurityLogEntity>
    ): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val csv = com.example.service.SecurityLogCsvExporter.exportLogs(logs)
            val context = getApplication<android.app.Application>()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(java.nio.charset.StandardCharsets.UTF_8))
                out.flush()
            } ?: return@withContext -1
            repository.logSecurityEvent(
                "SECURITY_LOG_EXPORTED",
                "Exported ${logs.size} security audit log event(s) to CSV offline."
            )
            recordSuccessfulOperation()
            logs.size
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun importEncryptedBackupFromUri(uri: android.net.Uri, passphrase: String): Boolean {
        val ok = backupManager.importEncryptedBackupFromUri(uri, passphrase)
        if (ok) {
            refreshPrivatePhotos()
            repository.logSecurityEvent("ENCRYPTED_BACKUP_RESTORED", "AES-256-GCM encrypted .plk vault backup restored.")
            recordSuccessfulOperation()
        }
        return ok
    }

    suspend fun verifyEncryptedBackupFromUri(
        uri: android.net.Uri,
        passphrase: String
    ): com.example.service.BackupVerificationResult {
        val result = backupManager.verifyEncryptedBackupFromUri(uri, passphrase)
        repository.logSecurityEvent(
            "BACKUP_DRY_RUN_VERIFIED",
            "Dry-run .plk backup check completed: ${result.status.name}."
        )
        return result
    }

    suspend fun previewCsvImport(uri: android.net.Uri): com.example.service.CsvImportPreview? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val csvText = com.example.service.CsvVaultImporter.readCsvFromUri(getApplication(), uri)
                ?: return@withContext null
            com.example.service.CsvVaultImporter.parseAndPreview(
                csvText = csvText,
                existingItems = encryptedVaultItems.value
            )
        }

    suspend fun commitCsvImport(preview: com.example.service.CsvImportPreview): Int =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val imported = repository.batchInsertVaultItems(
                items = preview.allNewEntities,
                sourceLabel = preview.sourceFormat.name
            )
            if (imported > 0) {
                recordSuccessfulOperation()
            }
            imported
        }

    fun getBackupDirectory(): java.io.File {
        return backupManager.getBackupDirectory()
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            repository.saveRoomSetting("theme_mode", mode)
            userSettings.setThemeMode(mode)
            repository.logSecurityEvent("THEME_CHANGED", "UI Theme switched to $mode mode (persisted to Room DB & DataStore).")
        }
    }

    // ViewModel-scoped session & Auto-Lock state (survives configuration changes like rotation & theme switch)
    private val _hasSplashFinished = MutableStateFlow(false)
    val hasSplashFinished: StateFlow<Boolean> = _hasSplashFinished.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private var autoLockJob: kotlinx.coroutines.Job? = null
    private var lastActivityResetMs: Long = 0L
    private val _isAppAutoLocked = MutableStateFlow(false)
    val isAppAutoLocked: StateFlow<Boolean> get() = _isAppAutoLocked

    fun markSplashFinished() {
        _hasSplashFinished.value = true
    }

    fun lockApp() {
        _isAuthenticated.value = false
        _isAppAutoLocked.value = true
        cancelAutoLockTimer()
        clearSensitiveState()
    }

    fun resetAutoLockTimer(onTimeout: () -> Unit = {}) {
        autoLockJob?.cancel()
        _isAppAutoLocked.value = false
        val sec = inactivityTimeoutSec.value
        if (sec > 0 && _isAuthenticated.value) {
            lastActivityResetMs = System.currentTimeMillis()
            autoLockJob = viewModelScope.launch {
                kotlinx.coroutines.delay(sec * 1000L)
                _isAuthenticated.value = false
                _isAppAutoLocked.value = true
                clearSensitiveState()
                onTimeout()
                logSecurityEvent("AUTO_LOCK_TRIGGERED", "App automatically locked after $sec seconds of inactivity.")
            }
        }
    }

    fun cancelAutoLockTimer() {
        autoLockJob?.cancel()
        autoLockJob = null
    }

    fun onUserActivity(onTimeout: () -> Unit = {}) {
        if (!_isAuthenticated.value) return
        val now = System.currentTimeMillis()
        if (autoLockJob != null && (now - lastActivityResetMs) < 1_500L) return
        resetAutoLockTimer(onTimeout)
    }

    fun unlockApp() {
        _isAuthenticated.value = true
        _isAppAutoLocked.value = false
        resetAutoLockTimer()
    }

    fun setInactivityTimeoutSec(sec: Int) {
        viewModelScope.launch {
            repository.saveRoomSetting("inactivity_timeout_sec", sec.toString())
            userSettings.setAutoLockInactivitySec(sec)
            repository.logSecurityEvent("INACTIVITY_TIMEOUT_UPDATED", "App UI Inactivity auto-lock set to $sec seconds (persisted to Room DB & DataStore).")
            resetAutoLockTimer()
        }
    }

    fun setBiometricSettingsSecured(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setBiometricSettingsSecured(enabled)
            val logMsg = if (enabled) "Biometric protection enabled for settings screen." else "Biometric protection disabled for settings screen."
            repository.logSecurityEvent("BIOMETRIC_SETTINGS_TOGGLED", logMsg)
        }
    }
}
