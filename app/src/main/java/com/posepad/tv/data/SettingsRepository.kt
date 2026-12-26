package com.posepad.tv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.posepad.tv.adb.AdbClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "posepad_prefs")

data class AppSettings(
    val tvHost: String = "",
    val tvPort: Int = 5555,
    val enforceLanOnly: Boolean = true,
    val useFrontCamera: Boolean = true,
    val mirrorFrontPreview: Boolean = true,
    val showSkeletonOverlay: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val enableSpecialGesture: Boolean = true,
    val doubleTapSpecial: Boolean = true,
    val sensitivity: Float = 0.65f,
    val jumpCooldownMs: Int = 420,
    val horizontalCooldownMs: Int = 240,
    val crouchCooldownMs: Int = 380,
    val specialCooldownMs: Int = 950,
    val movementMode: MovementMode = MovementMode.IMPULSE_LEAN,
    val commandMode: AdbClient.CommandMode = AdbClient.CommandMode.INPUT_KEYEVENT,
    val selectedProfileId: String = GameProfiles.SUBWAY_SURFERS.id,
    val customKeyOverrides: Map<GameAction, Int> = emptyMap()
) {
    val activeProfile: GameProfile
        get() = GameProfiles.byId(selectedProfileId)

    fun keyCodeFor(action: GameAction): Int {
        return customKeyOverrides[action]
            ?: activeProfile.bindings[action]
            ?: GameProfiles.SUBWAY_SURFERS.bindings[action]
            ?: 19
    }
}

class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val modeName = prefs[KEY_MOVEMENT_MODE] ?: MovementMode.IMPULSE_LEAN.name
        val cmdName = prefs[KEY_COMMAND_MODE] ?: AdbClient.CommandMode.INPUT_KEYEVENT.name
        val overrides = mutableMapOf<GameAction, Int>()
        GameAction.entries.forEach { action ->
            prefs[keyForAction(action)]?.let { overrides[action] = it }
        }

        AppSettings(
            tvHost = prefs[KEY_TV_HOST] ?: "",
            tvPort = prefs[KEY_TV_PORT] ?: 5555,
            enforceLanOnly = prefs[KEY_LAN_ONLY] ?: true,
            useFrontCamera = prefs[KEY_FRONT_CAMERA] ?: true,
            mirrorFrontPreview = prefs[KEY_MIRROR_PREVIEW] ?: true,
            showSkeletonOverlay = prefs[KEY_SHOW_SKELETON] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
            enableSpecialGesture = prefs[KEY_ENABLE_SPECIAL] ?: true,
            doubleTapSpecial = prefs[KEY_DOUBLE_TAP_SPECIAL] ?: true,
            sensitivity = prefs[KEY_SENSITIVITY] ?: 0.65f,
            jumpCooldownMs = prefs[KEY_JUMP_CD] ?: 420,
            horizontalCooldownMs = prefs[KEY_HORIZ_CD] ?: 240,
            crouchCooldownMs = prefs[KEY_CROUCH_CD] ?: 380,
            specialCooldownMs = prefs[KEY_SPECIAL_CD] ?: 950,
            movementMode = runCatching { MovementMode.valueOf(modeName) }
                .getOrDefault(MovementMode.IMPULSE_LEAN),
            commandMode = runCatching { AdbClient.CommandMode.valueOf(cmdName) }
                .getOrDefault(AdbClient.CommandMode.INPUT_KEYEVENT),
            selectedProfileId = prefs[KEY_PROFILE_ID] ?: GameProfiles.SUBWAY_SURFERS.id,
            customKeyOverrides = overrides
        )
    }

    suspend fun saveTvTarget(host: String, port: Int, enforceLanOnly: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TV_HOST] = host.trim()
            prefs[KEY_TV_PORT] = port
            prefs[KEY_LAN_ONLY] = enforceLanOnly
        }
    }

    suspend fun setUseFrontCamera(useFront: Boolean) {
        context.dataStore.edit { it[KEY_FRONT_CAMERA] = useFront }
    }

    suspend fun setShowSkeletonOverlay(show: Boolean) {
        context.dataStore.edit { it[KEY_SHOW_SKELETON] = show }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_HAPTICS] = enabled }
    }

    suspend fun setMirrorFrontPreview(mirror: Boolean) {
        context.dataStore.edit { it[KEY_MIRROR_PREVIEW] = mirror }
    }

    suspend fun setEnableSpecialGesture(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ENABLE_SPECIAL] = enabled }
    }

    suspend fun setDoubleTapSpecial(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DOUBLE_TAP_SPECIAL] = enabled }
    }

    suspend fun setSensitivity(value: Float) {
        context.dataStore.edit { it[KEY_SENSITIVITY] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setCooldowns(jumpMs: Int, horizontalMs: Int, crouchMs: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_JUMP_CD] = jumpMs.coerceIn(150, 1200)
            prefs[KEY_HORIZ_CD] = horizontalMs.coerceIn(120, 800)
            prefs[KEY_CROUCH_CD] = crouchMs.coerceIn(150, 1200)
        }
    }

    suspend fun setMovementMode(mode: MovementMode) {
        context.dataStore.edit { it[KEY_MOVEMENT_MODE] = mode.name }
    }

    suspend fun setCommandMode(mode: AdbClient.CommandMode) {
        context.dataStore.edit { it[KEY_COMMAND_MODE] = mode.name }
    }

    suspend fun selectProfile(profile: GameProfile) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PROFILE_ID] = profile.id
            prefs[KEY_MOVEMENT_MODE] = profile.recommendedMode.name
            prefs[KEY_SENSITIVITY] = profile.recommendedSensitivity
            prefs[KEY_DOUBLE_TAP_SPECIAL] = profile.doubleTapSpecial
            // Reset custom overrides to match the selected preset cleanly
            GameAction.entries.forEach { action ->
                prefs.remove(keyForAction(action))
            }
        }
    }

    suspend fun setActionKeyCode(action: GameAction, keyCode: Int) {
        context.dataStore.edit { prefs ->
            prefs[keyForAction(action)] = keyCode
        }
    }

    private fun keyForAction(action: GameAction) = intPreferencesKey("key_override_${action.name}")

    companion object {
        private val KEY_TV_HOST = stringPreferencesKey("tv_host")
        private val KEY_TV_PORT = intPreferencesKey("tv_port")
        private val KEY_LAN_ONLY = booleanPreferencesKey("enforce_lan_only")
        private val KEY_FRONT_CAMERA = booleanPreferencesKey("front_camera")
        private val KEY_MIRROR_PREVIEW = booleanPreferencesKey("mirror_front_preview")
        private val KEY_SHOW_SKELETON = booleanPreferencesKey("show_skeleton")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        private val KEY_ENABLE_SPECIAL = booleanPreferencesKey("enable_special_gesture")
        private val KEY_DOUBLE_TAP_SPECIAL = booleanPreferencesKey("double_tap_special")
        private val KEY_SENSITIVITY = floatPreferencesKey("sensitivity")
        private val KEY_JUMP_CD = intPreferencesKey("jump_cd_ms")
        private val KEY_HORIZ_CD = intPreferencesKey("horiz_cd_ms")
        private val KEY_CROUCH_CD = intPreferencesKey("crouch_cd_ms")
        private val KEY_SPECIAL_CD = intPreferencesKey("special_cd_ms")
        private val KEY_MOVEMENT_MODE = stringPreferencesKey("movement_mode")
        private val KEY_COMMAND_MODE = stringPreferencesKey("command_mode")
        private val KEY_PROFILE_ID = stringPreferencesKey("profile_id")
    }
}
