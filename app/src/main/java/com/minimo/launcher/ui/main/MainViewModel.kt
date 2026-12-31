package com.minimo.launcher.ui.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.CustomFonts
import com.minimo.launcher.data.FontUse
import com.minimo.launcher.data.MainPreferences
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.utils.HomePressedNotifier
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferenceHelper: PreferenceHelper,
    private val homePressedNotifier: HomePressedNotifier,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _preferences = MutableStateFlow<MainPreferences?>(null)

    /** Null until the saved settings are loaded. */
    val preferences: StateFlow<MainPreferences?> = _preferences

    init {
        viewModelScope.launch {
            preferenceHelper.getMainPreferencesFlow()
                .collect { prefs ->
                    // Load a custom font before publishing it so the first frame already uses it.
                    CustomFonts.activate(context, FontUse.App, prefs.fontPreference)
                    _preferences.value = prefs
                }
        }
    }

    fun onHomeButtonPressed(fromAnotherApp: Boolean) {
        homePressedNotifier.notifyHomePressed(fromAnotherApp)
    }

    fun getHomePressedNotifier() = homePressedNotifier
}
