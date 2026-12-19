package com.minimo.launcher.data

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IntroTest {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val helper by lazy {
        PreferenceHelper(PreferenceDataStoreFactory.create(scope = scope) {
            temp.root.resolve("intro.preferences_pb")
        })
    }

    @After fun tearDown() = scope.cancel()

    @Test fun continueWithoutButtons() = runBlocking {
        helper.completeIntro(showQuickButtons = false)
        assertTrue(helper.observe(Prefs.introCompleted).first())
        assertFalse(helper.getHomePreferencesFlow().first().showQuickButtons)
        assertFalse(helper.getCustomisationPreferencesFlow().first().home.showQuickButtons)
    }

    @Test fun optInAndHideWithoutLosingAssignments() = runBlocking {
        helper.completeIntro(showQuickButtons = true)
        assertTrue(helper.getHomePreferencesFlow().first().showQuickButtons)
        helper.set(Prefs.quickButtons.first(), "saved-action")
        helper.set(Prefs.showQuickButtons, false)
        assertFalse(helper.getHomePreferencesFlow().first().showQuickButtons)
        helper.set(Prefs.showQuickButtons, true)
        assertEquals("saved-action", helper.getHomePreferencesFlow().first().quickButtons.first())
    }

    @Test fun existingUsersDoNotGetButtonsUntilTheyOptIn() = runBlocking {
        helper.set(Prefs.introCompleted, true)
        assertFalse(helper.getHomePreferencesFlow().first().showQuickButtons)
        helper.set(Prefs.showQuickButtons, true)
        assertTrue(helper.getHomePreferencesFlow().first().showQuickButtons)
    }
}
