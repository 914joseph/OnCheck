package com.oncheck.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors =
    lightColorScheme(
        primary = OnCheckBlue,
        secondary = OnCheckBlue,
        tertiary = OnCheckLightBlue,
    )

private val DarkColors =
    darkColorScheme(
        primary = OnCheckDarkBlue,
        secondary = OnCheckDarkBlue,
        tertiary = OnCheckBlue,
    )

@Composable
fun OnCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
