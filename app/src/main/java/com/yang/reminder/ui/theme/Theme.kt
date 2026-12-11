package com.yang.reminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 调色板之外的三个「量」：控件填充、卡片、分组底。
 * 组件里不要直接写 hex，取这里，深浅切换才会跟着走。
 */
data class Tones(
    val fill: Color,
    val card: Color,
    val grouped: Color
)

val LocalTones = staticCompositionLocalOf {
    Tones(fill = PaperFill, card = PaperSurface, grouped = PaperBackground)
}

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
    surfaceVariant = PaperFill,
    onSurfaceVariant = PaperInkSoft,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = PaperBackground,
    surfaceContainerHigh = PaperBackground,
    surfaceContainerHighest = PaperFill,
    outline = PaperMuted,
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
    surfaceVariant = InkFill,
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = InkSurface,
    surfaceContainerLow = InkBackground,
    surfaceContainer = InkSurface,
    surfaceContainerHigh = InkSurface,
    surfaceContainerHighest = InkFill,
    outline = InkMuted,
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
    val scheme = if (darkTheme) DarkScheme else LightScheme
    val tones = if (darkTheme) {
        Tones(fill = InkFill, card = InkSurface, grouped = InkBackground)
    } else {
        Tones(fill = PaperFill, card = PaperSurface, grouped = PaperBackground)
    }
    CompositionLocalProvider(LocalTones provides tones) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            content = content
        )
    }
}
