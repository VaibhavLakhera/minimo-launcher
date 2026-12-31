package com.minimo.launcher.ui.hidden_apps

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.R
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.usecase.AddUpdateAppsUseCase
import com.minimo.launcher.ui.app_list.SearchableApps
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.AppUtils
import com.minimo.launcher.utils.PrivateSpaceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HiddenAppsViewModel @Inject constructor(
    @ApplicationContext private val applicationContext: Context,
    private val appInfoDao: AppInfoDao,
    appUtils: AppUtils,
    preferenceHelper: PreferenceHelper,
    privateSpaceManager: PrivateSpaceManager,
    private val addUpdateAppsUseCase: AddUpdateAppsUseCase
) : ViewModel() {
    val apps = SearchableApps(
        scope = viewModelScope,
        apps = combine(
            appInfoDao.getAllNonFavouriteAppsFlow(),
            privateSpaceManager.loadedState
        ) { appInfoList, privateSpace ->
            // Private space apps can only be hidden or unhidden while it is unlocked.
            appUtils.mapToAppInfo(appInfoList, privateSpaceState = privateSpace)
                .filter { !it.isPrivateSpace || privateSpace.isUnlocked }
        }.flowOn(Dispatchers.Default),
        preferenceHelper = preferenceHelper,
        appUtils = appUtils,
        isSelected = AppInfo::isHidden
    )

    fun onToggleHiddenAppClick(appInfo: AppInfo) {
        viewModelScope.launch {
            if (appInfo.isHidden) {
                appInfoDao.removeAppFromHidden(
                    appInfo.itemType,
                    appInfo.targetId,
                    appInfo.packageName,
                    appInfo.userHandle
                )
            } else {
                appInfoDao.addAppToHiddenTransaction(
                    appInfo.itemType,
                    appInfo.targetId,
                    appInfo.packageName,
                    appInfo.userHandle
                )
            }
        }
    }

    fun onAppLaunchFailed(app: AppInfo) {
        Toast.makeText(applicationContext, R.string.app_launch_failed, Toast.LENGTH_SHORT).show()
        viewModelScope.launch {
            addUpdateAppsUseCase.resyncAfterFailedLaunch(app.packageName, app.userHandle)
        }
    }
}
