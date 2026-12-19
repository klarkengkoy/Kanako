package com.smyddevstudio.kanako.data.tokenizer

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallClient
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.smyddevstudio.kanako.KanakoApplication
import com.smyddevstudio.kanako.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed interface ReaderPreparationState {
    data object Idle : ReaderPreparationState
    data class DownloadingOcr(val percent: Int?) : ReaderPreparationState
    data object PreparingDictionary : ReaderPreparationState
    data object Ready : ReaderPreparationState
    data class Failed(val messageRes: Int) : ReaderPreparationState
}

internal object ReaderPreparationManager {
    private val mutableState = MutableStateFlow<ReaderPreparationState>(ReaderPreparationState.Idle)
    val state = mutableState.asStateFlow()

    private val lock = Any()
    private var job: Job? = null

    fun ensureReady(context: Context, retry: Boolean = false) {
        val app = context.applicationContext
        synchronized(lock) {
            if (mutableState.value == ReaderPreparationState.Ready) return
            if (!retry && (job?.isActive == true || mutableState.value is ReaderPreparationState.Failed)) return
            job?.cancel()
            val scope = (app as? KanakoApplication)?.appScope
                ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
            job = scope.launch(Dispatchers.IO) {
                prepare(app)
            }
        }
    }

    private suspend fun prepare(app: Context) {
        try {
            val ocrReady = ensureOcrModule(app)
            if (!ocrReady) {
                mutableState.value = ReaderPreparationState.Failed(R.string.reader_download_failed)
                return
            }
            if (!ActiveJapaneseReadingEngine.isReady) {
                mutableState.value = ReaderPreparationState.PreparingDictionary
                ActiveJapaneseReadingEngine.warmUp(app)
            }
            mutableState.value = ReaderPreparationState.Ready
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = ReaderPreparationState.Failed(R.string.reading_ocr_failed)
        }
    }

    private suspend fun ensureOcrModule(app: Context): Boolean {
        val moduleInstallClient = ModuleInstall.getClient(app)
        val recognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        return try {
            val available = try {
                moduleInstallClient.areModulesAvailable(recognizer).await().areModulesAvailable()
            } catch (_: ApiException) {
                // Optional module check isn't supported in some environments; let OCR attempt directly.
                return true
            }
            if (available) return true
            mutableState.value = ReaderPreparationState.DownloadingOcr(null)
            installOcrModule(moduleInstallClient, recognizer)
        } finally {
            recognizer.close()
        }
    }

    private suspend fun installOcrModule(
        client: ModuleInstallClient,
        recognizer: TextRecognizer
    ): Boolean = suspendCancellableCoroutine { continuation ->
        val completed = AtomicBoolean(false)
        lateinit var listener: InstallStatusListener

        fun finish(success: Boolean) {
            if (completed.compareAndSet(false, true)) {
                client.unregisterListener(listener)
                if (continuation.isActive) continuation.resume(success)
            }
        }

        listener = InstallStatusListener { update ->
            val progress = update.progressInfo
            if (progress != null && progress.totalBytesToDownload > 0L) {
                val pct = ((progress.bytesDownloaded * 100L) / progress.totalBytesToDownload)
                    .toInt()
                    .coerceIn(0, 100)
                mutableState.value = ReaderPreparationState.DownloadingOcr(pct)
            }
            when (update.installState) {
                ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> finish(true)
                ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                ModuleInstallStatusUpdate.InstallState.STATE_CANCELED -> finish(false)
                else -> Unit
            }
        }

        continuation.invokeOnCancellation {
            if (completed.compareAndSet(false, true)) {
                client.unregisterListener(listener)
            }
        }

        val request = ModuleInstallRequest.newBuilder()
            .addApi(recognizer)
            .setListener(listener)
            .build()

        client.installModules(request)
            .addOnSuccessListener { response ->
                // Play Services does not invoke the listener when modules are already installed.
                if (response.areModulesAlreadyInstalled()) finish(true)
            }
            .addOnFailureListener {
                finish(false)
            }
    }
}
