package com.minimo.launcher.ui.home.components

import android.app.Application
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Inspect only the intents. Never dispatch a call or open a dialer from a test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class QuickButtonsTest {
    private val number = "+1 (202) 555-0142"

    @Test fun directCallRequiresConsentAndPermission() {
        for (consent in listOf(false, true)) {
            for (permission in listOf(false, true)) {
                val intent = phoneIntent(number, consent, permission)
                val action = if (consent && permission) Intent.ACTION_CALL else Intent.ACTION_DIAL
                assertEquals(action, intent.action)
                assertEquals("tel", intent.data?.scheme)
                assertEquals("+12025550142", intent.data?.schemeSpecificPart)
            }
        }
    }

    @Test fun shortCodesNeverDirectCall() {
        assertEquals(Intent.ACTION_DIAL, phoneIntent("123", true, true).action)
    }

    @Test fun excludesDialCommandsAndMalformedNumbers() {
        for (invalid in listOf("*123#", "911,23", "123;45", "++12345", "12", "", "tel:5551234")) {
            assertNull(plainNumber(invalid))
        }
    }
}
