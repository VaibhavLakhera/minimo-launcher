package com.minimo.launcher.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.minimo.launcher.data.entities.WidgetEntity
import com.minimo.launcher.widgets.GridWidget
import kotlinx.coroutines.flow.Flow

@Dao
interface WidgetDao {
    @Query("SELECT * FROM widgetEntity WHERE is_pending = 0 ORDER BY grid_row, grid_column")
    fun observeWidgets(): Flow<List<WidgetEntity>>

    @Query("SELECT * FROM widgetEntity")
    suspend fun getAll(): List<WidgetEntity>

    @Query("SELECT * FROM widgetEntity WHERE is_pending = 1")
    suspend fun getPending(): List<WidgetEntity>

    @Upsert
    suspend fun upsert(widget: WidgetEntity)

    @Query("UPDATE widgetEntity SET grid_column = :column, grid_row = :row, column_span = :columnSpan, row_span = :rowSpan WHERE app_widget_id = :id")
    suspend fun updatePosition(id: Int, column: Int, row: Int, columnSpan: Int, rowSpan: Int)

    /** Saves a whole layout at once, so widgets never overlap in between. */
    @Transaction
    suspend fun updateLayout(widgets: List<GridWidget>) {
        widgets.forEach { updatePosition(it.id, it.column, it.row, it.columnSpan, it.rowSpan) }
    }

    /** Saves [widget] along with the cells [widgets] gives it and the others. */
    @Transaction
    suspend fun upsertInLayout(widget: WidgetEntity, widgets: List<GridWidget>) {
        upsert(widget)
        updateLayout(widgets)
    }

    @Query("DELETE FROM widgetEntity WHERE app_widget_id = :id")
    suspend fun delete(id: Int)
}
