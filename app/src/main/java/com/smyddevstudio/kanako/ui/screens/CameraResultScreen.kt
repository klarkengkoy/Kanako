package com.smyddevstudio.kanako.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smyddevstudio.kanako.camera.CameraReaderViewModel
import com.smyddevstudio.kanako.camera.CameraReadingStatus
import com.smyddevstudio.kanako.data.tokenizer.ReaderPreparationManager
import com.smyddevstudio.kanako.data.tokenizer.ReaderPreparationState
import com.smyddevstudio.kanako.model.KanakoPreferences
import com.smyddevstudio.kanako.service.KanakoOverlaySession
import com.smyddevstudio.kanako.service.ReadingBounds
import com.smyddevstudio.kanako.ui.components.CameraPhotoSurface

@Composable
internal fun CameraResultScreen(
    viewModel: CameraReaderViewModel,
    onBack: () -> Unit,
    onNavigateToPreferences: () -> Unit,
    modifier: Modifier = Modifier,
    preferences: KanakoPreferences = KanakoPreferences(),
    onToggleScriptType: () -> Unit = {},
    onCompleteCameraTip: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preparationState by ReaderPreparationManager.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state.status) {
        if (state.status == CameraReadingStatus.MODEL_NEEDED) {
            ReaderPreparationManager.ensureReady(context, retry = true)
        }
    }
    LaunchedEffect(preparationState, state.status) {
        if (preparationState == ReaderPreparationState.Ready && state.status == CameraReadingStatus.MODEL_NEEDED) {
            viewModel.retryPhotoRecognition()
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> KanakoOverlaySession.setPhotoReaderVisible(true)
                Lifecycle.Event.ON_PAUSE -> KanakoOverlaySession.setPhotoReaderVisible(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        KanakoOverlaySession.setPhotoReaderVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose {
            lifecycle.removeObserver(observer)
            KanakoOverlaySession.setPhotoReaderVisible(false)
        }
    }
    var showReadings by rememberSaveable(state.photo) { mutableStateOf(true) }
    var controlsHeight by remember { mutableIntStateOf(0) }
    var tipDismissed by rememberSaveable { mutableStateOf(false) }
    var sawSuccessfulRead by rememberSaveable(state.photo) { mutableStateOf(false) }
    var visibleClip by remember(state.photo) { mutableStateOf<ReadingBounds?>(null) }
    var currentZoom by remember(state.photo) { mutableFloatStateOf(1f) }
    var lastRecognizedClip by remember(state.photo) { mutableStateOf<ReadingBounds?>(null) }
    LaunchedEffect(state.status, preferences.hasCompletedCameraTip) {
        if (state.status == CameraReadingStatus.PHOTO && !preferences.hasCompletedCameraTip) {
            sawSuccessfulRead = true
        }
    }
    fun finishCameraTip() {
        tipDismissed = true
        if (!preferences.hasCompletedCameraTip) onCompleteCameraTip()
    }
    val returnToCamera = {
        if (sawSuccessfulRead && !preferences.hasCompletedCameraTip) onCompleteCameraTip()
        viewModel.returnToLive()
        onBack()
    }
    BackHandler(onBack = returnToCamera)
    CameraResultContent(
        state = state,
        onBack = returnToCamera,
        onPreferences = onNavigateToPreferences,
        modifier = modifier,
        preferences = preferences,
        onToggleScriptType = onToggleScriptType,
        showReadings = showReadings,
        onShowReadingsChange = {
            showReadings = it
            if (sawSuccessfulRead) finishCameraTip()
        },
        onControlsHeight = { controlsHeight = it },
        showFirstUseTip = !preferences.hasCompletedCameraTip && !tipDismissed,
        onDismissTip = ::finishCameraTip,
        preparationState = preparationState,
        onRetryPreparation = {
            val crop = visibleClip?.takeIf { currentZoom > 1.05f }
            lastRecognizedClip = crop
            ReaderPreparationManager.ensureReady(context, retry = true)
            viewModel.retryPhotoRecognition(crop)
        },
        onMascotTap = {
            when (state.status) {
                CameraReadingStatus.PROCESSING -> Unit
                CameraReadingStatus.NO_TEXT,
                CameraReadingStatus.READ_ERROR,
                CameraReadingStatus.MODEL_NEEDED -> {
                    val crop = visibleClip?.takeIf { currentZoom > 1.05f }
                    if (state.status == CameraReadingStatus.MODEL_NEEDED) {
                        ReaderPreparationManager.ensureReady(context, retry = true)
                    }
                    showReadings = true
                    lastRecognizedClip = crop
                    viewModel.retryPhotoRecognition(crop)
                }
                CameraReadingStatus.PHOTO -> {
                    val zoomedCrop = visibleClip?.takeIf { currentZoom > 1.05f }
                    if (zoomedCrop != null && zoomedCrop != lastRecognizedClip) {
                        showReadings = true
                        lastRecognizedClip = zoomedCrop
                        viewModel.retryPhotoRecognition(zoomedCrop)
                    } else {
                        showReadings = !showReadings
                        if (sawSuccessfulRead) finishCameraTip()
                    }
                }
                else -> {
                    showReadings = !showReadings
                    if (sawSuccessfulRead) finishCameraTip()
                }
            }
        },
        photograph = { surfaceModifier ->
            state.photo?.let { photo ->
                CameraPhotoSurface(
                    photo = photo,
                    lines = state.lines,
                    preferences = preferences,
                    modifier = surfaceModifier,
                    showReadings = showReadings,
                    topOverlayHeight = controlsHeight,
                    onWordSelected = { key ->
                        if (key != null && sawSuccessfulRead) finishCameraTip()
                    },
                    onViewportChanged = { clip, zoom ->
                        visibleClip = clip
                        currentZoom = zoom
                    }
                )
            }
        }
    )
}
