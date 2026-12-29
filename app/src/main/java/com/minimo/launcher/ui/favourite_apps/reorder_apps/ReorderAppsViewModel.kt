package com.minimo.launcher.ui.favourite_apps.reorder_apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.entities.AppOrderUpdate
import com.minimo.launcher.utils.AppUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class ReorderAppsViewModel @Inject constructor(
    private val appUtils: AppUtils,
    private val appInfoDao: AppInfoDao
) : ViewModel() {
    private val _state = MutableStateFlow(ReorderAppsState())
    val state: StateFlow<ReorderAppsState> = _state

    private var firstResultReceived = false

    init {
        viewModelScope.launch {
            appInfoDao.getFavouriteAppsFlow()
                .collect { appList ->
                    val apps =
                        withContext(Dispatchers.Default) { appUtils.mapToMainAppInfo(appList) }
                    _state.update {
                        _state.value.copy(
                            apps = apps
                        )
                    }

                    // In rare scenario, due to package change notifier, order index changes to some incorrect value and needs to be fixed.
                    if (!firstResultReceived) {
                        firstResultReceived = true
                        if (isCorrectOrderIndex(apps).not()) {
                            saveOrder(apps)
                        }
                    }
                }
        }
    }

    private fun isCorrectOrderIndex(apps: List<AppInfo>): Boolean {
        for (index in apps.indices) {
            if (apps[index].orderIndex != index + 1) {
                return false
            }
        }
        return true
    }

    /** Saves the order the apps were dragged into, given as their ids. */
    fun onAppsReordered(ids: List<String>) {
        val positions = ids.withIndex().associate { (index, id) -> id to index }
        val current = _state.value.apps
        // Apps may have been added or removed during the drag: new ones stay last.
        val apps = current.sortedBy { positions[it.id] ?: Int.MAX_VALUE }
            .mapIndexed { index, app -> app.copy(orderIndex = index + 1) }
        if (apps == current) return
        _state.update { it.copy(apps = apps) }
        saveOrder(apps)
    }

    private fun saveOrder(apps: List<AppInfo>) {
        val updates = apps.mapIndexed { index, app ->
            AppOrderUpdate(
                packageName = app.packageName,
                itemType = app.itemType,
                targetId = app.targetId,
                userHandle = app.userHandle,
                orderIndex = index + 1
            )
        }
        viewModelScope.launch {
            appInfoDao.updateAppOrder(updates)
        }
    }
}
