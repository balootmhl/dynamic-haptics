package com.dynamicpulse.app.engine

import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.AppNotificationRule
import com.dynamicpulse.app.model.ContactHapticRule
import com.dynamicpulse.app.model.ContactMatchMode
import com.dynamicpulse.app.model.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRuleResolverTest {

    @Test
    fun `contact rule overrides app rule and default`() {
        val config = AppConfigState(
            notificationSettings = NotificationSettings(defaultPatternId = "taptic_double"),
            appRules = listOf(
                AppNotificationRule("org.telegram.messenger", "Telegram", "soft_breeze", enabled = true)
            ),
            contactRules = listOf(
                ContactHapticRule("c1", "Mom", null, "vip_chime", ContactMatchMode.CONTAINS, enabled = true)
            )
        )

        val res = NotificationRuleResolver.resolve("org.telegram.messenger", "Mom (Mobile)", config)
        assertTrue(res.shouldVibrate)
        assertEquals("vip_chime", res.patternId)
    }

    @Test
    fun `muted app rule suppresses vibration when no contact rule matches`() {
        val config = AppConfigState(
            appRules = listOf(
                AppNotificationRule("com.noisy.app", "Noisy", "taptic_double", enabled = false)
            )
        )

        val res = NotificationRuleResolver.resolve("com.noisy.app", "Promo", config)
        assertFalse(res.shouldVibrate)
        assertNull(res.patternId)
    }

    @Test
    fun `exact contact mode does not match substring`() {
        val config = AppConfigState(
            notificationSettings = NotificationSettings(defaultPatternId = "taptic_double"),
            contactRules = listOf(
                ContactHapticRule("c1", "Boss", null, "vip_chime", ContactMatchMode.EXACT, enabled = true)
            )
        )

        val res = NotificationRuleResolver.resolve("com.whatsapp", "Boss Group", config)
        assertTrue(res.shouldVibrate)
        assertEquals("taptic_double", res.patternId)
    }
}
