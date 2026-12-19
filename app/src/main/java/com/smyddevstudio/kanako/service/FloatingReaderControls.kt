package com.smyddevstudio.kanako.service

import android.graphics.Rect
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.data.tokenizer.ReaderPreparationState
import com.smyddevstudio.kanako.model.FabSize
import com.smyddevstudio.kanako.model.KanakoPreferences
import com.smyddevstudio.kanako.ui.components.labelRes
import com.smyddevstudio.kanako.ui.components.AnimatedMascot
import com.smyddevstudio.kanako.ui.components.FloatingMascotMotion
import com.smyddevstudio.kanako.ui.components.MascotPhase
import com.smyddevstudio.kanako.ui.components.rememberAnimationsEnabled
import com.smyddevstudio.kanako.ui.theme.KanakoTheme
import kotlinx.coroutines.delay

@Composable
fun FloatingOverlayContent(
    preferences: KanakoPreferences,
    showFurigana: Boolean,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onToggleScriptType: () -> Unit,
    onOpenApp: () -> Unit,
    onStopService: () -> Unit,
    modifier: Modifier = Modifier,
    onReadOrClear: () -> Unit = {},
    mirrorMascot: Boolean = false,
    onControlSizeChanged: (Int) -> Unit = {},
    onLayoutSizeChanged: (IntSize) -> Unit = {},
    isReading: Boolean = false,
    statusMessage: Int = R.string.reading_ready,
    controlsVisible: Boolean = true,
    interactionEnabled: Boolean = true,
    showServiceActions: Boolean = true,
    statusDescription: String? = null,
    animateWhenReadingsShown: Boolean = false,
    showFirstUseTip: Boolean = false,
    onDismissFirstUseTip: () -> Unit = {},
    onUpdateAutoReadAfterScroll: ((Boolean) -> Unit)? = null,
    preparationState: ReaderPreparationState = ReaderPreparationState.Ready,
    onRetryPreparation: () -> Unit = {}
) {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    var isExpanded by remember { mutableStateOf(false) }
    var confirmAutoRead by remember { mutableStateOf(false) }
    var readAttempt by remember { mutableIntStateOf(0) }
    var statusPopupMessage by remember { mutableStateOf<Int?>(null) }
    var reaction by remember { mutableStateOf<Int?>(null) }
    var reactionVersion by remember { mutableIntStateOf(0) }
    var motion by remember { mutableStateOf(FloatingMascotMotion()) }
    var sawFirstFloatingRead by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    val animationsEnabled = rememberAnimationsEnabled()
    LaunchedEffect(showFirstUseTip, showFurigana) {
        if (!showFirstUseTip) sawFirstFloatingRead = false
        else if (showFurigana) sawFirstFloatingRead = true
    }
    val preparing = preparationState is ReaderPreparationState.DownloadingOcr ||
        preparationState is ReaderPreparationState.PreparingDictionary
    val prepFailed = preparationState is ReaderPreparationState.Failed
    LaunchedEffect(isReading, preparing, controlsVisible, animationsEnabled) {
        motion = motion.update(isReading || preparing, controlsVisible, animationsEnabled)
    }
    LaunchedEffect(showFurigana, animateWhenReadingsShown, controlsVisible, animationsEnabled) {
        if (showFurigana && animateWhenReadingsShown && controlsVisible && animationsEnabled) {
            motion = motion.requestReadingAnimation()
        } else if (animateWhenReadingsShown && !showFurigana) {
            motion = motion.copy(readQueued = false)
        }
    }
    fun openControls() {
        if (!interactionEnabled) return
        if (showFirstUseTip && sawFirstFloatingRead) onDismissFirstUseTip()
        statusPopupMessage = null
        isExpanded = true
    }
    val accessibilityManager = LocalAccessibilityManager.current
    fun dismiss() {
        isExpanded = false
        confirmAutoRead = false
        statusPopupMessage = null
        reaction = null
    }
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) dismiss()
    }
    LaunchedEffect(statusMessage, isReading, readAttempt, showFurigana) {
        if (!controlsVisible || isReading || statusMessage == R.string.reading_working) {
            statusPopupMessage = null
            reaction = null
        } else if (statusMessage == R.string.reading_shown) {
            statusPopupMessage = null
            reaction = if (showFurigana) R.drawable.kanako_success else null
            if (reaction != null) reactionVersion++
        } else if (statusMessage != R.string.reading_ready) {
            statusPopupMessage = statusMessage
            reaction = R.drawable.kanako_error_reaction
            reactionVersion++
        }
    }
    LaunchedEffect(statusPopupMessage, readAttempt, accessibilityManager) {
        if (statusPopupMessage != null) {
            delay(accessibilityManager?.calculateRecommendedTimeoutMillis(
                6_000L, containsText = true, containsControls = true
            ) ?: 6_000L)
            statusPopupMessage = null
        }
    }
    val fabSize = when (preferences.fabSize) {
        FabSize.COMPACT -> 48.dp
        FabSize.MEDIUM -> 56.dp
        FabSize.LARGE -> 68.dp
    }
    val controlDescription = stringResource(R.string.floating_control_description)
    val currentStatusDescription = statusDescription ?: stringResource(statusMessage)
    var bubbleAbove by remember { mutableStateOf(false) }
    var bubbleTip by remember { mutableFloatStateOf(0.5f) }
    val popupPosition = rememberFloatingMenuPosition { above, tip -> bubbleAbove = above; bubbleTip = tip }
    val menuMaxHeight = maxOf(48.dp, LocalConfiguration.current.screenHeightDp.dp - 96.dp)
    val confirmationWidth = minOf(360.dp, maxOf(48.dp, LocalConfiguration.current.screenWidthDp.dp - 32.dp))

    Box(
        modifier = modifier.size(fabSize).onSizeChanged {
            onControlSizeChanged(it.width)
            onLayoutSizeChanged(it)
        }
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
                .systemGestureExclusion()
                .semantics {
                    contentDescription = controlDescription
                    stateDescription = currentStatusDescription
                }
                .combinedClickable(
                    enabled = interactionEnabled,
                    onClick = {
                        if (showFirstUseTip && sawFirstFloatingRead && showFurigana) {
                            onDismissFirstUseTip()
                        }
                        dismiss()
                        readAttempt++
                        onReadOrClear()
                    },
                    onLongClick = { if (isExpanded) dismiss() else openControls() },
                    onDoubleClick = { if (isExpanded) dismiss() else openControls() }
                )
                .pointerInput(interactionEnabled) {
                    var pickupOffset = Offset.Zero
                    detectDragGestures(
                        onDragStart = { position ->
                            if (!interactionEnabled) return@detectDragGestures
                            val bodyAnchor = Offset(size.width * 0.5f, size.height * 0.7f)
                            pickupOffset = position - bodyAnchor
                            isDragging = true
                            dismiss()
                            motion = motion.startDrag()
                        },
                        onDragEnd = { isDragging = false; motion = motion.endDrag(); currentOnDragEnd() },
                        onDragCancel = { isDragging = false; motion = motion.endDrag(); currentOnDragEnd() },
                        onDrag = { change, dragAmount ->
                            if (!interactionEnabled) return@detectDragGestures
                            change.consume()
                            val bodyPosition = change.position - pickupOffset
                            val previousBodyPosition = change.position - dragAmount - pickupOffset
                            val movement = bodyPosition - previousBodyPosition
                            currentOnDrag(movement.x, movement.y)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val phase = motion.phase
            val mascotModifier = Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.7f)
                scaleX = if (mirrorMascot) -1f else 1f
            }
            AnimatedMascot(
                animationRes = mascotAnimation(phase) ?: reaction.takeIf {
                    controlsVisible && phase == MascotPhase.RESTING
                },
                size = fabSize,
                modifier = mascotModifier,
                staticRes = if (phase == MascotPhase.DRAGGING) R.drawable.kanako_drag_hold
                    else R.drawable.kanako_floating,
                playbackKey = when (phase) {
                    MascotPhase.RESTING -> reactionVersion
                    MascotPhase.LOADING_LOOP -> phase to motion.loopPass
                    else -> phase
                },
                animationsEnabled = animationsEnabled,
                loop = phase == MascotPhase.LOADING_LOOP && motion.reading,
                holdLastFrame = phase != MascotPhase.RESTING,
                showStaticWhileLoading = phase != MascotPhase.CREEPING,
                onFinished = {
                    if (motion.phase == phase && phase in listOf(MascotPhase.CREEPING, MascotPhase.LOADING_END)) {
                        reaction = null
                    }
                    motion = motion.finished(phase)
                }
            )
            val dotColor = when {
                isReading || statusMessage !in listOf(R.string.reading_ready, R.string.reading_shown) ->
                    MaterialTheme.colorScheme.error
                showFurigana -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.outline
            }
            val dotAlpha = if (isReading) {
                val pulse = rememberInfiniteTransition(label = "Reading status")
                val alpha by pulse.animateFloat(
                    initialValue = 0.35f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                    label = "Reading status opacity"
                )
                alpha
            } else 1f
            Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(12.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.dp)
                .graphicsLayer { alpha = dotAlpha }
                .background(dotColor, CircleShape))
        }
        val firstUseTipMessage = when {
            !showFirstUseTip || !controlsVisible || isExpanded || statusPopupMessage != null ||
                isDragging || isReading || preparing || prepFailed -> null
            sawFirstFloatingRead && showFurigana -> R.string.floating_tip_reading
            !sawFirstFloatingRead && statusMessage == R.string.reading_ready -> R.string.floating_tip_tap
            else -> null
        }
        val showPrepPopup = controlsVisible && interactionEnabled && !isExpanded && !isDragging && (preparing || prepFailed)
        val showPopup = controlsVisible && interactionEnabled &&
            (isExpanded || showPrepPopup || statusPopupMessage != null || firstUseTipMessage != null)
        val showingTipOnly = !showPrepPopup && firstUseTipMessage != null && !isExpanded && statusPopupMessage == null
        if (showPopup) {
            Popup(
                popupPositionProvider = popupPosition,
                onDismissRequest = ::dismiss,
                properties = PopupProperties(
                    focusable = isExpanded,
                    dismissOnBackPress = !showingTipOnly,
                    dismissOnClickOutside = !showingTipOnly,
                    excludeFromSystemGesture = false
                )
            ) {
                Surface(
                    modifier = Modifier.width(if (confirmAutoRead) confirmationWidth else 220.dp).heightIn(max = menuMaxHeight),
                    shape = MascotSpeechBubbleShape(bubbleAbove, bubbleTip),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isExpanded && confirmAutoRead) {
                            Text(stringResource(R.string.auto_read_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.auto_read_summary), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.auto_read_point_device_body), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.auto_read_point_control_body), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = {
                                confirmAutoRead = false
                                dismiss()
                                onUpdateAutoReadAfterScroll?.invoke(true)
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.auto_read_enable))
                            }
                            TextButton(onClick = { confirmAutoRead = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.snapshot_disclosure_cancel))
                            }
                        } else if (isExpanded) {
                            Text(stringResource(R.string.controls_title), fontSize = 12.sp,
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(currentStatusDescription, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FloatingMenuAction(
                                stringResource(R.string.controls_script, stringResource(preferences.scriptType.labelRes)),
                                { onToggleScriptType() }
                            )
                            if (onUpdateAutoReadAfterScroll != null) {
                                FloatingMenuAction(
                                    stringResource(R.string.controls_mode, stringResource(
                                        if (preferences.autoReadAfterScroll) R.string.mode_auto_reader else R.string.mode_tap_to_read)),
                                    onClick = {
                                        if (preferences.autoReadAfterScroll || preferences.hasAcceptedAutoReadDisclosure) {
                                            dismiss()
                                            onUpdateAutoReadAfterScroll(!preferences.autoReadAfterScroll)
                                        } else confirmAutoRead = true
                                    }
                                )
                            }
                            if (showServiceActions) {
                                FloatingMenuAction(stringResource(R.string.controls_open), { dismiss(); onOpenApp() })
                                FloatingMenuAction(stringResource(R.string.controls_stop), { dismiss(); onStopService() },
                                    emphasized = true)
                            }
                        } else if (showPrepPopup) {
                            if (preparing) {
                                val prepText = if (preparationState is ReaderPreparationState.DownloadingOcr) {
                                    val pct = preparationState.percent
                                    if (pct != null) stringResource(R.string.reader_downloading_ocr_percent, pct)
                                    else stringResource(R.string.reader_downloading_ocr)
                                } else {
                                    stringResource(R.string.reader_preparing_dictionary)
                                }
                                Text(
                                    text = prepText,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                val pct = (preparationState as? ReaderPreparationState.DownloadingOcr)?.percent
                                if (pct != null) {
                                    LinearProgressIndicator(
                                        progress = { pct / 100f },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            } else if (preparationState is ReaderPreparationState.Failed) {
                                Text(
                                    text = stringResource(preparationState.messageRes),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(
                                    onClick = onRetryPreparation,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.camera_retry), fontWeight = FontWeight.Bold)
                                }
                            }
                        } else if (firstUseTipMessage != null) {
                            Text(
                                text = stringResource(firstUseTipMessage),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodySmall
                            )
                            TextButton(
                                onClick = onDismissFirstUseTip,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.tip_got_it), fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text(stringResource(statusPopupMessage ?: statusMessage),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { openControls() },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.controls_title))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun mascotAnimation(phase: MascotPhase): Int? = when (phase) {
    MascotPhase.CREEPING -> R.drawable.kanako_floater_creep
    MascotPhase.LOADING_START -> R.drawable.kanako_loading_1_start
    MascotPhase.LOADING_LOOP -> R.drawable.kanako_loading_2_reading_loop
    MascotPhase.LOADING_END -> R.drawable.kanako_loading_3_end
    else -> null
}

@Composable
internal fun LoadingMascot(
    size: Dp,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = rememberAnimationsEnabled()
) {
    var motion by remember { mutableStateOf(FloatingMascotMotion(MascotPhase.RESTING)) }
    LaunchedEffect(animationsEnabled) {
        motion = motion.update(reading = true, visible = true, motionEnabled = animationsEnabled)
    }
    val phase = motion.phase
    AnimatedMascot(
        animationRes = mascotAnimation(phase),
        playbackKey = if (phase == MascotPhase.LOADING_LOOP) phase to motion.loopPass else phase,
        size = size,
        modifier = modifier,
        loop = phase == MascotPhase.LOADING_LOOP && motion.reading,
        animationsEnabled = animationsEnabled,
        holdLastFrame = true,
        onFinished = { motion = motion.finished(phase) }
    )
}

@Composable
private fun FloatingMenuAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false
) {
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        onClick = onClick,
        enabled = enabled
    ) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, fontSize = 12.sp,
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun rememberFloatingMenuPosition(onPosition: (Boolean, Float) -> Unit = { _, _ -> }): PopupPositionProvider {
    val latestPosition by rememberUpdatedState(onPosition)
    val host = LocalView.current
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    return remember(host, gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize
            ): IntOffset {
                val screen = IntArray(2)
                val window = IntArray(2)
                host.getLocationOnScreen(screen)
                host.getLocationInWindow(window)
                val origin = IntOffset(screen[0] - window[0], screen[1] - window[1])
                val visible = Rect()
                host.getWindowVisibleDisplayFrame(visible)
                val area = if (visible.isEmpty) ReadingBounds(0, 0, windowSize.width, windowSize.height)
                    else ReadingBounds(visible.left + gap, visible.top + gap,
                        maxOf(visible.left + gap, visible.right - gap),
                        maxOf(visible.top + gap, visible.bottom - gap))
                val anchor = ReadingBounds(anchorBounds.left + origin.x, anchorBounds.top + origin.y,
                    anchorBounds.right + origin.x, anchorBounds.bottom + origin.y)
                val position = floatingMenuPosition(area, anchor,
                    popupContentSize.width, popupContentSize.height, gap)
                latestPosition(position.y + popupContentSize.height / 2 < (anchor.top + anchor.bottom) / 2,
                    ((anchor.left + anchor.right) / 2f - position.x) / popupContentSize.width.coerceAtLeast(1))
                return IntOffset(position.x - origin.x, position.y - origin.y)
            }
        }
    }
}

@Preview
@Composable
fun FloatingOverlayContentPreview() {
    KanakoTheme {
        Box(Modifier.background(Color.Gray).padding(20.dp)) {
            FloatingOverlayContent(
                preferences = KanakoPreferences(), showFurigana = true,
                onDrag = { _, _ -> }, onDragEnd = {}, onToggleScriptType = {},
                onOpenApp = {}, onStopService = {}
            )
        }
    }
}

@Preview
@Composable
private fun FloatingReaderWorkingPreview() {
    KanakoTheme {
        FloatingOverlayContent(
            preferences = KanakoPreferences(), showFurigana = false,
            onDrag = { _, _ -> }, onDragEnd = {}, onToggleScriptType = {},
            onOpenApp = {}, onStopService = {},
            isReading = true, statusMessage = R.string.reading_working
        )
    }
}
