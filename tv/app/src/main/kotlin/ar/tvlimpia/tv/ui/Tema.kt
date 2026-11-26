package ar.tvlimpia.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fondo = Color(0xFF0F1216)
val Superficie = Color(0xFF1A1F26)
val Acento = Color(0xFF4FC3A1)
val Texto = Color(0xFFECEFF3)
val TextoSuave = Color(0xFF9AA4B2)
val Alerta = Color(0xFFF2B35B)

@Composable
fun TemaTv(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Acento, onPrimary = Color(0xFF00201A), background = Fondo, surface = Superficie,
            onBackground = Texto, onSurface = Texto, secondary = Alerta,
        ),
        content = contenido,
    )
}
