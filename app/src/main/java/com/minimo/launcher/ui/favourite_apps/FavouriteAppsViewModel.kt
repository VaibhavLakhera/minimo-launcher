package com.minimo.launcher.ui.favourite_apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.ui.app_list.SearchableApps
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.AppUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FavouriteAppsViewModel @Inject constructor(
    private val appInfoDao: AppInfoDao,
    appUtils: AppUtils,
    preferenceHelper: PreferenceHelper
) : ViewModel() {
    val apps = SearchableApps(
        scope = viewModelScope,
        apps = appInfoDao.getAllNonHiddenAppsFlow()
            .map(appUtils::mapToMainAppInfo)
            .flowOn(Dispatchers.Default),
        preferenceHelper = preferenceHelper,
        appUtils = appUtils,
        isSelected = AppInfo::isFavourite
    )

    fun onToggleFavouriteAppClick(appInfo: AppInfo) {
        viewModelScope.launch {
            appInfoDao.setIndividualFavourite(
                appInfo.itemType,
                appInfo.targetId,
                appInfo.packageName,
                appInfo.userHandle,
                isFavourite = !appInfo.isFavourite
            )
        }
    }
}
