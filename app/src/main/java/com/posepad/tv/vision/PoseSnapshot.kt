package com.posepad.tv.vision

/**
 * Normalized (0..1) 2D landmark point in upright image space.
 */
data class NormPoint(
    val x: Float,
    val y: Float,
    val confidence: Float
)

/**
 * Lightweight, allocation-minimal pose frame extracted from ML Kit Pose Detection.
 */
data class PoseSnapshot(
    val timestampMs: Long,
    val isMirrored: Boolean,
    val imageWidth: Int,
    val imageHeight: Int,
    val nose: NormPoint?,
    val leftShoulder: NormPoint?,
    val rightShoulder: NormPoint?,
    val leftElbow: NormPoint?,
    val rightElbow: NormPoint?,
    val leftWrist: NormPoint?,
    val rightWrist: NormPoint?,
    val leftHip: NormPoint?,
    val rightHip: NormPoint?,
    val leftKnee: NormPoint?,
    val rightKnee: NormPoint?,
    val leftAnkle: NormPoint?,
    val rightAnkle: NormPoint?
) {
    /**
     * Returns all skeleton bone pairs for drawing the live camera overlay.
     */
    fun skeletonSegments(): List<Pair<NormPoint, NormPoint>> {
        val out = ArrayList<Pair<NormPoint, NormPoint>>(12)
        fun addIfGood(a: NormPoint?, b: NormPoint?) {
            if (a != null && b != null && a.confidence >= 0.35f && b.confidence >= 0.35f) {
                out.add(a to b)
            }
        }
        addIfGood(leftShoulder, rightShoulder)
        addIfGood(leftShoulder, leftElbow)
        addIfGood(leftElbow, leftWrist)
        addIfGood(rightShoulder, rightElbow)
        addIfGood(rightElbow, rightWrist)
        addIfGood(leftShoulder, leftHip)
        addIfGood(rightShoulder, rightHip)
        addIfGood(leftHip, rightHip)
        addIfGood(leftHip, leftKnee)
        addIfGood(leftKnee, leftAnkle)
        addIfGood(rightHip, rightKnee)
        addIfGood(rightKnee, rightAnkle)
        return out
    }
}

/**
 * Real-time detector diagnostics surfaced to the Play HUD.
 */
data class DetectorTelemetry(
    val isCalibrated: Boolean = false,
    val calibrationProgress: Float = 0f,
    val personVisible: Boolean = false,
    val currentLane: Int = 0, // -1 = Left, 0 = Center, +1 = Right
    val baselineCenterX: Float = 0.5f,
    val baselineShoulderY: Float = 0.35f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)
