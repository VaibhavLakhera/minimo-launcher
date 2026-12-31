package com.minimo.launcher.ui.app_list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.ToggleAppItem
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.badgeRes

/** A searchable list with a switch for each app, and a menu to list only the selected ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToggleAppsScreen(
    title: String,
    selectedOnlyLabel: String,
    apps: SearchableApps,
    state: SearchableAppsState,
    isSelected: (AppInfo) -> Boolean,
    onToggleClick: (AppInfo) -> Unit,
    onBackClick: () -> Unit,
    onLongClick: ((AppInfo) -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    bottomContent: @Composable () -> Unit = {}
) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    val onToggleSelectedOnly = {
        showMenu = false
        apps.toggleSelectedOnly()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    actions()

                    Box {
                        IconButton(onClick = { showMenu = !showMenu }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_more_vert),
                                contentDescription = null
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clickable(onClick = onToggleSelectedOnly)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(text = selectedOnlyLabel, fontSize = 18.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = state.showSelectedOnly,
                                    onCheckedChange = { onToggleSelectedOnly() }
                                )
                            }
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            AppSearchBar(state.searchPreferences, apps.searchState)
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 20.dp)
            ) {
                items(items = state.shownApps, key = { it.id }) { appInfo ->
                    ToggleAppItem(
                        modifier = Modifier.animateItem(),
                        appName = appInfo.name,
                        isChecked = isSelected(appInfo),
                        badgeRes = appInfo.profileType.badgeRes,
                        onToggleClick = { onToggleClick(appInfo) },
                        onLongClick = onLongClick?.let { { it(appInfo) } }
                    )
                }
            }
            bottomContent()
        }
    }
}
