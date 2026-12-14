package tiome.denismedia.com.ui

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Native front-camera pose signal. It does not write a verification marker by itself. */
@Composable
@androidx.annotation.OptIn(markerClass = [ExperimentalGetImage::class])
fun NativeFaceCamera(
    modifier: Modifier = Modifier,
    onYawChanged: (Float?) -> Int?,
    onError: (String) -> Unit,
    onSampleCaptured: (Int, ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val latestDispatch = remember { AtomicLong(0L) }
    val yawCallback = rememberUpdatedState(onYawChanged)
    val errorCallback = rememberUpdatedState(onError)
    val sampleCallback = rememberUpdatedState(onSampleCaptured)

    DisposableEffect(lifecycleOwner, context) {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.2f)
                .build(),
        )
        val analyzerExecutor = Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            runCatching {
                val activeProvider = future.get()
                provider = activeProvider
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                    val image = imageProxy.image
                    if (image == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val input = InputImage.fromMediaImage(image, imageProxy.imageInfo.rotationDegrees)
                    detector.process(input)
                        .addOnSuccessListener { faces ->
                            if (disposed) return@addOnSuccessListener
                            val now = System.currentTimeMillis()
                            if (now - latestDispatch.get() < 120L) return@addOnSuccessListener
                            latestDispatch.set(now)
                            if (faces.size > 1) {
                                errorCallback.value("Kadrajda yalnızca sen olmalısın.")
                                yawCallback.value(null)
                                return@addOnSuccessListener
                            }
                            val face = faces.singleOrNull()
                            if (face == null) {
                                errorCallback.value("")
                                yawCallback.value(null)
                                return@addOnSuccessListener
                            }
                            val rotation = imageProxy.imageInfo.rotationDegrees
                            val uprightWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                            val uprightHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
                            val bounds = face.boundingBox
                            val widthRatio = bounds.width().toFloat() / uprightWidth.coerceAtLeast(1)
                            val heightRatio = bounds.height().toFloat() / uprightHeight.coerceAtLeast(1)
                            val centerX = bounds.exactCenterX() / uprightWidth.coerceAtLeast(1)
                            val centerY = bounds.exactCenterY() / uprightHeight.coerceAtLeast(1)
                            val centered = kotlin.math.abs(centerX - 0.5f) <= 0.24f && kotlin.math.abs(centerY - 0.48f) <= 0.28f
                            if (widthRatio < 0.24f || heightRatio < 0.24f) {
                                errorCallback.value("Telefona biraz yaklaş.")
                                yawCallback.value(null)
                            } else if (!centered) {
                                errorCallback.value("Yüzünü kadrajın ortasına al.")
                                yawCallback.value(null)
                            } else {
                                errorCallback.value("")
                                yawCallback.value(face.headEulerAngleY)?.let { phase ->
                                    runCatching {
                                        val bitmap = imageProxy.toBitmap()
                                        try { nativeFaceJpeg(bitmap, rotation) } finally { bitmap.recycle() }
                                    }.onSuccess { sampleCallback.value(phase, it) }
                                        .onFailure { errorCallback.value("Fotoğraf okunamadı. Lütfen tekrar dene.") }
                                }
                            }
                        }
                        .addOnFailureListener { if (!disposed) { errorCallback.value("Kamera izni gerekli"); yawCallback.value(null) } }
                        .addOnCompleteListener { imageProxy.close() }
                }
                activeProvider.unbindAll()
                activeProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            }.onFailure { if (!disposed) errorCallback.value("Kamera izni gerekli") }
        }, mainExecutor)
        onDispose {
            disposed = true
            provider?.unbindAll()
            detector.close()
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
