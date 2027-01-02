package com.example

import com.example.review.InAppReviewAndShareManager

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.service.InAppUpdateController
import com.example.service.InAppUpdateStatus
import com.example.ui.*
import com.example.ui.theme.PureLockTheme

class MainActivity : FragmentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager


    private val viewModel: PureLockViewModel by viewModels()

    private val shortcutActionState = mutableStateOf<String?>(null)

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutActionState.value = intent.getStringExtra("shortcut_action")
    }

    override fun onStart() {
        super.onStart()
        inAppUpdateController.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.isOnboardingCompleted.value == true && viewModel.isAuthenticated.value) {
            inAppUpdateController.resumeStalledUpdateIfNeeded()
        }
    }

    override fun onStop() {
        inAppUpdateController.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        inAppUpdateController.onDestroy()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        // Prevent plaintext screenshots, screen recording, and Recents thumbnails in release builds.
        // Debug builds permit screenshots for local QA/AVD verification.
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        enableEdgeToEdge()
        shortcutActionState.value = intent?.getStringExtra("shortcut_action")

        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }

        viewModel.bindBillingSession(this)
        viewModel.recordAppLaunch()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val dynamicColorEnabled by viewModel.dynamicColorEnabled.collectAsState()
            val inactivityTimeoutSec by viewModel.inactivityTimeoutSec.collectAsState()
            val shakeToLockEnabled by viewModel.shakeToLockEnabled.collectAsState()
            val shakeSensitivity by viewModel.shakeSensitivity.collectAsState()
            val hapticFeedbackEnabled by viewModel.hapticFeedbackEnabled.collectAsState()
            val isOnboardingCompleted by viewModel.isOnboardingCompleted.collectAsState()
            val hasSplashFinished by viewModel.hasSplashFinished.collectAsState()
            val appAuthenticated by viewModel.isAuthenticated.collectAsState()
            val inAppUpdateState by inAppUpdateController.uiState.collectAsState()

            val forceDarkBars = isOnboardingCompleted != true || !hasSplashFinished

            PureLockTheme(
                themeMode = themeMode,
                dynamicColor = dynamicColorEnabled,
                forceDarkSystemBars = forceDarkBars
            ) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

                val latestInactivityTimeoutSec by rememberUpdatedState(inactivityTimeoutSec)
                val latestAppAuthenticated by rememberUpdatedState(appAuthenticated)

                val shortcutAction by shortcutActionState

                val latestHapticEnabled by rememberUpdatedState(hapticFeedbackEnabled)
                val parsedSensitivity = remember(shakeSensitivity) {
                    com.example.service.ShakeSensitivity.fromKey(shakeSensitivity)
                }

                // Lifecycle-aware, gravity-filtered Shake-to-Lock Accelerometer Controller
                val shakeController = remember(context) {
                    com.example.service.ShakeToLockSensorController(
                        context = context,
                        onShakeDetected = {
                            if (latestAppAuthenticated) {
                                if (latestHapticEnabled) {
                                    com.example.service.ShakeToLockSensorController.triggerLockHapticFeedback(context)
                                }
                                viewModel.lockApp()
                                viewModel.triggerEmergencySessionLockdown()
                                viewModel.logSecurityEvent(
                                    "SHAKE_TO_LOCK",
                                    "Emergency lockdown triggered inside PureLock via accelerometer shake gesture."
                                )
                            }
                        }
                    )
                }

                LaunchedEffect(parsedSensitivity) {
                    shakeController.updateSensitivity(parsedSensitivity)
                }

                DisposableEffect(lifecycleOwner, shakeToLockEnabled, appAuthenticated, parsedSensitivity) {
                    val shouldListen = shakeToLockEnabled && appAuthenticated
                    if (!shouldListen) {
                        shakeController.stop()
                        onDispose { shakeController.stop() }
                    } else {
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            shakeController.start(parsedSensitivity)
                        }
                        val sensorLifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            when (event) {
                                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                                    if (latestAppAuthenticated) {
                                        shakeController.start(parsedSensitivity)
                                    }
                                }
                                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                                    shakeController.stop()
                                }
                                else -> {}
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(sensorLifecycleObserver)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(sensorLifecycleObserver)
                            shakeController.stop()
                        }
                    }
                }

                // Auto-Lock on App Background Movement & Screen-Off (preserving session across configuration changes)
                var appBackgroundTimestamp by remember { mutableLongStateOf(0L) }

                DisposableEffect(lifecycleOwner) {
                    val screenOffReceiver = object : android.content.BroadcastReceiver() {
                        override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                            if (intent?.action == android.content.Intent.ACTION_SCREEN_OFF) {
                                if (latestAppAuthenticated) {
                                    viewModel.lockApp()
                                }
                            }
                        }
                    }
                    val filter = android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF)
                    androidx.core.content.ContextCompat.registerReceiver(
                        context,
                        screenOffReceiver,
                        filter,
                        androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                    )

                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        when (event) {
                            androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations && latestAppAuthenticated) {
                                    appBackgroundTimestamp = System.currentTimeMillis()
                                    viewModel.cancelAutoLockTimer()
                                    if (!com.example.util.PermissionManager.isReturningFromSettings()) {
                                        viewModel.clearSensitiveState()
                                    }
                                }
                            }
                            androidx.lifecycle.Lifecycle.Event.ON_START -> {
                                if (appBackgroundTimestamp > 0L) {
                                    val elapsed = System.currentTimeMillis() - appBackgroundTimestamp
                                    val timeoutSec = latestInactivityTimeoutSec
                                    val timeoutMillis = if (timeoutSec > 0) timeoutSec * 1000L else 0L
                                    val returningFromSettings = com.example.util.PermissionManager.isReturningFromSettings()
                                    if (returningFromSettings) {
                                        com.example.util.PermissionManager.clearReturningFromSettings()
                                    }

                                    if (latestAppAuthenticated && !returningFromSettings && elapsed >= timeoutMillis) {
                                        viewModel.lockApp()
                                        viewModel.logSecurityEvent(
                                            "BACKGROUND_AUTO_LOCK",
                                            "PureLock secured on background return. Master authentication required."
                                        )
                                    } else if (latestAppAuthenticated) {
                                        viewModel.resetAutoLockTimer()
                                    }
                                    appBackgroundTimestamp = 0L
                                }
                            }
                            else -> {}
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)

                    onDispose {
                        try {
                            context.unregisterReceiver(screenOffReceiver)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Inactivity Auto-Lock Loop driven directly by ViewModel without triggering Compose recomposition per tap
                LaunchedEffect(appAuthenticated, inactivityTimeoutSec) {
                    if (appAuthenticated && inactivityTimeoutSec > 0) {
                        viewModel.resetAutoLockTimer()
                    } else if (!appAuthenticated) {
                        viewModel.cancelAutoLockTimer()
                    }
                }

                if (isOnboardingCompleted == null || !hasSplashFinished) {
                    SecuritySplashScreen(
                        onSplashFinished = { viewModel.markSplashFinished() }
                    )
                } else {
                    AnimatedContent(
                        targetState = Pair(isOnboardingCompleted == true, appAuthenticated),
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(450)) + scaleIn(initialScale = 0.94f, animationSpec = tween(450))) togetherWith
                            (fadeOut(animationSpec = tween(350)) + scaleOut(targetScale = 1.05f, animationSpec = tween(350)))
                        },
                        label = "AppLockTransition"
                    ) { (onboarded, isAuthenticated) ->
                        if (!onboarded) {
                            com.example.ui.OnboardingScreen(
                                onOnboardingComplete = { pin, securityType, pattern ->
                                    viewModel.completeOnboarding(pin, securityType, pattern)
                                    viewModel.unlockApp()
                                }
                            )
                        } else if (!isAuthenticated) {
                            LockOverlayScreen(
                                packageName = context.packageName,
                                repository = viewModel.repository,
                                onUnlocked = {
                                    viewModel.unlockApp()
                                    viewModel.recordVaultUnlock()
                                    inAppReviewAndShareManager.recordPositiveAction(
                                        this@MainActivity,
                                        isOnboarding = false
                                    )
                                },
                                onCancelled = { finish() }
                            )
                        } else {
                            val navController = rememberNavController()
                            val navBackStackEntry by navController.currentBackStackEntryAsState()
                            val currentRoute = navBackStackEntry?.destination?.route ?: "vault"

                            // Automatically check Google Play for updates once authenticated (fails silently offline/sideloaded)
                            LaunchedEffect(Unit) {
                                inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
                            }

                            // Handle warm app shortcut intents while already authenticated
                            LaunchedEffect(shortcutAction) {
                                val targetRoute = when (shortcutAction) {
                                    "VIEW_SHIELD" -> "shield"
                                    "VIEW_INTRUDER" -> "intruder"
                                    "VIEW_AUDIT" -> "audit"
                                    "VIEW_SETTINGS" -> "suite"
                                    "VIEW_VAULT", "GENERATE_PASSWORD" -> "vault"
                                    else -> null
                                }
                                if (targetRoute != null && targetRoute != currentRoute) {
                                    navController.navigate(targetRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                                if (shortcutAction != null && shortcutAction != "GENERATE_PASSWORD") {
                                    shortcutActionState.value = null
                                }
                            }

                            val navDestinations = remember {
                                listOf(
                                    Triple("vault", R.string.nav_vault, Pair(Icons.Filled.Lock, Icons.Outlined.Lock)),
                                    Triple("shield", R.string.nav_shield, Pair(Icons.Filled.Shield, Icons.Outlined.Shield)),
                                    Triple("intruder", R.string.nav_intruder, Pair(Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt)),
                                    Triple("suite", R.string.nav_settings, Pair(Icons.Filled.Tune, Icons.Outlined.Tune)),
                                    Triple("audit", R.string.nav_audit, Pair(Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser))
                                )
                            }

                            var pendingSettingsFocusSection by remember {
                                mutableStateOf<SettingsSectionFocus?>(null)
                            }

                            val navigateToTab: (String) -> Unit = { route ->
                                viewModel.onUserActivity()
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }

                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                                viewModel.onUserActivity()
                                            }
                                        }
                                    }
                            ) {
                                val useNavigationRail = maxWidth >= 600.dp

                                val navHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
                                    val routeIndex: (String?) -> Int = { route ->
                                        when (route) {
                                            "vault" -> 0
                                            "shield" -> 1
                                            "intruder" -> 2
                                            "suite" -> 3
                                            "audit" -> 4
                                            else -> 0
                                        }
                                    }
                                    NavHost(
                                        navController = navController,
                                        startDestination = "vault",
                                        modifier = hostModifier,
                                        enterTransition = {
                                            val forward = routeIndex(targetState.destination.route) >= routeIndex(initialState.destination.route)
                                            fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) + slideInHorizontally(
                                                initialOffsetX = { if (forward) it / 8 else -it / 8 },
                                                animationSpec = tween(260, easing = FastOutSlowInEasing)
                                            )
                                        },
                                        exitTransition = {
                                            val forward = routeIndex(targetState.destination.route) >= routeIndex(initialState.destination.route)
                                            fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing)) + slideOutHorizontally(
                                                targetOffsetX = { if (forward) -it / 8 else it / 8 },
                                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                                            )
                                        },
                                        popEnterTransition = {
                                            val forward = routeIndex(targetState.destination.route) >= routeIndex(initialState.destination.route)
                                            fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) + slideInHorizontally(
                                                initialOffsetX = { if (forward) it / 8 else -it / 8 },
                                                animationSpec = tween(260, easing = FastOutSlowInEasing)
                                            )
                                        },
                                        popExitTransition = {
                                            val forward = routeIndex(targetState.destination.route) >= routeIndex(initialState.destination.route)
                                            fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing)) + slideOutHorizontally(
                                                targetOffsetX = { if (forward) -it / 8 else it / 8 },
                                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                                            )
                                        }
                                    ) {
                                        composable("vault") {
                                            EncryptedVaultDashboardScreen(
                                                viewModel = viewModel,
                                                openGeneratorOnLaunch = shortcutAction == "GENERATE_PASSWORD",
                                                onGeneratorLaunchConsumed = {
                                                    if (shortcutActionState.value == "GENERATE_PASSWORD") {
                                                        shortcutActionState.value = null
                                                    }
                                                },
                                                onNavigateToSettings = { navigateToTab("suite") }
                                            )
                                        }
                                        composable("shield") {
                                            AppShieldScreen(
                                                viewModel = viewModel,
                                                onNavigateToSettings = { navigateToTab("suite") }
                                            )
                                        }
                                        composable("intruder") {
                                            IntruderVaultScreen(viewModel = viewModel)
                                        }
                                        composable("suite") {
                                            InvisibleSuiteScreen(
                                                viewModel = viewModel,
                                                initialFocusSection = pendingSettingsFocusSection,
                                                onFocusConsumed = { pendingSettingsFocusSection = null },
                                                inAppUpdateState = inAppUpdateState,
                                                onCheckForUpdates = {
                                                    inAppUpdateController.checkForUpdates(manual = true, autoLaunchFlow = true)
                                                },
                                                onStartAvailableUpdate = { inAppUpdateController.startAvailableUpdate() },
                                                onCompleteUpdate = { inAppUpdateController.completeUpdate() }
                                            )
                                        }
                                        composable("audit") {
                                            PrivacyShieldScreen(
                                                viewModel = viewModel,
                                                onNavigateToVault = { navigateToTab("vault") },
                                                onNavigateToSettings = { section ->
                                                    pendingSettingsFocusSection = section
                                                    navigateToTab("suite")
                                                }
                                            )
                                        }
                                    }
                                }

                                if (useNavigationRail) {
                                    // Medium & Expanded Form Factors: Side NavigationRail + Content Pane
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.background)
                                    ) {
                                        NavigationRail(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            header = {
                                                Box(modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                                                    PureLockLogoEmblem(
                                                        size = 38.dp,
                                                        showGlowRing = false,
                                                        badgeBackground = MaterialTheme.colorScheme.primaryContainer
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .windowInsetsPadding(
                                                    WindowInsets.safeDrawing.only(
                                                        WindowInsetsSides.Start + WindowInsetsSides.Vertical
                                                    )
                                                )
                                                .testTag("main_navigation_bar")
                                        ) {
                                            val railColors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primary,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                            )
                                            navDestinations.forEach { (route, labelRes, icons) ->
                                                val isSelected = currentRoute == route
                                                val label = androidx.compose.ui.res.stringResource(labelRes)
                                                val iconScale by animateFloatAsState(
                                                    targetValue = if (isSelected) 1.12f else 1.0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    ),
                                                    label = "RailIconScale_$route"
                                                )
                                                NavigationRailItem(
                                                    selected = isSelected,
                                                    colors = railColors,
                                                    onClick = { navigateToTab(route) },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (isSelected) icons.first else icons.second,
                                                            contentDescription = label,
                                                            modifier = Modifier.graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                            }
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = label,
                                                            fontSize = 11.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("nav_item_$route")
                                                )
                                            }
                                        }
                                        VerticalDivider(
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                        )
                                        Scaffold(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            contentWindowInsets = WindowInsets.safeDrawing.only(
                                                WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom
                                            )
                                        ) { innerPadding ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(innerPadding)
                                            ) {
                                                navHostContent(Modifier.fillMaxSize())
                                                UpdateReadyFloatingBanner(
                                                    visible = inAppUpdateState.status == InAppUpdateStatus.DOWNLOADED,
                                                    onRestart = { inAppUpdateController.completeUpdate() },
                                                    onDismiss = { inAppUpdateController.dismissBanner() },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(16.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Compact Form Factor: Standard Bottom NavigationBar
                                    Scaffold(
                                        modifier = Modifier.fillMaxSize(),
                                        bottomBar = {
                                            Column {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                                )
                                                NavigationBar(
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                                    tonalElevation = 0.dp,
                                                    modifier = Modifier.testTag("main_navigation_bar")
                                                ) {
                                                    val navColors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                    )
                                                    navDestinations.forEach { (route, labelRes, icons) ->
                                                        val isSelected = currentRoute == route
                                                        val label = androidx.compose.ui.res.stringResource(labelRes)
                                                        val iconScale by animateFloatAsState(
                                                            targetValue = if (isSelected) 1.12f else 1.0f,
                                                            animationSpec = spring(
                                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                                stiffness = Spring.StiffnessMedium
                                                            ),
                                                            label = "NavIconScale_$route"
                                                        )
                                                        NavigationBarItem(
                                                            selected = isSelected,
                                                            colors = navColors,
                                                            onClick = { navigateToTab(route) },
                                                            icon = {
                                                                Icon(
                                                                    imageVector = if (isSelected) icons.first else icons.second,
                                                                    contentDescription = label,
                                                                    modifier = Modifier.graphicsLayer {
                                                                        scaleX = iconScale
                                                                        scaleY = iconScale
                                                                    }
                                                                )
                                                            },
                                                            label = {
                                                                Text(
                                                                    text = label,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                )
                                                            },
                                                            modifier = Modifier.testTag("nav_item_$route")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    ) { innerPadding ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(innerPadding)
                                        ) {
                                            navHostContent(Modifier.fillMaxSize())
                                            UpdateReadyFloatingBanner(
                                                visible = inAppUpdateState.status == InAppUpdateStatus.DOWNLOADED,
                                                onRestart = { inAppUpdateController.completeUpdate() },
                                                onDismiss = { inAppUpdateController.dismissBanner() },
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateReadyFloatingBanner(
    visible: Boolean,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)) + slideInVertically { it / 2 },
        exit = fadeOut(animationSpec = tween(180)) + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("banner_in_app_update_ready")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.in_app_update_ready_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.in_app_update_ready_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
                Button(
                    onClick = onRestart,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("btn_in_app_update_restart")
                ) {
                    Text(stringResource(R.string.in_app_update_btn_restart), fontSize = 12.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.btn_close),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
