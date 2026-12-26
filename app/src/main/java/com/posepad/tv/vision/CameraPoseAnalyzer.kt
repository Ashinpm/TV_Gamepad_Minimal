package com.posepad.tv.vision

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-copy CameraX analyzer driving ML Kit Pose Detection in STREAM_MODE.
 *
 * Performance optimizations:
 *  - Uses `InputImage.fromMediaImage` directly (no YUV->RGB conversion or Bitmap allocation).
 *  - Guards overlapping inference calls and always closes `ImageProxy` on completion.
 *  - Reports live inference time (ms) and effective pose FPS.
 */
class CameraPoseAnalyzer(
    private val isFrontCamera: () -> Boolean,
    private val onPoseFrame: (snapshot: PoseSnapshot, inferenceMs: Long, fps: Float) -> Unit,
    private val onNoPose: (inferenceMs: Long, fps: Float) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val detector: PoseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val isClosed = AtomicBoolean(false)
    private var frameCounter = 0
    private var lastFpsTimestampMs = SystemClock.elapsedRealtime()
    private var currentFps = 0f

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val mirrored = isFrontCamera()
        val startNanos = SystemClock.elapsedRealtimeNanos()
        val frameTimestamp = SystemClock.elapsedRealtime()

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { pose ->
                val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L)
                    .coerceAtLeast(1L)
                updateFps(frameTimestamp)
                val snapshot = extractSnapshot(pose, frameTimestamp, mirrored, uprightWidth, uprightHeight)
                if (snapshot != null) {
                    onPoseFrame(snapshot, elapsedMs, currentFps)
                } else {
                    onNoPose(elapsedMs, currentFps)
                }
            }
            .addOnFailureListener {
                val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L)
                    .coerceAtLeast(1L)
                updateFps(frameTimestamp)
                onNoPose(elapsedMs, currentFps)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun updateFps(nowMs: Long) {
        frameCounter++
        val dt = nowMs - lastFpsTimestampMs
        if (dt >= 500L) {
            currentFps = (frameCounter * 1000f) / dt
            frameCounter = 0
            lastFpsTimestampMs = nowMs
        }
    }

    private fun extractSnapshot(
        pose: Pose,
        timestampMs: Long,
        mirrored: Boolean,
        width: Int,
        height: Int
    ): PoseSnapshot? {
        if (pose.allPoseLandmarks.isEmpty() || width <= 0 || height <= 0) return null

        val invW = 1f / width.toFloat()
        val invH = 1f / height.toFloat()

        fun lm(type: Int): NormPoint? {
            val p = pose.getPoseLandmark(type) ?: return null
            return NormPoint(
                x = (p.position.x * invW).coerceIn(-0.2f, 1.2f),
                y = (p.position.y * invH).coerceIn(-0.2f, 1.2f),
                confidence = p.inFrameLikelihood
            )
        }

        return PoseSnapshot(
            timestampMs = timestampMs,
            isMirrored = mirrored,
            imageWidth = width,
            imageHeight = height,
            nose = lm(PoseLandmark.NOSE),
            leftShoulder = lm(PoseLandmark.LEFT_SHOULDER),
            rightShoulder = lm(PoseLandmark.RIGHT_SHOULDER),
            leftElbow = lm(PoseLandmark.LEFT_ELBOW),
            rightElbow = lm(PoseLandmark.RIGHT_ELBOW),
            leftWrist = lm(PoseLandmark.LEFT_WRIST),
            rightWrist = lm(PoseLandmark.RIGHT_WRIST),
            leftHip = lm(PoseLandmark.LEFT_HIP),
            rightHip = lm(PoseLandmark.RIGHT_HIP),
            leftKnee = lm(PoseLandmark.LEFT_KNEE),
            rightKnee = lm(PoseLandmark.RIGHT_KNEE),
            leftAnkle = lm(PoseLandmark.LEFT_ANKLE),
            rightAnkle = lm(PoseLandmark.RIGHT_ANKLE)
        )
    }

    override fun close() {
        if (isClosed.compareAndSet(false, true)) {
            detector.close()
        }
    }
}
