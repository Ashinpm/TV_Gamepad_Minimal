package com.posepad.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posepad.tv.adb.AdbClient
import com.posepad.tv.data.AppSettings
import com.posepad.tv.ui.theme.BgObsidian
import com.posepad.tv.ui.theme.BorderSubtle
import com.posepad.tv.ui.theme.NeonAmber
import com.posepad.tv.ui.theme.NeonCoral
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.NeonLime
import com.posepad.tv.ui.theme.SurfaceCard
import com.posepad.tv.ui.theme.SurfaceElevated
import com.posepad.tv.ui.theme.TextSecondary

@Composable
fun ConnectScreen(
    settings: AppSettings,
    connectionState: AdbClient.ConnectionState,
    adbLatencyMs: Long?,
    commandsSent: Long,
    lastDispatchedLabel: String?,
    keyFingerprint: String,
    phoneLocalIp: String?,
    onConnect: (host: String, port: String, enforceLanOnly: Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onPing: () -> Unit,
    onManualKey: (code: Int, label: String) -> Unit,
    onRotateKey: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onOpenGuide: () -> Unit
) {
    var hostInput by remember { mutableStateOf(settings.tvHost) }
    var portInput by remember { mutableStateOf(settings.tvPort.toString()) }
    var lanOnly by remember { mutableStateOf(settings.enforceLanOnly) }

    LaunchedEffect(settings.tvHost, settings.tvPort, settings.enforceLanOnly) {
        if (hostInput.isBlank() && settings.tvHost.isNotBlank()) {
            hostInput = settings.tvHost
            portInput = settings.tvPort.toString()
        }
        lanOnly = settings.enforceLanOnly
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Connect Android TV",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Uses a single persistent ADB-over-Wi-Fi shell stream with instant input keyevent commands.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // Status Card
        ConnectionBannerCard(
            state = connectionState,
            adbLatencyMs = adbLatencyMs,
            commandsSent = commandsSent,
            lastDispatchedLabel = lastDispatchedLabel,
            onPing = onPing,
            onOpenGuide = onOpenGuide
        )

        // TV Connection Form
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TV Network Target",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    IconButton(onClick = onRefreshNetwork, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh IP",
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (phoneLocalIp != null) {
                    Text(
                        text = "This phone's Wi-Fi IP: $phoneLocalIp (your TV should share the same first 3 numbers)",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("TV IP Address") },
                        placeholder = { Text("192.168.1.42") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.weight(1.8f)
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        placeholder = { Text("5555") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Network Only (Recommended)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = "Blocks public internet IPs so ADB keys stay on your home Wi-Fi.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = lanOnly,
                        onCheckedChange = { lanOnly = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgObsidian,
                            checkedTrackColor = NeonLime
                        )
                    )
                }

                val isConnectedOrBusy = connectionState is AdbClient.ConnectionState.Connected ||
                    connectionState is AdbClient.ConnectionState.Connecting ||
                    connectionState is AdbClient.ConnectionState.AwaitingTvApproval

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onConnect(hostInput, portInput, lanOnly) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = BgObsidian
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isConnectedOrBusy) "Reconnect" else "Connect",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (isConnectedOrBusy) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.weight(0.8f)
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                }
            }
        }

        // Manual D-Pad Test Remote
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick D-Pad Test",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "input keyevent",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = NeonLime
                    )
                }

                DpadButton(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "19",
                    onClick = { onManualKey(19, "UP (19)") }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DpadButton(
                        icon = Icons.Rounded.ArrowBack,
                        label = "21",
                        onClick = { onManualKey(21, "LEFT (21)") }
                    )
                    DpadButton(
                        icon = Icons.Rounded.RadioButtonChecked,
                        label = "23",
                        tint = NeonAmber,
                        onClick = { onManualKey(23, "OK (23)") }
                    )
                    DpadButton(
                        icon = Icons.Rounded.ArrowForward,
                        label = "22",
                        onClick = { onManualKey(22, "RIGHT (22)") }
                    )
                }
                DpadButton(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "20",
                    onClick = { onManualKey(20, "DOWN (20)") }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onManualKey(62, "SPACE (62)") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("SPACE (62)")
                    }
                    OutlinedButton(
                        onClick = { onManualKey(4, "BACK (4)") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("BACK (4)")
                    }
                }
            }
        }

        // Security & RSA Key Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonLime)
                    Text(
                        text = "ADB Key Security (RSA-2048)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                Text(
                    text = "Your private key is encrypted at rest using Android Keystore (AES-256-GCM) and excluded from cloud backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "SHA-256 Key Fingerprint",
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = keyFingerprint,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = NeonCyan,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRotateKey,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rotate ADB Keypair")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ConnectionBannerCard(
    state: AdbClient.ConnectionState,
    adbLatencyMs: Long?,
    commandsSent: Long,
    lastDispatchedLabel: String?,
    onPing: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val borderColor = when (state) {
        is AdbClient.ConnectionState.Connected -> NeonLime
        is AdbClient.ConnectionState.Connecting,
        is AdbClient.ConnectionState.AwaitingTvApproval -> NeonAmber
        is AdbClient.ConnectionState.Error -> NeonCoral
        is AdbClient.ConnectionState.Disconnected -> BorderSubtle
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCard,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                is AdbClient.ConnectionState.Connected -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NeonLime)
                            Column {
                                Text(
                                    text = "Connected • ${state.deviceBanner}",
                                    fontWeight = FontWeight.Bold,
                                    color = NeonLime
                                )
                                Text(
                                    text = "${state.host}:${state.port} (persistent shell active)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        OutlinedButton(onClick = onPing) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ping")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Latency: ${adbLatencyMs?.let { "${it} ms" } ?: "--"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                        Text(
                            text = "Sent: $commandsSent",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        lastDispatchedLabel?.let {
                            Text(
                                text = "Last: $it",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonAmber
                            )
                        }
                    }
                }

                is AdbClient.ConnectionState.Connecting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = NeonAmber
                        )
                        Text(
                            text = "Connecting to ${state.host}:${state.port}...",
                            color = NeonAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                is AdbClient.ConnectionState.AwaitingTvApproval -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = NeonAmber
                        )
                        Column {
                            Text(
                                text = "Look at your TV screen!",
                                color = NeonAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap 'Allow' (and check 'Always allow') on the USB debugging popup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Key: ${state.fingerprint}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = NeonCyan
                            )
                        }
                    }
                }

                is AdbClient.ConnectionState.Error -> {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NeonCoral)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Connection Failed",
                                fontWeight = FontWeight.Bold,
                                color = NeonCoral
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                            if (state.isTlsRequired) {
                                OutlinedButton(onClick = onOpenGuide) {
                                    Text("Open TV Setup Guide")
                                }
                            }
                        }
                    }
                }

                is AdbClient.ConnectionState.Disconnected -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = TextSecondary)
                        Text(
                            text = "Not connected. Enter your TV's Wi-Fi IP below to start.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DpadButton(
    icon: ImageVector,
    label: String,
    tint: Color = NeonCyan,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(SurfaceElevated)
                .border(1.5.dp, tint.copy(alpha = 0.55f), CircleShape)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(28.dp))
        }
        Text(text = label, fontSize = 10.sp, color = TextSecondary, fontFamily = FontFamily.Monospace)
    }
}
