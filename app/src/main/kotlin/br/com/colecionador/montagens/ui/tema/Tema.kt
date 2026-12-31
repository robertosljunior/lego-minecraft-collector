package br.com.colecionador.montagens.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val CoresClaras = lightColorScheme(
    primary = Color(0xFF2F6B3C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE8CF),
    onPrimaryContainer = Color(0xFF0A2912),
    secondary = Color(0xFF7D4B32),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4DFD3),
    onSecondaryContainer = Color(0xFF30140A),
    tertiary = Color(0xFF775700),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDF9E),
    onTertiaryContainer = Color(0xFF261A00),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFBF8F2),
    onBackground = Color(0xFF1D1B16),
    surface = Color(0xFFFBF8F2),
    onSurface = Color(0xFF1D1B16),
    surfaceVariant = Color(0xFFE8E2D6),
    onSurfaceVariant = Color(0xFF4B463C),
    outline = Color(0xFF7C7669),
    outlineVariant = Color(0xFFCEC6B8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2EA),
    surfaceContainer = Color(0xFFF0ECE3),
    surfaceContainerHigh = Color(0xFFEAE6DD),
    surfaceContainerHighest = Color(0xFFE4E0D7),
    inverseSurface = Color(0xFF32302A),
    inverseOnSurface = Color(0xFFF5F0E7),
    inversePrimary = Color(0xFF9BD4A2),
)

private val CoresEscuras = darkColorScheme(
    primary = Color(0xFF9BD4A2),
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF165228),
    onPrimaryContainer = Color(0xFFB6F1BC),
    secondary = Color(0xFFF0B9A0),
    onSecondary = Color(0xFF4A2110),
    secondaryContainer = Color(0xFF643623),
    onSecondaryContainer = Color(0xFFFFDBCD),
    tertiary = Color(0xFFEFC04A),
    onTertiary = Color(0xFF402D00),
    tertiaryContainer = Color(0xFF5C4200),
    onTertiaryContainer = Color(0xFFFFDF9E),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF14130F),
    onBackground = Color(0xFFE7E2D9),
    surface = Color(0xFF14130F),
    onSurface = Color(0xFFE7E2D9),
    surfaceVariant = Color(0xFF4B463C),
    onSurfaceVariant = Color(0xFFCEC6B8),
    outline = Color(0xFF979083),
    outlineVariant = Color(0xFF4B463C),
    surfaceContainerLowest = Color(0xFF0F0E0A),
    surfaceContainerLow = Color(0xFF1D1B16),
    surfaceContainer = Color(0xFF211F1A),
    surfaceContainerHigh = Color(0xFF2B2A24),
    surfaceContainerHighest = Color(0xFF36342F),
    inverseSurface = Color(0xFFE7E2D9),
    inverseOnSurface = Color(0xFF32302A),
    inversePrimary = Color(0xFF2F6B3C),
)

private val Formas = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

private val Tipografia = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Sem cor dinâmica: a barra de cobertura precisa manter o mesmo significado em qualquer aparelho. */
@Composable
fun TemaMontagens(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (escuro) CoresEscuras else CoresClaras,
        shapes = Formas,
        typography = Tipografia,
        content = conteudo,
    )
}
