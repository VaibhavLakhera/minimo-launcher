package com.minimo.launcher.data.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** An app widget on Home and where it sits in the widget grid. */
@Entity(tableName = "widgetEntity")
data class WidgetEntity(
    @PrimaryKey @ColumnInfo(name = "app_widget_id") val appWidgetId: Int,
    /** The provider's flattened ComponentName. */
    val provider: String,
    @ColumnInfo(name = "user_handle") val userHandle: Int,
    @ColumnInfo(name = "grid_column") val column: Int,
    @ColumnInfo(name = "grid_row") val row: Int,
    @ColumnInfo(name = "column_span") val columnSpan: Int,
    @ColumnInfo(name = "row_span") val rowSpan: Int,
    /**
     * Still being bound or configured in another activity. Saved, so that an add survives Minimo's
     * process ending behind that activity.
     */
    @ColumnInfo(name = "is_pending", defaultValue = "0") val isPending: Boolean = false
)
