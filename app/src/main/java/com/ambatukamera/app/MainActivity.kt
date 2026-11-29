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
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }

    var lens by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashEnabled by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var isCapturing by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    val shutterScale by animateFloatAsState(if (isCapturing) .9f else 1f, label = "shutter")
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(hasPermission, lens, flashEnabled, lifecycleOwner, previewView) {
        if (!hasPermission) {
            onDispose { }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            var cameraProvider: ProcessCameraProvider? = null
            var disposed = false
            providerFuture.addListener({
                if (!disposed) {
                    try {
                        val provider = providerFuture.get()
                        cameraProvider = provider
                        val selector = CameraSelector.Builder().requireLensFacing(lens).build()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setFlashMode(if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                            .build()
                        provider.unbindAll()
                        val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                        imageCapture = capture
                        activeCamera = camera
                        val state = camera.cameraInfo.zoomState.value
                        if (state != null) zoom = zoom.coerceIn(state.minZoomRatio, state.maxZoomRatio)
                        if (flashEnabled && !camera.cameraInfo.hasFlashUnit()) {
                            flashEnabled = false
                            Toast.makeText(context, "Flash tidak tersedia di kamera ini", Toast.LENGTH_SHORT).show()
                        }
                    } catch (error: Exception) {
                        imageCapture = null
                        activeCamera = null
                        Toast.makeText(context, "Kamera gagal dibuka: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                }
            }, ContextCompat.getMainExecutor(context))
            onDispose {
                disposed = true
                cameraProvider?.unbindAll()
                imageCapture = null
                activeCamera = null
            }
        }
    }

    LaunchedEffect(activeCamera, zoom) {
        val camera = activeCamera ?: return@LaunchedEffect
        val state = camera.cameraInfo.zoomState.value ?: return@LaunchedEffect
        camera.cameraControl.setZoomRatio(zoom.coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        if (hasPermission) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { previewView })
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("AMBATUKAMERA", color = White, fontSize = 24.sp)
                Spacer(Modifier.height(10.dp))
                Text("Izinkan akses kamera untuk mulai memotret.", color = Muted)
                Spacer(Modifier.height(18.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Izinkan kamera")
                }
            }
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
            GlassIcon(
                icon = when {
                    !flashEnabled -> Icons.Default.FlashOff
                    else -> Icons.Default.FlashOn
                },
                description = "Flash"
            ) {
                if (activeCamera?.cameraInfo?.hasFlashUnit() == true || !flashEnabled) {
                    flashEnabled = !flashEnabled
                } else {
                    Toast.makeText(context, "Flash tidak tersedia", Toast.LENGTH_SHORT).show()
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AMBATUKAMERA", color = White, fontSize = 14.sp, letterSpacing = 2.sp)
                Text("CAMERA SYSTEM", color = Muted, fontSize = 9.sp, letterSpacing = 2.sp)
            }
            GlassIcon(Icons.Default.Tune, "Controls") { showControls = !showControls }
        }

        if (showControls && hasPermission) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.background(Glass, RoundedCornerShape(30.dp))
                        .border(1.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(30.dp))
                        .padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(.5f, 1f, 2f).forEach { ratio ->
                        TextButton(onClick = { zoom = ratio }) {
                            Text(
                                "${ratio}x",
                                color = if (kotlin.math.abs(zoom - ratio) < .05f) Accent else White
                            )
                        }
                    }
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xED000000))))
                .navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("FOTO", color = Accent, fontSize = 12.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIcon(Icons.Default.PhotoLibrary, "Galeri") {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        type = "image/*"
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    runCatching { context.startActivity(intent) }
                        .onFailure { Toast.makeText(context, "Aplikasi galeri tidak ditemukan", Toast.LENGTH_SHORT).show() }
                }

                Box(
                    Modifier.size(84.dp).scale(shutterScale)
                        .background(Color.White.copy(alpha = .16f), CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = .85f), CircleShape)
                        .padding(7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            val capture = imageCapture
                            if (capture == null || isCapturing) {
                                Toast.makeText(context, "Kamera sedang disiapkan", Toast.LENGTH_SHORT).show()
                            } else {
                                isCapturing = true
                                val name = "AMBATUKAMERA_" +
                                    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
                                val values = ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ambatukamera")
                                }
                                val output = ImageCapture.OutputFileOptions.Builder(
                                    context.contentResolver,
                                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                    values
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
                        },
                        modifier = Modifier.fillMaxSize(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
                        contentPadding = PaddingValues(0.dp)
                    ) { }
                }

                GlassIcon(Icons.Default.FlipCameraAndroid, "Ganti kamera") {
                    lens = if (lens == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                    zoom = 1f
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("HOLD STILL  •  CAPTURE THE MOMENT", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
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
        color = Glass,
        contentColor = White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .2f)),
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = White)
        }
    }
}
