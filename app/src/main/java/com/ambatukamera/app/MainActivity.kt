package com.ambatukamera.app

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.PendingRecording
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Ink = Color(0xFF050608)
private val Glass = Color(0xA820242B)
private val White = Color(0xFFF5F6F8)
private val Muted = Color(0xFF9CA3AF)
private val Accent = Color(0xFFFFD36A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent { AmbatuCameraScreen() }
    }
}

@Composable
private fun AmbatuCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }

    var lens by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashEnabled by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var lensTransition by remember { mutableStateOf(false) }
    var exposure by remember { mutableIntStateOf(0) }
    var exposureMin by remember { mutableIntStateOf(-2) }
    var exposureMax by remember { mutableIntStateOf(2) }
    var mode by remember { mutableStateOf("FOTO") }
    var showControls by remember { mutableStateOf(true) }
    var showGallery by remember { mutableStateOf(false) }
    var photoRatio by remember { mutableStateOf("4:3") }
    var videoQuality by remember { mutableStateOf("HD") }
    var timerSeconds by remember { mutableIntStateOf(0) }
    var gridEnabled by remember { mutableStateOf(false) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    val shutterScale by animateFloatAsState(if (isCapturing || isRecording) .9f else 1f, animationSpec = tween(220, easing = FastOutSlowInEasing), label = "shutter")
    val smoothZoom by animateFloatAsState(zoom, animationSpec = tween(460, easing = FastOutSlowInEasing), label = "smoothZoom")
    val lensFade by animateFloatAsState(if (lensTransition) .58f else 0f, animationSpec = tween(220, easing = FastOutSlowInEasing), label = "lensFade")

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val startVideoRecording: (Boolean) -> Unit = { withAudio ->
        val video = videoCapture
        if (video == null || recording != null) {
            Toast.makeText(context, "Video sedang disiapkan", Toast.LENGTH_SHORT).show()
        } else {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "AMBATUKAMERA_$stamp.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Ambatukamera")
            }
            val output = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(values).build()
            var pending: PendingRecording = video.output.prepareRecording(context, output)
            if (withAudio) pending = pending.withAudioEnabled()
            recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        isRecording = true
                        elapsedSeconds = 0L
                    }
                    is VideoRecordEvent.Status -> {
                        elapsedSeconds = TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos)
                    }
                    is VideoRecordEvent.Finalize -> {
                        isRecording = false
                        recording = null
                        if (event.hasError()) {
                            Toast.makeText(context, "Video gagal disimpan: ${event.error}", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, "Video tersimpan di Movies/Ambatukamera", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        startVideoRecording(granted)
        if (!granted) Toast.makeText(context, "Video direkam tanpa audio", Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(hasPermission, lens, flashEnabled, photoRatio, videoQuality, lifecycleOwner, previewView) {
        if (!hasPermission) {
            onDispose { }
        } else {
            val future = ProcessCameraProvider.getInstance(context)
            var providerForCleanup: ProcessCameraProvider? = null
            var disposed = false
            future.addListener({
                if (!disposed) {
                    try {
                        val provider = future.get()
                        providerForCleanup = provider
                        val selector = CameraSelector.Builder().requireLensFacing(lens).build()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                        val image = ImageCapture.Builder()
                            .setTargetAspectRatio(if (photoRatio == "16:9") AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3)
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setFlashMode(if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                            .build()
                        val recorder = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.from(
                                    when (videoQuality) {
                                        "FHD" -> Quality.FHD
                                        "SD" -> Quality.SD
                                        else -> Quality.HD
                                    },
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                                )
                            ).build()
                        val video = VideoCapture.withOutput(recorder)
                        provider.unbindAll()
                        val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, image, video)
                        imageCapture = image
                        videoCapture = video
                        activeCamera = camera
                        camera.cameraInfo.zoomState.value?.let { state ->
                            zoom = zoom.coerceIn(state.minZoomRatio, state.maxZoomRatio)
                        }
                        val range = camera.cameraInfo.exposureState.exposureCompensationRange
                        exposureMin = range.lower
                        exposureMax = range.upper
                        exposure = 0.coerceIn(range.lower, range.upper)
                        if (flashEnabled && !camera.cameraInfo.hasFlashUnit()) {
                            flashEnabled = false
                            Toast.makeText(context, "Flash tidak tersedia di kamera ini", Toast.LENGTH_SHORT).show()
                        }
                    } catch (error: Exception) {
                        imageCapture = null
                        videoCapture = null
                        activeCamera = null
                        Toast.makeText(context, "Kamera gagal dibuka: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                }
            }, ContextCompat.getMainExecutor(context))
            onDispose {
                disposed = true
                recording?.stop()
                providerForCleanup?.unbindAll()
                imageCapture = null
                videoCapture = null
                activeCamera = null
            }
        }
    }

    LaunchedEffect(activeCamera, smoothZoom) {
        val camera = activeCamera ?: return@LaunchedEffect
        val state = camera.cameraInfo.zoomState.value ?: return@LaunchedEffect
        camera.cameraControl.setZoomRatio(smoothZoom.coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    LaunchedEffect(lens) {
        if (lensTransition) {
            delay(320)
            lensTransition = false
        }
    }

    LaunchedEffect(activeCamera, exposure) {
        val camera = activeCamera ?: return@LaunchedEffect
        camera.cameraControl.setExposureCompensationIndex(exposure)
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize().pointerInput(activeCamera) {
                    detectTapGestures { offset ->
                        val point: MeteringPoint = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(point)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        activeCamera?.cameraControl?.startFocusAndMetering(action)
                    }
                },
                factory = { previewView }
            )
        } else {
            Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AMBATUKAMERA", color = White, fontSize = 24.sp)
                Spacer(Modifier.height(10.dp))
                Text("Izinkan akses kamera untuk mulai memotret.", color = Muted)
                Spacer(Modifier.height(18.dp))
                Button(onClick = { cameraPermission.launch(Manifest.permission.CAMERA) }) { Text("Izinkan kamera") }
            }
        }

        if (lensFade > 0.01f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = lensFade)))
        }

        Box(
            Modifier.fillMaxWidth().height(170.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0xD9000000), Color.Transparent)))
        )
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIcon(if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff, "Flash") {
                if (!isRecording) {
                    if (activeCamera?.cameraInfo?.hasFlashUnit() == true || !flashEnabled) flashEnabled = !flashEnabled
                    else Toast.makeText(context, "Flash tidak tersedia", Toast.LENGTH_SHORT).show()
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AMBATUKAMERA", color = White, fontSize = 14.sp, letterSpacing = 2.sp)
                Text("CAMERA SYSTEM", color = Muted, fontSize = 9.sp, letterSpacing = 2.sp)
            }
            GlassIcon(Icons.Default.Tune, "Controls") { showControls = !showControls }
        }

        AnimatedVisibility(
            visible = showControls && hasPermission,
            enter = fadeIn(tween(260)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it / 3 }
        ) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 184.dp)
                    .heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                    .animateContentSize(tween(300, easing = FastOutSlowInEasing))
                    .shadow(22.dp, RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(listOf(Color(0xD936414D), Color(0xA8171D26), Color(0xC92B3039))),
                        RoundedCornerShape(24.dp)
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = .72f), Color.White.copy(alpha = .12f), Accent.copy(alpha = .24f))),
                        RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf(.5f, 1f, 2f).forEach { ratio ->
                        TextButton(onClick = { zoom = ratio }) {
                            Text("${ratio}x", color = if (kotlin.math.abs(zoom - ratio) < .05f) Accent else White)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("VIDEO", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(8.dp))
                    listOf("SD", "HD", "FHD").forEach { quality ->
                        TextButton(enabled = !isRecording && !isCapturing, onClick = { videoQuality = quality }) {
                            Text(quality, color = if (videoQuality == quality) Accent else White, fontSize = 11.sp)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("RATIO", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(8.dp))
                    listOf("4:3", "16:9").forEach { ratio ->
                        TextButton(enabled = !isRecording, onClick = { photoRatio = ratio }) {
                            Text(ratio, color = if (photoRatio == ratio) Accent else White, fontSize = 11.sp)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TIMER", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(8.dp))
                    listOf(0, 3, 5, 10).forEach { seconds ->
                        TextButton(onClick = { if (!isRecording) timerSeconds = seconds }) {
                            Text(if (seconds == 0) "OFF" else "${seconds}s", color = if (timerSeconds == seconds) Accent else White, fontSize = 11.sp)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("GRID", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { gridEnabled = !gridEnabled }) {
                        Text(if (gridEnabled) "ON" else "OFF", color = if (gridEnabled) Accent else White, fontSize = 11.sp)
                    }
                }
                Text("EXPOSURE  ${if (exposure > 0) "+" else ""}$exposure", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                Slider(
                    value = exposure.toFloat(),
                    onValueChange = { exposure = it.toInt() },
                    valueRange = exposureMin.toFloat()..exposureMax.toFloat(),
                    steps = (exposureMax - exposureMin - 1).coerceAtLeast(0),
                    modifier = Modifier.width(190.dp),
                    colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent)
                )
            }
        }

        AnimatedVisibility(
            visible = gridEnabled && hasPermission && !showGallery,
            enter = fadeIn(tween(320)),
            exit = fadeOut(tween(220))
        ) {
            Canvas(Modifier.fillMaxSize().padding(top = 110.dp, bottom = 210.dp)) {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                for (i in 1..2) {
                    drawLine(Color.White.copy(alpha = .48f), Offset(thirdW * i, 0f), Offset(thirdW * i, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = .48f), Offset(0f, thirdH * i), Offset(size.width, thirdH * i), strokeWidth = 1.dp.toPx())
                }
            }
        }
        if (countdownRemaining > 0 && !showGallery) {
            Text(countdownRemaining.toString(), color = Color.White, fontSize = 76.sp, modifier = Modifier.align(Alignment.Center))
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xED000000))))
                .navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.shadow(16.dp, RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xD936414D), Color(0xA8171D26))), RoundedCornerShape(24.dp))
                    .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .65f), Color.White.copy(alpha = .12f))), RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("FOTO", "VIDEO").forEach { item ->
                    TextButton(onClick = { if (!isRecording) mode = item }) {
                        Text(item, color = if (mode == item) Accent else Muted, fontSize = 12.sp, letterSpacing = 1.5.sp)
                    }
                }
            }
            if (isRecording) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "●  REC  %02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60),
                    color = Color(0xFFFF5B5B), fontSize = 11.sp, letterSpacing = 1.5.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIcon(Icons.Default.PhotoLibrary, "Galeri") {
                    if (!isRecording) showGallery = true
                }

                Box(
                    Modifier.size(84.dp).scale(shutterScale)
                        .background(Color.White.copy(alpha = .16f), CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = .85f), CircleShape).padding(7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            if (mode == "VIDEO") {
                                if (isRecording) recording?.stop()
                                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    startVideoRecording(true)
                                } else {
                                    audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                val capture = imageCapture
                                if (capture == null || isCapturing || isRecording) {
                                    Toast.makeText(context, "Kamera sedang disiapkan", Toast.LENGTH_SHORT).show()
                                } else if (countdownRemaining == 0) {
                                    isCapturing = true
                                    scope.launch {
                                        for (remaining in timerSeconds downTo 1) {
                                            countdownRemaining = remaining
                                            delay(1000)
                                        }
                                        countdownRemaining = 0
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                        val values = ContentValues().apply {
                                            put(MediaStore.MediaColumns.DISPLAY_NAME, "AMBATUKAMERA_$stamp.jpg")
                                            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                                            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ambatukamera")
                                        }
                                        val output = ImageCapture.OutputFileOptions.Builder(
                                            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                                        ).build()
                                        capture.takePicture(output, ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageSavedCallback {
                                                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                                    isCapturing = false
                                                    Toast.makeText(context, "Foto tersimpan di Pictures/Ambatukamera", Toast.LENGTH_SHORT).show()
                                                }
                                                override fun onError(exception: ImageCaptureException) {
                                                    isCapturing = false
                                                    Toast.makeText(context, "Gagal mengambil foto: ${exception.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mode == "VIDEO" && isRecording) Color(0xFFFF5252) else Color.White,
                            contentColor = Ink
                        ),
                        contentPadding = PaddingValues(0.dp)
                    ) { }
                }

                GlassIcon(Icons.Default.FlipCameraAndroid, "Ganti kamera") {
                    if (!isRecording && !lensTransition) {
                        lensTransition = true
                        lens = if (lens == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                        zoom = 1f
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (mode == "VIDEO") "TAP TO RECORD  •  TAP AGAIN TO STOP" else "TAP PREVIEW TO FOCUS  •  CAPTURE THE MOMENT",
                color = Muted, fontSize = 9.sp, letterSpacing = 1.1.sp
            )
        }
        AnimatedVisibility(
            visible = showGallery,
            enter = fadeIn(tween(240)) + slideInVertically(tween(360, easing = FastOutSlowInEasing)) { it / 14 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it / 16 }
        ) {
            AmbatuGalleryScreen(onClose = { showGallery = false })
        }
    }
}

@Composable
private fun GlassIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xA92A303A),
        contentColor = White,
        shadowElevation = 12.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .72f), Color.White.copy(alpha = .12f)))),
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = White)
        }
    }
}
