package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.util.FirebaseManager
import com.example.util.PermissionUtils

@Composable
fun OnboardingScreen(
    onOnboardingComplete: (pin: String, securityType: String, pattern: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    var currentStep by remember { mutableIntStateOf(0) }

    var selectedSecurityType by remember { mutableStateOf("PIN") }
    var inputPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var patternNodes by remember { mutableStateOf(listOf<Int>()) }
    var pinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentStep) {
        FirebaseManager.logScreenView("onboarding_step_$currentStep")
    }

    androidx.activity.compose.BackHandler(enabled = currentStep > 0) {
        currentStep--
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF030712),
                        Color(0xFF0F172A),
                        Color(0xFF090D16)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Animated Header Indicator Dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val dotWidth by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (index == currentStep) 28.dp else 8.dp,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy
                        ),
                        label = "OnboardingDotWidth_$index"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = when {
                            index == currentStep -> Color(0xFF38BDF8)
                            index < currentStep -> Color(0xFF10B981)
                            else -> Color(0xFF334155)
                        },
                        animationSpec = androidx.compose.animation.core.tween(250),
                        label = "OnboardingDotColor_$index"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(width = dotWidth, height = 8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            // Step Content
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { width -> width / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { width -> -width / 3 } + fadeOut())
                    } else {
                        (slideInHorizontally { width -> -width / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { width -> width / 3 } + fadeOut())
                    }
                },
                label = "OnboardingTransition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { step ->
                when (step) {
                    0 -> OnboardingStepWelcome()
                    1 -> OnboardingStepSecuritySetup(
                        selectedSecurityType = selectedSecurityType,
                        onSecurityTypeSelected = { selectedSecurityType = it },
                        pin = inputPin,
                        onPinChanged = { inputPin = it },
                        confirmPin = confirmPin,
                        onConfirmPinChanged = { confirmPin = it },
                        patternNodes = patternNodes,
                        onPatternNodesChanged = { patternNodes = it },
                        error = pinError
                    )
                    2 -> OnboardingStepPermissions(context = context)
                    3 -> OnboardingStepComplete()
                }
            }

            // Navigation Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentStep > 0) {
                    OutlinedButton(
                        onClick = { currentStep-- },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_onboarding_back")
                    ) {
                        Text(stringResource(R.string.onboarding_btn_back))
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                val minPinError = stringResource(R.string.onboarding_pin_min_length_error)
                val mismatchError = stringResource(R.string.onboarding_pin_mismatch_error)
                val patternError = stringResource(R.string.onboarding_pattern_min_nodes_error)

                Button(
                    onClick = {
                        if (currentStep == 1) {
                            if (inputPin.length < 4) {
                                pinError = minPinError
                                return@Button
                            }
                            if (inputPin != confirmPin) {
                                pinError = mismatchError
                                return@Button
                            }
                            if (selectedSecurityType == "PATTERN" && patternNodes.size < 4) {
                                pinError = patternError
                                return@Button
                            }
                            pinError = null
                        }

                        if (currentStep < 3) {
                            currentStep++
                        } else {
                            if (inputPin.length < 4) {
                                currentStep = 1
                                pinError = minPinError
                                return@Button
                            }
                            val finalPattern = patternNodes.joinToString(",")
                            onOnboardingComplete(inputPin, selectedSecurityType, finalPattern)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_onboarding_next")
                ) {
                    Text(
                        text = if (currentStep == 3) stringResource(R.string.onboarding_btn_enter) else stringResource(R.string.onboarding_btn_continue),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepWelcome() {
    val titleAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val titleOffsetY = remember { androidx.compose.animation.core.Animatable(24f) }
    val descAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val descOffsetY = remember { androidx.compose.animation.core.Animatable(18f) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        titleAlpha.animateTo(1f, androidx.compose.animation.core.tween(380))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        titleOffsetY.animateTo(
            0f,
            androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
            )
        )
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(220)
        descAlpha.animateTo(1f, androidx.compose.animation.core.tween(380))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(220)
        descOffsetY.animateTo(
            0f,
            androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PureLockLogoEmblem(
            size = 108.dp,
            showGlowRing = true,
            showRadarScan = true,
            elevation = 16.dp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                alpha = titleAlpha.value
                translationY = titleOffsetY.value
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.onboarding_welcome_desc),
            fontSize = 15.sp,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    alpha = descAlpha.value
                    translationY = descOffsetY.value
                }
        )
    }
}

@Composable
private fun OnboardingStepSecuritySetup(
    selectedSecurityType: String,
    onSecurityTypeSelected: (String) -> Unit,
    pin: String,
    onPinChanged: (String) -> Unit,
    confirmPin: String,
    onConfirmPinChanged: (String) -> Unit,
    patternNodes: List<Int>,
    onPatternNodesChanged: (List<Int>) -> Unit,
    error: String?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.onboarding_setup_key_title),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = when (selectedSecurityType) {
                "PATTERN" -> stringResource(R.string.onboarding_setup_pattern_desc)
                "BIOMETRIC" -> stringResource(R.string.onboarding_biometrics_desc)
                else -> stringResource(R.string.onboarding_setup_pin_desc)
            },
            fontSize = 13.sp,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                "PIN" to R.string.lock_mode_pin,
                "PATTERN" to R.string.lock_mode_pattern,
                "BIOMETRIC" to R.string.lock_mode_biometric
            ).forEach { (mode, labelRes) ->
                FilterChip(
                    selected = selectedSecurityType == mode,
                    onClick = { onSecurityTypeSelected(mode) },
                    label = { Text(stringResource(labelRes), fontWeight = FontWeight.SemiBold, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF2563EB),
                        selectedLabelColor = Color.White,
                        containerColor = Color(0xFF1E293B),
                        labelColor = Color(0xFF94A3B8)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (selectedSecurityType) {
            "PATTERN" -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (patternNodes.isEmpty()) stringResource(R.string.onboarding_draw_pattern_hint) else stringResource(R.string.onboarding_selected_nodes_format, patternNodes.joinToString("-")),
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    PatternGridDrawer(
                        selectedNodes = patternNodes,
                        hidePath = false,
                        onNodeSelected = { node ->
                            onPatternNodesChanged(appendPatternNodeWithMidpoint(patternNodes, node))
                        },
                        onPatternCompleted = {}
                    )

                    if (patternNodes.isNotEmpty()) {
                        TextButton(onClick = { onPatternNodesChanged(emptyList()) }) {
                            Text(stringResource(R.string.onboarding_reset_pattern), color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            "BIOMETRIC" -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.onboarding_biometrics_title),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Text(
                                text = stringResource(R.string.onboarding_biometrics_desc),
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Master PIN (Always required as primary or essential fallback)
        OutlinedTextField(
            value = pin,
            onValueChange = { value ->
                if (value.length <= 8 && value.all { it.isDigit() }) {
                    onPinChanged(value)
                }
            },
            label = { Text(if (selectedSecurityType == "PIN") stringResource(R.string.onboarding_master_pin_label) else stringResource(R.string.onboarding_fallback_pin_label)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF2563EB),
                unfocusedBorderColor = Color(0xFF475569),
                focusedLabelColor = Color(0xFF2563EB),
                unfocusedLabelColor = Color(0xFF94A3B8),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = confirmPin,
            onValueChange = { value ->
                if (value.length <= 8 && value.all { it.isDigit() }) {
                    onConfirmPinChanged(value)
                }
            },
            label = { Text(stringResource(R.string.onboarding_confirm_pin_label)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF2563EB),
                unfocusedBorderColor = Color(0xFF475569),
                focusedLabelColor = Color(0xFF2563EB),
                unfocusedLabelColor = Color(0xFF94A3B8),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (error != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OnboardingStepPermissions(context: android.content.Context) {
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showRestrictedSettingsHelp by remember { mutableStateOf(false) }

    var isAccessibilityGranted by remember { mutableStateOf(PermissionUtils.isAccessibilityServiceEnabled(context)) }
    var isOverlayGranted by remember { mutableStateOf(PermissionUtils.isOverlayPermissionGranted(context)) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isAccessibilityGranted = PermissionUtils.isAccessibilityServiceEnabled(context)
                isOverlayGranted = PermissionUtils.isOverlayPermissionGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            icon = { Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = Color(0xFF38BDF8)) },
            title = { Text(stringResource(R.string.onboarding_disclosure_title), fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_why_title),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_why_desc),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_privacy_title),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(R.string.onboarding_disclosure_privacy_desc),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        PermissionUtils.openAccessibilitySettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.onboarding_disclosure_agree))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showAccessibilityDisclosure = false },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.onboarding_disclosure_decline))
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    if (showRestrictedSettingsHelp) {
        AlertDialog(
            onDismissRequest = { showRestrictedSettingsHelp = false },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8)) },
            title = { Text(stringResource(R.string.restricted_settings_dialog_title), fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.restricted_settings_desc),
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(text = stringResource(R.string.restricted_settings_step_1), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Text(text = stringResource(R.string.restricted_settings_step_2), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Text(text = stringResource(R.string.restricted_settings_step_3), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Text(text = stringResource(R.string.restricted_settings_step_4), color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestrictedSettingsHelp = false
                        PermissionUtils.openAppInfoSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.restricted_settings_open_app_info))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showRestrictedSettingsHelp = false },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.onboarding_perm_title),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.onboarding_perm_desc),
            fontSize = 14.sp,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        // 1. Accessibility Service Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isAccessibilityGranted) Color(0xFF132E22) else Color(0xFF1E293B)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isAccessibilityGranted) Icons.Default.CheckCircle else Icons.Default.AccessibilityNew,
                        contentDescription = null,
                        tint = if (isAccessibilityGranted) Color(0xFF4ADE80) else Color(0xFF38BDF8)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.onboarding_perm_acc_title), fontWeight = FontWeight.Bold, color = Color.White)
                            if (isAccessibilityGranted) {
                                Text(
                                    text = stringResource(R.string.status_parenthesized_format, stringResource(R.string.perm_status_active)),
                                    fontSize = 12.sp,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(stringResource(R.string.onboarding_perm_acc_desc), fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (!isAccessibilityGranted) {
                    Button(
                        onClick = { showAccessibilityDisclosure = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(stringResource(R.string.onboarding_perm_acc_btn))
                    }
                    TextButton(
                        onClick = { showRestrictedSettingsHelp = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = stringResource(R.string.restricted_settings_help_btn),
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Display Over Other Apps (Overlay) Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isOverlayGranted) Color(0xFF132E22) else Color(0xFF1E293B)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isOverlayGranted) Icons.Default.CheckCircle else Icons.Default.Layers,
                        contentDescription = null,
                        tint = if (isOverlayGranted) Color(0xFF4ADE80) else Color(0xFF38BDF8)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.onboarding_perm_overlay_title), fontWeight = FontWeight.Bold, color = Color.White)
                            if (isOverlayGranted) {
                                Text(
                                    text = stringResource(R.string.status_parenthesized_format, stringResource(R.string.perm_status_granted)),
                                    fontSize = 12.sp,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(stringResource(R.string.onboarding_perm_overlay_desc), fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (!isOverlayGranted) {
                    Button(
                        onClick = { PermissionUtils.openOverlaySettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
                    ) {
                        Text(stringResource(R.string.onboarding_perm_overlay_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepComplete() {
    val badgeScale = remember { androidx.compose.animation.core.Animatable(0.6f) }
    LaunchedEffect(Unit) {
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessLow
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape),
                shape = CircleShape,
                color = Color(0xFF10B981).copy(alpha = 0.14f)
            ) {}
            Surface(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape),
                shape = CircleShape,
                color = Color(0xFF166534)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier
                            .size(56.dp)
                            .graphicsLayer {
                                scaleX = badgeScale.value
                                scaleY = badgeScale.value
                            }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.onboarding_complete_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.onboarding_complete_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
