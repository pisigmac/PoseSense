package com.posesense.app.camera

import android.os.Handler
import android.os.Looper
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.posesense.app.model.Point2D
import com.posesense.app.model.SceneFrameState
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class SceneAndPoseAnalyzer(
    private val onSceneUpdated: (SceneFrameState) -> Unit
) : ImageAnalysis.Analyzer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private var lastLabelTimeMs = 0L
    @Volatile private var cachedLabels: List<String> = emptyList()
    @Volatile var isFrontCamera: Boolean = false

    private val poseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )
    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )
    private val imageLabeler: ImageLabeler = com.google.mlkit.vision.label.ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build()
    )

    private val landmarkKeys = mapOf(
        PoseLandmark.LEFT_SHOULDER to "left_shoulder",
        PoseLandmark.RIGHT_SHOULDER to "right_shoulder",
        PoseLandmark.LEFT_ELBOW to "left_elbow",
        PoseLandmark.RIGHT_ELBOW to "right_elbow",
        PoseLandmark.LEFT_WRIST to "left_wrist",
        PoseLandmark.RIGHT_WRIST to "right_wrist",
        PoseLandmark.LEFT_HIP to "left_hip",
        PoseLandmark.RIGHT_HIP to "right_hip",
        PoseLandmark.LEFT_KNEE to "left_knee",
        PoseLandmark.RIGHT_KNEE to "right_knee",
        PoseLandmark.LEFT_ANKLE to "left_ankle",
        PoseLandmark.RIGHT_ANKLE to "right_ankle"
    )

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (!running.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            running.set(false)
            imageProxy.close()
            return
        }
        try {
            val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            val now = System.currentTimeMillis()
            val shouldLabel = now - lastLabelTimeMs >= 1500L
            if (shouldLabel) lastLabelTimeMs = now
            val remaining = AtomicInteger(if (shouldLabel) 3 else 2)
            var poseLandmarks = emptyMap<String, Point2D>()
            var objectPeople = 0

            fun publish() {
                val count = when {
                    objectPeople > 0 -> maxOf(objectPeople, if (poseLandmarks.isNotEmpty()) 1 else 0)
                    poseLandmarks.isNotEmpty() -> 1
                    else -> 0
                }
                val frame = SceneFrameState(
                    subjectCount = count,
                    sceneLabels = cachedLabels,
                    landmarks = poseLandmarks,
                    personPoseDetected = poseLandmarks.isNotEmpty()
                )
                mainHandler.post { onSceneUpdated(frame) }
            }

            fun completeOne() {
                if (remaining.decrementAndGet() == 0) {
                    publish()
                    running.set(false)
                    imageProxy.close()
                }
            }

            poseDetector.process(input)
                .addOnSuccessListener { pose ->
                    poseLandmarks = landmarkKeys.mapNotNull { (type, key) ->
                        pose.getPoseLandmark(type)?.let { lm ->
                            val p = mapPoint(lm.position.x / imageProxy.width, lm.position.y / imageProxy.height, imageProxy.imageInfo.rotationDegrees)
                            key to p
                        }
                    }.toMap()
                }
                .addOnCompleteListener { completeOne() }

            objectDetector.process(input)
                .addOnSuccessListener { objects ->
                    objectPeople = objects.count { obj ->
                        obj.labels.any { it.text.contains("person", true) || it.text.contains("human", true) } ||
                            (obj.trackingId != null && obj.boundingBox.height() > imageProxy.height * 0.42f && obj.boundingBox.width() > imageProxy.width * 0.12f)
                    }
                }
                .addOnCompleteListener { completeOne() }

            if (shouldLabel) {
                imageLabeler.process(input)
                    .addOnSuccessListener { labels ->
                        cachedLabels = labels.filter { it.confidence > 0.65f }.map { normalizeTag(it.text) }.distinct().take(8)
                    }
                    .addOnCompleteListener { completeOne() }
            }
        } catch (_: Throwable) {
            running.set(false)
            imageProxy.close()
        }
    }

    private fun mapPoint(nx: Float, ny: Float, rotation: Int): Point2D {
        val p = when (rotation) {
            90 -> Point2D(1f - ny, nx)
            180 -> Point2D(1f - nx, 1f - ny)
            270 -> Point2D(ny, 1f - nx)
            else -> Point2D(nx, ny)
        }
        return if (isFrontCamera) Point2D(1f - p.x, p.y) else p
    }

    private fun normalizeTag(raw: String): String = raw.lowercase()
        .replace("coffee cup", "coffee")
        .replace("cup", "coffee")
        .replace("automobile", "car")
        .replace("motor vehicle", "car")
        .replace("furniture", "chair")
        .replace("interior design", "indoor")
        .replace("house", "building")
        .take(24)

    fun close() {
        poseDetector.close()
        objectDetector.close()
        imageLabeler.close()
    }
}
