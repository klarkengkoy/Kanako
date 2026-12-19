package com.smyddevstudio.kanako.ui.navigation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.smyddevstudio.kanako.BuildConfig
import com.smyddevstudio.kanako.KanakoApplication
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.camera.CameraReaderViewModel
import com.smyddevstudio.kanako.data.account.ReadingAccess
import com.smyddevstudio.kanako.data.repository.UserPreferencesRepository
import com.smyddevstudio.kanako.model.KanakoPreferences
import com.smyddevstudio.kanako.model.ScriptType
import com.smyddevstudio.kanako.service.KanakoAccessibilityService
import com.smyddevstudio.kanako.service.KanakoOverlayService
import com.smyddevstudio.kanako.service.KanakoOverlaySession
import com.smyddevstudio.kanako.ui.components.SnapshotDisclosureDialog
import com.smyddevstudio.kanako.ui.screens.CameraGalleryScreen
import com.smyddevstudio.kanako.ui.screens.CameraReaderScreen
import com.smyddevstudio.kanako.ui.screens.CameraResultScreen
import com.smyddevstudio.kanako.ui.screens.HomeScreen
import com.smyddevstudio.kanako.ui.screens.HowItWorksScreen
import com.smyddevstudio.kanako.ui.screens.LoginDialog
import com.smyddevstudio.kanako.ui.screens.PreferencesScreen
import com.smyddevstudio.kanako.ui.screens.PrivacyPolicyDialog
import com.smyddevstudio.kanako.ui.screens.SavedCameraImageScreen
import com.smyddevstudio.kanako.ui.screens.cameraActivity
import com.smyddevstudio.kanako.ui.screens.isEmbeddedPhotoPickerAvailable
import kotlinx.coroutines.launch

@Composable
fun KanakoApp(
    modifier: Modifier = Modifier,
    startCaptureRequest: Int = 0,
    onInitialContentReady: () -> Unit = {}
) {
    val context = LocalContext.current
    val accounts = remember(context) { (context.applicationContext as KanakoApplication).accounts }
    val state by accounts.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, accounts) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) accounts.resume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!state.initialAuthResolved) return
    SideEffect(onInitialContentReady)
    if (!state.hasSession) {
        Surface(
            modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {}
        LoginDialog(
            state = state,
            testLoginEnabled = BuildConfig.TEST_LOGIN_ENABLED,
            onSignIn = { context.cameraActivity()?.let { scope.launch { accounts.signIn(it) } } },
            onTestLogin = accounts::testLogin,
            onPrivacy = { showPrivacy = true },
            modifier = modifier
        )
        if (showPrivacy) PrivacyPolicyDialog(onDismiss = { showPrivacy = false })
    } else {
        KanakoSignedInApp(modifier, startCaptureRequest)
    }
}

@Composable
private fun KanakoSignedInApp(
    modifier: Modifier,
    startCaptureRequest: Int
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val repository = remember(context) { UserPreferencesRepository(context) }
    val preferencesFlow = remember(repository) {
        repository.userPreferencesFlow
    }
    val savedPreferences by preferencesFlow.collectAsStateWithLifecycle(initialValue = KanakoPreferences())
    val readerActive by KanakoOverlaySession.isActive.collectAsStateWithLifecycle()
    val preferences = savedPreferences.copy(isOverlayActive = readerActive)
    val coroutineScope = rememberCoroutineScope()
    val backStack = rememberNavBackStack(Screen.Home)
    val accounts = remember(context) { (context.applicationContext as KanakoApplication).accounts }
    val accountState by accounts.state.collectAsStateWithLifecycle()
    var showAccessPrompt by rememberSaveable { mutableStateOf(false) }
    var pendingAccessAction by rememberSaveable { mutableStateOf<PendingAccessAction?>(null) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    if (showPrivacy) PrivacyPolicyDialog(onDismiss = { showPrivacy = false })
    fun requireReadingAccess(action: PendingAccessAction? = null): Boolean {
        if (ReadingAccess.allowedNow()) return true
        if (action != null) pendingAccessAction = action
        accounts.refresh()
        showAccessPrompt = true
        return false
    }
    LaunchedEffect(accountState.paywallRequested, accountState.canRead, accountState.hasPaidAccess, accountState.testSession) {
        if (accountState.hasPaidAccess || accountState.testSession ||
            accountState.canRead && !accountState.paywallRequested) showAccessPrompt = false
        else if (accountState.paywallRequested) showAccessPrompt = true
    }
    val cameraReader: CameraReaderViewModel = viewModel()
    DisposableEffect(cameraReader) {
        onDispose {
            if (!accounts.state.value.hasSession) {
                cameraReader.returnToLive()
                cameraReader.clearCaptureThumbnail()
            }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && backStack.lastOrNull() == Screen.Camera && requireReadingAccess()) {
            cameraReader.openPhoto(context, uri)
            backStack.add(Screen.CameraResult)
        }
    }
    fun launchPhotoPicker() {
        if (!requireReadingAccess()) return
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val hasCameraEntry = Screen.Camera in backStack
    val cameraForeground = backStack.lastOrNull() == Screen.CameraResult ||
        (backStack.lastOrNull() == Screen.Camera && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED)
    val hostView = LocalView.current
    val cameraWindow = context.cameraActivity()?.window
    DisposableEffect(cameraForeground, cameraWindow, hostView) {
        if (cameraForeground && cameraWindow != null) {
            val controller = WindowCompat.getInsetsController(cameraWindow, hostView)
            val previousLightStatus = controller.isAppearanceLightStatusBars
            val previousLightNavigation = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            onDispose {
                controller.isAppearanceLightStatusBars = previousLightStatus
                controller.isAppearanceLightNavigationBars = previousLightNavigation
            }
        } else onDispose {}
    }
    LaunchedEffect(hasCameraEntry) {
        if (!hasCameraEntry) { cameraReader.returnToLive(); cameraReader.clearCaptureThumbnail() }
    }
    val snackbar = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayGranted by remember { mutableStateOf(KanakoOverlayService.canDrawOverlays(context)) }
    var accessibilityEnabled by remember { mutableStateOf(KanakoAccessibilityService.isEnabled(context)) }
    val accessibilityConnected by KanakoAccessibilityService.connected.collectAsStateWithLifecycle()
    LaunchedEffect(accessibilityConnected) {
        accessibilityEnabled = KanakoAccessibilityService.isEnabled(context)
    }
    var resumeEpoch by remember { mutableIntStateOf(0) }
    var pendingActivation by rememberSaveable { mutableStateOf(false) }
    var showDisclosure by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = KanakoOverlayService.canDrawOverlays(context)
                accessibilityEnabled = KanakoAccessibilityService.isEnabled(context)
                resumeEpoch++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun feedback(message: Int) {
        coroutineScope.launch { snackbar.showSnackbar(resources.getString(message)) }
    }
    fun openHome() {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    fun startReader() {
        if (!requireReadingAccess(PendingAccessAction.START_OVERLAY)) { pendingActivation = false; return }
        showDisclosure = false
        pendingActivation = false
        try {
            KanakoOverlayService.startService(context)
        } catch (_: RuntimeException) {
            feedback(R.string.setup_start_failed)
        }
    }
    val handleToggleOverlay: (Boolean) -> Unit = { active ->
        if (!active) {
            pendingActivation = false
            KanakoOverlayService.stopService(context)
            feedback(R.string.setup_stopped)
        } else if (!requireReadingAccess(PendingAccessAction.START_OVERLAY)) {
            pendingActivation = false
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            openHome()
            feedback(R.string.reading_unsupported)
        } else if (!KanakoOverlayService.canDrawOverlays(context)) {
            pendingActivation = true
            openHome()
            context.startActivity(KanakoOverlayService.createOverlayPermissionIntent(context))
        } else if (!preferences.hasAcceptedSnapshotDisclosure ||
            !KanakoAccessibilityService.isEnabled(context)
        ) {
            pendingActivation = true
            openHome()
            showDisclosure = true
        } else if (!accessibilityConnected) {
            openHome()
            feedback(R.string.setup_connecting)
        } else {
            startReader()
        }
    }
    LaunchedEffect(resumeEpoch, accessibilityConnected, preferences.hasAcceptedSnapshotDisclosure) {
        if (pendingActivation && overlayGranted) {
            if (!preferences.hasAcceptedSnapshotDisclosure || !accessibilityEnabled) {
                showDisclosure = true
            } else if (accessibilityConnected) {
                startReader()
            }
        }
    }
    LaunchedEffect(startCaptureRequest) {
        if (startCaptureRequest > 0) {
            openHome()
            requireReadingAccess()
            feedback(R.string.setup_incomplete)
        }
    }
    fun openCamera() {
        if (!requireReadingAccess(PendingAccessAction.OPEN_CAMERA)) return
        val existing = backStack.indexOfLast { it == Screen.Camera || it == Screen.CameraResult }
        if (existing >= 0) {
            while (backStack.lastIndex > existing) backStack.removeAt(backStack.lastIndex)
        } else backStack.add(Screen.Camera)
    }
    LaunchedEffect(accountState.canRead, accountState.hasPaidAccess, accountState.testSession, pendingAccessAction) {
        val nextAction = pendingAccessAction ?: return@LaunchedEffect
        if (ReadingAccess.allowedNow() && !accountState.paywallRequested) {
            pendingAccessAction = null
            showAccessPrompt = false
            when (nextAction) {
                PendingAccessAction.START_OVERLAY -> handleToggleOverlay(true)
                PendingAccessAction.OPEN_CAMERA -> openCamera()
            }
        }
    }
    fun handleBack() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    if (showDisclosure) {
        SnapshotDisclosureDialog(
            onConfirm = {
                showDisclosure = false
                coroutineScope.launch {
                    repository.acceptSnapshotDisclosure()
                    if (!pendingActivation || !KanakoAccessibilityService.isEnabled(context)) {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
            },
            onDismiss = {
                showDisclosure = false
                pendingActivation = false
            }
        )
    }
    @Suppress("DEPRECATION")
    LaunchedEffect(accountState.canRead, backStack.lastOrNull()) {
        if (!ReadingAccess.allowedNow()) {
            pendingActivation = false
            cameraReader.returnToLive()
            cameraReader.clearCaptureThumbnail()
            if (readerActive) KanakoOverlayService.stopService(context)
            fun protectedRoute(route: NavKey?): Boolean =
                route == Screen.Camera || route == Screen.CameraResult || route == Screen.Gallery ||
                    route is Screen.Tutorial || route is Screen.SavedImage
            for (index in backStack.lastIndex downTo 1) {
                if (protectedRoute(backStack[index])) backStack.removeAt(index)
            }
        }
    }
    if (showAccessPrompt && !accountState.hasPaidAccess && !accountState.testSession) {
        AccountAccessDialog(
            preferTrialFirst = !accountState.paywallRequested,
            onClose = {
                pendingAccessAction = null
                accounts.dismissPaywall()
                showAccessPrompt = false
            }
        )
    }
    Box(modifier = modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            onBack = { handleBack() },
            modifier = Modifier.fillMaxSize(),
            entryProvider = entryProvider {
                entry<Screen.Home> {
                    HomeScreen(
                        preferences = preferences,
                        onUpdateOverlayActive = handleToggleOverlay,
                        onNavigateToHowItWorks = { backStack.add(Screen.HowItWorks) },
                        onNavigateToCamera = { openCamera() },
                        supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                        overlayGranted = overlayGranted,
                        accessibilityEnabled = accessibilityEnabled,
                        accessibilityConnected = accessibilityConnected,
                        onRequestOverlay = {
                            context.startActivity(KanakoOverlayService.createOverlayPermissionIntent(context))
                        },
                        onRequestAccessibility = {
                            if (preferences.hasAcceptedSnapshotDisclosure) {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            } else showDisclosure = true
                        },
                        onNavigateToPreferences = { backStack.add(Screen.Preferences) }
                    )
                }
                @Suppress("DEPRECATION") // Restored legacy stacks return to Home.
                entry<Screen.SetupPermissions> {
                    LaunchedEffect(Unit) { openHome() }
                }
                @Suppress("DEPRECATION") // Restored legacy stacks return to Home.
                entry<Screen.Tutorial> {
                    LaunchedEffect(Unit) { openHome() }
                }
                entry<Screen.HowItWorks> {
                    HowItWorksScreen(
                        onBack = { handleBack() },
                        onNavigateToHome = { openHome() },
                        onResetFirstUseTips = { coroutineScope.launch { repository.resetFirstUseTips() } },
                        firstUseTipsReset = !preferences.hasCompletedCameraTip && !preferences.hasCompletedFloatingTip
                    )
                }
                entry<Screen.Help> { route ->
                    HowItWorksScreen(
                        initialTopic = route.topic,
                        onBack = { handleBack() },
                        onNavigateToHome = { openHome() },
                        onResetFirstUseTips = { coroutineScope.launch { repository.resetFirstUseTips() } },
                        firstUseTipsReset = !preferences.hasCompletedCameraTip && !preferences.hasCompletedFloatingTip
                    )
                }
                entry<Screen.Camera> {
                    if (ReadingAccess.allowedNow()) CameraReaderScreen(
                        viewModel = cameraReader,
                        preferences = preferences,
                        onPermissionDenied = {
                            coroutineScope.launch {
                                repository.recordCameraPermissionDenial()
                            }
                        },
                        onCompleteCameraTip = {
                            coroutineScope.launch { repository.completeCameraTip() }
                        },
                        onBack = { handleBack() },
                        onCaptured = {
                            if (backStack.lastOrNull() == Screen.Camera && requireReadingAccess()) {
                                backStack.add(Screen.CameraResult)
                            }
                        },
                        onNavigateToGallery = {
                            if (backStack.lastOrNull() == Screen.Camera && requireReadingAccess()) {
                                if (isEmbeddedPhotoPickerAvailable()) backStack.add(Screen.Gallery)
                                else launchPhotoPicker()
                            }
                        },
                        onNavigateToPreferences = { backStack.add(Screen.Preferences) }
                    )
                }
                entry<Screen.CameraResult> {
                    if (ReadingAccess.allowedNow()) CameraResultScreen(
                        viewModel = cameraReader,
                        preferences = preferences,
                        onToggleScriptType = {
                            coroutineScope.launch {
                                repository.updateScriptType(if (preferences.scriptType == ScriptType.KANA)
                                    ScriptType.ROMAJI else ScriptType.KANA)
                            }
                        },
                        onCompleteCameraTip = {
                            coroutineScope.launch { repository.completeCameraTip() }
                        },
                        onBack = { handleBack() },
                        onNavigateToPreferences = { backStack.add(Screen.Preferences) }
                    )
                }
                entry<Screen.Gallery> {
                    if (ReadingAccess.allowedNow()) CameraGalleryScreen(
                        onBack = { handleBack() },
                        onUseSystemPicker = {
                            if (backStack.lastOrNull() == Screen.Gallery) {
                                backStack.removeAt(backStack.lastIndex)
                                if (backStack.lastOrNull() == Screen.Camera) launchPhotoPicker()
                            }
                        },
                        onOpen = { uri ->
                            if (backStack.lastOrNull() == Screen.Gallery && requireReadingAccess()) {
                                cameraReader.openPhoto(context, uri)
                                backStack.add(Screen.CameraResult)
                            }
                        }
                    )
                }
                entry<Screen.SavedImage> { image ->
                    if (ReadingAccess.allowedNow())
                        SavedCameraImageScreen(Uri.parse(image.uri), image.name, onBack = { handleBack() })
                }
                entry<Screen.Account> {
                    LaunchedEffect(Unit) {
                        if (backStack.lastOrNull() == Screen.Account) {
                            backStack.removeAt(backStack.lastIndex)
                            if (backStack.lastOrNull() != Screen.Preferences) backStack.add(Screen.Preferences)
                        }
                    }
                }
                entry<Screen.Preferences> {
                    PreferencesScreen(
                        preferences = preferences,
                        onUpdateFuriganaSize = { size ->
                            coroutineScope.launch { repository.updateFuriganaSize(size) }
                        },
                        onUpdateFuriganaColor = { color ->
                            coroutineScope.launch { repository.updateFuriganaColor(color) }
                        },
                        onUpdateScriptType = { scriptType ->
                            coroutineScope.launch { repository.updateScriptType(scriptType) }
                        },
                        onUpdateAnnotationPlateStyle = { style ->
                            coroutineScope.launch { repository.updateAnnotationPlateStyle(style) }
                        },
                        onUpdateFabSize = { size ->
                            coroutineScope.launch { repository.updateFabSize(size) }
                        },
                        onUpdateAutoHideOnKeyboard = { enabled ->
                            coroutineScope.launch { repository.updateAutoHideOnKeyboard(enabled) }
                        },
                        onOpenPrivacyPolicy = {
                            showPrivacy = true
                        },
                        accountContent = { AccountSettings() },
                        onBack = { handleBack() }
                    )
                }
            }
        )
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
        )
    }
}

private enum class PendingAccessAction { START_OVERLAY, OPEN_CAMERA }
