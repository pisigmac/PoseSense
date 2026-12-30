package com.posesense.app

import android.app.Application
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.posesense.app.domain.PoseAlignmentEvaluator
import com.posesense.app.domain.PoseRecommender
import com.posesense.app.model.PoseCameraUiState
import com.posesense.app.model.PoseCatalog
import com.posesense.app.model.SceneFrameState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class PoseCameraViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PoseCameraUiState())
    val uiState: StateFlow<PoseCameraUiState> = _uiState.asStateFlow()
    private val json = Json { ignoreUnknownKeys = true }
    private var pendingSignature = ""
    private var pendingCount = 0

    init {
        viewModelScope.launch(Dispatchers.Default) {
            val catalog = runCatching {
                val raw = getApplication<Application>().assets.open("poses.json").bufferedReader().use { it.readText() }
                json.decodeFromString(PoseCatalog.serializer(), raw).poses
            }.getOrDefault(emptyList())
            _uiState.update { state ->
                val initial = PoseRecommender.rank(catalog, 1, emptyList())
                state.copy(poses = catalog, recommendations = initial, selectedPoseId = initial.firstOrNull()?.id)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) { _uiState.update { it.copy(hasCameraPermission = granted) } }
    fun onSceneFrame(scene: SceneFrameState) {
        val state = _uiState.value
        val candidates = PoseRecommender.rank(state.poses, scene.subjectCount.coerceAtLeast(1), scene.sceneLabels)
        val signature = candidates.joinToString("|") { it.id }
        val currentSignature = state.recommendations.joinToString("|") { it.id }
        val stableCandidates: List<com.posesense.app.model.PoseTemplate>? = when {
            signature == currentSignature -> null
            signature == pendingSignature -> {
                pendingCount++
                if (pendingCount >= 2) candidates else null
            }
            else -> { pendingSignature = signature; pendingCount = 1; null }
        }
        val selected = state.poses.firstOrNull { it.id == state.selectedPoseId }
        val alignment = if (selected != null) PoseAlignmentEvaluator.evaluate(selected, scene.landmarks) else null
        _uiState.update {
            it.copy(
                scene = scene,
                recommendations = stableCandidates ?: it.recommendations,
                alignmentScore = alignment?.score,
                microCue = alignment?.cue ?: "Choose a pose below to begin"
            )
        }
    }

    fun selectPose(id: String) { _uiState.update { it.copy(selectedPoseId = id) } }
    fun clearOverlay() { _uiState.update { it.copy(selectedPoseId = null, alignmentScore = null) } }
    fun toggleGrid() { _uiState.update { it.copy(gridEnabled = !it.gridEnabled) } }
    fun toggleOverlayMirror() { _uiState.update { it.copy(overlayMirrored = !it.overlayMirrored) } }
    fun toggleFlash() { _uiState.update { it.copy(flashEnabled = !it.flashEnabled) } }
    fun setOverlayOpacity(value: Float) { _uiState.update { it.copy(overlayOpacity = value.coerceIn(0.2f, 0.9f)) } }
    fun switchCamera() {
        _uiState.update {
            it.copy(lensFacing = if (it.lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK)
        }
    }
    fun setCaptureInProgress(value: Boolean) { _uiState.update { it.copy(captureInProgress = value) } }
    fun onPhotoSaved(uri: Uri?) { _uiState.update { it.copy(captureInProgress = false, latestPhotoUri = uri ?: it.latestPhotoUri) } }
}
