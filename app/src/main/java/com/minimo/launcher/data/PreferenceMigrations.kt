package com.minimo.launcher.data

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.minimo.launcher.ui.theme.ThemeMode
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.HomeTimeFormat

object PreferenceMigrations {
    /** Seeds the drawer's horizontal alignment from Home's, which the drawer shared before. */
    private val DRAWER_ALIGNMENT = object : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean =
            currentData[Prefs.homeAppsAlignmentHorizontal.key] != null &&
                    currentData[Prefs.drawerAppsAlignmentHorizontal.key] == null

        override suspend fun migrate(currentData: Preferences): Preferences {
            val preferences = currentData.toMutablePreferences()
            val homeAlignment = currentData[Prefs.homeAppsAlignmentHorizontal.key]
            if (homeAlignment != null) {
                preferences[Prefs.drawerAppsAlignmentHorizontal.key] = homeAlignment
            }
            return preferences.toPreferences()
        }

        override suspend fun cleanUp() = Unit
    }

    /**
     * Moves the old "24 Hour Format" toggle to the Time Format setting and deletes the toggle's
     * key, so it runs once. On becomes 24-Hour; off writes nothing, so the 12-Hour default applies.
     */
    private val TIME_FORMAT = object : DataMigration<Preferences> {
        private val KEY_TWENTY_FOUR_HOUR_FORMAT =
            booleanPreferencesKey("KEY_TWENTY_FOUR_HOUR_FORMAT")

        override suspend fun shouldMigrate(currentData: Preferences): Boolean =
            currentData.contains(KEY_TWENTY_FOUR_HOUR_FORMAT)

        override suspend fun migrate(currentData: Preferences): Preferences {
            val preferences = currentData.toMutablePreferences()
            if (preferences[KEY_TWENTY_FOUR_HOUR_FORMAT] == true) {
                preferences[Prefs.timeFormat.key] = HomeTimeFormat.TwentyFourHour.name
            }
            preferences.remove(KEY_TWENTY_FOUR_HOUR_FORMAT)
            return preferences.toPreferences()
        }

        override suspend fun cleanUp() = Unit
    }

    /**
     * Gives the drawer its own app size, spacing and icon size, seeded from what the drawer showed
     * before: the home text size only when "Apply To All Apps" was on (else the fixed default),
     * and the home spacing and icon size, which the drawer always shared.
     *
     * All three drawer keys are written, so the drawer text size key also marks the migration as
     * done and later home changes are never copied again.
     */
    private val DRAWER_APP_SIZE = object : DataMigration<Preferences> {
        private val KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS =
            booleanPreferencesKey("KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS")

        override suspend fun shouldMigrate(currentData: Preferences): Boolean =
            !currentData.contains(Prefs.drawerTextSize.key)

        override suspend fun migrate(currentData: Preferences): Preferences {
            val preferences = currentData.toMutablePreferences()
            val homeTextSize =
                currentData[Prefs.homeTextSize.key] ?: Constants.DEFAULT_HOME_TEXT_SIZE
            preferences[Prefs.drawerTextSize.key] =
                if (currentData[KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS] == true) {
                    homeTextSize
                } else {
                    Constants.DEFAULT_HOME_TEXT_SIZE
                }
            preferences[Prefs.drawerAppVerticalPadding.key] =
                currentData[Prefs.homeAppVerticalPadding.key]
                    ?: Constants.DEFAULT_HOME_VERTICAL_PADDING
            preferences[Prefs.drawerAppIconSizePercent.key] =
                currentData[Prefs.homeAppIconSizePercent.key]
                    ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT
            preferences.remove(KEY_APPLY_HOME_APP_SIZE_TO_ALL_APPS)
            return preferences.toPreferences()
        }

        override suspend fun cleanUp() = Unit
    }

    /**
     * Black used to be a theme mode. It is now Dark with the Black Theme switch on, so the old
     * value is rewritten that way: the screen looks the same and the switch can be turned off.
     */
    private val BLACK_THEME = object : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean =
            currentData[Prefs.themeMode.key] == "Black"

        override suspend fun migrate(currentData: Preferences): Preferences {
            val preferences = currentData.toMutablePreferences()
            Prefs.themeMode.write(preferences, ThemeMode.Dark)
            Prefs.blackTheme.write(preferences, true)
            return preferences.toPreferences()
        }

        override suspend fun cleanUp() = Unit
    }

    /** Every preference migration, in the order DataStore runs them before the first read. */
    val ALL: List<DataMigration<Preferences>> = listOf(
        DRAWER_ALIGNMENT,
        TIME_FORMAT,
        DRAWER_APP_SIZE,
        BLACK_THEME
    )
}
