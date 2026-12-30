package com.posesense.app.domain

import com.posesense.app.model.PoseTemplate

object PoseRecommender {
    fun rank(
        catalog: List<PoseTemplate>,
        subjectCount: Int,
        sceneTags: List<String>
    ): List<PoseTemplate> {
        val normalizedLabels = sceneTags.map { it.lowercase() }.toSet()
        val effectiveCount = subjectCount.coerceAtLeast(1)
        return catalog
            .map { pose -> pose to score(pose, effectiveCount, normalizedLabels) }
            .sortedWith(compareByDescending<Pair<PoseTemplate, Float>> { it.second }.thenBy { it.first.name })
            .take(6)
            .map { it.first }
    }

    private fun score(pose: PoseTemplate, subjectCount: Int, labels: Set<String>): Float {
        val countMatch = pose.subjectCount == subjectCount
        val tagHits = pose.sceneTags.count { tag ->
            labels.any { label -> label.contains(tag.lowercase()) || tag.lowercase().contains(label) }
        }
        val countScore = if (countMatch) 5f else -3.5f * kotlin.math.abs(pose.subjectCount - subjectCount)
        return countScore + tagHits * 1.6f + if (labels.isEmpty() && pose.category in setOf("solo", "standing", "portrait")) 0.35f else 0f
    }

    fun contextLabel(scene: com.posesense.app.model.SceneFrameState): String {
        val people = when {
            scene.subjectCount <= 1 -> "1 Person"
            scene.subjectCount == 2 -> "2 People"
            else -> "${scene.subjectCount} People"
        }
        val indoor = scene.sceneLabels.any { it in setOf("indoor", "furniture", "room", "wall") }
        val setting = if (scene.sceneLabels.isNotEmpty() && !indoor) "Outdoor" else if (indoor) "Indoor" else null
        val prop = scene.sceneLabels.firstOrNull { it in setOf("car", "chair", "coffee", "bench", "stairs", "tree", "railing") }
            ?.replaceFirstChar { it.uppercase() }
        return listOfNotNull(people, setting, prop).joinToString(" • ")
    }
}
