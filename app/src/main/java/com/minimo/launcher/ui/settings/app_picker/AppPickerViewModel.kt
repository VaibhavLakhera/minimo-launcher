package com.minimo.launcher.ui.settings.app_picker

import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.ui.app_list.SearchableApps
import com.minimo.launcher.utils.AppUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    appInfoDao: AppInfoDao,
    appUtils: AppUtils,
    preferenceHelper: PreferenceHelper
) : ViewModel() {
    val apps = SearchableApps(
        scope = viewModelScope,
        apps = appInfoDao.getAllAppsFlow()
            .map(appUtils::mapToMainAppInfo)
            .flowOn(Dispatchers.Default),
        preferenceHelper = preferenceHelper,
        appUtils = appUtils
    )

    fun clearSearch() {
        apps.searchState.clearText()
    }
}
