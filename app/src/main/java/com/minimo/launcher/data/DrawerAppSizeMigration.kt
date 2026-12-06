package com.minimo.launcher.data

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.minimo.launcher.utils.Constants

/**
 * Gives the drawer its own app size, spacing and icon size, seeded from what the drawer showed
 * before: the home text size only when "Apply To All Apps" was on (else the fixed default), and the
 * home spacing and icon size, which the drawer always shared.
 *
 * All three drawer keys are written, so the drawer text size key also marks the migration as done
 * and later home changes are never copied again.
 */
object DrawerAppSizeMigration : DataMigration<Preferences> {
    private val KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS =
        booleanPreferencesKey("KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        !currentData.contains(PreferenceHelper.KEY_DRAWER_TEXT_SIZE)

    override suspend fun migrate(currentData: Preferences): Preferences {
        val preferences = currentData.toMutablePreferences()
        val homeTextSize =
            currentData[PreferenceHelper.KEY_HOME_TEXT_SIZE] ?: Constants.DEFAULT_HOME_TEXT_SIZE
        preferences[PreferenceHelper.KEY_DRAWER_TEXT_SIZE] =
            if (currentData[KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS] == true) {
                homeTextSize
            } else {
                Constants.DEFAULT_HOME_TEXT_SIZE
            }
        preferences[PreferenceHelper.KEY_DRAWER_APP_VERTICAL_PADDING] =
            currentData[PreferenceHelper.KEY_HOME_APP_VERTICAL_PADDING]
                ?: Constants.DEFAULT_HOME_VERTICAL_PADDING
        preferences[PreferenceHelper.KEY_DRAWER_APP_ICON_SIZE_PERCENT] =
            currentData[PreferenceHelper.KEY_HOME_APP_ICON_SIZE_PERCENT]
                ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT
        preferences.remove(KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS)
        return preferences.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}
