package com.posepad.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import com.posepad.tv.data.MovementMode
import com.posepad.tv.ui.theme.NeonAmber
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.NeonLime
import com.posepad.tv.vision.DetectorTelemetry
import com.posepad.tv.vision.PoseSnapshot

/**
 * Draws the live ML Kit skeleton, neutral baseline crosshair, and optional 3-Lane zone lines
 * aligned to the PreviewView's FILL_CENTER crop transformation.
 */
@Composable
fun PoseOverlay(
    pose: PoseSnapshot?,
    telemetry: DetectorTelemetry,
    movementMode: MovementMode,
    mirrorFrontPreview: Boolean,
    showSkeleton: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Draw 3-lane vertical guides when in THREE_LANE_ZONES mode
        if (movementMode == MovementMode.THREE_LANE_ZONES) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
            val leftLine = w * 0.34f
            val rightLine = w * 0.66f
            drawLine(
                color = NeonCyan.copy(alpha = 0.45f),
                start = Offset(leftLine, 0f),
                end = Offset(leftLine, h),
                strokeWidth = 3f,
                pathEffect = dash
            )
            drawLine(
                color = NeonCyan.copy(alpha = 0.45f),
                start = Offset(rightLine, 0f),
                end = Offset(rightLine, h),
                strokeWidth = 3f,
                pathEffect = dash
            )
        }

        // Draw calibrated baseline shoulder-height marker
        if (telemetry.isCalibrated && showSkeleton) {
            val baseY = telemetry.baselineShoulderY * h
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
            drawLine(
                color = NeonAmber.copy(alpha = 0.35f),
                start = Offset(w * 0.12f, baseY),
                end = Offset(w * 0.88f, baseY),
                strokeWidth = 2.5f,
                pathEffect = dash
            )
        }

        if (!showSkeleton || pose == null) return@Canvas

        // Match PreviewView FILL_CENTER scaling so skeleton hugs the user cleanly
        val imgW = pose.imageWidth.toFloat().coerceAtLeast(1f)
        val imgH = pose.imageHeight.toFloat().coerceAtLeast(1f)
        val scale = maxOf(w / imgW, h / imgH)
        val drawnW = imgW * scale
        val drawnH = imgH * scale
        val offsetX = (w - drawnW) * 0.5f
        val offsetY = (h - drawnH) * 0.5f

        val shouldMirror = pose.isMirrored && mirrorFrontPreview

        fun mapPoint(nx: Float, ny: Float): Offset {
            val mx = if (shouldMirror) 1f - nx else nx
            return Offset(offsetX + mx * drawnW, offsetY + ny * drawnH)
        }

        val segments = pose.skeletonSegments()
        for ((a, b) in segments) {
            drawLine(
                color = NeonLime.copy(alpha = 0.88f),
                start = mapPoint(a.x, a.y),
                end = mapPoint(b.x, b.y),
                strokeWidth = 7f,
                cap = StrokeCap.Round
            )
        }

        val joints = listOfNotNull(
            pose.nose,
            pose.leftShoulder, pose.rightShoulder,
            pose.leftElbow, pose.rightElbow,
            pose.leftWrist, pose.rightWrist,
            pose.leftHip, pose.rightHip,
            pose.leftKnee, pose.rightKnee,
            pose.leftAnkle, pose.rightAnkle
        )
        for (j in joints) {
            if (j.confidence < 0.38f) continue
            val pt = mapPoint(j.x, j.y)
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = 12f,
                center = pt
            )
            drawCircle(
                color = NeonCyan,
                radius = 8f,
                center = pt
            )
        }
    }
}
