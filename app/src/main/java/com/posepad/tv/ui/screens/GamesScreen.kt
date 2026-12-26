package com.posepad.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.posepad.tv.adb.AdbClient
import com.posepad.tv.data.AppSettings
import com.posepad.tv.data.CommonKeyCodes
import com.posepad.tv.data.GameAction
import com.posepad.tv.data.GameProfile
import com.posepad.tv.data.GameProfiles
import com.posepad.tv.data.MovementMode
import com.posepad.tv.ui.theme.BgObsidian
import com.posepad.tv.ui.theme.BorderSubtle
import com.posepad.tv.ui.theme.NeonAmber
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.NeonLime
import com.posepad.tv.ui.theme.SurfaceCard
import com.posepad.tv.ui.theme.SurfaceElevated
import com.posepad.tv.ui.theme.TextSecondary

@Composable
fun GamesScreen(
    settings: AppSettings,
    onSelectProfile: (GameProfile) -> Unit,
    onUpdateKeyCode: (GameAction, Int) -> Unit,
    onUpdateSensitivity: (Float) -> Unit,
    onUpdateMovementMode: (MovementMode) -> Unit,
    onUpdateCommandMode: (AdbClient.CommandMode) -> Unit,
    onUpdateMirrorControls: (Boolean) -> Unit,
    onUpdateHaptics: (Boolean) -> Unit,
    onUpdateSpecialGesture: (Boolean) -> Unit,
    onUpdateDoubleTapSpecial: (Boolean) -> Unit,
    onUpdateCooldowns: (Int, Int, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Games & Controls",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Pick a preset or customize keycodes for any Android TV game.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // 1. Game Profile Presets
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Game Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                GameProfiles.ALL.forEach { profile ->
                    val selected = profile.id == settings.selectedProfileId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) NeonCyan.copy(alpha = 0.14f) else SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) NeonCyan else BorderSubtle,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectProfile(profile) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) NeonCyan else Color.White
                            )
                            Text(
                                text = profile.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (selected) {
                            Text(
                                text = "ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonLime,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // 2. Action -> Android KeyEvent Mapping
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Movement → KeyEvent Mapping",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                GameAction.entries.forEach { action ->
                    ActionMappingRow(
                        action = action,
                        selectedCode = settings.keyCodeFor(action),
                        onSelectCode = { onUpdateKeyCode(action, it) }
                    )
                }
            }
        }

        // 3. Movement Algorithm & Tuning
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Detection Algorithm",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MovementMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.movementMode == mode,
                            onClick = { onUpdateMovementMode(mode) },
                            label = { Text(mode.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                selectedLabelColor = NeonCyan
                            )
                        )
                    }
                }
                Text(
                    text = settings.movementMode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Motion Sensitivity",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${(settings.sensitivity * 100).toInt()}%",
                            color = NeonLime,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = settings.sensitivity,
                        onValueChange = onUpdateSensitivity,
                        valueRange = 0.15f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonLime,
                            activeTrackColor = NeonLime
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Horizontal Cooldown",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${settings.horizontalCooldownMs} ms",
                            color = NeonCyan,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Slider(
                        value = settings.horizontalCooldownMs.toFloat(),
                        onValueChange = {
                            onUpdateCooldowns(
                                settings.jumpCooldownMs,
                                it.toInt(),
                                settings.crouchCooldownMs
                            )
                        },
                        valueRange = 140f..600f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = NeonCyan
                        )
                    )
                }

                ToggleRow(
                    title = "Hands-Up Special Gesture",
                    subtitle = "Raise both hands above shoulders to trigger Special (e.g. Hoverboard).",
                    checked = settings.enableSpecialGesture,
                    onCheckedChange = onUpdateSpecialGesture
                )
                ToggleRow(
                    title = "Double-Tap Special Key",
                    subtitle = "Sends the Special key twice quickly (useful for Subway Surfers hoverboard).",
                    checked = settings.doubleTapSpecial,
                    onCheckedChange = onUpdateDoubleTapSpecial
                )
                ToggleRow(
                    title = "Mirror Left / Right Controls",
                    subtitle = "Keep ON when facing the camera toward your TV (works for front & back cam).",
                    checked = settings.mirrorFrontPreview,
                    onCheckedChange = onUpdateMirrorControls
                )
                ToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Subtle vibration when a movement command is dispatched.",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onUpdateHaptics
                )
            }
        }

        // 4. ADB Dispatch Mode
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ADB Command Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                AdbClient.CommandMode.entries.forEach { mode ->
                    val selected = settings.commandMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) NeonAmber.copy(alpha = 0.14f) else SurfaceElevated)
                            .border(
                                1.dp,
                                if (selected) NeonAmber else BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onUpdateCommandMode(mode) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) NeonAmber else Color.White
                            )
                            Text(
                                text = "${mode.prefix} 19",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ActionMappingRow(
    action: GameAction,
    selectedCode: Int,
    onSelectCode: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = action.displayName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = Color.White
        )
        Box {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(8.dp),
                color = NeonCyan.copy(alpha = 0.15f),
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f))
            ) {
                Text(
                    text = CommonKeyCodes.labelFor(selectedCode),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                CommonKeyCodes.ALL.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelectCode(option.code)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BgObsidian,
                checkedTrackColor = NeonCyan
            )
        )
    }
}
