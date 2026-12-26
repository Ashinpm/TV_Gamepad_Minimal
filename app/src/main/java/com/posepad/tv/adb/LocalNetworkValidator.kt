package com.posepad.tv.adb

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * Security validator ensuring ADB traffic stays on trusted local networks
 * and all dispatched Android keycodes are strictly numeric (no shell injection).
 */
object LocalNetworkValidator {

    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String? = null
    )

    fun validateTarget(host: String, port: Int, enforceLanOnly: Boolean): ValidationResult {
        val trimmed = host.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(false, "Enter your Android TV's local IP address.")
        }
        if (port !in 1..65535) {
            return ValidationResult(false, "Port must be between 1 and 65535 (default: 5555).")
        }

        val match = IPV4_REGEX.matchEntire(trimmed)
        if (match != null) {
            val octets = match.groupValues.drop(1).map { it.toIntOrNull() ?: -1 }
            if (octets.any { it !in 0..255 }) {
                return ValidationResult(false, "Invalid IPv4 address.")
            }
            if (enforceLanOnly && !isPrivateOrLocalIpv4(octets[0], octets[1])) {
                return ValidationResult(
                    false,
                    "Blocked non-LAN IP for security. Use a local Wi-Fi IP (192.168.x.x, 10.x.x.x, or 172.16–31.x.x)."
                )
            }
            return ValidationResult(true)
        }

        // Allow .local mDNS hostnames when on LAN
        if (trimmed.endsWith(".local", ignoreCase = true) &&
            trimmed.all { it.isLetterOrDigit() || it == '.' || it == '-' }
        ) {
            return ValidationResult(true)
        }

        return if (enforceLanOnly) {
            ValidationResult(false, "Enter a valid local IPv4 address (e.g., 192.168.1.42).")
        } else {
            ValidationResult(true)
        }
    }

    fun isPrivateOrLocalIpv4(a: Int, b: Int): Boolean {
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            a == 127
    }

    /**
     * Prevents shell injection by validating keycodes strictly as safe integers.
     */
    fun sanitizeKeyCode(keyCode: Int): Int? {
        return if (keyCode in 0..320) keyCode else null
    }

    /**
     * Returns this phone's current private Wi-Fi IPv4 address, if available,
     * to help users identify their subnet (e.g. `192.168.1.x`).
     */
    fun getDeviceLocalIp(): String? {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
                        if (parts.size == 4 && isPrivateOrLocalIpv4(parts[0], parts[1])) {
                            return ip
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
