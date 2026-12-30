package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PureLockDatabase
import com.example.data.PureLockPreferences
import com.example.data.PureLockRepository
import com.example.data.UserSettingsManager
import com.example.data.VaultIntegrityResult
import com.example.data.model.EncryptedVaultEntity
import com.example.data.model.IntruderSelfieEntity
import com.example.data.model.LockedAppEntity
import com.example.data.model.ScheduleRuleEntity
import com.example.data.model.SecurityLogEntity
import com.example.service.*
import com.example.util.ClipboardSecurityManager
import com.example.util.DonationEngagementManager
import com.example.util.DonationEngagementState
import com.example.util.FirebaseManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Main ViewModel orchestrating user settings, authentication lifecycle, donation billing,
 * security logs, and delegating modular domains to [VaultDomainDelegate] and [ShieldDomainDelegate].
 */
class PureLockViewModel(application: Application) : AndroidViewModel(application) {

    val repository: PureLockRepository
    val userSettings: UserSettingsManager

    private val donationBillingManager: DonationBillingManager

    // --- Centralized Clipboard Security with EXTRA_IS_SENSITIVE and Auto-Wipe ---
    private val _activeCopiedItemId = MutableStateFlow<Long?>(null)
    val activeCopiedItemId: StateFlow<Long?> = _activeCopiedItemId.asStateFlow()

    val clipboardCountdown: StateFlow<Int> = ClipboardSecurityManager.clipboardClearCountdown
    val isSensitiveClipActive: StateFlow<Boolean> = ClipboardSecurityManager.isSensitiveClipActive

    // --- Modular Domain Delegates ---
    val vaultDelegate: VaultDomainDelegate
    val shieldDelegate: ShieldDomainDelegate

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

        vaultDelegate = VaultDomainDelegate(
            application = application,
            repository = repository,
            coroutineScope = viewModelScope,
            onRecordSuccessfulOperation = { recordSuccessfulOperation() },
            onClearClipboard = { clearClipboardNow() },
            getActiveCopiedItemId = { _activeCopiedItemId.value }
        )

        shieldDelegate = ShieldDomainDelegate(
            repository = repository,
            coroutineScope = viewModelScope
        )

        donationBillingManager = DonationBillingManager(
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

        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.initializeDefaultAppsIfNeeded()
                repository.clearOldLogsAndCache()
                repository.preferences.trashPurgeDays.first().let { days ->
                    repository.purgeTrashVault(days)
                }
                DatabaseChecksumManager(application).validateChecksumAndLog()
                BackupHealthService(application).checkBackupHealth()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Immediately lock in-app session whenever Quick Settings Tile, Widget, or Screen-Off broadcasts lockdown
        viewModelScope.launch {
            LockdownSignalBus.lockdownEvents.collect {
                lockApp()
            }
        }
    }

    override fun onCleared() {
        donationBillingManager.release()
        super.onCleared()
    }

    // --- Vault Domain Delegation ---
    val encryptedVaultItems: StateFlow<List<EncryptedVaultEntity>> get() = vaultDelegate.encryptedVaultItems
    val trashVaultItems: StateFlow<List<EncryptedVaultEntity>> get() = vaultDelegate.trashVaultItems
    val vaultPasswordHistory: StateFlow<Map<Long, List<PasswordHistoryEntry>>> get() = vaultDelegate.vaultPasswordHistory

    fun saveEncryptedVaultItem(
        title: String,
        secretContent: String,
        category: String = "NOTE",
        username: String = "",
        websiteOrApp: String = "",
        notes: String = "",
        isPinned: Boolean = false,
        isFavorite: Boolean = false
    ) = vaultDelegate.saveEncryptedVaultItem(
        title = title,
        secretContent = secretContent,
        category = category,
        username = username,
        websiteOrApp = websiteOrApp,
        notes = notes,
        isPinned = isPinned,
        isFavorite = isFavorite
    )

    fun updateEncryptedVaultItem(item: EncryptedVaultEntity) = vaultDelegate.updateEncryptedVaultItem(item)
    fun rollbackVaultItemSecret(item: EncryptedVaultEntity, entry: PasswordHistoryEntry) = vaultDelegate.rollbackVaultItemSecret(item, entry)
    fun clearVaultPasswordHistory(itemId: Long) = vaultDelegate.clearVaultPasswordHistory(itemId)
    fun toggleVaultItemPin(id: Long, isPinned: Boolean) = vaultDelegate.toggleVaultItemPin(id, isPinned)
    fun toggleVaultItemFavorite(id: Long, isFavorite: Boolean) = vaultDelegate.toggleVaultItemFavorite(id, isFavorite)
    fun moveVaultItemToTrash(id: Long) = vaultDelegate.moveVaultItemToTrash(id)
    fun restoreVaultItemFromTrash(id: Long) = vaultDelegate.restoreVaultItemFromTrash(id)
    fun emptyTrashVault() = vaultDelegate.emptyTrashVault()
    fun deleteEncryptedVaultItem(id: Long) = vaultDelegate.deleteEncryptedVaultItem(id)
    fun bulkSetVaultPinned(ids: Set<Long>, isPinned: Boolean) = vaultDelegate.bulkSetVaultPinned(ids, isPinned)
    fun bulkSetVaultFavorite(ids: Set<Long>, isFavorite: Boolean) = vaultDelegate.bulkSetVaultFavorite(ids, isFavorite)
    fun bulkMoveVaultItemsToTrash(ids: Set<Long>) = vaultDelegate.bulkMoveVaultItemsToTrash(ids)
    fun bulkRestoreVaultItemsFromTrash(ids: Set<Long>) = vaultDelegate.bulkRestoreVaultItemsFromTrash(ids)
    fun bulkDeleteVaultItemsPermanently(ids: Set<Long>) = vaultDelegate.bulkDeleteVaultItemsPermanently(ids)
    suspend fun runVaultIntegrityCheck(): VaultIntegrityResult = vaultDelegate.runVaultIntegrityCheck()

    // --- Private Photos Delegation ---
    val privatePhotos: StateFlow<List<PrivatePhotoEntry>> get() = vaultDelegate.privatePhotos
    val isImportingPhotos: StateFlow<Boolean> get() = vaultDelegate.isImportingPhotos
    fun refreshPrivatePhotos() = vaultDelegate.refreshPrivatePhotos()
    fun importPrivatePhotos(uris: List<Uri>, onComplete: (Int) -> Unit = {}) = vaultDelegate.importPrivatePhotos(uris, onComplete)
    suspend fun loadDecryptedPhotoThumbnail(photoId: String): ByteArray? = vaultDelegate.loadDecryptedPhotoThumbnail(photoId)
    suspend fun loadDecryptedPhotoFull(photoId: String): ByteArray? = vaultDelegate.loadDecryptedPhotoFull(photoId)
    suspend fun exportPrivatePhotoToUri(photoId: String, destinationUri: Uri): Boolean = vaultDelegate.exportPrivatePhotoToUri(photoId, destinationUri)
    fun deletePrivatePhoto(photoId: String, onDeleted: () -> Unit = {}) = vaultDelegate.deletePrivatePhoto(photoId, onDeleted)
    fun clearAllPrivatePhotos() = vaultDelegate.clearAllPrivatePhotos()

    // --- Offline Backups & Portability Delegation ---
    suspend fun exportEncryptedBackup(passphrase: String, includePrivatePhotos: Boolean = true): String =
        vaultDelegate.exportEncryptedBackup(passphrase, includePrivatePhotos)

    suspend fun importEncryptedBackup(backupJson: String, passphrase: String): Boolean =
        vaultDelegate.importEncryptedBackup(backupJson, passphrase)

    suspend fun exportEncryptedNotesJson(passphrase: String): String =
        vaultDelegate.exportEncryptedNotesJson(passphrase)

    suspend fun importEncryptedNotesJson(jsonPackageStr: String, passphrase: String): Boolean =
        vaultDelegate.importEncryptedNotesJson(jsonPackageStr, passphrase)

    suspend fun exportEncryptedNotesToFile(passphrase: String): File =
        vaultDelegate.exportEncryptedNotesToFile(passphrase)

    suspend fun importEncryptedNotesFromFile(file: File, passphrase: String): Boolean =
        vaultDelegate.importEncryptedNotesFromFile(file, passphrase)

    suspend fun exportEncryptedBackupToUri(uri: Uri, passphrase: String, includePrivatePhotos: Boolean = true): Boolean =
        vaultDelegate.exportEncryptedBackupToUri(uri, passphrase, includePrivatePhotos)

    suspend fun exportPortableVaultToUri(uri: Uri, format: VaultExportFormat): Int =
        vaultDelegate.exportPortableVaultToUri(uri, format)

    suspend fun importEncryptedBackupFromUri(uri: Uri, passphrase: String): Boolean =
        vaultDelegate.importEncryptedBackupFromUri(uri, passphrase)

    suspend fun verifyEncryptedBackupFromUri(uri: Uri, passphrase: String): BackupVerificationResult =
        vaultDelegate.verifyEncryptedBackupFromUri(uri, passphrase)

    suspend fun previewCsvImport(uri: Uri): CsvImportPreview? = vaultDelegate.previewCsvImport(uri)
    suspend fun commitCsvImport(preview: CsvImportPreview): Int = vaultDelegate.commitCsvImport(preview)
    fun getBackupDirectory(): File = vaultDelegate.getBackupDirectory()

    // --- Shield Domain Delegation ---
    val allApps: StateFlow<List<LockedAppEntity>> get() = shieldDelegate.allApps
    val activeLockedAppsCount: StateFlow<Int> get() = shieldDelegate.activeLockedAppsCount
    val scheduleRules: StateFlow<List<ScheduleRuleEntity>> get() = shieldDelegate.scheduleRules
    val isSyncingApps: StateFlow<Boolean> get() = shieldDelegate.isSyncingApps

    fun syncInstalledApps(onComplete: (Int) -> Unit = {}) = shieldDelegate.syncInstalledApps(onComplete)
    fun toggleAppLock(packageName: String, currentIsLocked: Boolean) = shieldDelegate.toggleAppLock(packageName, currentIsLocked)
    fun toggleLockState(packageName: String, currentIsLocked: Boolean) = toggleAppLock(packageName, currentIsLocked)
    fun setAllAppsLockState(isLocked: Boolean) = shieldDelegate.setAllAppsLockState(isLocked)
    fun applyAppLockProfile(profile: AppLockProfile, onApplied: (AppLockProfilePlan, Map<String, Boolean>) -> Unit = { _, _ -> }) =
        shieldDelegate.applyAppLockProfile(profile, onApplied)
    fun restoreAppLockSnapshot(snapshot: Map<String, Boolean>) = shieldDelegate.restoreAppLockSnapshot(snapshot)
    fun triggerImmediateLockAll() = shieldDelegate.triggerImmediateLockAll()
    fun addScheduleRule(rule: ScheduleRuleEntity) = shieldDelegate.addScheduleRule(rule)
    fun deleteScheduleRule(id: Long) = shieldDelegate.deleteScheduleRule(id)
    fun toggleScheduleRule(id: Long, isEnabled: Boolean) = shieldDelegate.toggleScheduleRule(id, isEnabled)
    fun resetUnlockStats() = shieldDelegate.resetUnlockStats()

    // --- Clipboard Security Helpers ---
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
        ClipboardSecurityManager.copySensitive(
            context = getApplication(),
            label = label,
            sensitiveText = sensitiveText,
            autoClearDurationSec = duration
        )
    }

    fun clearClipboardNow() {
        _activeCopiedItemId.value = null
        ClipboardSecurityManager.clearClipboard(getApplication(), showNotification = false)
    }

    fun clearSensitiveState() {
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

    // --- Security Logs & Intruder Selfies ---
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

    suspend fun exportSecurityLogsCsvToUri(
        uri: Uri,
        logs: List<SecurityLogEntity>
    ): Int = withContext(Dispatchers.IO) {
        try {
            val csv = SecurityLogCsvExporter.exportLogs(logs)
            val context = getApplication<Application>()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(StandardCharsets.UTF_8))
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

    // --- App Preferences & Settings Flow ---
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
            FirebaseManager.logEvent("onboarding_complete", mapOf("security_type" to securityType))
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
            FirebaseManager.logEvent("vault_unlocked", mapOf("total_unlocks" to count.toString()))
        }
    }

    // --- Non-Intrusive Multi-Channel Donation Engagement & Billing ---
    private var launchRecordedThisProcess = false
    private var postOpPromptShownThisSession = false

    val donationEngagementState: StateFlow<DonationEngagementState> =
        userSettings.donationEngagementState
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = DonationEngagementState()
            )

    val shouldShowHomeDonationBanner: StateFlow<Boolean> = donationEngagementState
        .map { DonationEngagementManager.shouldShowHomeBanner(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val donationBillingState: StateFlow<DonationBillingUiState>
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
            if (DonationEngagementManager.shouldShowPostOperationPrompt(
                    state = updatedState,
                    sessionAlreadyPrompted = postOpPromptShownThisSession
                )
            ) {
                val milestone = DonationEngagementManager.getMilestoneReached(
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

    fun launchGooglePlayDonation(tier: DonationTier) {
        donationBillingManager.launchDonationFlow(tier)
    }

    fun launchGooglePlayDonation(context: Context, tier: DonationTier) {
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
        val normalized = ShakeSensitivity.fromKey(level).key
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

    // --- CSV Config Export & Import ---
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
            viewModelScope.launch(Dispatchers.IO) {
                val header = lines.first()
                if (header.startsWith("RecordType")) {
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
        } catch (_: Exception) {
            false
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            repository.saveRoomSetting("theme_mode", mode)
            userSettings.setThemeMode(mode)
            repository.logSecurityEvent("THEME_CHANGED", "UI Theme switched to $mode mode (persisted to Room DB & DataStore).")
        }
    }

    // --- Inactivity Auto-Lock & Session Lifecycle ---
    private val _hasSplashFinished = MutableStateFlow(false)
    val hasSplashFinished: StateFlow<Boolean> = _hasSplashFinished.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private var autoLockJob: Job? = null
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
                delay(sec * 1000L)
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
