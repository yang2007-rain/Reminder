package com.yang.reminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightScheme = lightColorScheme(
    primary = PaperInk,
    onPrimary = PaperSurface,
    primaryContainer = PaperHairline,
    onPrimaryContainer = PaperInk,
    secondary = PaperInkSoft,
    onSecondary = PaperSurface,
    secondaryContainer = PaperHairline,
    onSecondaryContainer = PaperInk,
    tertiary = PaperInkSoft,
    surfaceTint = PaperInk,
    background = PaperBackground,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperBackground,
    onSurfaceVariant = PaperInkSoft,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = PaperBackground,
    surfaceContainerHigh = PaperBackground,
    surfaceContainerHighest = PaperBackground,
    outline = PaperHairline,
    outlineVariant = PaperHairline,
    error = PaperUrgent,
    onError = PaperSurface,
    errorContainer = PaperSurface,
    onErrorContainer = PaperUrgent
)

private val DarkScheme = darkColorScheme(
    primary = InkInk,
    onPrimary = InkBackground,
    primaryContainer = InkHairline,
    onPrimaryContainer = InkInk,
    secondary = InkSoft,
    onSecondary = InkBackground,
    secondaryContainer = InkHairline,
    onSecondaryContainer = InkInk,
    tertiary = InkSoft,
    surfaceTint = InkInk,
    background = InkBackground,
    onBackground = InkInk,
    surface = InkSurface,
    onSurface = InkInk,
    surfaceVariant = InkBackground,
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = InkSurface,
    surfaceContainerLow = InkBackground,
    surfaceContainer = InkSurface,
    surfaceContainerHigh = InkSurface,
    surfaceContainerHighest = InkSurface,
    outline = InkHairline,
    outlineVariant = InkHairline,
    error = InkUrgent,
    onError = InkBackground,
    errorContainer = InkSurface,
    onErrorContainer = InkUrgent
)

/**
 * 刻意关闭动态取色（Monet）：极简风格只允许一套黑白灰，
 * 系统壁纸带来的彩色会破坏层级。
 */
@Composable
fun ReminderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = Typography,
        content = content
    )
}
