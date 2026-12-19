package com.smyddevstudio.kanako.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Size
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.PreviewView
import androidx.compose.ui.geometry.Offset
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.smyddevstudio.kanako.data.account.ReadingAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import java.util.concurrent.atomic.AtomicBoolean

internal class LiveCameraSession(
    private val context: Context,
    private val onCameraError: () -> Unit
) : AutoCloseable {
    private val executor = Dispatchers.Default.limitedParallelism(1).asExecutor()
    private val main = ContextCompat.getMainExecutor(context)
    private val closed = AtomicBoolean()
    private val resourceLock = Any()

    private val imageCapture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                )
                .build()
        )
        .build()
    private var binding: CameraPreviewBinding? = null

    fun bind(owner: LifecycleOwner, view: PreviewView): Boolean {
        if (!ReadingAccess.allowedNow() || closed.get() || binding != null ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) return false
        val created = CameraPreviewBinding(
            context = context,
            capture = imageCapture,
            onError = onCameraError
        )
        binding = created
        return created.bind(owner, view)
    }

    fun zoomBy(factor: Float) {
        binding?.zoomBy(factor)
    }

    fun focusAt(point: Offset?) {
        binding?.focusAt(point?.x, point?.y)
    }

    fun capture(onResult: (Result<CameraPhoto>) -> Unit) {
        if (!ReadingAccess.allowedNow() || closed.get() ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            onResult(Result.failure(SecurityException("Camera access unavailable")))
            return
        }
        try {
            imageCapture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    if (closed.get() || !ReadingAccess.allowedNow()) {
                        image.close()
                        return
                    }
                    val result = runCatching { CameraPhoto.fromCapture(image) }
                    main.execute {
                        if (closed.get() || !ReadingAccess.allowedNow())
                            result.getOrNull()?.close() else onResult(result)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    main.execute { if (!closed.get()) onResult(Result.failure(exception)) }
                }
            })
        } catch (error: RuntimeException) {
            onResult(Result.failure(error))
        }
    }

    override fun close() {
        synchronized(resourceLock) {
            if (!closed.compareAndSet(false, true)) return
        }
        binding?.close()
        binding = null
    }
}
