package com.posesense.app.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executors

class CameraController(private val context: Context) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var boundAnalyzer: ImageAnalysis? = null
    private var previewView: PreviewView? = null
    private var lifecycleOwner: LifecycleOwner? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var flashEnabled = false
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    fun bind(
        previewView: PreviewView,
        lifecycleOwner: LifecycleOwner,
        analyzer: SceneAndPoseAnalyzer,
        lensFacing: Int = this.lensFacing
    ) {
        this.previewView = previewView
        this.lifecycleOwner = lifecycleOwner
        this.lensFacing = lensFacing
        analyzer.isFrontCamera = lensFacing == CameraSelector.LENS_FACING_FRONT
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            cameraProvider = provider
            val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetRotation(rotation)
                .build()
            capture.flashMode = if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(rotation)
                .build()
                .also { it.setAnalyzer(cameraExecutor, analyzer) }
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            try {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                imageCapture = capture
                boundAnalyzer = analysis
            } catch (_: Exception) {
                val fallback = CameraSelector.Builder()
                    .requireLensFacing(if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK)
                    .build()
                runCatching { provider.bindToLifecycle(lifecycleOwner, fallback, preview, capture, analysis) }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setFlash(enabled: Boolean) {
        flashEnabled = enabled
        imageCapture?.flashMode = if (enabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    fun unbind() {
        boundAnalyzer?.clearAnalyzer()
        cameraProvider?.unbindAll()
    }

    fun takePhoto(onSaved: (Uri?) -> Unit) {
        val capture = imageCapture ?: run { onSaved(null); return }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "PoseSense_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PoseSense")
            }
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()
        capture.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onSaved(output.savedUri)
            }
            override fun onError(exception: ImageCaptureException) {
                onSaved(null)
            }
        })
    }

    fun release() {
        unbind()
        cameraExecutor.shutdown()
    }
}
