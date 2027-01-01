package com.minimo.launcher.utils

import android.content.ComponentName
import android.util.DisplayMetrics
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The test app itself is the icon pack, see appfilter.xml and drawable.xml in its resources. */
@RunWith(AndroidJUnit4::class)
class IconPackRepositoryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val pack = instrumentation.context.packageName
    private val repository = IconPackRepository(instrumentation.targetContext)

    @Test
    fun iconsOfTheAppComeFirstThenThePickerListWithoutRepeatsOrMissingOnes() = runBlocking {
        assertEquals(
            listOf("pack_red", "pack_blue", "pack_green"),
            repository.iconNames(pack, ComponentName("com.browser", "com.browser.Main"))
        )
        assertEquals(
            listOf("pack_blue", "pack_red", "pack_green"),
            repository.iconNames(pack, ComponentName("com.browser", "com.browser.Private"))
        )
        assertEquals(
            listOf("pack_green", "pack_blue"),
            repository.iconNames(pack, ComponentName("com.unknown", "com.unknown.Main"))
        )
        // Folders have no app to look for.
        assertEquals(listOf("pack_green", "pack_blue"), repository.iconNames(pack, null))
    }

    @Test
    fun drawableIsFoundByNameOnlyInAnInstalledPack() {
        val density = DisplayMetrics.DENSITY_XXHIGH
        assertNotNull(repository.drawable(pack, "pack_green", density))
        assertNull(repository.drawable(pack, "pack_missing", density))
        assertNull(repository.drawable("com.minimo.not.installed", "pack_green", density))
    }
}
