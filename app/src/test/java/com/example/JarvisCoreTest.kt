package com.example

import com.example.data.local.SensitiveDataGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisCoreTest {

    @Test
    fun `sensitive data guard blocks passwords OTPs and banking info`() {
        assertTrue(SensitiveDataGuard.isSensitive("My bank OTP is 482910"))
        assertTrue(SensitiveDataGuard.isSensitive("Save my Instagram password please"))
        assertTrue(SensitiveDataGuard.isSensitive("UPI PIN 1234"))
        assertTrue(SensitiveDataGuard.isSensitive("Card number 4111 2222 3333 4444"))

        assertFalse(SensitiveDataGuard.isSensitive("CapCut export preference is 1080p 60fps"))
        assertFalse(SensitiveDataGuard.isSensitive("Preferred language Hinglish and short replies"))
        assertFalse(SensitiveDataGuard.isSensitive("Morning routine: open YouTube coding lectures"))
    }
}
