package com.minimo.launcher.data

import com.minimo.launcher.ui.entities.AppPreferenceTarget
import com.minimo.launcher.ui.entities.toAppPreferenceTarget

private const val ALL_FOLDERS = "folders"
private const val FOLDER_PREFIX = "folder:"

/** What a [CustomIcon] is chosen for. [value] names it in the route of the Change Icon screen. */
sealed interface IconTarget {
    val value: String

    data class App(val app: AppPreferenceTarget) : IconTarget {
        override val value get() = app.preferenceValue
    }

    data class Folder(val id: String) : IconTarget {
        override val value get() = "$FOLDER_PREFIX$id"
    }

    /** The default of every folder that has no icon of its own. */
    data object AllFolders : IconTarget {
        override val value get() = ALL_FOLDERS
    }

    companion object {
        fun parse(value: String): IconTarget? = when {
            value == ALL_FOLDERS -> AllFolders
            value.startsWith(FOLDER_PREFIX) -> Folder(value.removePrefix(FOLDER_PREFIX))
            else -> value.toAppPreferenceTarget()?.let(::App)
        }
    }
}
