package br.com.willendary.designacoesjw.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Paletas modernas e elegantes (Android e Desktop compartilham o mesmo sistema visual).
 */
enum class JwPalette(
    val nome: String,
    val claro: Pair<Color, Color>,
    val escuro: Pair<Color, Color>
) {
    AZUL(
        "Azul",
        Color(0xFF1D4ED8) to Color(0xFF3B82F6),
        Color(0xFF93C5FD) to Color(0xFF60A5FA)
    ),
    VERDE(
        "Verde",
        Color(0xFF15803D) to Color(0xFF22C55E),
        Color(0xFF86EFAC) to Color(0xFF4ADE80)
    ),
    ROXO(
        "Roxo",
        Color(0xFF5B4582) to Color(0xFF7C63A8),
        Color(0xFFD8C2FF) to Color(0xFFBBA3E8)
    ),
    LARANJA(
        "Laranja",
        Color(0xFFC2410C) to Color(0xFFF97316),
        Color(0xFFFDBA74) to Color(0xFFFB923C)
    ),
    VINHO(
        "Vinho",
        Color(0xFF9F1239) to Color(0xFFE11D48),
        Color(0xFFFDA4AF) to Color(0xFFFB7185)
    );

    companion object {
        /** Índice seguro: tema gravado antigo ou arquivo editado na mão. */
        fun porIndice(indice: Int): JwPalette = entries.getOrElse(indice) { AZUL }
    }
}

private val JwShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private val JwTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp
    )
)

/**
 * Instala o tema elegante e unificado do app (Android + Desktop).
 */
@Composable
fun JwThemeProvider(
    paleta: JwPalette = JwPalette.ROXO,
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val cores = paleta.cores(isDark)

    CompositionLocalProvider(
        LocalJwColors provides cores.jw,
        LocalJwSpacing provides JwSpacing()
    ) {
        MaterialTheme(
            colorScheme = cores.esquema,
            typography = JwTypography,
            shapes = JwShapes
        ) {
            content()
        }
    }
}

@Composable
private fun JwPalette.cores(isDark: Boolean): CoresDoTema {
    val (primaria, secundaria) = if (isDark) escuro else claro

    val esquema: ColorScheme = if (isDark) {
        darkColorScheme(
            primary = primaria,
            onPrimary = Color(0xFF0B0F17),
            secondary = secundaria,
            primaryContainer = androidx.compose.ui.graphics.lerp(Color(0xFF151B26), primaria, 0.20f),
            onPrimaryContainer = primaria,
            secondaryContainer = Color(0xFF1D2635),
            onSecondaryContainer = Color(0xFFE2E8F0),
            surface = Color(0xFF131922),
            onSurface = Color(0xFFF1F5F9),
            background = Color(0xFF0C1017),
            onBackground = Color(0xFFF1F5F9),
            surfaceVariant = Color(0xFF1E2633),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF475569),
            outlineVariant = Color(0xFF283344)
        )
    } else {
        lightColorScheme(
            primary = primaria,
            onPrimary = Color.White,
            secondary = secundaria,
            primaryContainer = androidx.compose.ui.graphics.lerp(Color.White, primaria, 0.11f),
            onPrimaryContainer = primaria,
            secondaryContainer = Color(0xFFEEF2F7),
            onSecondaryContainer = Color(0xFF1E293B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            background = Color(0xFFF6F7FB),
            onBackground = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFEDF0F7),
            onSurfaceVariant = Color(0xFF526075),
            outline = Color(0xFF94A3B8),
            outlineVariant = Color(0xFFE2E8F0)
        )
    }

    return CoresDoTema(
        esquema = esquema,
        jw = if (isDark) {
            JwColors(
                sucesso = Color(0xFF81C784),
                sucessoContainer = Color(0xFF1B3A20),
                alerta = Color(0xFFFFB74D),
                perigo = Color(0xFFEF9A9A),
                whatsapp = Color(0xFF25D366),
                salaoFundo = Color(0xFFFFFFFF),
                salaoTexto = Color(0xFF1E293B),
                salaoPrimaria = Color(0xFF1565C0),
                telaoFundo = Color(0xFF0B1220),
                telaoTexto = Color(0xFFF1F5F9),
                telaoPrimaria = Color(0xFF60A5FA),
                grade = Color(0xFF94A3B8)
            )
        } else {
            JwColors(
                sucesso = Color(0xFF2E7D32),
                sucessoContainer = Color(0xFFE8F5E9),
                alerta = Color(0xFFEF6C00),
                perigo = Color(0xFFC62828),
                whatsapp = Color(0xFF25D366),
                salaoFundo = Color(0xFFFFFFFF),
                salaoTexto = Color(0xFF1E293B),
                salaoPrimaria = Color(0xFF1565C0),
                telaoFundo = Color(0xFF0B1220),
                telaoTexto = Color(0xFFF1F5F9),
                telaoPrimaria = Color(0xFF60A5FA),
                grade = Color(0xFFCBD5E1)
            )
        }
    )
}

@Immutable
private data class CoresDoTema(val esquema: ColorScheme, val jw: JwColors)