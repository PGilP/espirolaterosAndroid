package com.espirolateros.app.geometria

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.min

// === EXPORTACIÓN A SVG === (port de js/exportar.js)

/** Píxeles por unidad a escala 1, igual que en la web. */
const val PIXELES_POR_UNIDAD = 24.0

// Como +v.toFixed(3) en JavaScript: 3 decimales como mucho, sin ceros de más.
private fun n(v: Double): String {
    val redondeado = BigDecimal(v).setScale(3, RoundingMode.HALF_UP)
    if (redondeado.signum() == 0) return "0"
    return redondeado.stripTrailingZeros().toPlainString()
}

fun generarSVG(subtrazados: List<List<Comando>>, grosor: Int, curvas: Boolean): String {
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    fun considerar(p: Punto) {
        minX = min(minX, p.x); maxX = max(maxX, p.x)
        minY = min(minY, p.y); maxY = max(maxY, p.y)
    }
    for (comandos in subtrazados) {
        for (c in comandos) {
            considerar(c.de)
            considerar(c.a)
            if (c is Curva) considerar(c.control)
        }
    }

    val x = minX - grosor
    val y = minY - grosor
    val ancho = (maxX - minX) + 2 * grosor
    val alto = (maxY - minY) + 2 * grosor

    val atributosUnion = if (curvas) " stroke-linejoin=\"round\" stroke-linecap=\"round\"" else ""

    // Un mismo subtrazado puede llevar varios colores (patrón complejo): se
    // corta en un <path> nuevo cada vez que cambia.
    val rutas = mutableListOf<Pair<String, StringBuilder>>()
    for (comandos in subtrazados) {
        if (comandos.isEmpty()) continue
        var actual: Pair<String, StringBuilder>? = null
        for (c in comandos) {
            var ruta = actual
            if (ruta == null || ruta.first != c.color) {
                ruta = c.color to StringBuilder("M ${n(c.de.x)} ${n(c.de.y)}")
                rutas.add(ruta)
                actual = ruta
            }
            when (c) {
                is Linea -> ruta.second.append(" L ${n(c.a.x)} ${n(c.a.y)}")
                is Curva -> ruta.second.append(" Q ${n(c.control.x)} ${n(c.control.y)} ${n(c.a.x)} ${n(c.a.y)}")
            }
        }
    }
    val rutasSVG = rutas.joinToString("\n") { "  <path d=\"${it.second}\" stroke=\"${it.first}\"/>" }

    return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"${n(x)} ${n(y)} ${n(ancho)} ${n(alto)}\" " +
        "width=\"${n(ancho)}\" height=\"${n(alto)}\">\n" +
        "<g fill=\"none\" stroke-width=\"$grosor\"$atributosUnion>\n" +
        "$rutasSVG\n" +
        "</g>\n" +
        "</svg>"
}

/** SVG de una figura centrada en el origen, a [escala] veces 24 px por unidad. */
fun generarSVGDeFigura(figura: Figura, config: Config, escala: Double): String {
    val segmentos = colocar(figura.segmentos, PIXELES_POR_UNIDAD * escala, 0.0, 0.0)
    val subtrazados = construirTrazado(segmentos, config.curvas, config.radioEsquina, config.color)
    return generarSVG(subtrazados, config.grosor, config.curvas)
}
