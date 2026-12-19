package com.smyddevstudio.kanako.camera

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import com.smyddevstudio.kanako.data.account.ReadingAccess
import com.smyddevstudio.kanako.service.ReadingBounds
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class CameraReaderUiState(
    val status: CameraReadingStatus = CameraReadingStatus.STARTING,
    val lines: List<CameraReadingLine> = emptyList(),
    val photo: CameraPhoto? = null,
    val ready: Boolean = false
)

internal class CameraReaderViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(CameraReaderUiState())
    val state = mutableState.asStateFlow()
    private val mutableCaptureThumbnail = MutableStateFlow<Bitmap?>(null)
    val captureThumbnail = mutableCaptureThumbnail.asStateFlow()
    private var thumbnail: Job? = null
    private val gate = CameraRequestGate()
    private val liveReadings = CameraLiveReadings()
    private var expiry: Job? = null
    private var recognition: Job? = null
    private var photoLoad: Job? = null
    private var photoTicket = 0L
    private var photoRequest = 0L
    private var liveRequest = 0L
    private val recognizerLock = Any()
    private var sharedRecognizer: TextRecognizer? = null
    private var recognizerClosed = false
    private var recognizerInFlight = 0

    private fun acquirePhotoRecognizer(): TextRecognizer? = synchronized(recognizerLock) {
        if (recognizerClosed) return null
        val client = sharedRecognizer ?: TextRecognition.getClient(
            JapaneseTextRecognizerOptions.Builder().build()
        ).also { sharedRecognizer = it }
        recognizerInFlight++
        client
    }

    private fun releasePhotoRecognizer() {
        val toClose = synchronized(recognizerLock) {
            recognizerInFlight = (recognizerInFlight - 1).coerceAtLeast(0)
            if (recognizerClosed && recognizerInFlight == 0) {
                sharedRecognizer.also { sharedRecognizer = null }
            } else null
        }
        toClose?.close()
    }

    fun liveTicket() = if (ReadingAccess.allowedNow()) gate.liveTicket() else null

    fun resumeLive() {
        if (!ReadingAccess.allowedNow()) { returnToLive(); return }
        if (mutableState.value.photo != null) return
        gate.resumeLive()
        liveReadings.reset()
        mutableState.value = mutableState.value.copy(status = CameraReadingStatus.STARTING, ready = false, lines = emptyList())
    }

    fun pauseLive() {
        gate.pauseLive()
        liveReadings.reset()
        expiry?.cancel()
        if (mutableState.value.photo == null) {
            mutableState.value = mutableState.value.copy(lines = emptyList(), ready = false, status = CameraReadingStatus.STARTING)
        }
    }

    fun invalidateGeometry() {
        gate.invalidateLive()
        liveReadings.reset()
        expiry?.cancel()
        if (mutableState.value.photo == null) mutableState.value = mutableState.value.copy(lines = emptyList())
    }

    fun previewReady(ready: Boolean) {
        if (gate.liveTicket() != null) {
            mutableState.value = mutableState.value.copy(
                ready = ready,
                status = if (ready) CameraReadingStatus.LIVE else CameraReadingStatus.STARTING
            )
        }
    }

    fun cameraError() {
        gate.pauseLive()
        liveReadings.reset()
        expiry?.cancel()
        mutableState.value = mutableState.value.copy(ready = false, lines = emptyList(), status = CameraReadingStatus.CAMERA_ERROR)
    }

    fun receiveLive(ticket: Long, started: Long, result: Result<List<CameraReadingLine>>) {
        if (!ReadingAccess.allowedNow()) { returnToLive(); return }
        if (!gate.acceptsLive(ticket)) return
        val now = SystemClock.elapsedRealtime()
        val lines = liveReadings.update(started, now, result.getOrDefault(emptyList())) ?: return
        mutableState.value = mutableState.value.copy(
            lines = lines,
            status = result.exceptionOrNull()?.let(::recognitionFailure)
                ?: if (lines.hasReadings) CameraReadingStatus.LIVE else CameraReadingStatus.NO_TEXT
        )
        val request = ++liveRequest
        expiry?.cancel()
        expiry = viewModelScope.launch {
            while (request == liveRequest && gate.acceptsLive(ticket)) {
                val deadline = liveReadings.nextExpiryAt ?: break
                delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1))
                if (request == liveRequest && gate.acceptsLive(ticket)) {
                    mutableState.value = mutableState.value.copy(lines = liveReadings.expire(SystemClock.elapsedRealtime()))
                }
            }
        }
    }

    fun capture(session: LiveCameraSession, onCaptured: () -> Unit) {
        if (!ReadingAccess.allowedNow() || !mutableState.value.ready) return
        val ticket = gate.beginCapture() ?: return
        liveReadings.reset()
        expiry?.cancel()
        mutableState.value = mutableState.value.copy(status = CameraReadingStatus.CAPTURING, ready = false, lines = emptyList())
        session.capture captured@{ result ->
            if (!ReadingAccess.allowedNow() || !gate.acceptCapture(ticket)) {
                result.getOrNull()?.close()
                return@captured
            }
            val photo = result.getOrElse {
                gate.returnToLive()
                gate.resumeLive()
                mutableState.value = CameraReaderUiState(status = CameraReadingStatus.READ_ERROR, ready = true)
                return@captured
            }
            mutableState.value.photo?.close()
            thumbnail?.cancel()
            val lease = photo.acquire()
            thumbnail = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                if (lease != null) try {
                    mutableCaptureThumbnail.value = withContext(Dispatchers.Default) {
                        cameraCaptureThumbnail(lease.bitmap)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableCaptureThumbnail.value = null
                } finally {
                    lease.close()
                }
            }
            photoTicket = ticket
            mutableState.value = CameraReaderUiState(status = CameraReadingStatus.PROCESSING, photo = photo)
            onCaptured()
            recognizePhoto()
        }
    }

    fun openPhoto(context: Context, uri: Uri) {
        if (!ReadingAccess.allowedNow()) { returnToLive(); return }
        photoLoad?.cancel()
        recognition?.cancel()
        expiry?.cancel()
        liveReadings.reset()
        val ticket = gate.openPhoto()
        photoTicket = ticket
        photoRequest++
        val previous = mutableState.value.photo
        mutableState.value = CameraReaderUiState(status = CameraReadingStatus.PROCESSING)
        previous?.close()
        val app = context.applicationContext
        photoLoad = viewModelScope.launch {
            try {
                val photo = readDevicePhoto(app, uri)
                if (ReadingAccess.allowedNow() && gate.acceptsPhoto(ticket)) {
                    mutableState.value = CameraReaderUiState(status = CameraReadingStatus.PROCESSING, photo = photo)
                    recognizePhoto()
                } else photo.close()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (ReadingAccess.allowedNow() && gate.acceptsPhoto(ticket)) {
                    mutableState.value = CameraReaderUiState(status = CameraReadingStatus.READ_ERROR)
                }
            }
        }
    }

    private fun clampedPhotoCrop(photo: CameraPhoto, crop: ReadingBounds?): ReadingBounds? {
        if (crop == null) return null
        val left = crop.left.coerceIn(0, photo.width)
        val top = crop.top.coerceIn(0, photo.height)
        val right = crop.right.coerceIn(left, photo.width)
        val bottom = crop.bottom.coerceIn(top, photo.height)
        if (right - left < 32 || bottom - top < 32) return null
        if (left == 0 && top == 0 && right == photo.width && bottom == photo.height) return null
        return ReadingBounds(left, top, right, bottom)
    }

    private fun recognizePhoto(crop: ReadingBounds? = null) {
        if (!ReadingAccess.allowedNow()) { returnToLive(); return }
        val photo = mutableState.value.photo ?: return
        val normalizedCrop = clampedPhotoCrop(photo, crop)
        val ticket = photoTicket
        val request = ++photoRequest
        recognition?.cancel()
        mutableState.value = mutableState.value.copy(status = CameraReadingStatus.PROCESSING, lines = emptyList())
        recognition = viewModelScope.launch {
            val recognizer = acquirePhotoRecognizer()
            if (recognizer == null) {
                if (ReadingAccess.allowedNow() && gate.acceptsPhoto(ticket) && request == photoRequest) {
                    mutableState.value = mutableState.value.copy(status = CameraReadingStatus.READ_ERROR, lines = emptyList())
                }
                return@launch
            }
            try {
                val lines = withContext(Dispatchers.Default) {
                    cameraReadingLines(
                        recognizeCameraPhoto(photo, recognizer, normalizedCrop),
                        offsetX = (normalizedCrop?.left ?: 0).toFloat(),
                        offsetY = (normalizedCrop?.top ?: 0).toFloat()
                    )
                }
                if (ReadingAccess.allowedNow() && gate.acceptsPhoto(ticket) && request == photoRequest) {
                    mutableState.value = mutableState.value.copy(
                        lines = lines,
                        status = if (lines.hasReadings) CameraReadingStatus.PHOTO else CameraReadingStatus.NO_TEXT
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (ReadingAccess.allowedNow() && gate.acceptsPhoto(ticket) && request == photoRequest) {
                    mutableState.value = mutableState.value.copy(status = recognitionFailure(error), lines = emptyList())
                }
            } finally {
                releasePhotoRecognizer()
            }
        }
    }

    fun returnToLive() {
        gate.returnToLive()
        liveReadings.reset()
        expiry?.cancel()
        photoLoad?.cancel()
        recognition?.cancel()
        photoRequest++
        val photo = mutableState.value.photo
        mutableState.value = CameraReaderUiState()
        photo?.close()
    }

    fun retryPhotoRecognition(crop: ReadingBounds? = null) {
        if (mutableState.value.photo != null && mutableState.value.status != CameraReadingStatus.PROCESSING) {
            recognizePhoto(crop)
        }
    }

    fun clearCaptureThumbnail() {
        thumbnail?.cancel()
        thumbnail = null
        mutableCaptureThumbnail.value = null
    }

    override fun onCleared() {
        clearCaptureThumbnail()
        returnToLive()
        val toClose = synchronized(recognizerLock) {
            recognizerClosed = true
            if (recognizerInFlight == 0) {
                sharedRecognizer.also { sharedRecognizer = null }
            } else null
        }
        toClose?.close()
    }
}

private fun recognitionFailure(error: Throwable): CameraReadingStatus =
    if (error is MlKitException && error.errorCode == MlKitException.UNAVAILABLE) CameraReadingStatus.MODEL_NEEDED
    else CameraReadingStatus.READ_ERROR

internal suspend fun recognizeCameraPhoto(
    photo: CameraPhoto,
    sharedRecognizer: TextRecognizer? = null,
    crop: ReadingBounds? = null
): Text = suspendCancellableCoroutine { continuation ->
    if (!ReadingAccess.allowedNow()) {
        continuation.resumeWithException(SecurityException("Reading access unavailable"))
        return@suspendCancellableCoroutine
    }
    val lease = photo.acquire()
    if (lease == null) {
        continuation.resumeWithException(IllegalStateException("Camera photo was released"))
    } else {
        val ownsRecognizer = sharedRecognizer == null
        val recognizer = sharedRecognizer ?: TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        var croppedBitmap: Bitmap? = null
        try {
            val targetBitmap = if (crop != null) {
                Bitmap.createBitmap(
                    lease.bitmap,
                    crop.left,
                    crop.top,
                    crop.right - crop.left,
                    crop.bottom - crop.top
                ).also { croppedBitmap = it }
            } else lease.bitmap
            recognizer.process(InputImage.fromBitmap(targetBitmap, 0))
                .addOnCompleteListener(Dispatchers.Default.asExecutor()) { task ->
                    try {
                        if (continuation.isActive) {
                            if (!ReadingAccess.allowedNow())
                                continuation.resumeWithException(SecurityException("Reading access unavailable"))
                            else if (task.isSuccessful) continuation.resume(task.result)
                            else continuation.resumeWithException(task.exception ?: IllegalStateException("Recognition failed"))
                        }
                    } finally {
                        if (ownsRecognizer) recognizer.close()
                        val toRecycle = croppedBitmap
                        if (toRecycle != null && toRecycle !== lease.bitmap) {
                            toRecycle.recycle()
                        }
                        lease.close()
                    }
                }
        } catch (error: Exception) {
            if (ownsRecognizer) recognizer.close()
            val toRecycle = croppedBitmap
            if (toRecycle != null && toRecycle !== lease.bitmap) {
                toRecycle.recycle()
            }
            lease.close()
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }
}
