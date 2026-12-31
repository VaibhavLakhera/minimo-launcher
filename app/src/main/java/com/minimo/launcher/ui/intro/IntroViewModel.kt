package com.minimo.launcher.ui.intro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.usecase.UpdateAllAppsUseCase
import com.minimo.launcher.data.usecase.UpdateAllShortcutsUseCase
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
class IntroViewModel @Inject constructor(
    private val updateAllAppsUseCase: UpdateAllAppsUseCase,
    private val updateAllShortcutsUseCase: UpdateAllShortcutsUseCase,
    private val appInfoDao: AppInfoDao,
    appUtils: AppUtils,
    private val preferenceHelper: PreferenceHelper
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

    init {
        viewModelScope.launch {
            updateAllAppsUseCase.invoke()
        }

        viewModelScope.launch {
            updateAllShortcutsUseCase.invoke()
        }
    }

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

    fun setIntroCompleted() {
        viewModelScope.launch {
            preferenceHelper.setIsIntroCompleted(true)
        }
    }
}
