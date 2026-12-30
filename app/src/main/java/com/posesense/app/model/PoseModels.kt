package com.posesense.app.model

import android.net.Uri
import kotlinx.serialization.Serializable

@Serializable
data class PoseCatalog(val poses: List<PoseTemplate>)

@Serializable
data class Point2D(val x: Float, val y: Float)

@Serializable
data class PoseTemplate(
    val id: String,
    val name: String,
    val category: String,
    val subjectCount: Int,
    val sceneTags: List<String>,
    val framing: String,
    val tipText: String,
    val svgPathData: String,
    val targetKeypoints: Map<String, Point2D>
)

data class SceneFrameState(
    val subjectCount: Int = 0,
    val sceneLabels: List<String> = emptyList(),
    val landmarks: Map<String, Point2D> = emptyMap(),
    val personPoseDetected: Boolean = false
)

data class PoseCameraUiState(
    val hasCameraPermission: Boolean = false,
    val lensFacing: Int = 0, // CameraSelector.LENS_FACING_BACK
    val flashEnabled: Boolean = false,
    val gridEnabled: Boolean = true,
    val overlayMirrored: Boolean = false,
    val overlayOpacity: Float = 0.5f,
    val poses: List<PoseTemplate> = emptyList(),
    val recommendations: List<PoseTemplate> = emptyList(),
    val selectedPoseId: String? = null,
    val scene: SceneFrameState = SceneFrameState(),
    val alignmentScore: Float? = null,
    val microCue: String = "Step into frame to begin alignment",
    val latestPhotoUri: Uri? = null,
    val captureInProgress: Boolean = false
) {
    val selectedPose: PoseTemplate? get() = poses.firstOrNull { it.id == selectedPoseId }
}
