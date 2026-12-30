package com.posesense.app.domain

import com.posesense.app.model.Point2D
import com.posesense.app.model.PoseTemplate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

data class AlignmentResult(val score: Float, val cue: String)

object PoseAlignmentEvaluator {
    private val triples = listOf(
        Triple("left_shoulder", "left_elbow", "left_wrist") to "Straighten or bend your left arm",
        Triple("right_shoulder", "right_elbow", "right_wrist") to "Adjust your right arm angle",
        Triple("left_hip", "left_knee", "left_ankle") to "Soften or straighten your left knee",
        Triple("right_hip", "right_knee", "right_ankle") to "Adjust your right leg position"
    )

    fun evaluate(template: PoseTemplate, live: Map<String, Point2D>): AlignmentResult {
        if (live.isEmpty()) return AlignmentResult(0f, "Step back slightly so your full pose is visible")
        val target = template.targetKeypoints
        val angleErrors = mutableListOf<Float>()
        var worstWeight = 0f
        var worstCue: String? = null

        for ((triple, fallbackCue) in triples) {
            val a = live[triple.first]; val b = live[triple.second]; val c = live[triple.third]
            val ta = target[triple.first]; val tb = target[triple.second]; val tc = target[triple.third]
            if (a != null && b != null && c != null && ta != null && tb != null && tc != null) {
                val error = abs(angle(a, b, c) - angle(ta, tb, tc)).coerceAtMost(180f)
                angleErrors += error
                val weight = if (triple.second.contains("elbow")) 1.25f else 1f
                if (error * weight > worstWeight && error > 18f) {
                    worstWeight = error * weight
                    worstCue = fallbackCue
                }
            }
        }

        val ls = live["left_shoulder"]; val rs = live["right_shoulder"]
        val tls = target["left_shoulder"]; val trs = target["right_shoulder"]
        var tiltError = 0f
        if (ls != null && rs != null && tls != null && trs != null) {
            val liveTilt = atan2(rs.y - ls.y, rs.x - ls.x) * 180f / PI.toFloat()
            val targetTilt = atan2(trs.y - tls.y, trs.x - tls.x) * 180f / PI.toFloat()
            tiltError = abs(normalizeDegrees(liveTilt - targetTilt)).coerceAtMost(90f)
            angleErrors += tiltError * 1.4f
        }

        if (angleErrors.isEmpty()) return AlignmentResult(0.25f, "Turn toward the camera so shoulders and hips are visible")
        val meanError = angleErrors.average().toFloat()
        val score = (1f - meanError / 85f).coerceIn(0f, 1f)
        val cue = when {
            score > 0.82f -> "Locked in — hold that pose and shoot"
            worstCue != null -> worstCue!!
            tiltError > 10f -> "Level your shoulders slightly"
            abs((ls?.x ?: 0.5f) - 0.5f) > 0.2f -> "Center yourself in the frame"
            else -> "Hold steady — small adjustment needed"
        }
        return AlignmentResult(score, cue)
    }

    private fun angle(a: Point2D, b: Point2D, c: Point2D): Float {
        val abx = a.x - b.x; val aby = a.y - b.y
        val cbx = c.x - b.x; val cby = c.y - b.y
        val denom = (sqrt(abx * abx + aby * aby) * sqrt(cbx * cbx + cby * cby)).coerceAtLeast(1e-6f)
        val cos = ((abx * cbx + aby * cby) / denom).coerceIn(-1f, 1f)
        return (acos(cos) * 180f / PI).toFloat()
    }

    private fun normalizeDegrees(value: Float): Float {
        var v = value
        while (v > 180f) v -= 360f
        while (v < -180f) v += 360f
        return v
    }
}
