package com.minimo.launcher.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.minimo.launcher.data.entities.WidgetEntity
import com.minimo.launcher.widgets.GridWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetDaoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun pendingWidgetsStayOffHomeUntilCompleted() = runBlocking {
        withDatabase { dao ->
            dao.upsert(widget(1))
            dao.upsert(widget(2).copy(isPending = true))
            assertEquals(listOf(1), dao.observeWidgets().first().map { it.appWidgetId })
            assertEquals(listOf(2), dao.getPending().map { it.appWidgetId })

            dao.upsert(widget(2).copy(row = 3))
            assertEquals(listOf(1, 2), dao.observeWidgets().first().map { it.appWidgetId })
            assertTrue(dao.getPending().isEmpty())
        }
    }

    @Test
    fun layoutUpdateChangesOnlyTheCells() = runBlocking {
        withDatabase { dao ->
            dao.upsert(widget(1))
            dao.upsert(widget(2))
            dao.updateLayout(listOf(GridWidget(1, 2, 3, 4, 5)))
            assertEquals(
                setOf(
                    widget(1).copy(column = 2, row = 3, columnSpan = 4, rowSpan = 5), widget(2)
                ),
                dao.getAll().toSet()
            )
            dao.delete(1)
            assertEquals(listOf(widget(2)), dao.getAll())
        }
    }

    @Test
    fun aCompletedWidgetIsSavedWithTheWholeLayout() = runBlocking {
        withDatabase { dao ->
            dao.upsert(widget(1).copy(row = 4))
            dao.upsert(widget(2).copy(isPending = true))
            dao.upsertInLayout(
                widget(2), listOf(GridWidget(1, 0, 0, 4, 2), GridWidget(2, 0, 2, 8, 3))
            )
            assertEquals(
                listOf(widget(1), widget(2).copy(row = 2, columnSpan = 8, rowSpan = 3)),
                dao.observeWidgets().first()
            )
        }
    }

    @Test
    fun upgradeFromVersion8KeepsAppsAndFolders() = runBlocking {
        val name = "widget-migration-test"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            VERSION_8_SCHEMA.forEach(db::execSQL)
            db.execSQL("INSERT INTO folderEntity (id, name, normalized_name) VALUES ('f', 'Work', 'work')")
            db.execSQL(
                "INSERT INTO appInfoEntity (package_name, item_type, target_id, user_handle, app_name, alternate_app_name, is_favourite, is_hidden, order_index, launch_delay_seconds, folder_id) " +
                        "VALUES ('a.b', 'APP', 'a.b.Main', 0, 'App', '', 1, 0, 0, 0, 'f')"
            )
            db.version = 8
        }
        // No destructive fallback here, so a failed migration throws.
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val folder = database.folderDao().getFolders().single()
            assertEquals("Work", folder.name)
            assertEquals("", folder.customIcon)
            assertEquals("App", database.appInfoDao().getAllAppsFlow().first().single().appName)
            assertTrue(database.widgetDao().getAll().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    private suspend fun withDatabase(block: suspend (WidgetDao) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            block(database.widgetDao())
        } finally {
            database.close()
        }
    }

    private fun widget(id: Int) = WidgetEntity(
        appWidgetId = id, provider = "a.b/.Widget", userHandle = 0,
        column = 0, row = 0, columnSpan = 4, rowSpan = 2
    )

    private companion object {
        // From schemas/8.json.
        val VERSION_8_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `folderEntity` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `normalized_name` TEXT NOT NULL, `is_favourite` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_folderEntity_normalized_name` ON `folderEntity` (`normalized_name`)",
            "CREATE TABLE IF NOT EXISTS `appInfoEntity` (`package_name` TEXT NOT NULL, `item_type` TEXT NOT NULL, `target_id` TEXT NOT NULL, `user_handle` INTEGER NOT NULL, `app_name` TEXT NOT NULL, `alternate_app_name` TEXT NOT NULL DEFAULT '', `is_favourite` INTEGER NOT NULL DEFAULT 0, `is_hidden` INTEGER NOT NULL DEFAULT 0, `order_index` INTEGER NOT NULL DEFAULT 0, `launch_delay_seconds` INTEGER NOT NULL DEFAULT 0, `folder_id` TEXT DEFAULT NULL, PRIMARY KEY(`package_name`, `item_type`, `target_id`, `user_handle`), FOREIGN KEY(`folder_id`) REFERENCES `folderEntity`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_appInfoEntity_folder_id` ON `appInfoEntity` (`folder_id`)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '2c6d0d6168e355271cb7108096d6ec66')"
        )
    }
}
