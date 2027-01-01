package com.minimo.launcher.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.minimo.launcher.data.entities.AppInfoEntity
import com.minimo.launcher.data.entities.AppItemTypeConverter
import com.minimo.launcher.data.entities.FolderEntity
import com.minimo.launcher.data.entities.WidgetEntity

@Database(
    entities = [AppInfoEntity::class, FolderEntity::class, WidgetEntity::class],
    version = 11,
    autoMigrations = [
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11)
    ]
)
@TypeConverters(AppItemTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appInfoDao(): AppInfoDao
    abstract fun folderDao(): FolderDao
    abstract fun widgetDao(): WidgetDao
}
