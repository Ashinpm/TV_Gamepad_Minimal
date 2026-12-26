package com.posepad.tv.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkValidatorTest {

    @Test
    fun acceptsPrivateLanIps() {
        assertTrue(LocalNetworkValidator.validateTarget("192.168.1.42", 5555, true).isValid)
        assertTrue(LocalNetworkValidator.validateTarget("10.0.0.15", 5555, true).isValid)
        assertTrue(LocalNetworkValidator.validateTarget("172.16.5.8", 5555, true).isValid)
        assertTrue(LocalNetworkValidator.validateTarget("livingroom-tv.local", 5555, true).isValid)
    }

    @Test
    fun blocksPublicIpsWhenLanOnlyEnforced() {
        assertFalse(LocalNetworkValidator.validateTarget("8.8.8.8", 5555, true).isValid)
        assertFalse(LocalNetworkValidator.validateTarget("172.32.0.1", 5555, true).isValid)
        assertFalse(LocalNetworkValidator.validateTarget("example.com", 5555, true).isValid)
    }

    @Test
    fun rejectsOutOfRangePortsAndInvalidOctets() {
        assertFalse(LocalNetworkValidator.validateTarget("192.168.1.10", 0, true).isValid)
        assertFalse(LocalNetworkValidator.validateTarget("192.168.1.10", 70000, true).isValid)
        assertFalse(LocalNetworkValidator.validateTarget("192.168.999.10", 5555, true).isValid)
    }

    @Test
    fun sanitizesKeyCodes() {
        assertEquals(19, LocalNetworkValidator.sanitizeKeyCode(19))
        assertEquals(62, LocalNetworkValidator.sanitizeKeyCode(62))
        assertNull(LocalNetworkValidator.sanitizeKeyCode(-1))
        assertNull(LocalNetworkValidator.sanitizeKeyCode(999))
    }
}
