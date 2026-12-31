package com.minimo.launcher.data.usecase

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.minimo.launcher.data.entities.AppInfoEntity
import com.minimo.launcher.data.entities.AppItemType
import com.minimo.launcher.utils.InstalledShortcut
import com.minimo.launcher.utils.ShortcutInventory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShortcutSyncTest {
    @Test
    fun unchangedShortcutsAreNotWritten() {
        val result = sync(listOf(installed("a", "Chat")), listOf(saved("a", "Chat", "My chat")))
        assertFalse(result.hasChanges)
    }

    @Test
    fun aNewLabelIsWrittenAndKeepsTheUsersName() {
        val result = sync(listOf(installed("a", "Talk")), listOf(saved("a", "Chat", "My chat")))
        assertEquals(listOf(saved("a", "Talk", "My chat")), result.updates)
    }

    @Test
    fun aNameEqualToTheLabelIsCleared() {
        val result = sync(listOf(installed("a", "Chat")), listOf(saved("a", "Chat", "Chat")))
        assertEquals(listOf(saved("a", "Chat", "")), result.updates)
    }

    @Test
    fun addedAndRemovedShortcutsAreChanges() {
        val result = sync(listOf(installed("b", "New")), listOf(saved("a", "Old", "")))
        assertEquals(listOf(saved("b", "New", "")), result.additions)
        assertEquals(listOf(saved("a", "Old", "")), result.deletions)
    }

    private fun sync(installed: List<InstalledShortcut>, saved: List<AppInfoEntity>) =
        syncPinnedShortcuts(ShortcutInventory(installed, setOf(0), setOf(0)), saved)!!

    private fun installed(id: String, name: String) = InstalledShortcut(name, "p", id, 0)

    private fun saved(id: String, name: String, alternateName: String) = AppInfoEntity(
        packageName = "p",
        itemType = AppItemType.SHORTCUT,
        targetId = id,
        userHandle = 0,
        appName = name,
        alternateAppName = alternateName,
        isFavourite = false,
        isHidden = false,
        orderIndex = 0
    )
}
