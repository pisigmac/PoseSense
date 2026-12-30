package com.posesense.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.posesense.app.PoseCameraViewModel
import com.posesense.app.camera.CameraController
import com.posesense.app.camera.SceneAndPoseAnalyzer
import com.posesense.app.domain.PoseRecommender
import com.posesense.app.ui.components.PoseCarousel
import com.posesense.app.ui.components.PoseSilhouetteOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PoseCameraScreen(viewModel: PoseCameraViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val cameraController = remember { CameraController(context) }
    val analyzer = remember { SceneAndPoseAnalyzer(viewModel::onSceneFrame) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var shutterFlash by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onPermissionResult(it)
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionResult(granted)
        if (!granted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(state.hasCameraPermission, state.lensFacing, previewView) {
        val pv = previewView
        if (state.hasCameraPermission && pv != null) {
            cameraController.bind(pv, lifecycleOwner, analyzer, state.lensFacing)
        }
    }
    LaunchedEffect(state.flashEnabled) { cameraController.setFlash(state.flashEnabled) }
    LaunchedEffect(state.alignmentScore?.let { it > 0.82f } == true) {
        if (state.alignmentScore != null && state.alignmentScore!! > 0.82f) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    LaunchedEffect(state.captureInProgress) {
        if (state.captureInProgress) { shutterFlash = true; delay(90); shutterFlash = false }
    }
    DisposableEffect(Unit) {
        onDispose { analyzer.close(); cameraController.release() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!state.hasCameraPermission) {
            PermissionFallback(
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewView = this
                } }
            )
            PoseSilhouetteOverlay(
                template = state.selectedPose,
                alignmentScore = state.alignmentScore,
                opacity = state.overlayOpacity,
                mirrored = state.overlayMirrored
            )
            if (state.gridEnabled) ThirdsGrid()
            if (shutterFlash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.7f)))

            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                TopControls(
                    contextText = PoseRecommender.contextLabel(state.scene),
                    grid = state.gridEnabled,
                    mirrored = state.overlayMirrored,
                    flash = state.flashEnabled,
                    onGrid = viewModel::toggleGrid,
                    onMirror = viewModel::toggleOverlayMirror,
                    onFlash = viewModel::toggleFlash,
                    onFlip = viewModel::switchCamera
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = Color(0xAA000000),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.microCue, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            state.alignmentScore?.let {
                                Text("Alignment ${(it * 100).toInt()}%", color = if (it > 0.82f) Color(0xFF00E676) else Color(0xFFFFC107), fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Column(
                    modifier = Modifier.fillMaxWidth().background(Color(0xB3000000)).padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PoseCarousel(state.recommendations, state.selectedPoseId, viewModel::selectPose)
                    if (state.selectedPose != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Overlay", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                            Slider(
                                value = state.overlayOpacity,
                                onValueChange = viewModel::setOverlayOpacity,
                                valueRange = 0.2f..0.9f,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                colors = SliderDefaults.colors(activeTrackColor = Color(0xFF00E676), thumbColor = Color(0xFF00E676))
                            )
                            Text("${(state.overlayOpacity * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LatestPhotoPill(state.latestPhotoUri)
                        ShutterButton(enabled = !state.captureInProgress) {
                            viewModel.setCaptureInProgress(true)
                            cameraController.takePhoto(viewModel::onPhotoSaved)
                        }
                        TextButton(onClick = viewModel::clearOverlay, modifier = Modifier.height(48.dp)) {
                            Text("Clear\nOverlay", color = Color.White, fontSize = 11.sp, lineHeight = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopControls(
    contextText: String,
    grid: Boolean,
    mirrored: Boolean,
    flash: Boolean,
    onGrid: () -> Unit,
    onMirror: () -> Unit,
    onFlash: () -> Unit,
    onFlip: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(color = Color(0x88000000), shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f)) {
            Text(contextText, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
        }
        RoundIcon(if (grid) Icons.Default.GridOn else Icons.Default.GridOff, grid, onGrid)
        RoundIcon(if (mirrored) Icons.Default.Flip else Icons.Default.FlipToBack, mirrored, onMirror)
        RoundIcon(if (flash) Icons.Default.FlashOn else Icons.Default.FlashOff, flash, onFlash)
        RoundIcon(Icons.Default.Cameraswitch, false, onFlip)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp).background(if (active) Color(0xAA00C853) else Color(0x88000000), CircleShape)) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ThirdsGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val c = Color.White.copy(alpha = 0.25f)
        for (i in 1..2) {
            drawLine(c, androidx.compose.ui.geometry.Offset(size.width * i / 3f, 0f), androidx.compose.ui.geometry.Offset(size.width * i / 3f, size.height), strokeWidth = 1.dp.toPx())
            drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height * i / 3f), androidx.compose.ui.geometry.Offset(size.width, size.height * i / 3f), strokeWidth = 1.dp.toPx())
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(76.dp).border(4.dp, Color.White, CircleShape).padding(6.dp)
            .clip(CircleShape).background(if (enabled) Color.White else Color.Gray).clickable(enabled = enabled, onClick = onClick)
    )
}

@Composable
private fun LatestPhotoPill(uri: Uri?) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            uri?.let { u -> runCatching { context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }.getOrNull() } }
        }
    }
    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x66FFFFFF)).clickable(enabled = uri != null) {
        uri?.let { context.startActivity(Intent(Intent.ACTION_VIEW, it).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }) }
    }, contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap = bitmap!!, contentDescription = "Latest photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
    }
}

@Composable
private fun PermissionFallback(onRequest: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(18.dp))
        Text("Camera access needed", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("PoseSense analyzes poses entirely on your device.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("Allow Camera") }
        TextButton(onClick = onSettings) { Text("Open Settings", color = Color(0xFF00E676)) }
    }
}
