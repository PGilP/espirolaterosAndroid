package com.espirolateros.app.geometria

import kotlin.math.round
import kotlin.math.sqrt

// === COMPARAR DOS FIGURAS: cálculos puros ===
// La pestaña Comparar superpone dos figuras en un mismo marco; aquí está cómo
// se alinean y qué diferencias de configuración se muestran.

/** Cómo se hacen coincidir dos figuras superpuestas. */
enum class Alineacion(val etiqueta: String) {
    /** El centro del rectángulo de cada figura (ajustado a un nodo de la red). */
    CENTRO("Por el centro"),

    /** El punto de salida de la tortuga, (0,0) en las dos. */
    ORIGEN("Por el origen"),
}

private val RAIZ3_MEDIOS = sqrt(3.0) / 2

/**
 * Nodo de [red] más cercano a (x, y), en cartesianas. Alinear por un nodo (y
 * no por el centro exacto) mantiene las dos figuras sobre la misma red, así
 * que la cuadrícula de fondo sigue valiendo para ambas.
 */
fun nodoCercano(x: Double, y: Double, red: Red): Punto = when (red) {
    Red.CUADRADA -> Punto(round(x), round(y))
    // Inverso de aCartesiano: x = -b·√3/2, y = a + b/2.
    Red.TRIANGULAR -> {
        val b = round(-x / RAIZ3_MEDIOS)
        val a = round(y - b / 2)
        red.aCartesiano(a, b)
    }
}

/** Punto de la figura que se lleva al (0,0) común al alinearla. */
fun anclaAlineacion(segmentos: List<Segmento>, red: Red, alineacion: Alineacion): Punto {
    if (alineacion == Alineacion.ORIGEN || segmentos.isEmpty()) return Punto(0.0, 0.0)
    val l = limites(segmentos)
    return nodoCercano((l.minX + l.maxX) / 2, (l.minY + l.maxY) / 2, red)
}

fun trasladar(segmentos: List<Segmento>, dx: Double, dy: Double): List<Segmento> =
    if (dx == 0.0 && dy == 0.0) segmentos
    else segmentos.map { Segmento(it.x1 + dx, it.y1 + dy, it.x2 + dx, it.y2 + dy, it.color) }

/** Segmentos de la figura movidos para que su ancla quede en (0,0). */
fun alinear(segmentos: List<Segmento>, red: Red, alineacion: Alineacion): List<Segmento> {
    val ancla = anclaAlineacion(segmentos, red, alineacion)
    return trasladar(segmentos, -ancla.x, -ancla.y)
}

/** Fila de la tabla de diferencias. */
data class Diferencia(val campo: String, val a: String, val b: String) {
    val distinta: Boolean get() = a != b
}

/** Tipo, red, patrón y ángulos de las dos figuras, en texto para mostrarlos lado a lado. */
fun diferenciasConfig(a: Config, b: Config): List<Diferencia> = listOf(
    Diferencia("Tipo", textoTipo(a), textoTipo(b)),
    Diferencia("Red", textoRed(a.red), textoRed(b.red)),
    Diferencia("Patrón", textoPatron(a), textoPatron(b)),
    Diferencia("Ángulos", textoAngulosConfig(a), textoAngulosConfig(b)),
)

private fun textoTipo(c: Config) = if (c.complejo) "Complejo" else "Simple"

private fun textoRed(red: Red) = when (red) {
    Red.CUADRADA -> "Cuadrada"
    Red.TRIANGULAR -> "Triangular"
}

// En complejo, los grupos separados por « | » (sin color: no cambia la forma).
private fun textoPatron(c: Config): String =
    if (c.complejo) c.grupos.joinToString(" | ") { it.longitudes.joinToString(",") }
    else c.patron.joinToString(",")

private fun textoAngulosConfig(c: Config): String =
    (if (c.complejo) c.grupos.map { it.anguloVisible } else c.angulosEntrada)
        .joinToString(", ") { numeroTexto(it) + "°" }
