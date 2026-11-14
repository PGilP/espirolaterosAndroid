package com.espirolateros.app.ui

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.espirolateros.app.R

// === TEMA ===
// Material 3 con color dinámico (Material You): en Android 12+ los colores
// salen del fondo de pantalla. En versiones anteriores, una paleta índigo.

private val Indigo = Color(0xFF4F46E5)
private val IndigoClaro = Color(0xFF818CF8)

// Solo se fija el primario: el resto de roles salen de los valores por
// defecto de Material 3, que ya son armónicos entre sí.
private val RespaldoClaro = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0FF),
    onPrimaryContainer = Color(0xFF14105E),
)

private val RespaldoOscuro = darkColorScheme(
    primary = IndigoClaro,
    onPrimary = Color(0xFF1C1676),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE0E0FF),
)

// Outfit (fuente variable, OFL) para títulos; el texto corrido usa la del
// sistema. Cada peso es una instancia de la variable.
private fun outfit(peso: FontWeight) = Font(
    R.font.outfit,
    weight = peso,
    variationSettings = FontVariation.Settings(FontVariation.weight(peso.weight)),
)

private val Outfit = FontFamily(
    outfit(FontWeight.Normal),
    outfit(FontWeight.Medium),
    outfit(FontWeight.SemiBold),
    outfit(FontWeight.Bold),
)

private val Base = Typography()

private fun TextStyle.conOutfit(peso: FontWeight) = copy(fontFamily = Outfit, fontWeight = peso)

private val Tipografia = Base.copy(
    displayLarge = Base.displayLarge.conOutfit(FontWeight.Medium),
    displayMedium = Base.displayMedium.conOutfit(FontWeight.Medium),
    displaySmall = Base.displaySmall.conOutfit(FontWeight.Medium),
    headlineLarge = Base.headlineLarge.conOutfit(FontWeight.SemiBold),
    headlineMedium = Base.headlineMedium.conOutfit(FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.conOutfit(FontWeight.SemiBold),
    titleLarge = Base.titleLarge.conOutfit(FontWeight.SemiBold),
    titleMedium = Base.titleMedium.conOutfit(FontWeight.SemiBold),
    titleSmall = Base.titleSmall.conOutfit(FontWeight.Medium),
)

private val Formas = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TemaEspirolateros(oscuro: Boolean, contenido: @Composable () -> Unit) {
    val esquema = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val contexto = LocalContext.current
        if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
    } else {
        if (oscuro) RespaldoOscuro else RespaldoClaro
    }
    MaterialTheme(colorScheme = esquema, typography = Tipografia, shapes = Formas, content = contenido)
}
