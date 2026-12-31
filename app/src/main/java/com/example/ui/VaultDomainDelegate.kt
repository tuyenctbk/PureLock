package com.example.ui

import android.app.Application
import android.net.Uri
import com.example.data.PureLockRepository
import com.example.data.model.EncryptedVaultEntity
import com.example.service.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Modular domain delegate for Encrypted Vault items, password history, AES-256-GCM private photos,
 * portable CSV/JSON export & import, and .plk offline backups.
 */
class VaultDomainDelegate(
    private val application: Application,
    private val repository: PureLockRepository,
    private val coroutineScope: CoroutineScope,
    private val onRecordSuccessfulOperation: () -> Unit,
    private val onClearClipboard: () -> Unit,
    private val getActiveCopiedItemId: () -> Long?
) {
    private val backupManager by lazy { OfflineBackupManager(application) }
    private val photoVaultManager by lazy { EncryptedPhotoVaultManager(application) }

    val encryptedVaultItems: StateFlow<List<EncryptedVaultEntity>> = repository.encryptedVaultItems
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val trashVaultItems: StateFlow<List<EncryptedVaultEntity>> = repository.trashVaultItems
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val vaultPasswordHistory: StateFlow<Map<Long, List<PasswordHistoryEntry>>> =
        repository.vaultPasswordHistoryFlow.stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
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
        coroutineScope.launch {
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
            onRecordSuccessfulOperation()
        }
    }

    fun updateEncryptedVaultItem(item: EncryptedVaultEntity) {
        coroutineScope.launch {
            repository.updateEncryptedVaultItem(item)
            onRecordSuccessfulOperation()
        }
    }

    fun rollbackVaultItemSecret(item: EncryptedVaultEntity, entry: PasswordHistoryEntry) {
        coroutineScope.launch {
            repository.rollbackVaultItemSecret(item, entry)
            onRecordSuccessfulOperation()
        }
    }

    fun clearVaultPasswordHistory(itemId: Long) {
        coroutineScope.launch {
            repository.clearVaultPasswordHistory(itemId)
        }
    }

    fun toggleVaultItemPin(id: Long, isPinned: Boolean) {
        coroutineScope.launch {
            repository.toggleVaultItemPin(id, isPinned)
        }
    }

    fun toggleVaultItemFavorite(id: Long, isFavorite: Boolean) {
        coroutineScope.launch {
            repository.toggleVaultItemFavorite(id, isFavorite)
        }
    }

    fun moveVaultItemToTrash(id: Long) {
        if (getActiveCopiedItemId() == id) {
            onClearClipboard()
        }
        coroutineScope.launch {
            repository.moveVaultItemToTrash(id)
        }
    }

    fun restoreVaultItemFromTrash(id: Long) {
        coroutineScope.launch {
            repository.restoreVaultItemFromTrash(id)
        }
    }

    fun emptyTrashVault() {
        onClearClipboard()
        coroutineScope.launch {
            repository.emptyTrashVault()
        }
    }

    fun deleteEncryptedVaultItem(id: Long) {
        if (getActiveCopiedItemId() == id) {
            onClearClipboard()
        }
        coroutineScope.launch {
            repository.deleteEncryptedVaultItem(id)
        }
    }

    fun bulkSetVaultPinned(ids: Set<Long>, isPinned: Boolean) {
        if (ids.isEmpty()) return
        coroutineScope.launch {
            repository.bulkSetVaultPinned(ids, isPinned)
        }
    }

    fun bulkSetVaultFavorite(ids: Set<Long>, isFavorite: Boolean) {
        if (ids.isEmpty()) return
        coroutineScope.launch {
            repository.bulkSetVaultFavorite(ids, isFavorite)
        }
    }

    fun bulkMoveVaultItemsToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (getActiveCopiedItemId() in ids) {
            onClearClipboard()
        }
        coroutineScope.launch {
            repository.bulkMoveVaultItemsToTrash(ids)
        }
    }

    fun bulkRestoreVaultItemsFromTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        coroutineScope.launch {
            repository.bulkRestoreVaultItemsFromTrash(ids)
        }
    }

    fun bulkDeleteVaultItemsPermanently(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (getActiveCopiedItemId() in ids) {
            onClearClipboard()
        }
        coroutineScope.launch {
            repository.bulkDeleteVaultItemsPermanently(ids)
        }
    }

    suspend fun runVaultIntegrityCheck(): com.example.data.VaultIntegrityResult {
        val result = repository.runVaultIntegrityCheck()
        if (result.isIntact) {
            onRecordSuccessfulOperation()
        }
        return result
    }

    // --- Zero-Permission AES-256-GCM Private Photo Vault ---
    private val _privatePhotos = MutableStateFlow<List<PrivatePhotoEntry>>(emptyList())
    val privatePhotos: StateFlow<List<PrivatePhotoEntry>> = _privatePhotos.asStateFlow()

    private val _isImportingPhotos = MutableStateFlow(false)
    val isImportingPhotos: StateFlow<Boolean> = _isImportingPhotos.asStateFlow()

    init {
        refreshPrivatePhotos()
    }

    fun refreshPrivatePhotos() {
        coroutineScope.launch(Dispatchers.IO) {
            _privatePhotos.value = photoVaultManager.listPhotos()
        }
    }

    fun importPrivatePhotos(uris: List<Uri>, onComplete: (Int) -> Unit = {}) {
        if (uris.isEmpty()) return
        coroutineScope.launch(Dispatchers.IO) {
            _isImportingPhotos.value = true
            var importedCount = 0
            try {
                for (uri in uris) {
                    if (photoVaultManager.importFromUri(application, uri) != null) {
                        importedCount++
                    }
                }
                _privatePhotos.value = photoVaultManager.listPhotos()
                if (importedCount > 0) {
                    repository.logSecurityEvent(
                        "PRIVATE_PHOTO_IMPORTED",
                        "Encrypted and stored $importedCount private photo(s) with AES-256-GCM."
                    )
                    onRecordSuccessfulOperation()
                }
            } finally {
                _isImportingPhotos.value = false
                withContext(Dispatchers.Main) {
                    onComplete(importedCount)
                }
            }
        }
    }

    suspend fun loadDecryptedPhotoThumbnail(photoId: String): ByteArray? =
        withContext(Dispatchers.IO) {
            photoVaultManager.decryptThumbnailBytes(photoId)
        }

    suspend fun loadDecryptedPhotoFull(photoId: String): ByteArray? =
        withContext(Dispatchers.IO) {
            photoVaultManager.decryptFullImageBytes(photoId)
        }

    suspend fun exportPrivatePhotoToUri(photoId: String, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val ok = photoVaultManager.exportPhotoToUri(application, photoId, destinationUri)
            if (ok) {
                repository.logSecurityEvent(
                    "PRIVATE_PHOTO_EXPORTED",
                    "Decrypted copy of a private photo exported via Storage Access Framework."
                )
            }
            ok
        }

    fun deletePrivatePhoto(photoId: String, onDeleted: () -> Unit = {}) {
        coroutineScope.launch(Dispatchers.IO) {
            photoVaultManager.deletePhoto(photoId)
            _privatePhotos.value = photoVaultManager.listPhotos()
            repository.logSecurityEvent("PRIVATE_PHOTO_DELETED", "Encrypted private photo permanently deleted.")
            withContext(Dispatchers.Main) {
                onDeleted()
            }
        }
    }

    fun clearAllPrivatePhotos() {
        coroutineScope.launch(Dispatchers.IO) {
            photoVaultManager.clearAllPhotos()
            _privatePhotos.value = emptyList()
            repository.logSecurityEvent("PRIVATE_PHOTOS_CLEARED", "All encrypted private photos permanently erased.")
        }
    }

    // --- Offline Backups & Portability ---
    suspend fun exportEncryptedBackup(passphrase: String, includePrivatePhotos: Boolean = true): String {
        val result = backupManager.exportEncryptedBackup(passphrase, includePrivatePhotos)
        onRecordSuccessfulOperation()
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
        onRecordSuccessfulOperation()
        return result
    }

    suspend fun importEncryptedNotesJson(jsonPackageStr: String, passphrase: String): Boolean {
        return backupManager.importEncryptedNotesJson(jsonPackageStr, passphrase)
    }

    suspend fun exportEncryptedNotesToFile(passphrase: String): File {
        val file = backupManager.exportEncryptedNotesToFile(passphrase)
        onRecordSuccessfulOperation()
        return file
    }

    suspend fun importEncryptedNotesFromFile(file: File, passphrase: String): Boolean {
        return backupManager.importEncryptedNotesFromFile(file, passphrase)
    }

    suspend fun exportEncryptedBackupToUri(
        uri: Uri,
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
            onRecordSuccessfulOperation()
        }
        return ok
    }

    suspend fun exportPortableVaultToUri(
        uri: Uri,
        format: VaultExportFormat
    ): Int = withContext(Dispatchers.IO) {
        try {
            val activeItems = repository.activeVaultItems.first()
            val result = VaultPortableExporter.exportVault(
                items = activeItems,
                format = format
            )
            application.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(result.content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return@withContext -1
            repository.logSecurityEvent(
                "VAULT_PORTABLE_EXPORTED",
                "Exported ${result.exportedCount} vault item(s) as ${format.name}."
            )
            onRecordSuccessfulOperation()
            result.exportedCount
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun importEncryptedBackupFromUri(uri: Uri, passphrase: String): Boolean {
        val ok = backupManager.importEncryptedBackupFromUri(uri, passphrase)
        if (ok) {
            refreshPrivatePhotos()
            repository.logSecurityEvent("ENCRYPTED_BACKUP_RESTORED", "AES-256-GCM encrypted .plk vault backup restored.")
            onRecordSuccessfulOperation()
        }
        return ok
    }

    suspend fun verifyEncryptedBackupFromUri(
        uri: Uri,
        passphrase: String
    ): BackupVerificationResult {
        val result = backupManager.verifyEncryptedBackupFromUri(uri, passphrase)
        repository.logSecurityEvent(
            "BACKUP_DRY_RUN_VERIFIED",
            "Dry-run .plk backup check completed: ${result.status.name}."
        )
        return result
    }

    suspend fun previewCsvImport(uri: Uri): CsvImportPreview? = withContext(Dispatchers.IO) {
        val csvText = CsvVaultImporter.readCsvFromUri(application, uri) ?: return@withContext null
        val activeItems = repository.activeVaultItems.first()
        CsvVaultImporter.parseAndPreview(
            csvText = csvText,
            existingItems = activeItems
        )
    }

    suspend fun commitCsvImport(preview: CsvImportPreview): Int = withContext(Dispatchers.IO) {
        val imported = repository.batchInsertVaultItems(
            items = preview.allNewEntities,
            sourceLabel = preview.sourceFormat.name
        )
        if (imported > 0) {
            onRecordSuccessfulOperation()
        }
        imported
    }

    fun getBackupDirectory(): File = backupManager.getBackupDirectory()
}
