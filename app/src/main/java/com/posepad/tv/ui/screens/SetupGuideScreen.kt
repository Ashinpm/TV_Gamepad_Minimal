package com.posepad.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posepad.tv.ui.theme.BgObsidian
import com.posepad.tv.ui.theme.NeonAmber
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.NeonLime
import com.posepad.tv.ui.theme.SurfaceCard
import com.posepad.tv.ui.theme.SurfaceElevated
import com.posepad.tv.ui.theme.TextSecondary

private data class GuideStep(
    val number: Int,
    val title: String,
    val summary: String,
    val details: List<String>,
    val codeSnippet: String? = null
)

private val SETUP_STEPS = listOf(
    GuideStep(
        number = 1,
        title = "Enable Developer Options on Android TV",
        summary = "Unlocks debugging controls hidden by default.",
        details = listOf(
            "Open Settings → System (or Device Preferences) → About on your Android TV.",
            "Scroll down to Android TV OS Build.",
            "Press the OK / Center button 7 times rapidly until you see 'You are now a developer!'."
        )
    ),
    GuideStep(
        number = 2,
        title = "Turn on Debugging over Wi-Fi",
        summary = "Allows your phone to send instant keyevents over your home Wi-Fi.",
        details = listOf(
            "Go back to Settings → Developer Options.",
            "Enable USB Debugging.",
            "If your TV shows 'Network Debugging' or 'ADB over Network', turn that ON too (usually listens directly on port 5555)."
        )
    ),
    GuideStep(
        number = 3,
        title = "Find Your TV's Local IP Address",
        summary = "Both your phone and TV must be on the same Wi-Fi router.",
        details = listOf(
            "On your TV, go to Settings → Network & Internet → click your connected Wi-Fi network.",
            "Note the IP address (looks like 192.168.1.42 or 192.168.0.105).",
            "Tip: Give your TV a static IP in your router settings so it never changes."
        )
    ),
    GuideStep(
        number = 4,
        title = "Android 11+ TVs: Enable TCP Port 5555 (One-Time)",
        summary = "Needed if your TV only shows TLS 'Wireless debugging'.",
        details = listOf(
            "If PosePad says 'TLS required', newer Android TVs use an encrypted pairing port that resets on reboot.",
            "You can switch it to classic TCP port 5555 once using a computer on the same Wi-Fi (or a USB cable):"
        ),
        codeSnippet = "adb connect <TV_IP>:<WIRELESS_PORT>\nadb tcpip 5555"
    ),
    GuideStep(
        number = 5,
        title = "Connect & Approve on TV",
        summary = "Authorize this phone's encrypted RSA-2048 key.",
        details = listOf(
            "Open the Connect tab in PosePad TV, enter your TV's IP and port 5555, and tap Connect.",
            "Look at your TV screen — a popup titled 'Allow USB debugging?' will appear.",
            "Check 'Always allow from this computer' and press OK.",
            "Compare the SHA-256 fingerprint shown in PosePad if you want extra verification."
        )
    ),
    GuideStep(
        number = 6,
        title = "Place Your Phone & Play Subway Surfers",
        summary = "Best framing for zero false triggers and fastest detection.",
        details = listOf(
            "Prop your phone upright directly below or beside your TV, about 1.8m–3.0m away.",
            "Use the Front Camera if you want to see your skeleton live, or the Back Camera for sharper low-light accuracy.",
            "Keep bright windows/lamps in front of you (avoid strong backlighting behind you).",
            "Stand still for 1 second on the Play tab to auto-calibrate — or tap Calibrate anytime.",
            "Move smoothly: Hop up = JUMP (19), Duck = ROLL (20), Step Left/Right = 21/22, Both Hands Up = Hoverboard!"
        )
    )
)

@Composable
fun SetupGuideScreen() {
    var expandedStep by remember { mutableIntStateOf(1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Android TV Setup Guide",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Follow these 6 quick steps once — after that, connecting takes 1 tap.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        SETUP_STEPS.forEach { step ->
            val isExpanded = expandedStep == step.number
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedStep = if (isExpanded) -1 else step.number }
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isExpanded) NeonCyan else SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = step.number.toString(),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isExpanded) BgObsidian else NeonCyan
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = step.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp, start = 44.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            step.details.forEach { bullet ->
                                Text(
                                    text = "• $bullet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFE0E7F5)
                                )
                            }
                            step.codeSnippet?.let { code ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BgObsidian,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = code,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = NeonLime,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Why input keyevent beats input swipe
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = NeonAmber)
                    Text(
                        text = "Why PosePad Is Ultra-Fast",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeonAmber
                    )
                }
                Text(
                    text = "• Uses input keyevent 19/20/21/22 instead of input swipe (saves 100–300 ms of touch interpolation delay).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Text(
                    text = "• Keeps ONE persistent ADB shell open instead of reconnecting per jump.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Text(
                    text = "• Triggers on the rising edge of velocity (not peak jump height) for arcade-level responsiveness.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }

        // Security note
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonLime)
                    Text(
                        text = "Security & Troubleshooting",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeonLime
                    )
                }
                Text(
                    text = "• Never forward port 5555 to the internet. Keep 'Local Network Only' enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "• Disable Wi-Fi debugging on the TV when you finish playing if you share your network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "• If Subway Surfers ignores arrow keys on a specific sideloaded APK version, test DPAD codes with the Quick D-Pad Test in the Connect tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}
