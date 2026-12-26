package com.posepad.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgObsidian = Color(0xFF0B0F17)
val SurfaceCard = Color(0xFF131A27)
val SurfaceElevated = Color(0xFF1B2436)
val BorderSubtle = Color(0xFF28344B)

val NeonCyan = Color(0xFF00E5FF)
val NeonLime = Color(0xFF69F0AE)
val NeonAmber = Color(0xFFFFD740)
val NeonCoral = Color(0xFFFF5252)
val NeonViolet = Color(0xFF7C4DFF)

val TextPrimary = Color(0xFFF3F6FC)
val TextSecondary = Color(0xFF9AA8C1)

private val PosePadDarkColors = darkColorScheme(
    primary = NeonCyan,
    onPrimary = BgObsidian,
    secondary = NeonLime,
    onSecondary = BgObsidian,
    tertiary = NeonAmber,
    onTertiary = BgObsidian,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = NeonCoral,
    onError = Color.White,
    outline = BorderSubtle
)

@Composable
fun PosePadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PosePadDarkColors,
        content = content
    )
}
