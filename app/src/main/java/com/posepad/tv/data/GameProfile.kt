package com.posepad.tv.data

/**
 * Abstract movement intents emitted by the pose detector.
 * Every game profile maps these intents to specific Android KeyEvent codes.
 */
enum class GameAction(val displayName: String, val shortLabel: String) {
    JUMP("Jump / Up", "UP"),
    CROUCH("Crouch / Roll / Down", "DOWN"),
    MOVE_LEFT("Step / Lean Left", "LEFT"),
    MOVE_RIGHT("Step / Lean Right", "RIGHT"),
    SPECIAL("Hands Up / Special", "SPEC")
}

/**
 * Movement detection algorithm style.
 */
enum class MovementMode(val displayName: String, val description: String) {
    IMPULSE_LEAN(
        "Quick Step / Lean",
        "Best for small spaces. Step or lean left/right to trigger; returning to center will not double-trigger."
    ),
    THREE_LANE_ZONES(
        "3-Lane Floor Zones",
        "Tracks Left, Center, and Right spots on your floor — perfect for Subway Surfers lane hopping."
    )
}

/**
 * Common Android KeyEvent integer codes offered in the mapping UI.
 */
data class KeyCodeOption(val code: Int, val label: String)

object CommonKeyCodes {
    val ALL: List<KeyCodeOption> = listOf(
        KeyCodeOption(19, "DPAD_UP (19)"),
        KeyCodeOption(20, "DPAD_DOWN (20)"),
        KeyCodeOption(21, "DPAD_LEFT (21)"),
        KeyCodeOption(22, "DPAD_RIGHT (22)"),
        KeyCodeOption(23, "DPAD_CENTER (23)"),
        KeyCodeOption(62, "SPACE (62)"),
        KeyCodeOption(66, "ENTER (66)"),
        KeyCodeOption(4, "BACK (4)"),
        KeyCodeOption(29, "KEY_A (29)"),
        KeyCodeOption(32, "KEY_D (32)"),
        KeyCodeOption(47, "KEY_S (47)"),
        KeyCodeOption(51, "KEY_W (51)"),
        KeyCodeOption(54, "KEY_Z (54)"),
        KeyCodeOption(52, "KEY_X (52)")
    )

    fun labelFor(code: Int): String = ALL.firstOrNull { it.code == code }?.label ?: "KEYCODE_$code"
}

/**
 * Represents a game preset mapping pose actions to Android TV keycodes.
 */
data class GameProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val bindings: Map<GameAction, Int>,
    val doubleTapSpecial: Boolean = false,
    val recommendedMode: MovementMode = MovementMode.IMPULSE_LEAN,
    val recommendedSensitivity: Float = 0.62f
)

object GameProfiles {
    val SUBWAY_SURFERS = GameProfile(
        id = "subway_surfers",
        name = "Subway Surfers",
        subtitle = "Instant D-Pad arrows (19/20/21/22) + Hoverboard hands-up",
        bindings = mapOf(
            GameAction.JUMP to 19,       // KEYCODE_DPAD_UP
            GameAction.CROUCH to 20,     // KEYCODE_DPAD_DOWN
            GameAction.MOVE_LEFT to 21,  // KEYCODE_DPAD_LEFT
            GameAction.MOVE_RIGHT to 22, // KEYCODE_DPAD_RIGHT
            GameAction.SPECIAL to 62     // KEYCODE_SPACE (Hoverboard / action)
        ),
        doubleTapSpecial = true,
        recommendedMode = MovementMode.IMPULSE_LEAN,
        recommendedSensitivity = 0.65f
    )

    val ENDLESS_RUNNER = GameProfile(
        id = "temple_runner",
        name = "Temple Run / 3D Runner",
        subtitle = "Fast directional turns, jumps, slides & power-up",
        bindings = mapOf(
            GameAction.JUMP to 19,
            GameAction.CROUCH to 20,
            GameAction.MOVE_LEFT to 21,
            GameAction.MOVE_RIGHT to 22,
            GameAction.SPECIAL to 23     // DPAD_CENTER
        ),
        doubleTapSpecial = false,
        recommendedMode = MovementMode.IMPULSE_LEAN,
        recommendedSensitivity = 0.60f
    )

    val RACING_ARCADE = GameProfile(
        id = "racing_arcade",
        name = "Racing / Lane Steering",
        subtitle = "Lean left/right to steer, jump for nitro/boost, crouch to brake",
        bindings = mapOf(
            GameAction.JUMP to 19,
            GameAction.CROUCH to 20,
            GameAction.MOVE_LEFT to 21,
            GameAction.MOVE_RIGHT to 22,
            GameAction.SPECIAL to 23
        ),
        doubleTapSpecial = false,
        recommendedMode = MovementMode.THREE_LANE_ZONES,
        recommendedSensitivity = 0.55f
    )

    val PLATFORMER = GameProfile(
        id = "platformer",
        name = "Platformer / Retro Arcade",
        subtitle = "Jump mapped to SPACE, directional D-Pad for movement",
        bindings = mapOf(
            GameAction.JUMP to 62,       // SPACE
            GameAction.CROUCH to 20,
            GameAction.MOVE_LEFT to 21,
            GameAction.MOVE_RIGHT to 22,
            GameAction.SPECIAL to 66     // ENTER
        ),
        doubleTapSpecial = false,
        recommendedMode = MovementMode.IMPULSE_LEAN,
        recommendedSensitivity = 0.62f
    )

    val CUSTOM = GameProfile(
        id = "custom",
        name = "Custom Game",
        subtitle = "Fully customizable keycode mapping for any Android TV game",
        bindings = mapOf(
            GameAction.JUMP to 19,
            GameAction.CROUCH to 20,
            GameAction.MOVE_LEFT to 21,
            GameAction.MOVE_RIGHT to 22,
            GameAction.SPECIAL to 23
        ),
        doubleTapSpecial = false,
        recommendedMode = MovementMode.IMPULSE_LEAN,
        recommendedSensitivity = 0.60f
    )

    val ALL: List<GameProfile> = listOf(
        SUBWAY_SURFERS,
        ENDLESS_RUNNER,
        RACING_ARCADE,
        PLATFORMER,
        CUSTOM
    )

    fun byId(id: String): GameProfile = ALL.firstOrNull { it.id == id } ?: SUBWAY_SURFERS
}
