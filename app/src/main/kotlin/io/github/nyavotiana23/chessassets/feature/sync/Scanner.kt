package io.github.nyavotiana23.chessassets.feature.sync

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.nyavotiana23.chessassets.R
import java.util.concurrent.Executors

private val ANALYSIS_SIZE = Size(1280, 720)

/** Camera preview that reports the text of every QR code it sees. */
@Composable
fun QrScanner(onText: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnText by rememberUpdatedState(onText)
    val preview = remember { PreviewView(context) }

    DisposableEffect(owner) {
        val analysisThread = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        var disposed = false
        future.addListener(
            {
                if (disposed) return@addListener
                val view = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(ANALYSIS_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisThread) { frame ->
                    val text = frame.use(::read)
                    if (text != null) main.execute { if (!disposed) currentOnText(text) }
                }
                // A phone without a back camera shows an empty preview.
                runCatching {
                    future.get().unbindAll()
                    future.get().bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis)
                }
            },
            main,
        )
        onDispose {
            disposed = true
            if (future.isDone) future.get().unbindAll()
            analysisThread.shutdown()
        }
    }

    val description = stringResource(R.string.sync_scanner_description)
    AndroidView({ preview }, modifier.semantics { contentDescription = description })
}

private fun read(frame: ImageProxy): String? {
    val plane = frame.planes.first()
    // The last row of the buffer may be shorter than the stride.
    val luma = ByteArray(plane.rowStride * frame.height)
    plane.buffer.get(luma, 0, minOf(luma.size, plane.buffer.remaining()))
    return decodeQr(luma, plane.rowStride, frame.width, frame.height)
}
