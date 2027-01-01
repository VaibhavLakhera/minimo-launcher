package com.minimo.launcher.ui.change_icon

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchIconsTest {
    private val names = listOf("play_store", "store", "camera_2")

    @Test
    fun wordsMatchHoweverTheNameSeparatesThem() {
        for (search in listOf("play store", "PlayStore", "play_store", " y st ")) {
            assertEquals(search, listOf("play_store"), searchIcons(names, search))
        }
        assertEquals(listOf("play_store", "store"), searchIcons(names, "store"))
        assertEquals(emptyList<String>(), searchIcons(names, "mail"))
    }

    @Test
    fun searchWithoutLettersOrDigitsShowsEverything() {
        assertEquals(names, searchIcons(names, ""))
        assertEquals(names, searchIcons(names, " _"))
    }
}
