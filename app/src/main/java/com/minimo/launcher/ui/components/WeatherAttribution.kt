package com.minimo.launcher.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R

private const val OPEN_METEO_NAME = "Open-Meteo.com"
private const val OPEN_METEO_URL = "https://open-meteo.com/"

/** Open-Meteo's data is CC BY 4.0, so it is credited wherever it is shown. */
@Composable
fun WeatherAttribution(modifier: Modifier = Modifier) {
    val text = stringResource(R.string.weather_attribution)
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, linkColor) {
        val start = text.indexOf(OPEN_METEO_NAME).takeIf { it >= 0 }
        buildAnnotatedString {
            val link = LinkAnnotation.Url(
                url = OPEN_METEO_URL,
                styles = TextLinkStyles(SpanStyle(color = linkColor))
            )
            if (start == null) {
                withLink(link) { append(text) }
            } else {
                append(text.substring(0, start))
                withLink(link) { append(OPEN_METEO_NAME) }
                append(text.substring(start + OPEN_METEO_NAME.length))
            }
        }
    }
    Text(
        text = annotated,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth()
    )
}
