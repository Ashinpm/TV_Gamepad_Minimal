package com.posepad.tv.vision

import com.posepad.tv.data.GameAction
import com.posepad.tv.data.MovementMode
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseMotionDetectorTest {

    private fun frame(
        t: Long,
        centerX: Float = 0.5f,
        shoulderY: Float = 0.35f,
        hipY: Float = 0.60f,
        wristY: Float = 0.55f
    ): PoseSnapshot {
        return PoseSnapshot(
            timestampMs = t,
            isMirrored = true,
            imageWidth = 480,
            imageHeight = 360,
            nose = NormPoint(centerX, shoulderY - 0.10f, 0.9f),
            leftShoulder = NormPoint(centerX + 0.08f, shoulderY, 0.95f),
            rightShoulder = NormPoint(centerX - 0.08f, shoulderY, 0.95f),
            leftElbow = NormPoint(centerX + 0.11f, shoulderY + 0.10f, 0.9f),
            rightElbow = NormPoint(centerX - 0.11f, shoulderY + 0.10f, 0.9f),
            leftWrist = NormPoint(centerX + 0.12f, wristY, 0.9f),
            rightWrist = NormPoint(centerX - 0.12f, wristY, 0.9f),
            leftHip = NormPoint(centerX + 0.06f, hipY, 0.9f),
            rightHip = NormPoint(centerX - 0.06f, hipY, 0.9f),
            leftKnee = null,
            rightKnee = null,
            leftAnkle = null,
            rightAnkle = null
        )
    }

    private fun calibrate(detector: PoseMotionDetector): Long {
        var t = 100L
        repeat(12) {
            detector.process(frame(t = t))
            t += 33L
        }
        return t
    }

    @Test
    fun detectsJumpOnRapidUpwardMotion() {
        val detector = PoseMotionDetector()
        detector.updateConfig(PoseMotionDetector.Config(sensitivity = 0.7f))
        var t = calibrate(detector)

        val out1 = detector.process(frame(t = t, shoulderY = 0.25f, hipY = 0.50f))
        t += 33L
        val out2 = detector.process(frame(t = t, shoulderY = 0.20f, hipY = 0.45f))
        assertTrue(
            "Expected JUMP action",
            out1.actions.contains(GameAction.JUMP) || out2.actions.contains(GameAction.JUMP)
        )
    }

    @Test
    fun detectsCrouchOnDownwardDrop() {
        val detector = PoseMotionDetector()
        detector.updateConfig(PoseMotionDetector.Config(sensitivity = 0.7f))
        var t = calibrate(detector)

        val out1 = detector.process(frame(t = t, shoulderY = 0.46f, hipY = 0.71f))
        t += 33L
        val out2 = detector.process(frame(t = t, shoulderY = 0.50f, hipY = 0.75f))
        assertTrue(
            "Expected CROUCH action",
            out1.actions.contains(GameAction.CROUCH) || out2.actions.contains(GameAction.CROUCH)
        )
    }

    @Test
    fun detectsLeftStepWithMirroredCoordinatesAndNoBounceBack() {
        val detector = PoseMotionDetector()
        detector.updateConfig(
            PoseMotionDetector.Config(
                sensitivity = 0.7f,
                movementMode = MovementMode.IMPULSE_LEAN,
                mirrorControls = true
            )
        )
        var t = calibrate(detector)

        // When mirrored player steps to their physical LEFT, raw sensor X increases
        val outLeft = detector.process(frame(t = t, centerX = 0.63f))
        t += 33L
        assertTrue("Expected MOVE_LEFT", outLeft.actions.contains(GameAction.MOVE_LEFT))

        // Slowly returning to center must NOT trigger MOVE_RIGHT
        var triggeredRight = false
        for (x in listOf(0.59f, 0.56f, 0.53f, 0.50f)) {
            t += 50L
            if (detector.process(frame(t = t, centerX = x)).actions.contains(GameAction.MOVE_RIGHT)) {
                triggeredRight = true
            }
        }
        assertTrue("Returning to center should not bounce-trigger RIGHT", !triggeredRight)
    }
}
