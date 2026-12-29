package com.minimo.launcher.ui.settings.widgets

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.widgets.GridWidget
import com.minimo.launcher.widgets.HomeWidget
import com.minimo.launcher.widgets.MinimoAppWidgetHostView
import com.minimo.launcher.widgets.WidgetRepository
import com.minimo.launcher.widgets.needsConfiguration
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

data class WidgetsState(
    val loaded: Boolean = false,
    val widgets: List<HomeWidget> = emptyList(),
    /** Home shows the widgets with their grid and handles, instead of using them. */
    val editing: Boolean = false,
    val selectedId: Int? = null,
    /** The picker's widget is on Home, so the picker is done. */
    val addCompleted: Boolean = false
) {
    val selected: HomeWidget? get() = widgets.firstOrNull { it.id == selectedId }
}

/** What only an activity can do. */
sealed interface WidgetRequest {
    /** Ask the user to let Minimo show the widget. */
    data class Bind(val intent: Intent) : WidgetRequest

    /** Open the settings of a widget that is being added, or of one already on Home. */
    data class Configure(val appWidgetId: Int, val adding: Boolean) : WidgetRequest

    data object ShowFailure : WidgetRequest
}

/** The widgets on Home. Shared by Home and Settings, so it belongs to the activity. */
@HiltViewModel
class WidgetsViewModel @Inject constructor(
    private val repository: WidgetRepository
) : ViewModel() {
    private val _state = MutableStateFlow(WidgetsState())
    val state: StateFlow<WidgetsState> = _state

    // A channel, so a request made while the activity is being recreated is not lost.
    private val _requests = Channel<WidgetRequest>(Channel.BUFFERED)
    val requests: Flow<WidgetRequest> = _requests.receiveAsFlow()

    // From the tap in the picker until the widget is on Home or given up, including the time
    // another activity asks for access or shows the widget's settings.
    private var adding = false

    // The widget just added, until the list has it. A list from before may still arrive first.
    private var justAddedId: Int? = null

    // The latest layout, until the database reports it back. Older ones may still arrive first.
    private var unsavedLayout: Map<Int, GridWidget> = emptyMap()
    private val saveMutex = Mutex()

    // Set when Home goes out of sight for something started from its edit mode.
    private var keepEditing = false

    private var started = false
    private var listening = false

    init {
        viewModelScope.launch {
            repository.widgets.collect { stored ->
                val widgets = withUnsavedLayout(stored)
                if (widgets.any { it.id == justAddedId }) justAddedId = null
                _state.update { state ->
                    state.copy(
                        loaded = true,
                        widgets = widgets,
                        // Nothing is left to edit once the last one is removed.
                        editing = state.editing && widgets.isNotEmpty(),
                        selectedId = state.selectedId.takeIf { id ->
                            id == justAddedId || widgets.any { it.id == id }
                        }
                    )
                }
                updateListening()
            }
        }
    }

    private fun withUnsavedLayout(stored: List<HomeWidget>): List<HomeWidget> {
        if (stored.all { (unsavedLayout[it.id] ?: it.cells) == it.cells }) {
            unsavedLayout = emptyMap()
            return stored
        }
        return stored.map { it.movedTo(unsavedLayout[it.id]) }
    }

    private fun HomeWidget.movedTo(cells: GridWidget?): HomeWidget =
        if (cells == null) {
            this
        } else {
            copy(
                entity = entity.copy(
                    column = cells.column,
                    row = cells.row,
                    columnSpan = cells.columnSpan,
                    rowSpan = cells.rowSpan
                )
            )
        }

    // Editing

    fun startEditing(selectedId: Int? = null) =
        _state.update { it.copy(editing = true, selectedId = selectedId) }

    fun stopEditing() {
        keepEditing = false
        _state.update { it.copy(editing = false, selectedId = null) }
    }

    fun onHomeResumed() {
        keepEditing = false
    }

    /** A rotation only recreates the activity, so editing goes on after it. */
    fun onHomeStopped(changingConfigurations: Boolean) {
        if (!keepEditing && !changingConfigurations) stopEditing()
    }

    fun onSelect(id: Int?) = _state.update { it.copy(selectedId = id) }

    fun onLayoutChange(layout: List<GridWidget>) {
        val cells = layout.associateBy { it.id }
        unsavedLayout = cells
        // Shown at once: waiting for the database would flash the old layout after each drop.
        _state.update { state ->
            state.copy(
                widgets = state.widgets.map { it.movedTo(cells[it.id]) }
            )
        }
        // One after the other, so an older layout never replaces a newer one.
        viewModelScope.launch { saveMutex.withLock { repository.saveLayout(layout) } }
    }

    fun onRemove(id: Int) {
        viewModelScope.launch { repository.remove(id) }
    }

    fun onReconfigure(id: Int) {
        keepEditing = true
        _requests.trySend(WidgetRequest.Configure(id, adding = false))
    }

    // Adding

    fun onPickerOpen() {
        keepEditing = true
        adding = false
        _state.update { it.copy(addCompleted = false) }
    }

    fun onAdd(info: AppWidgetProviderInfo) {
        if (adding) return
        adding = true
        viewModelScope.launch {
            val id = runCatching { repository.beginAdd(info) }.getOrNull()
            when {
                id == null -> {
                    adding = false
                    _requests.send(WidgetRequest.ShowFailure)
                }

                repository.bind(id, info) -> onBound(id, info)
                else -> _requests.send(WidgetRequest.Bind(repository.bindIntent(id, info)))
            }
        }
    }

    // The pending widget is read back rather than remembered: Minimo's process may have ended
    // while the other activity was in front.

    fun onBindResult(allowed: Boolean) {
        viewModelScope.launch {
            val id = repository.pendingWidgetId()
            if (id == null || !allowed) {
                giveUp(id)
                return@launch
            }
            val info = repository.boundInfo(id)
            if (info != null) onBound(id, info) else onAddFailed(id)
        }
    }

    /** [resultId] is the widget the settings were for, if they say so; they often do not. */
    fun onConfigureResult(accepted: Boolean, resultId: Int?) {
        viewModelScope.launch {
            val id = repository.pendingWidgetId()
            when {
                id == null || !accepted -> giveUp(id)
                // Another widget was set up instead, so this one would stay without its settings.
                resultId != null && resultId != id -> onAddFailed(id)
                else -> complete(id)
            }
        }
    }

    private suspend fun giveUp(id: Int?) {
        if (id != null) repository.remove(id)
        adding = false
    }

    private suspend fun onBound(id: Int, info: AppWidgetProviderInfo) {
        if (info.needsConfiguration) {
            _requests.send(WidgetRequest.Configure(id, adding = true))
        } else {
            complete(id)
        }
    }

    private suspend fun complete(id: Int) {
        justAddedId = id
        val added = repository.completeAdd(id)
        adding = false
        if (added) {
            _state.update { it.copy(addCompleted = true, selectedId = id.takeIf { _ -> it.editing }) }
        } else {
            justAddedId = null
            _requests.send(WidgetRequest.ShowFailure)
        }
    }

    private suspend fun onAddFailed(id: Int) {
        giveUp(id)
        _requests.send(WidgetRequest.ShowFailure)
    }

    fun openConfiguration(activity: Activity, request: WidgetRequest.Configure, requestCode: Int) {
        if (repository.openConfiguration(activity, request.appWidgetId, requestCode)) return
        viewModelScope.launch {
            if (request.adding) {
                onAddFailed(request.appWidgetId)
            } else {
                _requests.send(WidgetRequest.ShowFailure)
            }
        }
    }

    // Showing

    fun onStart() {
        started = true
        updateListening()
    }

    fun onStop() {
        started = false
        updateListening()
    }

    /** Without widgets there is nothing to listen for, so it costs nothing to those who use none. */
    private fun updateListening() {
        val listen = started && _state.value.widgets.isNotEmpty()
        if (listen == listening) return
        listening = listen
        if (listen) repository.startListening() else repository.stopListening()
    }

    fun clearViews() = repository.clearViews()

    fun createView(context: Context, id: Int, info: AppWidgetProviderInfo): MinimoAppWidgetHostView? =
        repository.createView(context, id, info)

    fun reportSize(
        view: AppWidgetHostView, info: AppWidgetProviderInfo, widthDp: Float, heightDp: Float
    ) = repository.reportSize(view, info, widthDp, heightDp)

    suspend fun loadPreview(info: AppWidgetProviderInfo, maxSizePx: Int): Bitmap? =
        repository.loadPreview(info, maxSizePx)
}
