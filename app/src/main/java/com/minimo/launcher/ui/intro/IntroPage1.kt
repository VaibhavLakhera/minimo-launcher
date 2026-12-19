package com.minimo.launcher.ui.intro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.AppButton
import com.minimo.launcher.ui.settings.customisation.components.ToggleItem
import com.minimo.launcher.ui.theme.Dimens

@Composable
internal fun IntroPage1(
    showQuickButtons: Boolean,
    onToggleQuickButtons: () -> Unit,
    onContinueClick: () -> Unit
) {
    Column(
        Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING),
                text = stringResource(R.string.app_name),
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 32.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING),
                text = stringResource(R.string.app_tagline),
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
            HorizontalDivider(
                Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 32.dp)
            )
            ToggleItem(
                title = stringResource(R.string.show_quick_buttons),
                subtitle = stringResource(R.string.show_quick_buttons_intro),
                isChecked = showQuickButtons,
                onToggleClick = onToggleQuickButtons
            )
        }
        AppButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING),
            text = stringResource(R.string.get_started),
            onClick = onContinueClick
        )
    }
}
