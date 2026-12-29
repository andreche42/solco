package io.github.andreche42.solco.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

/** Before Android 12 there are no colors to take from the wallpaper: these are the ones of the icon. */
private val warmLight = lightColorScheme(
    primary = Color(0xFF9A4522), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF), onPrimaryContainer = Color(0xFF380D00),
    secondary = Color(0xFF77574C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBCF), onSecondaryContainer = Color(0xFF2C160D),
    tertiary = Color(0xFF695E2F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF2E2A7), onTertiaryContainer = Color(0xFF221B00),
    background = Color(0xFFFFF8F6), onBackground = Color(0xFF231A16),
    surface = Color(0xFFFFF8F6), onSurface = Color(0xFF231A16),
    surfaceVariant = Color(0xFFF5DED6), onSurfaceVariant = Color(0xFF53433E),
    outline = Color(0xFF85736D), outlineVariant = Color(0xFFD8C2BB),
    inverseSurface = Color(0xFF392E2A), inverseOnSurface = Color(0xFFFFEDE7), inversePrimary = Color(0xFFFFB59A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainer = Color(0xFFFCEAE4), surfaceContainerHigh = Color(0xFFF7E4DE),
    surfaceContainerHighest = Color(0xFFF1DFD9), surfaceBright = Color(0xFFFFF8F6), surfaceDim = Color(0xFFE8D6D0),
    surfaceTint = Color(0xFF9A4522),
)

private val warmDark = darkColorScheme(
    primary = Color(0xFFFFB59A), onPrimary = Color(0xFF5B1B00),
    primaryContainer = Color(0xFF7B2F0D), onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFE7BDAF), onSecondary = Color(0xFF442A21),
    secondaryContainer = Color(0xFF5D4036), onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFFD5C68E), onTertiary = Color(0xFF393005),
    tertiaryContainer = Color(0xFF50461A), onTertiaryContainer = Color(0xFFF2E2A7),
    background = Color(0xFF1A110F), onBackground = Color(0xFFF1DFD9),
    surface = Color(0xFF1A110F), onSurface = Color(0xFFF1DFD9),
    surfaceVariant = Color(0xFF53433E), onSurfaceVariant = Color(0xFFD8C2BB),
    outline = Color(0xFFA08D86), outlineVariant = Color(0xFF53433E),
    inverseSurface = Color(0xFFF1DFD9), inverseOnSurface = Color(0xFF392E2A), inversePrimary = Color(0xFF9A4522),
    surfaceContainerLowest = Color(0xFF140C0A), surfaceContainerLow = Color(0xFF231A16),
    surfaceContainer = Color(0xFF271E1A), surfaceContainerHigh = Color(0xFF322824),
    surfaceContainerHighest = Color(0xFF3D322F), surfaceBright = Color(0xFF423733), surfaceDim = Color(0xFF1A110F),
    surfaceTint = Color(0xFFFFB59A),
)

private val type = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun SolcoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    MaterialTheme(
        colorScheme = when {
            Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
            Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
            dark -> warmDark
            else -> warmLight
        },
        typography = type,
        content = content,
    )
}
