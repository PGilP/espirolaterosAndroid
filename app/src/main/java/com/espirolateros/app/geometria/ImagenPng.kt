package com.espirolateros.app.geometria

import kotlin.math.max
import kotlin.math.roundToInt

// === EXPORTACIÓN A PNG: cálculos puros ===
// El dibujo en un Bitmap está en ui/ExportarImagen.kt; aquí solo lo que no
// depende de Android, para poder probarlo.

/** Lado mayor del PNG, en píxeles: tamaño fijo, sea cual sea la escala del editor. */
const val LADO_MAYOR_PNG = 2048

/** Margen alrededor de la figura, en píxeles (cabe de sobra medio trazo grueso). */
const val MARGEN_PNG = 64.0

/**
 * Píxeles de trazo por unidad de «Ancho de línea». En pantalla el grosor va en
 * dp; un móvil típico mide unos 410 dp de ancho, así que a 2048 px cada dp
 * equivale a unos 5 px: la imagen se ve con el mismo grosor relativo.
 */
const val TRAZO_PNG_POR_GROSOR = 5f

enum class FondoPng(val etiqueta: String) {
    TRANSPARENTE("Transparente"),
    BLANCO("Blanco"),
    NEGRO("Negro"),
}

/**
 * Color con el que se pinta un trazo sobre [fondo]: sobre blanco, lo blanco
 * pasa a negro, y sobre negro, lo negro pasa a blanco, para que no
 * desaparezca. El resto de colores (y todos sobre transparente) no cambia.
 */
fun colorParaFondo(color: String, fondo: FondoPng): String = when (fondo) {
    FondoPng.BLANCO if color.equals("#FFFFFF", ignoreCase = true) -> "#000000"
    FondoPng.NEGRO if color.equals("#000000", ignoreCase = true) -> "#FFFFFF"
    else -> color
}

/** Tamaño del PNG y factor unidades -> píxeles para una figura de límites. */
data class LienzoPng(val ancho: Int, val alto: Int, val factor: Double)

fun lienzoPng(l: Limites, ladoMayor: Int = LADO_MAYOR_PNG, margen: Double = MARGEN_PNG): LienzoPng {
    val anchoUnidades = l.maxX - l.minX
    val altoUnidades = l.maxY - l.minY
    // Una línea recta tiene ancho o alto 0: el lado mayor manda igualmente.
    val factor = (ladoMayor - 2 * margen) / max(max(anchoUnidades, altoUnidades), 1e-9)
    return LienzoPng(
        ancho = (anchoUnidades * factor + 2 * margen).roundToInt(),
        alto = (altoUnidades * factor + 2 * margen).roundToInt(),
        factor = factor,
    )
}

/** Mismos subtrazados con los colores ajustados a [fondo] (ver [colorParaFondo]). */
fun ajustarColoresAlFondo(subtrazados: List<List<Comando>>, fondo: FondoPng): List<List<Comando>> =
    if (fondo == FondoPng.TRANSPARENTE) subtrazados
    else subtrazados.map { comandos ->
        comandos.map { c ->
            when (c) {
                is Linea -> c.copy(color = colorParaFondo(c.color, fondo))
                is Curva -> c.copy(color = colorParaFondo(c.color, fondo))
            }
        }
    }
