package com.minimo.launcher.ui.components

import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.minimo.launcher.ui.theme.Dimens

/**
 * False where sheets may not stay open, such as the launcher layer that has gone behind the other
 * one (Home or the App Drawer). An [AppBottomSheetDialog] there dismisses itself.
 */
val LocalBottomSheetsEnabled = compositionLocalOf { true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheetDialog(
    /** The sheet's title; null shows a drag handle instead of a title row. */
    appName: String?,
    onDismiss: () -> Unit,
    statusBarVisible: Boolean = true,
    navigationBarVisible: Boolean = true,
    useDarkStatusBarIcons: Boolean? = null,
    useDarkNavigationBarIcons: Boolean? = null,
    titleAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalBottomSheetsEnabled.current) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )
    val properties =
        if (useDarkStatusBarIcons != null && useDarkNavigationBarIcons != null) {
            ModalBottomSheetProperties(
                isAppearanceLightStatusBars = useDarkStatusBarIcons,
                isAppearanceLightNavigationBars = useDarkNavigationBarIcons
            )
        } else {
            ModalBottomSheetDefaults.properties
        }

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        // A tall sheet, such as one on a phone in landscape, stops below the status bar and a top
        // cutout instead of running under them. Hidden bars take no space.
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
        ),
        // In the sheet's own slot, which gives it the dismiss action for accessibility services.
        dragHandle = if (appName == null) {
            { BottomSheetDefaults.DragHandle() }
        } else {
            null
        },
        properties = properties
    ) {
        ApplyBottomSheetWindowPreferences(
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible
        )

        if (appName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        vertical = 24.dp,
                        horizontal = Dimens.APP_HORIZONTAL_SPACING
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = appName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (titleAction != null) {
                    Spacer(Modifier.width(16.dp))
                    titleAction()
                }
            }
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))
        }
        content()
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
private fun ApplyBottomSheetWindowPreferences(
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean
) {
    val view = LocalView.current
    SideEffect {
        val window = ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))
            ?.window ?: return@SideEffect

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val insetsController = WindowCompat.getInsetsController(window, view)
        if (!statusBarVisible || !navigationBarVisible) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        if (statusBarVisible) {
            insetsController.show(WindowInsetsCompat.Type.statusBars())
        } else {
            insetsController.hide(WindowInsetsCompat.Type.statusBars())
        }

        if (navigationBarVisible) {
            insetsController.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            insetsController.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }
}
