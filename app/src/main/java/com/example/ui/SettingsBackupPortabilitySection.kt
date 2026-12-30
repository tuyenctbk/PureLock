package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.BackupVerificationResult
import com.example.service.CsvImportPreview
import com.example.service.VaultExportFormat
import com.example.service.VaultPortableExporter
import com.example.util.LocaleDateFormatter
import com.example.util.PermissionManager
import kotlinx.coroutines.launch

/**
 * Self-contained Backup, Dry-Run .plk Verifier, CSV Import, Portable Export (PIN-gated),
 * and Autofill settings module extracted from InvisibleSuiteScreen.kt.
 * Uses zero-permission Android SAF document launchers exclusively.
 */
@Composable
fun SettingsBackupPortabilitySection(
    viewModel: PureLockViewModel,
    masterPin: String,
    encryptedVaultItems: List<EncryptedVaultEntity>,
    privatePhotosCount: Int,
    lastBackupTimestamp: Long,
    highlighted: Boolean
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showExportBackupDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var includePhotosInBackup by remember { mutableStateOf(true) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingExportIncludePhotos by remember { mutableStateOf(true) }

    var showImportBackupDialog by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importPassphrase by remember { mutableStateOf("") }
    var isBackupBusy by remember { mutableStateOf(false) }

    var showVerifyBackupDialog by remember { mutableStateOf(false) }
    var pendingVerifyUri by remember { mutableStateOf<Uri?>(null) }
    var verifyPassphrase by remember { mutableStateOf("") }
    var isVerifyingBackup by remember { mutableStateOf(false) }
    var verifyBackupResult by remember { mutableStateOf<BackupVerificationResult?>(null) }

    var pendingCsvPreview by remember { mutableStateOf<CsvImportPreview?>(null) }
    var isCsvImporting by remember { mutableStateOf(false) }

    var showPortableExportDialog by remember { mutableStateOf(false) }
    var pendingPortableExportFormat by remember { mutableStateOf<VaultExportFormat?>(null) }

    // SAF Activity Launchers (Zero Storage Permissions)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingExportPassphrase
        val withPhotos = pendingExportIncludePhotos
        pendingExportPassphrase = null
        if (uri != null && !pass.isNullOrEmpty()) {
            isBackupBusy = true
            coroutineScope.launch {
                val ok = try {
                    viewModel.exportEncryptedBackupToUri(uri, pass, includePrivatePhotos = withPhotos)
                } finally {
                    isBackupBusy = false
                }
                val msg = if (ok) {
                    context.getString(R.string.export_file_success, uri.lastPathSegment ?: "purelock_backup.plk")
                } else {
                    context.getString(R.string.import_file_error)
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            importPassphrase = ""
            showImportBackupDialog = true
        }
    }

    val verifyBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingVerifyUri = uri
            verifyPassphrase = ""
            verifyBackupResult = null
            showVerifyBackupDialog = true
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val preview = viewModel.previewCsvImport(uri)
                if (preview != null) {
                    pendingCsvPreview = preview
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.csv_import_parse_error_toast),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val handlePortableExportUri: (Uri?) -> Unit = { uri ->
        val fmt = pendingPortableExportFormat
        pendingPortableExportFormat = null
        if (uri != null && fmt != null) {
            coroutineScope.launch {
                val exportedCount = viewModel.exportPortableVaultToUri(uri, fmt)
                val msg = if (exportedCount >= 0) {
                    context.getString(R.string.vault_export_success_toast, exportedCount)
                } else {
                    context.getString(R.string.vault_export_error_toast)
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportPortableCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
        onResult = handlePortableExportUri
    )

    val exportPortableJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = handlePortableExportUri
    )

    SettingsSectionCard(
        title = stringResource(R.string.settings_section_backup_portability),
        highlighted = highlighted
    ) {
        val backupDateFormatted = remember(lastBackupTimestamp) {
            if (lastBackupTimestamp > 0L) {
                LocaleDateFormatter.formatMediumDateTime(lastBackupTimestamp)
            } else null
        }

        SettingsActionRow(
            icon = Icons.Default.FileUpload,
            title = stringResource(R.string.suite_export_backup_title),
            subtitle = backupDateFormatted ?: stringResource(R.string.suite_export_backup_desc),
            onClick = {
                if (!isBackupBusy) {
                    exportPassphrase = ""
                    includePhotosInBackup = true
                    showExportBackupDialog = true
                }
            },
            testTag = "btn_export_encrypted_backup"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

        SettingsActionRow(
            icon = Icons.Default.FileDownload,
            title = stringResource(R.string.suite_import_backup_title),
            subtitle = stringResource(R.string.suite_import_backup_desc),
            onClick = {
                if (!isBackupBusy) {
                    PermissionManager.recordSettingsOpened()
                    importBackupLauncher.launch(arrayOf("*/*"))
                }
            },
            testTag = "btn_import_encrypted_backup"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

        // Dry-Run Encrypted .plk Backup Verifier
        SettingsActionRow(
            icon = Icons.Default.VerifiedUser,
            title = stringResource(R.string.backup_verify_row_title),
            subtitle = stringResource(R.string.backup_verify_row_desc),
            onClick = {
                if (!isVerifyingBackup) {
                    PermissionManager.recordSettingsOpened()
                    verifyBackupLauncher.launch(arrayOf("*/*"))
                }
            },
            testTag = "btn_verify_encrypted_backup"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

        // Offline Chrome / Bitwarden / 1Password CSV Password Importer
        SettingsActionRow(
            icon = Icons.Default.TableChart,
            title = stringResource(R.string.csv_import_row_title),
            subtitle = stringResource(R.string.csv_import_row_desc),
            onClick = {
                if (!isCsvImporting) {
                    PermissionManager.recordSettingsOpened()
                    importCsvLauncher.launch(
                        arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
                    )
                }
            },
            testTag = "btn_import_csv_passwords"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

        // Portable CSV / JSON Vault Export (PIN-gated)
        SettingsActionRow(
            icon = Icons.Default.Download,
            title = stringResource(R.string.vault_export_row_title),
            subtitle = stringResource(R.string.vault_export_row_desc),
            onClick = { showPortableExportDialog = true },
            testTag = "btn_export_portable_vault"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            SettingsActionRow(
                icon = Icons.Default.Password,
                title = stringResource(R.string.autofill_title),
                subtitle = stringResource(R.string.autofill_desc),
                onClick = {
                    PermissionManager.recordSettingsOpened()
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        PermissionManager.openAppSettings(context)
                    }
                },
                testTag = "btn_enable_autofill"
            )
        }
    }

    if (showExportBackupDialog) {
        ExportEncryptedBackupDialog(
            passphrase = exportPassphrase,
            includePhotos = includePhotosInBackup,
            privatePhotoCount = privatePhotosCount,
            onPassphraseChange = { exportPassphrase = it },
            onIncludePhotosChange = { includePhotosInBackup = it },
            onExport = {
                pendingExportPassphrase = exportPassphrase
                pendingExportIncludePhotos = includePhotosInBackup
                exportPassphrase = ""
                showExportBackupDialog = false
                PermissionManager.recordSettingsOpened()
                exportBackupLauncher.launch("purelock_backup_${System.currentTimeMillis()}.plk")
            },
            onDismiss = { showExportBackupDialog = false }
        )
    }

    if (showImportBackupDialog && pendingImportUri != null) {
        ImportEncryptedBackupDialog(
            passphrase = importPassphrase,
            isBusy = isBackupBusy,
            onPassphraseChange = { importPassphrase = it },
            onImport = {
                val uri = pendingImportUri ?: return@ImportEncryptedBackupDialog
                val pass = importPassphrase
                importPassphrase = ""
                showImportBackupDialog = false
                pendingImportUri = null
                isBackupBusy = true
                coroutineScope.launch {
                    val ok = try {
                        viewModel.importEncryptedBackupFromUri(uri, pass)
                    } finally {
                        isBackupBusy = false
                    }
                    Toast.makeText(
                        context,
                        context.getString(if (ok) R.string.backup_photos_restored_toast else R.string.import_file_error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDismiss = { showImportBackupDialog = false; pendingImportUri = null }
        )
    }

    if (showVerifyBackupDialog && pendingVerifyUri != null) {
        BackupVerifierDialog(
            passphrase = verifyPassphrase,
            isBusy = isVerifyingBackup,
            result = verifyBackupResult,
            onPassphraseChange = {
                verifyPassphrase = it
                verifyBackupResult = null
            },
            onVerify = {
                val uri = pendingVerifyUri ?: return@BackupVerifierDialog
                val pass = verifyPassphrase
                isVerifyingBackup = true
                coroutineScope.launch {
                    val result = try {
                        viewModel.verifyEncryptedBackupFromUri(uri, pass)
                    } finally {
                        isVerifyingBackup = false
                    }
                    verifyBackupResult = result
                }
            },
            onDismiss = {
                showVerifyBackupDialog = false
                pendingVerifyUri = null
                verifyPassphrase = ""
                verifyBackupResult = null
            }
        )
    }

    val activeCsvPreview = pendingCsvPreview
    if (activeCsvPreview != null) {
        CsvImportPreviewDialog(
            preview = activeCsvPreview,
            isImporting = isCsvImporting,
            onConfirmImport = {
                isCsvImporting = true
                coroutineScope.launch {
                    val count = try {
                        viewModel.commitCsvImport(activeCsvPreview)
                    } finally {
                        isCsvImporting = false
                    }
                    pendingCsvPreview = null
                    Toast.makeText(
                        context,
                        context.getString(R.string.csv_import_success_toast, count),
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDismiss = { pendingCsvPreview = null }
        )
    }

    if (showPortableExportDialog) {
        VaultExportDialog(
            vaultItems = encryptedVaultItems,
            expectedMasterPin = masterPin,
            onDismiss = { showPortableExportDialog = false },
            onExportAuthorized = { format ->
                showPortableExportDialog = false
                pendingPortableExportFormat = format
                val fileName = VaultPortableExporter.defaultFileName(format)
                PermissionManager.recordSettingsOpened()
                if (format == VaultExportFormat.JSON) {
                    exportPortableJsonLauncher.launch(fileName)
                } else {
                    exportPortableCsvLauncher.launch(fileName)
                }
            }
        )
    }
}
