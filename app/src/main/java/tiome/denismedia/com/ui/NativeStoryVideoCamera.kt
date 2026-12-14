package tiome.denismedia.com.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Range
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File

/** Direct sensor frames/audio; the shared composer normalizes incompatible codecs. */
@Composable
fun NativeStoryVideoCamera(
    modifier: Modifier = Modifier,
    startRequest: Int,
    stopRequest: Int,
    capturePhotoRequest: Int = 0,
    frontFacing: Boolean = false,
    mirrored: Boolean = false,
    zoom: Float = 1f,
    onReady: () -> Unit,
    onRecordingChanged: (Boolean) -> Unit,
    onDurationChanged: (Int) -> Unit,
    onRecorded: (Uri) -> Unit,
    onPhotoCaptured: (Uri) -> Unit = {},
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var video by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var photo by remember { mutableStateOf<ImageCapture?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var consumedStart by remember { mutableIntStateOf(0) }
    var consumedPhoto by remember { mutableIntStateOf(0) }
    var alive by remember { mutableStateOf(true) }
    val readyCallback by rememberUpdatedState(onReady)
    val recordingCallback by rememberUpdatedState(onRecordingChanged)
    val secondsCallback by rememberUpdatedState(onDurationChanged)
    val resultCallback by rememberUpdatedState(onRecorded)
    val photoCallback by rememberUpdatedState(onPhotoCaptured)
    val errorCallback by rememberUpdatedState(onError)

    LaunchedEffect(camera, zoom) {
        camera?.let { it.cameraControl.setZoomRatio(zoom.coerceIn(1f, it.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f)) }
    }
    LaunchedEffect(startRequest, video) {
        val capture = video ?: return@LaunchedEffect
        if (startRequest <= consumedStart || recording != null) return@LaunchedEffect
        consumedStart = startRequest
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            errorCallback("Kamera/Mikrofon cihaz erişimi reddedildi veya hata oluştu.")
            return@LaunchedEffect
        }
        val output = File(context.cacheDir, "tiome-camera-${System.currentTimeMillis()}.mp4")
        val options = FileOutputOptions.Builder(output).setDurationLimitMillis(15_000L).build()
        runCatching {
            capture.output.prepareRecording(context, options).withAudioEnabled().start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Status -> secondsCallback((event.recordingStats.recordedDurationNanos / 1_000_000_000L).toInt().coerceAtMost(15))
                    is VideoRecordEvent.Finalize -> {
                        recording = null
                        recordingCallback(false)
                        val successful = !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
                        if (!alive || !successful || output.length() == 0L) {
                            output.delete()
                            if (alive) errorCallback("Video kaydı tamamlanamadı.")
                        } else resultCallback(Uri.fromFile(output))
                    }
                }
            }.also { recording = it; recordingCallback(true); secondsCallback(0) }
        }.onFailure { output.delete(); recording = null; recordingCallback(false); errorCallback("Video kaydı tamamlanamadı.") }
    }
    LaunchedEffect(stopRequest) { if (stopRequest > 0) recording?.stop() }
    LaunchedEffect(capturePhotoRequest, photo) {
        val capture = photo ?: return@LaunchedEffect
        if (capturePhotoRequest <= consumedPhoto || recording != null) return@LaunchedEffect
        consumedPhoto = capturePhotoRequest
        val output = File(context.cacheDir, "tiome-camera-${System.currentTimeMillis()}.jpg")
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = mirrored }
        val options = ImageCapture.OutputFileOptions.Builder(output).setMetadata(metadata).build()
        capture.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                if (alive) photoCallback(result.savedUri ?: Uri.fromFile(output)) else output.delete()
            }
            override fun onError(exception: ImageCaptureException) { output.delete(); if (alive) errorCallback("Fotoğraf çekilemedi.") }
        })
    }
    DisposableEffect(lifecycle, frontFacing, mirrored) {
        alive = true
        var provider: ProcessCameraProvider? = null
        var bound = emptyArray<UseCase>()
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed) runCatching {
                val current = future.get()
                provider = current
                val selector = if (frontFacing) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                check(current.hasCamera(selector))
                val previewUseCase = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
                val recorder = Recorder.Builder().setTargetVideoEncodingBitRate(2_400_000).setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD))).build()
                val videoUseCase = VideoCapture.Builder(recorder).setTargetFrameRate(Range(30, 30)).setMirrorMode(if (mirrored) MirrorMode.MIRROR_MODE_ON else MirrorMode.MIRROR_MODE_OFF).build()
                val photoUseCase = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                bound = arrayOf(previewUseCase, videoUseCase, photoUseCase)
                camera = current.bindToLifecycle(lifecycle, selector, *bound)
                video = videoUseCase; photo = photoUseCase
                readyCallback()
            }.onFailure { errorCallback("Kamera/Mikrofon cihaz erişimi reddedildi veya hata oluştu.") }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true; alive = false
            recording?.stop(); recording = null
            video = null; photo = null; camera = null
            provider?.unbind(*bound)
        }
    }
    // CameraX already mirrors the front camera preview. Match the requested output.
    AndroidView(factory = { preview }, modifier = modifier.graphicsLayer { scaleX = if (frontFacing != mirrored) -1f else 1f })
}
