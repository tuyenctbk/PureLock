package com.example.ui

import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PureLockRepository
import com.example.service.BiometricPromptManager
import com.example.service.BiometricStatus
import com.example.util.ClipboardSecurityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val panicActionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun LockOverlayScreen(
    packageName: String,
    repository: PureLockRepository,
    onUnlocked: () -> Unit,
    onCancelled: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    BackHandler {
        onCancelled()
    }

    var isConfigLoaded by remember { mutableStateOf(false) }
    var appName by remember { mutableStateOf(packageName) }
    var appIconBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var masterPin by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }
    var masterPattern by remember { mutableStateOf("") }
    var masterKnock by remember { mutableStateOf("") }
    var securityType by remember { mutableStateOf("PIN") }
    var isBiometricEnabled by remember { mutableStateOf(true) }
    var isRandomKeyboard by remember { mutableStateOf(false) }
    var isHidePatternPath by remember { mutableStateOf(false) }
    var isIntruderCapture by remember { mutableStateOf(true) }
    var isTvMode by remember { mutableStateOf(false) }
    var isStealthDecoy by remember { mutableStateOf(false) }
    var decoyType by remember { mutableStateOf("NONE") }
    var isHapticFeedbackEnabled by remember { mutableStateOf(true) }
    var isCalculatorDisguiseActive by remember { mutableStateOf(false) }
    var isFakeCrashActive by remember { mutableStateOf(false) }

    var inputPin by remember { mutableStateOf("") }
    var patternSelectedNodes by remember { mutableStateOf(listOf<Int>()) }
    var failedAttempts by remember { mutableStateOf(0) }
    var scrambleNonce by remember { mutableIntStateOf(0) }
    var lockoutRemainingSec by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var intruderCapturedBanner by remember { mutableStateOf(false) }
    var isUnlockingSuccess by remember { mutableStateOf(false) }
    var secondaryAuthNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lockoutRemainingSec) {
        if (lockoutRemainingSec > 0) {
            delay(1000L)
            lockoutRemainingSec = (lockoutRemainingSec - 1).coerceAtLeast(0)
        }
    }

    val isBioHardwareAvailable = remember {
        BiometricPromptManager(context).isBiometricAvailable()
    }

    // Cryptographically shuffled digits (guaranteed != standard layout) when PIN scrambling is active.
    // Re-shuffles on every fresh overlay, every failed PIN attempt, and manual reshuffle tap.
    val keyboardDigits = remember(isRandomKeyboard, packageName, scrambleNonce) {
        buildPinKeypadDigits(scrambled = isRandomKeyboard)
    }

    fun triggerHapticSuccess() {
        if (!isHapticFeedbackEnabled) return
        try {
            val vibrator = context.getSystemService(Vibrator::class.java)
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 50, 40, 50), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(100)
                }
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        } catch (_: Exception) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun triggerHapticFailure() {
        if (!isHapticFeedbackEnabled) return
        try {
            val vibrator = context.getSystemService(Vibrator::class.java)
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 90, 50, 90), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0, 90, 50, 90), -1)
                }
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } catch (_: Exception) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun triggerDuressPanic(sourceDetails: String) {
        ClipboardSecurityManager.clearClipboard(context, showNotification = false)
        panicActionScope.launch {
            try {
                repository.lockAllAndClearSessions()
                repository.logSecurityEvent("PANIC_MODE_ACTIVATED", sourceDetails)
                repository.emptyTrashVault()
            } catch (_: Exception) {
            }
        }
        onCancelled()
    }

    fun handleSuccessUnlock() {
        if (isUnlockingSuccess) return
        isUnlockingSuccess = true
        lockoutRemainingSec = 0
        triggerHapticSuccess()
        scope.launch {
            delay(400) // Smooth unlock visual animation spec transition delay
            onUnlocked()
        }
    }

    fun recordFailedAttempt(msg: String) {
        errorMessage = msg
        triggerHapticFailure()
        failedAttempts++
        if (isRandomKeyboard && securityType == "PIN") {
            scrambleNonce++
        }
        val cooldownSec = computeLockoutCooldownSeconds(failedAttempts)
        if (cooldownSec > 0) {
            lockoutRemainingSec = cooldownSec
        }
        if (failedAttempts >= 3) {
            intruderCapturedBanner = true
            if (isIntruderCapture && failedAttempts % 3 == 0) {
                val appCtx = context.applicationContext
                val capturedAttempts = failedAttempts
                val targetAppName = appName
                panicActionScope.launch {
                    try {
                        val intruderSnapshotData = createIntruderSnapshotBitmap(appCtx, targetAppName)
                        repository.recordIntruderSelfie(
                            packageName = packageName,
                            appName = targetAppName,
                            photoData = intruderSnapshotData,
                            attempts = capturedAttempts
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun handleDigitPressed(digit: Int) {
        if (!isConfigLoaded || isUnlockingSuccess || lockoutRemainingSec > 0 || masterPin.isEmpty()) return
        val hasValidDuress = duressPin.isNotBlank() && duressPin != masterPin
        val maxTargetLen = maxOf(
            masterPin.length.coerceAtLeast(4),
            if (hasValidDuress) duressPin.length.coerceAtLeast(4) else 4
        )
        if (inputPin.length < maxTargetLen) {
            val updated = inputPin + digit
            inputPin = updated
            errorMessage = null

            // 1. Always evaluate Master PIN first so a matching PIN can never lock out the user
            if (updated == masterPin) {
                handleSuccessUnlock()
                return
            }

            // 2. Check distinct Duress PIN (emergency panic mode)
            if (hasValidDuress && updated == duressPin) {
                triggerDuressPanic("Duress PIN entered! Panic mode triggered rapid wipe / lockout.")
                return
            }

            // 3. Determine whether more digits could still complete masterPin or duressPin
            val canStillMatchMaster = updated.length < masterPin.length && masterPin.startsWith(updated)
            val canStillMatchDuress = hasValidDuress && updated.length < duressPin.length && duressPin.startsWith(updated)
            val expectedLength = when {
                canStillMatchMaster && canStillMatchDuress -> maxOf(masterPin.length, duressPin.length)
                canStillMatchMaster -> masterPin.length
                canStillMatchDuress -> duressPin.length
                else -> masterPin.length
            }

            if (updated.length >= expectedLength) {
                inputPin = ""
                recordFailedAttempt(context.getString(R.string.lock_incorrect_pin))
            }
        }
    }

    LaunchedEffect(packageName) {
        isConfigLoaded = false
        inputPin = ""
        patternSelectedNodes = emptyList()
        failedAttempts = 0
        scrambleNonce = 0
        lockoutRemainingSec = 0
        errorMessage = null
        secondaryAuthNotice = null
        isUnlockingSuccess = false
        intruderCapturedBanner = false
        isCalculatorDisguiseActive = false
        isFakeCrashActive = false

        // Load app name, app icon, and atomic lock configuration off the main thread
        val (loadedName, loadedIcon) = withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(packageName, 0)
                val label = pm.getApplicationLabel(info).toString()
                val rawIcon = pm.getApplicationIcon(info)
                label to drawableToBitmap(rawIcon)
            } catch (_: Exception) {
                packageName.substringAfterLast('.') to null
            }
        }
        appName = loadedName
        appIconBitmap = loadedIcon

        val lockConfig = repository.preferences.lockScreenConfig.first()
        masterPin = lockConfig.masterPin
        duressPin = lockConfig.duressPin
        masterPattern = lockConfig.masterPattern
        masterKnock = lockConfig.masterKnock
        securityType = lockConfig.securityType
        isBiometricEnabled = lockConfig.isBiometricEnabled
        isRandomKeyboard = lockConfig.isRandomKeyboard
        isHidePatternPath = lockConfig.isHidePatternPath
        isIntruderCapture = lockConfig.isIntruderCapture
        isTvMode = lockConfig.isTvMode
        isStealthDecoy = lockConfig.isStealthDecoy
        decoyType = lockConfig.decoyType
        isHapticFeedbackEnabled = lockConfig.isHapticFeedbackEnabled

        if (decoyType == "FAKE_CRASH") {
            isFakeCrashActive = true
        } else if (decoyType == "CALCULATOR" || (isStealthDecoy && decoyType == "NONE")) {
            isCalculatorDisguiseActive = true
        }

        val bioManager = BiometricPromptManager(context)
        val bioStatus = bioManager.checkBiometricAvailability()

        if (securityType == "BIOMETRIC") {
            if (!isBiometricEnabled) {
                securityType = "PIN"
            } else {
                when (bioStatus) {
                    BiometricStatus.AVAILABLE -> Unit
                    BiometricStatus.NO_HARDWARE -> {
                        securityType = "PIN"
                        secondaryAuthNotice = context.getString(R.string.lock_biometric_no_hardware)
                    }
                    BiometricStatus.NOT_ENROLLED -> {
                        securityType = "PIN"
                        secondaryAuthNotice = context.getString(R.string.lock_biometric_not_enrolled)
                    }
                    BiometricStatus.UNAVAILABLE -> {
                        securityType = "PIN"
                        secondaryAuthNotice = context.getString(R.string.lock_biometric_no_hardware)
                    }
                }
            }
        } else if (securityType == "PATTERN" && masterPattern.isBlank()) {
            securityType = "PIN"
        } else if (securityType == "KNOCK" && masterKnock.isBlank()) {
            securityType = "PIN"
        }
        isConfigLoaded = true
    }

    if (!isConfigLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (isFakeCrashActive) {
        FakeCrashDecoyView(
            appName = appName,
            appIcon = appIconBitmap,
            onCancel = onCancelled,
            onBypass = { isFakeCrashActive = false }
        )
        return
    }

    if (isCalculatorDisguiseActive) {
        CalculatorDisguiseView(
            masterPin = masterPin,
            duressPin = duressPin,
            onUnlock = { handleSuccessUnlock() },
            onDuress = {
                triggerDuressPanic("Duress PIN entered via Calculator disguise! Panic mode triggered.")
            },
            onCancel = onCancelled,
            onSwitchToDirectLock = { isCalculatorDisguiseActive = false }
        )
        return
    }

    val pinShakeOffset = remember { Animatable(0f) }
    LaunchedEffect(failedAttempts) {
        if (failedAttempts > 0) {
            listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f).forEach { target ->
                pinShakeOffset.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 36)
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isTvMode) 640.dp else 420.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header Shield Badge with smooth unlock animation feedback
            val isSelfLock = packageName == context.packageName
            val animatedScale by animateFloatAsState(
                targetValue = if (isUnlockingSuccess) 1.18f else 1.0f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f),
                label = "BadgeScale"
            )

            Box(
                modifier = Modifier.graphicsLayer(scaleX = animatedScale, scaleY = animatedScale),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isUnlockingSuccess,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(200))) togetherWith
                            (scaleOut(tween(150)) + fadeOut(tween(150)))
                    },
                    label = "LockBadgeSuccessTransition"
                ) { unlocked ->
                    if (unlocked) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = stringResource(R.string.lock_access_granted),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    } else if (isSelfLock) {
                        PureLockLogoEmblem(
                            size = 64.dp,
                            showGlowRing = true,
                            elevation = 12.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            val iconBitmap = appIconBitmap
                            if (iconBitmap != null) {
                                Image(
                                    bitmap = iconBitmap.asImageBitmap(),
                                    contentDescription = appName,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                PureLockLogoEmblem(
                                    size = 52.dp,
                                    showGlowRing = false,
                                    badgeBackground = Color.Transparent
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = if (isUnlockingSuccess) stringResource(R.string.lock_access_granted) else stringResource(R.string.lock_security_shield),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = if (isUnlockingSuccess) {
                    stringResource(R.string.lock_auth_success_opening, appName)
                } else {
                    stringResource(R.string.lock_auth_required_for, appName)
                },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            // Secondary Auth / Fallback Banner
            AnimatedVisibility(
                visible = secondaryAuthNotice != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = secondaryAuthNotice ?: "",
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Error Message / Progressive Lockout Cooldown Banner
            val bannerErrorText = if (lockoutRemainingSec > 0) {
                "${errorMessage ?: stringResource(R.string.lock_incorrect_pin)} (${stringResource(R.string.duration_sec_short, lockoutRemainingSec)})"
            } else {
                errorMessage
            }
            AnimatedVisibility(
                visible = bannerErrorText != null,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = bannerErrorText ?: "",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Intruder Selfie Captured Alert
            AnimatedVisibility(
                visible = intruderCapturedBanner,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = stringResource(R.string.lock_failed_attempts_intruder, failedAttempts),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // Security Mode Selector Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = securityType == "PIN",
                    onClick = {
                        securityType = "PIN"
                        secondaryAuthNotice = null
                    },
                    label = { Text(stringResource(R.string.lock_mode_pin)) },
                    leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("chip_pin_mode")
                )
                if (masterPattern.isNotBlank()) {
                    FilterChip(
                        selected = securityType == "PATTERN",
                        onClick = {
                            securityType = "PATTERN"
                            secondaryAuthNotice = null
                        },
                        label = { Text(stringResource(R.string.lock_mode_pattern)) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("chip_pattern_mode")
                    )
                }
                if (masterKnock.isNotBlank()) {
                    FilterChip(
                        selected = securityType == "KNOCK",
                        onClick = {
                            securityType = "KNOCK"
                            secondaryAuthNotice = null
                        },
                        label = { Text(stringResource(R.string.lock_mode_knock)) },
                        leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("chip_knock_mode")
                    )
                }
                if (isBiometricEnabled && isBioHardwareAvailable) {
                    FilterChip(
                        selected = securityType == "BIOMETRIC",
                        onClick = {
                            securityType = "BIOMETRIC"
                            secondaryAuthNotice = null
                        },
                        label = { Text(stringResource(R.string.lock_mode_biometric)) },
                        leadingIcon = { Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("chip_biometric_mode")
                    )
                }
            }

            // Animated Content for switching security modes
            AnimatedContent(
                targetState = securityType,
                transitionSpec = {
                    (fadeIn() + slideInVertically { height -> height / 4 }) togetherWith (fadeOut() + slideOutVertically { height -> -height / 4 })
                },
                label = "LockModeTransition"
            ) { currentMode ->
                when (currentMode) {
                    "PIN" -> {
                        PinLockSection(
                            masterPinLength = masterPin.length,
                            inputPinLength = inputPin.length,
                            hasError = errorMessage != null,
                            pinShakeOffset = pinShakeOffset.value,
                            keyboardDigits = keyboardDigits,
                            isRandomKeyboard = isRandomKeyboard,
                            isTvMode = isTvMode,
                            hapticEnabled = isHapticFeedbackEnabled,
                            lockoutRemainingSec = lockoutRemainingSec,
                            showBiometricShortcut = isBiometricEnabled && isBioHardwareAvailable,
                            onDigitPressed = { handleDigitPressed(it) },
                            onClear = { inputPin = "" },
                            onBackspace = {
                                if (inputPin.isNotEmpty()) inputPin = inputPin.dropLast(1)
                            },
                            onReshuffle = {
                                scrambleNonce++
                                inputPin = ""
                            },
                            onBiometricClick = {
                                launchBiometricPrompt(
                                    context = context,
                                    onSuccess = { handleSuccessUnlock() },
                                    onError = { err -> recordFailedAttempt(err) },
                                    onDismiss = { /* User dismissed prompt */ }
                                )
                            }
                        )
                    }

                    "PATTERN" -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isHidePatternPath) {
                                    stringResource(R.string.lock_draw_pattern_invisible)
                                } else {
                                    stringResource(R.string.lock_draw_pattern)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            PatternGridDrawer(
                                selectedNodes = patternSelectedNodes,
                                hidePath = isHidePatternPath,
                                hapticEnabled = isHapticFeedbackEnabled,
                                onNodeSelected = { node ->
                                    if (lockoutRemainingSec > 0) return@PatternGridDrawer
                                    patternSelectedNodes = appendPatternNodeWithMidpoint(patternSelectedNodes, node)
                                },
                                onPatternCompleted = {
                                    if (lockoutRemainingSec > 0 || patternSelectedNodes.isEmpty()) {
                                        patternSelectedNodes = emptyList()
                                        return@PatternGridDrawer
                                    }
                                    val userPatternStr = patternSelectedNodes.joinToString(",")
                                    if (userPatternStr == masterPattern) {
                                        handleSuccessUnlock()
                                    } else {
                                        recordFailedAttempt(context.getString(R.string.lock_incorrect_pattern))
                                    }
                                    patternSelectedNodes = emptyList()
                                }
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { patternSelectedNodes = emptyList() },
                                    modifier = Modifier.testTag("btn_reset_pattern")
                                ) {
                                    Text(stringResource(R.string.lock_reset_pattern))
                                }

                                if (isBiometricEnabled && isBioHardwareAvailable) {
                                    FilledTonalButton(
                                        onClick = {
                                            launchBiometricPrompt(
                                                context = context,
                                                onSuccess = { handleSuccessUnlock() },
                                                onError = { err -> recordFailedAttempt(err) },
                                                onDismiss = { /* User dismissed prompt */ }
                                            )
                                        },
                                        modifier = Modifier.testTag("btn_quick_biometric_pattern")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Fingerprint,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.lock_mode_biometric))
                                    }
                                }
                            }
                        }
                    }

                    "BIOMETRIC" -> {
                        LaunchedEffect(Unit) {
                            if (!isUnlockingSuccess) {
                                launchBiometricPrompt(
                                    context = context,
                                    onSuccess = { handleSuccessUnlock() },
                                    onError = { err -> recordFailedAttempt(err) },
                                    onDismiss = { securityType = "PIN" }
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(vertical = 24.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    launchBiometricPrompt(
                                        context = context,
                                        onSuccess = { handleSuccessUnlock() },
                                        onError = { err -> recordFailedAttempt(err) },
                                        onDismiss = { securityType = "PIN" }
                                    )
                                },
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .testTag("btn_biometric_trigger")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = stringResource(R.string.lock_touch_sensor_prompt, appName),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(56.dp)
                                )
                            }

                            Text(
                                text = stringResource(R.string.lock_touch_sensor_prompt, appName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    "KNOCK" -> {
                        KnockCodeDrawer(
                            masterKnock = masterKnock,
                            enabled = lockoutRemainingSec == 0,
                            hapticEnabled = isHapticFeedbackEnabled,
                            onUnlock = { handleSuccessUnlock() },
                            onFailed = { msg -> recordFailedAttempt(msg) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            var isExiting by remember { mutableStateOf(false) }
            val exitAlpha by animateFloatAsState(
                targetValue = if (isExiting) 0f else 1f,
                animationSpec = tween(300),
                label = "exitAlpha"
            )

            TextButton(
                onClick = {
                    if (isExiting) return@TextButton
                    scope.launch {
                        isExiting = true
                        delay(250)
                        onCancelled()
                    }
                },
                modifier = Modifier
                    .graphicsLayer(alpha = exitAlpha)
                    .testTag("btn_cancel_overlay")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.lock_cancel_exit))
            }
        }
    }
}

@Composable
private fun PinLockSection(
    masterPinLength: Int,
    inputPinLength: Int,
    hasError: Boolean,
    pinShakeOffset: Float,
    keyboardDigits: List<Int>,
    isRandomKeyboard: Boolean,
    isTvMode: Boolean,
    hapticEnabled: Boolean,
    lockoutRemainingSec: Int,
    showBiometricShortcut: Boolean,
    onDigitPressed: (Int) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    onReshuffle: () -> Unit,
    onBiometricClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // PIN Indicators with spring pop + error shake animation
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(vertical = 8.dp)
                .graphicsLayer { translationX = pinShakeOffset }
        ) {
            repeat(masterPinLength) { idx ->
                val filled = idx < inputPinLength
                val dotScale by animateFloatAsState(
                    targetValue = if (filled) 1.22f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "PinDotScale_$idx"
                )
                val dotColor by animateColorAsState(
                    targetValue = when {
                        hasError -> MaterialTheme.colorScheme.error
                        filled -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    animationSpec = tween(160),
                    label = "PinDotColor_$idx"
                )
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer(scaleX = dotScale, scaleY = dotScale)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(
                            width = 1.2.dp,
                            color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                )
            }
        }

        // Anti-shoulder-surf badge & one-tap reshuffle when scrambled keypad is enabled
        if (isRandomKeyboard) {
            AssistChip(
                onClick = onReshuffle,
                enabled = lockoutRemainingSec == 0,
                label = {
                    Text(
                        text = stringResource(R.string.lock_keypad_scrambled_badge),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = stringResource(R.string.lock_keypad_reshuffle_cd),
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("chip_scrambled_keypad_reshuffle")
            )
        }

        val rows = listOf(
            keyboardDigits.subList(0, 3),
            keyboardDigits.subList(3, 6),
            keyboardDigits.subList(6, 9)
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            rows.forEach { rowDigits ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowDigits.forEach { digit ->
                        KeypadButton(
                            text = digit.toString(),
                            isTvMode = isTvMode,
                            hapticEnabled = hapticEnabled,
                            enabled = lockoutRemainingSec == 0,
                            onClick = { onDigitPressed(digit) }
                        )
                    }
                }
            }

            // Bottom Row (Clear, Last Digit, Backspace)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KeypadButton(
                    text = stringResource(R.string.lock_keypad_clear),
                    isTvMode = isTvMode,
                    isAction = true,
                    hapticEnabled = hapticEnabled,
                    enabled = lockoutRemainingSec == 0,
                    onClick = onClear
                )
                KeypadButton(
                    text = keyboardDigits[9].toString(),
                    isTvMode = isTvMode,
                    hapticEnabled = hapticEnabled,
                    enabled = lockoutRemainingSec == 0,
                    onClick = { onDigitPressed(keyboardDigits[9]) }
                )
                KeypadButton(
                    text = stringResource(R.string.lock_keypad_backspace),
                    isTvMode = isTvMode,
                    isAction = true,
                    hapticEnabled = hapticEnabled,
                    enabled = lockoutRemainingSec == 0,
                    onClick = onBackspace
                )
            }

            if (showBiometricShortcut) {
                TextButton(
                    onClick = onBiometricClick,
                    modifier = Modifier.testTag("btn_quick_biometric_pin")
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.lock_unlock_biometrics))
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    text: String,
    isTvMode: Boolean,
    isAction: Boolean = false,
    hapticEnabled: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val buttonScale by animateFloatAsState(
        targetValue = when {
            isPressed && enabled -> 0.90f
            isFocused -> 1.08f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "KeypadScale_$text"
    )

    Surface(
        onClick = {
            if (!enabled) return@Surface
            if (hapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = when {
            isFocused -> MaterialTheme.colorScheme.primary
            isPressed -> MaterialTheme.colorScheme.primaryContainer
            isAction -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = when {
            isFocused -> MaterialTheme.colorScheme.onPrimary
            isPressed -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        tonalElevation = if (isAction) 2.dp else 4.dp,
        modifier = Modifier
            .size(if (isTvMode) 76.dp else 66.dp)
            .scale(buttonScale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .testTag("pin_key_$text")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = if (isAction) MaterialTheme.typography.labelLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
