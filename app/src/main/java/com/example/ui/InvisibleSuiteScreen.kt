package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.review.InAppReviewAndShareManager
import com.example.service.InAppUpdateStatus
import com.example.service.InAppUpdateUiState
import com.example.util.SmartPromptsManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvisibleSuiteScreen(
    viewModel: PureLockViewModel,
    initialFocusSection: SettingsSectionFocus? = null,
    onFocusConsumed: () -> Unit = {},
    inAppUpdateState: InAppUpdateUiState = InAppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onStartAvailableUpdate: () -> Unit = {},
    onCompleteUpdate: () -> Unit = {}
) {
    val masterPin by viewModel.masterPin.collectAsState()
    val encryptedVaultItems by viewModel.encryptedVaultItems.collectAsState()
    val masterPattern by viewModel.masterPattern.collectAsState()
    val masterKnock by viewModel.masterKnock.collectAsState()
    val securityType by viewModel.securityType.collectAsState()
    val stealthDecoy by viewModel.stealthDecoy.collectAsState()
    val decoyType by viewModel.decoyType.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val shakeToLockEnabled by viewModel.shakeToLockEnabled.collectAsState()
    val shakeSensitivity by viewModel.shakeSensitivity.collectAsState()
    val inactivityTimeoutSec by viewModel.inactivityTimeoutSec.collectAsState()
    val gracePeriodMs by viewModel.gracePeriodMs.collectAsState()
    val duressPin by viewModel.duressPin.collectAsState()
    val randomKeyboard by viewModel.randomKeyboard.collectAsState()
    val hidePatternPath by viewModel.hidePatternPath.collectAsState()
    val intruderCapture by viewModel.intruderCapture.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()
    val clipboardAutoClearSec by viewModel.clipboardAutoClearSec.collectAsState()
    val trashPurgeDays by viewModel.trashPurgeDays.collectAsState()
    val lastBackupTimestamp by viewModel.lastBackupTimestamp.collectAsState()
    val privatePhotos by viewModel.privatePhotos.collectAsState()
    val donationEngagementState by viewModel.donationEngagementState.collectAsState()
    val donationBillingState by viewModel.donationBillingState.collectAsState()

    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Search & Deep-Link Section Filtering
    var searchQuery by remember { mutableStateOf("") }
    var activeSectionFilter by remember { mutableStateOf(SettingsSectionFocus.ALL) }
    var highlightedSection by remember { mutableStateOf<SettingsSectionFocus?>(null) }

    LaunchedEffect(initialFocusSection) {
        if (initialFocusSection != null && initialFocusSection != SettingsSectionFocus.ALL) {
            searchQuery = ""
            activeSectionFilter = initialFocusSection
            highlightedSection = initialFocusSection
            scrollState.animateScrollTo(0)
            onFocusConsumed()
        }
    }

    // Dialog States
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogMessage by remember { mutableStateOf<String?>(null) }
    var showSupportDialog by remember { mutableStateOf(false) }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var newPinInput by remember { mutableStateOf("") }
    var confirmNewPinInput by remember { mutableStateOf("") }
    var changePinError by remember { mutableStateOf<String?>(null) }


    var showChangePatternDialog by remember { mutableStateOf(false) }
    var newPatternNodes by remember { mutableStateOf(listOf<Int>()) }
    var activatePatternAfterSave by remember { mutableStateOf(false) }

    var showChangeKnockDialog by remember { mutableStateOf(false) }
    var newKnockList by remember { mutableStateOf(listOf<Int>()) }
    var activateKnockAfterSave by remember { mutableStateOf(false) }

    var showDuressPinDialog by remember { mutableStateOf(false) }
    var newDuressPinInput by remember { mutableStateOf(duressPin) }
    var duressPinError by remember { mutableStateOf<String?>(null) }


    // Section Visibility Resolver (Search + Quick Filter Chips)
    val normalizedQuery = searchQuery.trim().lowercase()
    fun sectionVisible(section: SettingsSectionFocus, keywords: String): Boolean {
        val matchesChip = activeSectionFilter == SettingsSectionFocus.ALL || activeSectionFilter == section
        if (!matchesChip) return false
        if (normalizedQuery.isEmpty()) return true
        return keywords.contains(normalizedQuery, ignoreCase = true)
    }

    val showCredentials = sectionVisible(
        SettingsSectionFocus.CREDENTIALS,
        "pin pattern knock biometric fingerprint lock credential keypad scramble hide invisible unlock authentication"
    )
    val showStealth = sectionVisible(
        SettingsSectionFocus.STEALTH,
        "stealth decoy calculator fake crash disguise camouflage duress panic intruder selfie camera capture"
    )
    val showTheme = sectionVisible(
        SettingsSectionFocus.THEME,
        "theme color palette dark oled midnight emerald sapphire monet light minimal appearance"
    )
    val showAutoLock = sectionVisible(
        SettingsSectionFocus.AUTOLOCK,
        "autolock auto-lock timeout inactivity shake trigger sensitivity grace period relock clipboard clear trash purge"
    )
    val showBackup = sectionVisible(
        SettingsSectionFocus.BACKUP,
        "backup export import restore verify integrity dry-run plk encrypted photo photos csv json chrome bitwarden 1password keepass password autofill portability"
    )
    val showSupport = activeSectionFilter == SettingsSectionFocus.ALL &&
        (normalizedQuery.isEmpty() || "support donate coffee paypal kofi share rate review architecture version offline update play store upgrade".contains(normalizedQuery))
    val anySectionVisible = showCredentials || showStealth || showTheme || showAutoLock || showBackup || showSupport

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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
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
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.suite_header_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live Settings Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.isNotBlank()) {
                        activeSectionFilter = SettingsSectionFocus.ALL
                        highlightedSection = null
                    }
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.settings_search_placeholder),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_settings_search")
            )

            // Quick Section Filter Chips
            val filterOptions = listOf(
                SettingsSectionFocus.ALL to R.string.settings_filter_all,
                SettingsSectionFocus.CREDENTIALS to R.string.settings_filter_credentials,
                SettingsSectionFocus.STEALTH to R.string.settings_filter_stealth,
                SettingsSectionFocus.AUTOLOCK to R.string.settings_filter_autolock,
                SettingsSectionFocus.BACKUP to R.string.settings_filter_backup,
                SettingsSectionFocus.THEME to R.string.settings_filter_theme
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filterOptions) { (section, labelRes) ->
                    FilterChip(
                        selected = activeSectionFilter == section,
                        onClick = {
                            activeSectionFilter = section
                            highlightedSection = if (section == SettingsSectionFocus.ALL) null else section
                        },
                        label = { Text(stringResource(labelRes), fontSize = 12.sp) },
                        modifier = Modifier.testTag("chip_settings_section_${section.name.lowercase()}")
                    )
                }
            }

            if (!anySectionVisible) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_no_matches_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_no_matches_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        FilledTonalButton(
                            onClick = {
                                searchQuery = ""
                                activeSectionFilter = SettingsSectionFocus.ALL
                            }
                        ) {
                            Text(stringResource(R.string.settings_clear_search_btn))
                        }
                    }
                }
            }

            // Section 1: Authentication Type & Credentials
            if (showCredentials) {
                SettingsSectionCard(
                    title = stringResource(R.string.suite_section_credentials),
                    highlighted = highlightedSection == SettingsSectionFocus.CREDENTIALS
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.suite_lock_method), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = securityType == "PIN",
                                    onClick = { viewModel.setSecurityType("PIN") },
                                    label = { Text(stringResource(R.string.lock_mode_pin), fontSize = 12.sp, maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("chip_security_pin")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = securityType == "PATTERN",
                                    onClick = {
                                        val parsed = masterPattern.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..9 }
                                        if (parsed.size >= 4) {
                                            viewModel.setSecurityType("PATTERN")
                                        } else {
                                            newPatternNodes = emptyList()
                                            activatePatternAfterSave = true
                                            showChangePatternDialog = true
                                        }
                                    },
                                    label = { Text(stringResource(R.string.lock_mode_pattern), fontSize = 12.sp, maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.Pattern, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("chip_security_pattern")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = securityType == "KNOCK",
                                    onClick = {
                                        val parsed = masterKnock.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..4 }
                                        if (parsed.size >= 3) {
                                            viewModel.setSecurityType("KNOCK")
                                        } else {
                                            newKnockList = emptyList()
                                            activateKnockAfterSave = true
                                            showChangeKnockDialog = true
                                        }
                                    },
                                    label = { Text(stringResource(R.string.lock_mode_knock), fontSize = 12.sp, maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("chip_security_knock")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = securityType == "BIOMETRIC",
                                    onClick = { viewModel.setSecurityType("BIOMETRIC") },
                                    label = { Text(stringResource(R.string.lock_mode_biometric), fontSize = 12.sp, maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("chip_security_biometric")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    val dotsCount = masterPattern.split(',').filter { it.isNotEmpty() }.size
                    val tapsCount = masterKnock.split(',').filter { it.isNotEmpty() }.size
                    SettingsActionRow(
                        icon = when (securityType) {
                            "PATTERN" -> Icons.Default.Pattern
                            "KNOCK" -> Icons.Default.TouchApp
                            else -> Icons.Default.Pin
                        },
                        title = when (securityType) {
                            "PATTERN" -> stringResource(R.string.suite_change_pattern_title)
                            "KNOCK" -> stringResource(R.string.suite_change_knock_title)
                            else -> stringResource(R.string.suite_change_pin_title)
                        },
                        subtitle = when (securityType) {
                            "PATTERN" -> stringResource(R.string.suite_pattern_dots_subtitle, dotsCount)
                            "KNOCK" -> stringResource(R.string.suite_knock_taps_subtitle, tapsCount)
                            else -> stringResource(R.string.suite_pin_current_subtitle)
                        },
                        onClick = {
                            when (securityType) {
                                "PATTERN" -> {
                                    newPatternNodes = masterPattern.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..9 }
                                    activatePatternAfterSave = false
                                    showChangePatternDialog = true
                                }
                                "KNOCK" -> {
                                    newKnockList = emptyList()
                                    activateKnockAfterSave = false
                                    showChangeKnockDialog = true
                                }
                                else -> {
                                    newPinInput = ""
                                    confirmNewPinInput = ""
                                    changePinError = null
                                    showChangePinDialog = true
                                }
                            }
                        },
                        testTag = "btn_change_credential"
                    )

                    if (securityType == "PIN") {
                        val rndTitle = stringResource(R.string.suite_random_keypad_title)
                        val rndDesc = stringResource(R.string.suite_random_keypad_dialog_desc)
                        SettingsSwitchRow(
                            icon = Icons.Default.Shuffle,
                            title = rndTitle,
                            checked = randomKeyboard,
                            onCheckedChange = { viewModel.setRandomKeyboard(it) },
                            onInfoClick = { infoDialogTitle = rndTitle; infoDialogMessage = rndDesc },
                            testTag = "switch_random_keyboard"
                        )
                    } else if (securityType == "PATTERN") {
                        val invTitle = stringResource(R.string.suite_invisible_pattern_title)
                        val invDesc = stringResource(R.string.suite_invisible_pattern_dialog_desc)
                        SettingsSwitchRow(
                            icon = Icons.Default.VisibilityOff,
                            title = invTitle,
                            checked = hidePatternPath,
                            onCheckedChange = { viewModel.setHidePatternPath(it) },
                            onInfoClick = { infoDialogTitle = invTitle; infoDialogMessage = invDesc },
                            testTag = "switch_hide_pattern"
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    val bioTitle = stringResource(R.string.onboarding_biometrics_title)
                    val bioDesc = stringResource(R.string.onboarding_biometrics_desc)
                    SettingsSwitchRow(
                        icon = Icons.Default.Fingerprint,
                        title = bioTitle,
                        checked = biometricEnabled,
                        onCheckedChange = { viewModel.setBiometricEnabled(it) },
                        onInfoClick = { infoDialogTitle = bioTitle; infoDialogMessage = bioDesc },
                        testTag = "switch_biometric_enabled"
                    )
                }
            }

            // Section 2: Camouflage & Stealth Decoys
            if (showStealth) {
                SettingsSectionCard(
                    title = stringResource(R.string.suite_section_stealth),
                    highlighted = highlightedSection == SettingsSectionFocus.STEALTH
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.suite_decoy_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.suite_decoy_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        val activeDecoy = when {
                            decoyType == "FAKE_CRASH" -> "FAKE_CRASH"
                            decoyType == "CALCULATOR" || (stealthDecoy && decoyType == "NONE") -> "CALCULATOR"
                            else -> "NONE"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = activeDecoy == "NONE",
                                onClick = { viewModel.setDecoyType("NONE") },
                                label = { Text(stringResource(R.string.suite_decoy_none), fontSize = 11.sp) },
                                modifier = Modifier.weight(1f).testTag("chip_decoy_none")
                            )
                            FilterChip(
                                selected = activeDecoy == "CALCULATOR",
                                onClick = { viewModel.setDecoyType("CALCULATOR") },
                                label = { Text(stringResource(R.string.suite_decoy_calculator), fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(13.dp)) },
                                modifier = Modifier.weight(1f).testTag("chip_decoy_calculator")
                            )
                            FilterChip(
                                selected = activeDecoy == "FAKE_CRASH",
                                onClick = { viewModel.setDecoyType("FAKE_CRASH") },
                                label = { Text(stringResource(R.string.suite_decoy_fake_crash), fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(13.dp)) },
                                modifier = Modifier.weight(1f).testTag("chip_decoy_fake_crash")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    val duressTitle = stringResource(R.string.suite_duress_title)
                    val duressDesc = stringResource(R.string.suite_duress_dialog_desc)
                    SettingsActionRow(
                        icon = Icons.Default.GppBad,
                        title = duressTitle,
                        subtitle = if (duressPin.isNotBlank()) stringResource(R.string.suite_pin_current_subtitle) else stringResource(R.string.perm_status_inactive),
                        onClick = {
                            newDuressPinInput = ""
                            duressPinError = null
                            showDuressPinDialog = true
                        },
                        onInfoClick = { infoDialogTitle = duressTitle; infoDialogMessage = duressDesc },
                        testTag = "btn_duress_pin"
                    )

                    val intruderTitle = stringResource(R.string.suite_intruder_selfie_title)
                    val intruderDesc = stringResource(R.string.suite_intruder_selfie_dialog_desc)
                    SettingsSwitchRow(
                        icon = Icons.Default.CameraAlt,
                        title = intruderTitle,
                        checked = intruderCapture,
                        onCheckedChange = { viewModel.setIntruderCapture(it) },
                        onInfoClick = { infoDialogTitle = intruderTitle; infoDialogMessage = intruderDesc },
                        testTag = "switch_intruder_capture"
                    )
                }
            }

            // Section 3: Relock & Emergency Triggers
            if (showAutoLock) {
                SettingsSectionCard(
                    title = stringResource(R.string.suite_section_triggers),
                    highlighted = highlightedSection == SettingsSectionFocus.AUTOLOCK
                ) {
                    val shakeTitle = stringResource(R.string.suite_shake_title)
                    val shakeDesc = stringResource(R.string.suite_shake_dialog_desc)
                    val hasAccelerometer = remember(context) {
                        com.example.service.ShakeToLockSensorController.isAccelerometerAvailable(context)
                    }
                    SettingsSwitchRow(
                        icon = Icons.Default.Vibration,
                        title = shakeTitle,
                        checked = shakeToLockEnabled,
                        onCheckedChange = { viewModel.setShakeToLock(it) },
                        onInfoClick = { infoDialogTitle = shakeTitle; infoDialogMessage = shakeDesc },
                        testTag = "switch_shake_lock"
                    )

                    AnimatedVisibility(
                        visible = shakeToLockEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.shake_to_lock_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = if (hasAccelerometer) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.testTag("shake_sensor_status_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (hasAccelerometer) Icons.Default.Sensors else Icons.Default.SensorsOff,
                                            contentDescription = null,
                                            tint = if (hasAccelerometer) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = stringResource(if (hasAccelerometer) R.string.perm_status_active else R.string.perm_status_inactive),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (hasAccelerometer) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            val activeSensitivity = com.example.service.ShakeSensitivity.fromKey(shakeSensitivity)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    Triple(com.example.service.ShakeSensitivity.HIGH, Icons.Default.Bolt, "chip_shake_sensitivity_high"),
                                    Triple(com.example.service.ShakeSensitivity.MEDIUM, Icons.Default.Tune, "chip_shake_sensitivity_medium"),
                                    Triple(com.example.service.ShakeSensitivity.LOW, Icons.Default.Shield, "chip_shake_sensitivity_low")
                                ).forEach { (preset, presetIcon, tag) ->
                                    FilterChip(
                                        selected = activeSensitivity == preset,
                                        onClick = { viewModel.setShakeSensitivity(preset.key) },
                                        label = {
                                            Text(
                                                text = stringResource(preset.labelRes),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                fontWeight = if (activeSensitivity == preset) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        leadingIcon = { Icon(imageVector = presetIcon, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                        modifier = Modifier.weight(1f).testTag(tag)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Inactivity Auto-Lock Timeout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.suite_autolock_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (inactivityTimeoutSec <= 0) stringResource(R.string.suite_timeout_immediate) else stringResource(R.string.suite_timeout_seconds_format, inactivityTimeoutSec),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 30, 60).forEach { sec ->
                                FilterChip(
                                    selected = inactivityTimeoutSec == sec,
                                    onClick = { viewModel.setInactivityTimeout(sec) },
                                    label = { Text(stringResource(R.string.duration_sec_short, sec), fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // App Relock Grace Period
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.suite_grace_period_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.suite_grace_period_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val graceTitle = stringResource(R.string.suite_grace_period_title)
                            val graceDesc = stringResource(R.string.suite_grace_period_dialog_desc)
                            IconButton(onClick = { infoDialogTitle = graceTitle; infoDialogMessage = graceDesc }) {
                                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.details), tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                            }
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = gracePeriodMs <= 0L && gracePeriodMs != -1L,
                                    onClick = { viewModel.updateGracePeriodMs(0L) },
                                    label = { Text(stringResource(R.string.duration_sec_short, 0), fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = gracePeriodMs == 30_000L,
                                    onClick = { viewModel.updateGracePeriodMs(30_000L) },
                                    label = { Text(stringResource(R.string.duration_sec_short, 30), fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = gracePeriodMs == 60_000L,
                                    onClick = { viewModel.updateGracePeriodMs(60_000L) },
                                    label = { Text(stringResource(R.string.duration_min_short, 1), fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = gracePeriodMs == 300_000L,
                                    onClick = { viewModel.updateGracePeriodMs(300_000L) },
                                    label = { Text(stringResource(R.string.duration_min_short, 5), fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = gracePeriodMs == -1L,
                                    onClick = { viewModel.updateGracePeriodMs(-1L) },
                                    label = { Text(stringResource(R.string.grace_period_screen_off), fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Clipboard Auto-Clear Delay
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.clipboard_clear_delay_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (clipboardAutoClearSec <= 0) stringResource(R.string.clipboard_delay_disabled) else stringResource(R.string.suite_clipboard_autoclear_format, clipboardAutoClearSec),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val clipTitle = stringResource(R.string.clipboard_clear_delay_title)
                            val clipDesc = stringResource(R.string.clipboard_clear_delay_desc)
                            IconButton(onClick = { infoDialogTitle = clipTitle; infoDialogMessage = clipDesc }) {
                                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.details), tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                10 to stringResource(R.string.duration_sec_short, 10),
                                30 to stringResource(R.string.duration_sec_short, 30),
                                60 to stringResource(R.string.duration_sec_short, 60),
                                0 to stringResource(R.string.suite_decoy_none)
                            ).forEach { (sec, label) ->
                                FilterChip(
                                    selected = clipboardAutoClearSec == sec,
                                    onClick = { viewModel.setClipboardAutoClearSec(sec) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f).testTag("chip_clipboard_clear_$sec")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Trash Auto-Purge Period
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.trash_purge), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.trash_banner_info, trashPurgeDays), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(7, 14, 30, 90).forEach { days ->
                                FilterChip(
                                    selected = trashPurgeDays == days,
                                    onClick = { viewModel.setTrashPurgeDays(days) },
                                    label = { Text(stringResource(R.string.duration_days_short, days), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f).testTag("chip_trash_purge_$days")
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Encrypted Offline Backup (.plk + Photos), Verifier, CSV Import, Portable Export & Autofill
            if (showBackup) {
                SettingsBackupPortabilitySection(
                    viewModel = viewModel,
                    masterPin = masterPin,
                    encryptedVaultItems = encryptedVaultItems,
                    privatePhotosCount = privatePhotos.size,
                    lastBackupTimestamp = lastBackupTimestamp,
                    highlighted = highlightedSection == SettingsSectionFocus.BACKUP
                )
            }

            // Section 5: Visual Theme & Security Palette
            if (showTheme) {
                SettingsSectionCard(
                    title = stringResource(R.string.suite_section_theme),
                    highlighted = highlightedSection == SettingsSectionFocus.THEME
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.suite_palette_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        val themes = listOf(
                            "CYBER_MIDNIGHT" to stringResource(R.string.theme_midnight),
                            "DARK" to stringResource(R.string.theme_oled_black),
                            "EMERALD" to stringResource(R.string.theme_emerald),
                            "SAPPHIRE" to stringResource(R.string.theme_sapphire),
                            "MONET" to stringResource(R.string.theme_monet),
                            "LIGHT" to stringResource(R.string.theme_minimal)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            themes.take(3).forEach { (mode, label) ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            themes.drop(3).forEach { (mode, label) ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Section 6: Support Development & Security Architecture
            if (showSupport) {
                SettingsSectionCard(title = stringResource(R.string.settings_support_section_title)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (donationEngagementState.isActiveSupporter) Icons.Default.Verified else Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(if (donationEngagementState.isActiveSupporter) R.string.donation_supporter_active_title else R.string.settings_support_card_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(if (donationEngagementState.isActiveSupporter) R.string.donation_supporter_active_desc else R.string.settings_support_card_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (donationEngagementState.isActiveSupporter) {
                            OutlinedButton(
                                onClick = { showSupportDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_settings_support")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_support_cta))
                            }
                        } else {
                            Button(
                                onClick = { showSupportDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_settings_support")
                            ) {
                                Icon(Icons.Default.LocalCafe, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_support_cta))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                        val reviewAndShareManager = remember(context) { InAppReviewAndShareManager(context) }
                        SettingsActionRow(
                            icon = Icons.Default.Share,
                            title = stringResource(R.string.in_app_share_title),
                            subtitle = stringResource(R.string.in_app_share_desc),
                            onClick = { reviewAndShareManager.shareApp(context) },
                            testTag = "btn_settings_share_app"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                        SettingsActionRow(
                            icon = Icons.Default.StarRate,
                            title = stringResource(R.string.in_app_rate_title),
                            subtitle = stringResource(R.string.in_app_rate_desc),
                            onClick = { reviewAndShareManager.openPlayStoreForManualRating(context) },
                            testTag = "btn_settings_rate_app"
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PureLockLogoEmblem(size = 56.dp, showGlowRing = true, elevation = 8.dp)
                        Text(stringResource(R.string.suite_architecture_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = stringResource(R.string.suite_architecture_version_format, com.example.BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.suite_architecture_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        when (inAppUpdateState.status) {
                            InAppUpdateStatus.CHECKING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.in_app_update_checking),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            InAppUpdateStatus.DOWNLOADING -> {
                                val pct = inAppUpdateState.downloadProgressPercent
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (pct != null) {
                                        LinearProgressIndicator(
                                            progress = { pct / 100f },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = stringResource(R.string.in_app_update_downloading_progress, pct),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(
                                            text = stringResource(R.string.in_app_update_downloading),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            InAppUpdateStatus.DOWNLOADED -> {
                                Text(
                                    text = stringResource(R.string.in_app_update_ready_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = onCompleteUpdate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_settings_update_restart")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.in_app_update_btn_restart))
                                }
                            }
                            InAppUpdateStatus.UPDATE_AVAILABLE -> {
                                Text(
                                    text = stringResource(R.string.in_app_update_available_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = onStartAvailableUpdate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_settings_update_now")
                                ) {
                                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.in_app_update_btn_update))
                                }
                            }
                            InAppUpdateStatus.INSTALLING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.in_app_update_installing),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            InAppUpdateStatus.UP_TO_DATE -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = com.example.ui.theme.StatusSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.in_app_update_up_to_date, com.example.BuildConfig.VERSION_NAME),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = com.example.ui.theme.StatusSuccess
                                    )
                                }
                                OutlinedButton(
                                    onClick = onCheckForUpdates,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_check_app_updates")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.in_app_update_row_title))
                                }
                            }
                            InAppUpdateStatus.UNAVAILABLE,
                            InAppUpdateStatus.ERROR -> {
                                Text(
                                    text = stringResource(
                                        if (inAppUpdateState.status == InAppUpdateStatus.UNAVAILABLE) {
                                            R.string.in_app_update_unavailable
                                        } else {
                                            R.string.in_app_update_failed
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = onCheckForUpdates,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_check_app_updates")
                                    ) {
                                        Text(stringResource(R.string.in_app_update_row_title), fontSize = 12.sp, maxLines = 1)
                                    }
                                    TextButton(
                                        onClick = { SmartPromptsManager.openPlayStoreForRating(context) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_open_play_store_updates")
                                    ) {
                                        Text(stringResource(R.string.in_app_update_open_play_btn), fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                            InAppUpdateStatus.IDLE -> {
                                OutlinedButton(
                                    onClick = onCheckForUpdates,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_check_app_updates")
                                ) {
                                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.in_app_update_row_title))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modularized Dialogs
    val currentInfoTitle = infoDialogTitle
    val currentInfoMessage = infoDialogMessage
    if (currentInfoTitle != null && currentInfoMessage != null) {
        SettingsInfoDialog(
            title = currentInfoTitle,
            message = currentInfoMessage,
            onDismiss = { infoDialogTitle = null; infoDialogMessage = null }
        )
    }

    if (showChangePinDialog) {
        ChangeMasterPinDialog(
            newPinInput = newPinInput,
            confirmNewPinInput = confirmNewPinInput,
            errorText = changePinError,
            onNewPinChange = { newPinInput = it; changePinError = null },
            onConfirmPinChange = { confirmNewPinInput = it; changePinError = null },
            onSave = {
                when {
                    newPinInput.length < 4 -> changePinError = context.getString(R.string.onboarding_pin_min_length_error)
                    newPinInput != confirmNewPinInput -> changePinError = context.getString(R.string.onboarding_pin_mismatch_error)
                    else -> {
                        viewModel.setMasterPin(newPinInput)
                        showChangePinDialog = false
                        Toast.makeText(context, context.getString(R.string.suite_master_pin_updated_toast), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showChangePinDialog = false }
        )
    }


    if (showChangePatternDialog) {
        ChangePatternDialog(
            selectedNodes = newPatternNodes,
            onSelectNode = { node -> newPatternNodes = appendPatternNodeWithMidpoint(newPatternNodes, node) },
            onResetNodes = { newPatternNodes = emptyList() },
            onSave = {
                if (newPatternNodes.size >= 4) {
                    viewModel.setMasterPattern(newPatternNodes.joinToString(","))
                    if (activatePatternAfterSave) {
                        viewModel.setSecurityType("PATTERN")
                        activatePatternAfterSave = false
                    }
                    showChangePatternDialog = false
                    Toast.makeText(context, context.getString(R.string.suite_master_pattern_updated_toast), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.onboarding_pattern_min_nodes_error), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { activatePatternAfterSave = false; showChangePatternDialog = false }
        )
    }

    if (showChangeKnockDialog) {
        ChangeKnockCodeDialog(
            knockSequence = newKnockList,
            onAppendQuadrant = { q -> newKnockList = newKnockList + q },
            onResetSequence = { newKnockList = emptyList() },
            onSave = {
                if (newKnockList.size >= 3) {
                    viewModel.setMasterKnock(newKnockList.joinToString(","))
                    if (activateKnockAfterSave) {
                        viewModel.setSecurityType("KNOCK")
                        activateKnockAfterSave = false
                    }
                    showChangeKnockDialog = false
                    Toast.makeText(context, context.getString(R.string.suite_knock_configured_toast), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.suite_knock_min_error_toast), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { activateKnockAfterSave = false; showChangeKnockDialog = false }
        )
    }

    if (showDuressPinDialog) {
        DuressPinDialog(
            duressInput = newDuressPinInput,
            errorText = duressPinError,
            onInputChange = { newDuressPinInput = it; duressPinError = null },
            onSave = {
                when {
                    newDuressPinInput.isNotEmpty() && newDuressPinInput.length < 4 ->
                        duressPinError = context.getString(R.string.onboarding_pin_min_length_error)
                    newDuressPinInput.isNotEmpty() && newDuressPinInput == masterPin ->
                        duressPinError = context.getString(R.string.suite_duress_same_as_master_error)
                    else -> {
                        viewModel.setDuressPin(newDuressPinInput)
                        showDuressPinDialog = false
                        val toastRes = if (newDuressPinInput.isEmpty()) R.string.suite_duress_pin_cleared_toast else R.string.suite_duress_pin_configured_toast
                        Toast.makeText(context, context.getString(toastRes), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showDuressPinDialog = false }
        )
    }

    if (showSupportDialog) {
        SupportDevelopmentDialog(
            engagementState = donationEngagementState,
            billingState = donationBillingState,
            onLaunchGooglePlay = { launchContext, tier -> viewModel.launchGooglePlayDonation(launchContext, tier) },
            onClearBillingStatus = { viewModel.clearDonationBillingStatus() },
            onDismiss = { showSupportDialog = false }
        )
    }
}
