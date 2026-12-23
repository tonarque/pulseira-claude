package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.Nivel
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.TipoEtapa

private val Escuro = darkColorScheme(
    primary = Color(0xFF5FD4C8), onPrimary = Color(0xFF00332F), primaryContainer = Color(0xFF134640), onPrimaryContainer = Color(0xFFB5F2EA),
    secondaryContainer = Color(0xFF23393A), onSecondaryContainer = Color(0xFFD3ECEA),
    background = Color(0xFF0C1114), onBackground = Color(0xFFE8EDEF), surface = Color(0xFF0C1114), onSurface = Color(0xFFE8EDEF),
    surfaceVariant = Color(0xFF222B30), onSurfaceVariant = Color(0xFFA5B1B7), outline = Color(0xFF6F7C83), outlineVariant = Color(0xFF2C373C),
    surfaceContainerLowest = Color(0xFF080C0E), surfaceContainerLow = Color(0xFF141B1F), surfaceContainer = Color(0xFF161E22), surfaceContainerHigh = Color(0xFF1D262B), surfaceContainerHighest = Color(0xFF263136),
    error = Color(0xFFFFB3AB), errorContainer = Color(0xFF6B1F1B), onErrorContainer = Color(0xFFFFDAD5),
)

private val Claro = lightColorScheme(
    primary = Color(0xFF0B6A62), onPrimary = Color.White, primaryContainer = Color(0xFFBDEFE8), onPrimaryContainer = Color(0xFF00332F),
    secondaryContainer = Color(0xFFD5EAE7), onSecondaryContainer = Color(0xFF12312F),
    background = Color(0xFFF2F5F5), onBackground = Color(0xFF151B1D), surface = Color(0xFFF2F5F5), onSurface = Color(0xFF151B1D),
    surfaceVariant = Color(0xFFDFE6E7), onSurfaceVariant = Color(0xFF4F5B60), outline = Color(0xFF758186), outlineVariant = Color(0xFFD5DDDE),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFE9EEEE), surfaceContainerHighest = Color(0xFFE0E7E7),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFFDAD5), onErrorContainer = Color(0xFF410E0B),
)

private val Base = Typography()
private val Letras = Base.copy(
    displayMedium = Base.displayMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.5).sp),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun Tema(conteudo: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
    typography = Letras,
    shapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
    content = conteudo,
)

private val escuro @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

val Metrica.cor: Color
    @Composable @ReadOnlyComposable get() = when (this) {
        Metrica.PASSOS -> if (escuro) Color(0xFF5FD4C8) else Color(0xFF0B7F75)
        Metrica.BATIMENTOS -> if (escuro) Color(0xFFFF8A80) else Color(0xFFC63D37)
        Metrica.OXIGENIO -> if (escuro) Color(0xFF7DB9FF) else Color(0xFF1F6FBF)
        Metrica.SONO -> if (escuro) Color(0xFFB9A5FF) else Color(0xFF6A4FC4)
    }

val Metrica.icone: Int
    get() = when (this) {
        Metrica.PASSOS -> R.drawable.ic_passos
        Metrica.BATIMENTOS -> R.drawable.ic_coracao
        Metrica.OXIGENIO -> R.drawable.ic_gota
        Metrica.SONO -> R.drawable.ic_lua
    }

val TipoEtapa.cor: Color
    @Composable @ReadOnlyComposable get() = when (this) {
        TipoEtapa.ACORDADO -> if (escuro) Color(0xFFFFC27A) else Color(0xFFC77700)
        TipoEtapa.REM -> if (escuro) Color(0xFF8FD3FF) else Color(0xFF2B87C4)
        TipoEtapa.LEVE -> if (escuro) Color(0xFFB9A5FF) else Color(0xFF8E74E0)
        TipoEtapa.PROFUNDO -> if (escuro) Color(0xFF7B5CF0) else Color(0xFF4A2FB0)
    }

val Nivel.nome: String
    get() = when (this) {
        Nivel.HOJE -> "Procure atendimento hoje"
        Nivel.CONSULTA -> "Marque uma consulta"
        Nivel.ACOMPANHAR -> "Só para acompanhar"
        Nivel.PULSEIRA -> "Pulseira sem enviar dados"
    }
