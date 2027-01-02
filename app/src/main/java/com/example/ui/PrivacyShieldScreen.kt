package com.example.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.DatabaseEncryptionStatus
import com.example.data.PureLockDatabase
import com.example.data.VaultIntegrityResult
import com.example.data.model.SecurityLogEntity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.service.PostureFixTarget
import com.example.service.SecurityLogCsvExporter
import com.example.service.SecurityPostureAnalyzer
import com.example.util.DonationEngagementManager
import com.example.util.PermissionManager
import com.example.util.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyShieldScreen(
    viewModel: PureLockViewModel,
    onNavigateToVault: () -> Unit = {},
    onNavigateToSettings: (SettingsSectionFocus) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val securityLogs by viewModel.securityLogs.collectAsState()
    val allApps by viewModel.allApps.collectAsState()
    val encryptedVaultItems by viewModel.encryptedVaultItems.collectAsState()
    val duressPin by viewModel.duressPin.collectAsState()
    val decoyType by viewModel.decoyType.collectAsState()
    val stealthDecoy by viewModel.stealthDecoy.collectAsState()
    val lastBackupTimestamp by viewModel.lastBackupTimestamp.collectAsState()
    val inactivityTimeoutSec by viewModel.inactivityTimeoutSec.collectAsState()
    val donationEngagementState by viewModel.donationEngagementState.collectAsState()
    val donationBillingState by viewModel.donationBillingState.collectAsState()
    val pendingPostOpMilestone by viewModel.pendingPostOpSupportMilestone.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var showExportDialog by remember { mutableStateOf(false) }
    var logsToExport by remember { mutableStateOf<List<SecurityLogEntity>>(emptyList()) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val exportLogsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val snapshot = logsToExport.ifEmpty { securityLogs }
            coroutineScope.launch {
                val count = viewModel.exportSecurityLogsCsvToUri(uri, snapshot)
                val msg = if (count >= 0) {
                    context.getString(R.string.audit_export_success_toast, count)
                } else {
                    context.getString(R.string.audit_export_error_toast)
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                showExportDialog = false
            }
        }
    }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showRestrictedSettingsHelp by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var isRunningAudit by remember { mutableStateOf(false) }
    var latestIntegrityResult by remember { mutableStateOf<VaultIntegrityResult?>(null) }

    var isAccessibilityGranted by remember { mutableStateOf(PermissionUtils.isAccessibilityServiceEnabled(context)) }
    var isOverlayGranted by remember { mutableStateOf(PermissionUtils.isOverlayPermissionGranted(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityGranted = PermissionUtils.isAccessibilityServiceEnabled(context)
                isOverlayGranted = PermissionUtils.isOverlayPermissionGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val lockedAppsCount = remember(allApps) { allApps.count { it.isLocked } }
    val protectionScore = if (allApps.isNotEmpty()) (lockedAppsCount * 100) / allApps.size else 100
    val postureReport = remember(
        isAccessibilityGranted,
        isOverlayGranted,
        encryptedVaultItems,
        duressPin,
        decoyType,
        stealthDecoy,
        lastBackupTimestamp,
        inactivityTimeoutSec
    ) {
        SecurityPostureAnalyzer.evaluate(
            isAccessibilityGranted = isAccessibilityGranted,
            isOverlayGranted = isOverlayGranted,
            vaultItems = encryptedVaultItems,
            duressPinSet = duressPin.isNotBlank(),
            decoyType = decoyType,
            stealthDecoy = stealthDecoy,
            lastBackupTimestamp = lastBackupTimestamp,
            inactivityTimeoutSec = inactivityTimeoutSec
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PureLockLogoEmblem(
                        size = 38.dp,
                        showGlowRing = false,
                        badgeBackground = MaterialTheme.colorScheme.primaryContainer
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.nav_audit),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.splash_badge_offline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showInfoDialog = true },
                        modifier = Modifier.testTag("btn_audit_info")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = stringResource(R.string.shield_details_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Interactive Security Posture Checklist with 1-Tap Quick Fixes
            SecurityPostureChecklistCard(
                report = postureReport,
                onQuickFix = { target ->
                    when (target) {
                        PostureFixTarget.ACCESSIBILITY_PERMISSION -> showAccessibilityDisclosure = true
                        PostureFixTarget.OVERLAY_PERMISSION -> PermissionUtils.openOverlaySettings(context)
                        PostureFixTarget.VAULT_HEALTH,
                        PostureFixTarget.VAULT_ADD_2FA -> onNavigateToVault()
                        PostureFixTarget.SETTINGS_STEALTH -> onNavigateToSettings(SettingsSectionFocus.STEALTH)
                        PostureFixTarget.SETTINGS_BACKUP -> onNavigateToSettings(SettingsSectionFocus.BACKUP)
                        PostureFixTarget.SETTINGS_AUTOLOCK -> onNavigateToSettings(SettingsSectionFocus.AUTOLOCK)
                    }
                }
            )

            // Service Privileges Status Strip
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Accessibility Service Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isAccessibilityGranted) Icons.Default.CheckCircle else Icons.Default.AccessibilityNew,
                                contentDescription = null,
                                tint = if (isAccessibilityGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        stringResource(R.string.onboarding_perm_acc_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.status_parenthesized_format,
                                            stringResource(if (isAccessibilityGranted) R.string.perm_status_active else R.string.perm_status_inactive)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isAccessibilityGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    stringResource(R.string.onboarding_perm_acc_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!isAccessibilityGranted) {
                            OutlinedButton(
                                onClick = { showAccessibilityDisclosure = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("btn_grant_accessibility")
                            ) {
                                Text(stringResource(R.string.perm_action_grant), fontSize = 12.sp)
                            }
                        }
                    }

                    if (!isAccessibilityGranted) {
                        TextButton(
                            onClick = { showRestrictedSettingsHelp = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Text(
                                text = stringResource(R.string.restricted_settings_help_btn),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                    // Overlay Permission Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isOverlayGranted) Icons.Default.CheckCircle else Icons.Default.Layers,
                                contentDescription = null,
                                tint = if (isOverlayGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        stringResource(R.string.onboarding_perm_overlay_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.status_parenthesized_format,
                                            stringResource(if (isOverlayGranted) R.string.perm_status_granted else R.string.perm_status_required)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isOverlayGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    stringResource(R.string.onboarding_perm_overlay_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!isOverlayGranted) {
                            OutlinedButton(
                                onClick = { PermissionUtils.openOverlaySettings(context) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("btn_grant_overlay")
                            ) {
                                Text(stringResource(R.string.perm_action_grant), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            val dbEncryptionStatus by produceState(
                initialValue = DatabaseEncryptionStatus(
                    databaseName = PureLockDatabase.DATABASE_NAME,
                    isSqlCipherLoaded = PureLockDatabase.isSqlCipherNativeLoaded(),
                    isEncryptedOnDisk = false,
                    isKeyHardwareWrapped = false
                ),
                key1 = context
            ) {
                value = withContext(Dispatchers.IO) {
                    PureLockDatabase.getEncryptionStatus(context)
                }
            }

            // Interactive Cryptographic Vault Integrity Audit Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.audit_integrity_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.audit_integrity_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    val auditResult = latestIntegrityResult
                    AnimatedVisibility(
                        visible = auditResult != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        if (auditResult != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.audit_integrity_passed_format, auditResult.totalItemsChecked),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = auditResult.hashDigest,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = com.example.ui.theme.MonoFontFamily,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }

                                if (DonationEngagementManager.shouldShowHomeBanner(donationEngagementState)) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showSupportDialog = true }
                                            .testTag("strip_post_audit_support")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocalCafe,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.audit_integrity_support_strip),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Default.ChevronRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (!isRunningAudit) {
                                isRunningAudit = true
                                coroutineScope.launch {
                                    try {
                                        latestIntegrityResult = viewModel.runVaultIntegrityCheck()
                                    } finally {
                                        isRunningAudit = false
                                    }
                                }
                            }
                        },
                        enabled = !isRunningAudit,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_run_integrity_audit")
                    ) {
                        if (isRunningAudit) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.audit_integrity_running))
                        } else {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.audit_integrity_run_btn))
                        }
                    }
                }
            }

            // Security Analytics Dashboard (Threat level gauge, activity bar chart, donut chart, interactive audit stream)
            SecurityAnalyticsDashboard(
                securityLogs = securityLogs,
                protectionScore = protectionScore,
                isSqlCipherActive = dbEncryptionStatus.isSqlCipherLoaded || dbEncryptionStatus.isEncryptedOnDisk,
                backgroundTimeoutSec = inactivityTimeoutSec,
                onClearLogs = { viewModel.clearAllSecurityLogs() },
                onExportLogs = { filtered ->
                    logsToExport = filtered
                    showExportDialog = true
                }
            )
        }
    }

    // Privacy Details Info Dialog
    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.insights_zero_cloud_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.insights_zero_cloud_bullet1), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.insights_zero_cloud_bullet2), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.insights_zero_cloud_bullet3), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    // Accessibility Service Disclosure Dialog
    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            icon = { Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.onboarding_disclosure_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_why_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_why_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_privacy_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_privacy_desc),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        PermissionUtils.openAccessibilitySettings(context)
                    }
                ) {
                    Text(stringResource(R.string.onboarding_disclosure_agree))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Restricted Settings Help Dialog
    if (showRestrictedSettingsHelp) {
        AlertDialog(
            onDismissRequest = { showRestrictedSettingsHelp = false },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.restricted_settings_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.restricted_settings_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(text = stringResource(R.string.restricted_settings_step_1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = stringResource(R.string.restricted_settings_step_2), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = stringResource(R.string.restricted_settings_step_3), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = stringResource(R.string.restricted_settings_step_4), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestrictedSettingsHelp = false
                        PermissionUtils.openAppInfoSettings(context)
                    }
                ) {
                    Text(stringResource(R.string.restricted_settings_open_app_info))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestrictedSettingsHelp = false }) {
                    Text(stringResource(R.string.ok))
                }
            }
        )
    }

    // Export Logs Dialog (Offline CSV file via SAF or Copy)
    if (showExportDialog) {
        val activeExportLogs = logsToExport.ifEmpty { securityLogs }
        val exportText = remember(activeExportLogs) {
            SecurityLogCsvExporter.exportLogs(activeExportLogs)
        }

        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            icon = { Icon(Icons.Default.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.audit_export_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.privacy_export_csv_header, activeExportLogs.size), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = exportText.take(360) + if (exportText.length > 360) "..." else "",
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 5
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PermissionManager.recordSettingsOpened()
                        exportLogsCsvLauncher.launch(SecurityLogCsvExporter.defaultFileName())
                    },
                    modifier = Modifier.testTag("btn_save_audit_csv")
                ) {
                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.audit_export_save_csv_btn))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(exportText))
                            Toast.makeText(context, context.getString(R.string.privacy_export_copied_toast), Toast.LENGTH_SHORT).show()
                            showExportDialog = false
                        },
                        modifier = Modifier.testTag("btn_copy_audit_csv")
                    ) {
                        Text(stringResource(R.string.generator_btn_copy))
                    }
                    TextButton(onClick = { showExportDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        )
    }

    val milestone = pendingPostOpMilestone
    if (milestone != null) {
        PostOperationSupportDialog(
            milestoneCount = milestone,
            onSupportClick = {
                viewModel.dismissPostOpSupportPrompt()
                showSupportDialog = true
            },
            onDismiss = { viewModel.dismissPostOpSupportPrompt() }
        )
    }

    if (showSupportDialog) {
        SupportDevelopmentDialog(
            engagementState = donationEngagementState,
            billingState = donationBillingState,
            onLaunchGooglePlay = { launchContext, tier ->
                viewModel.launchGooglePlayDonation(launchContext, tier)
            },
            onClearBillingStatus = { viewModel.clearDonationBillingStatus() },
            onDismiss = { showSupportDialog = false }
        )
    }
}
