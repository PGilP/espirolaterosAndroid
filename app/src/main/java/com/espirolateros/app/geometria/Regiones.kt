package com.espirolateros.app.geometria

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

// === DIBUJO (MANDALAS): zonas y simetría ===
// Lógica pura de la pestaña Dibujo: la figura se rasteriza (en ui/) a una
// máscara de líneas, aquí se etiquetan las zonas cerradas y se calcula la
// simetría de giro para colorear a la vez todas las zonas equivalentes.

/** Lado mayor de la imagen de relleno, en píxeles: nítida al ampliar sin gastar demasiada memoria. */
const val LADO_MAYOR_DIBUJO = 1600

/**
 * Margen alrededor de la figura en la imagen de relleno, en píxeles. Misma
 * proporción que el PNG (50/1600 = 64/2048): al exportar, la capa de relleno
 * se escala sobre el PNG y encaja con las líneas.
 */
const val MARGEN_DIBUJO = 50.0

/** Grosor de las líneas de la máscara: sin huecos por los que se escape el relleno. */
const val GROSOR_MASCARA = 3f

/**
 * Zonas de una imagen: para cada píxel, el número de zona (1..[numZonas]).
 * Los píxeles de línea se asignan a una zona vecina, para que el relleno
 * llegue hasta debajo del trazo y no queden rendijas sin color.
 */
class MapaZonas(val ancho: Int, val alto: Int, val zonas: IntArray, val numZonas: Int) {
    /** Zona del píxel (x, y), o 0 si cae fuera de la imagen. */
    fun zonaEn(x: Int, y: Int): Int = if (x in 0 until ancho && y in 0 until alto) zonas[y * ancho + x] else 0
}

/**
 * [linea]: true donde hay trazo. Las zonas son las componentes conexas (con
 * vecinos en cruz) de los píxeles sin trazo; después, cada píxel de trazo se
 * une a la zona más cercana (búsqueda en anchura desde todas a la vez).
 */
fun etiquetarZonas(linea: BooleanArray, ancho: Int, alto: Int): MapaZonas {
    require(linea.size == ancho * alto) { "La máscara no mide ${ancho}x$alto" }
    val n = ancho * alto
    val zonas = IntArray(n)
    val cola = IntArray(n)
    var numZonas = 0

    // 1) Componentes conexas de los píxeles sin trazo.
    for (inicio in 0 until n) {
        if (linea[inicio] || zonas[inicio] != 0) continue
        numZonas++
        var cabeza = 0
        var fin = 0
        cola[fin++] = inicio
        zonas[inicio] = numZonas
        while (cabeza < fin) {
            val p = cola[cabeza++]
            val x = p % ancho
            if (x > 0) fin = visitar(p - 1, linea, zonas, cola, fin, numZonas)
            if (x < ancho - 1) fin = visitar(p + 1, linea, zonas, cola, fin, numZonas)
            if (p >= ancho) fin = visitar(p - ancho, linea, zonas, cola, fin, numZonas)
            if (p < n - ancho) fin = visitar(p + ancho, linea, zonas, cola, fin, numZonas)
        }
    }

    // 2) Píxeles de trazo -> zona más cercana. Se parte de todos los píxeles ya
    // etiquetados a la vez, así cada trazo se reparte a partes iguales entre
    // las dos zonas que separa.
    var cabeza = 0
    var fin = 0
    for (p in 0 until n) if (zonas[p] != 0) cola[fin++] = p
    while (cabeza < fin) {
        val p = cola[cabeza++]
        val z = zonas[p]
        val x = p % ancho
        if (x > 0 && zonas[p - 1] == 0) { zonas[p - 1] = z; cola[fin++] = p - 1 }
        if (x < ancho - 1 && zonas[p + 1] == 0) { zonas[p + 1] = z; cola[fin++] = p + 1 }
        if (p >= ancho && zonas[p - ancho] == 0) { zonas[p - ancho] = z; cola[fin++] = p - ancho }
        if (p < n - ancho && zonas[p + ancho] == 0) { zonas[p + ancho] = z; cola[fin++] = p + ancho }
    }
    return MapaZonas(ancho, alto, zonas, numZonas)
}

private fun visitar(q: Int, linea: BooleanArray, zonas: IntArray, cola: IntArray, fin: Int, zona: Int): Int {
    if (linea[q] || zonas[q] != 0) return fin
    zonas[q] = zona
    cola[fin] = q
    return fin + 1
}

/** Simetría de giro: [orden] copias alrededor de ([cx], [cy]). Orden 1 = sin simetría. */
data class Simetria(val orden: Int, val cx: Double, val cy: Double)

/**
 * Simetría de giro de una figura: orden 6, 4, 3 o 2 si al girarla 360°/orden
 * queda exactamente igual; 1 si no tiene. (En la red cuadrada solo caben 4 y
 * 2; en la triangular, 6, 3 y 2.) El centro es la media de los puntos medios
 * de los segmentos, que una simetría no cambia: en un triángulo no coincide
 * con el centro de su rectángulo.
 */
fun simetria(segmentos: List<Segmento>): Simetria {
    if (segmentos.isEmpty()) return Simetria(1, 0.0, 0.0)
    val cx = segmentos.sumOf { (it.x1 + it.x2) / 2 } / segmentos.size
    val cy = segmentos.sumOf { (it.y1 + it.y2) / 2 } / segmentos.size
    return Simetria(ordenAlrededor(segmentos, cx, cy), cx, cy)
}

/** Solo el orden de [simetria]. */
fun ordenSimetria(segmentos: List<Segmento>): Int = simetria(segmentos).orden

private fun ordenAlrededor(segmentos: List<Segmento>, cx: Double, cy: Double): Int {
    val claves = segmentos.mapTo(HashSet()) { claveSegmento(it.x1 - cx, it.y1 - cy, it.x2 - cx, it.y2 - cy) }
    for (orden in intArrayOf(6, 4, 3, 2)) {
        val a = 2 * PI / orden
        val c = cos(a)
        val s = sin(a)
        val coincide = segmentos.all {
            val x1 = it.x1 - cx; val y1 = it.y1 - cy; val x2 = it.x2 - cx; val y2 = it.y2 - cy
            claveSegmento(x1 * c - y1 * s, x1 * s + y1 * c, x2 * c - y2 * s, x2 * s + y2 * c) in claves
        }
        if (coincide) return orden
    }
    return 1
}

// Clave de un segmento sin sentido, redondeada para absorber errores de giro.
private fun claveSegmento(x1: Double, y1: Double, x2: Double, y2: Double): List<Long> {
    fun r(v: Double) = (v * 1e4).roundToLong()
    val a = listOf(r(x1), r(y1))
    val b = listOf(r(x2), r(y2))
    return if (a[0] < b[0] || (a[0] == b[0] && a[1] <= b[1])) a + b else b + a
}

/**
 * El punto (x, y) y sus copias giradas 360°/[orden] alrededor de (cx, cy):
 * [orden] puntos en total, el primero el propio (x, y).
 */
fun puntosSimetricos(x: Double, y: Double, cx: Double, cy: Double, orden: Int): List<Punto> =
    (0 until orden.coerceAtLeast(1)).map { k ->
        val a = 2 * PI * k / orden
        val dx = x - cx
        val dy = y - cy
        Punto(cx + dx * cos(a) - dy * sin(a), cy + dx * sin(a) + dy * cos(a))
    }
