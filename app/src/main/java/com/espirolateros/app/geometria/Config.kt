package com.espirolateros.app.geometria

import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

// === CONFIGURACIÓN ===
// Port de js/config.js: interpreta los textos del formulario y los que se
// guardan en Supabase. El formato de texto debe seguir siendo idéntico al de
// la web, porque las dos aplicaciones comparten la tabla `favoritos`.

/** Ángulos de la cuadrícula cuadrada (la única que entiende la web). */
val ANGULOS_PERMITIDOS = Red.CUADRADA.angulosPermitidos

// Mismo criterio que parseFloat() de JavaScript: toma el número con el que
// empieza el texto e ignora lo que venga detrás ("45°" -> 45).
private val NUMERO_INICIAL = Regex("""^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")

fun parsearNumero(texto: String): Double? =
    NUMERO_INICIAL.find(texto.trim())?.value?.toDoubleOrNull()?.takeIf { it.isFinite() }

fun parsearLista(texto: String): List<Double> = texto.split(',').mapNotNull { parsearNumero(it) }

/** Longitudes de tramo válidas: enteros positivos. */
fun parsearLongitudes(texto: String): List<Int> =
    parsearLista(texto).map { it.roundToInt() }.filter { it > 0 }

fun angulosInvalidos(lista: List<Double>, red: Red = Red.CUADRADA): List<Double> =
    lista.filter { it !in red.angulosPermitidos }

/** Como escribe JavaScript un número: 45.0 -> "45", 22.5 -> "22.5". */
fun numeroTexto(valor: Double): String =
    if (valor == round(valor) && abs(valor) < 1e15) valor.toLong().toString() else valor.toString()

// El usuario introduce el ángulo visible entre dos tramos (p. ej. 45° de
// vértice); la tortuga gira el complementario (180 - ángulo).
fun giroDesdeAnguloVisible(angulo: Double): Double {
    val signo = if (angulo < 0) -1 else 1
    return signo * (180 - abs(angulo))
}

/** Grupo de un patrón complejo: sus tramos, su ángulo visible y su color. */
data class Grupo(val longitudes: List<Int>, val anguloVisible: Double, val color: String) {
    val angulo: Double get() = giroDesdeAnguloVisible(anguloVisible)
}

/** Configuración con la que se genera y pinta una figura. */
data class Config(
    val complejo: Boolean,
    val patron: List<Int> = emptyList(),
    val angulosEntrada: List<Double> = emptyList(),
    val grupos: List<Grupo> = emptyList(),
    val color: String,
    val grosor: Int,
    val curvas: Boolean,
    /** Fracción 0-1 (el formulario y Supabase usan 0-100). */
    val radioEsquina: Double,
    /** Solo Android. Supabase no la guarda: al leer un favorito se deduce con [conRedDeducida]. */
    val red: Red = Red.CUADRADA,
) {
    val angulos: List<Double> get() = angulosEntrada.map(::giroDesdeAnguloVisible)
}

private val GRUPO_TEXTO = Regex("""^(.*?)\s*a\s*(-?\d+(?:\.\d+)?)\s*°?\s*(#[0-9a-fA-F]{6})?\s*$""")

/**
 * Texto -> grupos: inverso de [serializarGrupos]. El color es opcional
 * (favoritos guardados antes de que existiera el color por grupo).
 */
fun parsearGruposTexto(texto: String, colorPorDefecto: String = "#000000"): List<Grupo> =
    texto.split(" y ").mapNotNull { parte ->
        val m = GRUPO_TEXTO.find(parte) ?: return@mapNotNull null
        val longitudes = parsearLongitudes(m.groupValues[1])
        if (longitudes.isEmpty()) return@mapNotNull null
        val anguloVisible = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
        Grupo(longitudes, anguloVisible, m.groupValues[3].ifEmpty { colorPorDefecto })
    }

/** Grupos -> texto legible; es lo que se guarda en la columna `patron`. */
fun serializarGrupos(grupos: List<Grupo>): String =
    grupos.joinToString(" y ") { "${it.longitudes.joinToString(",")} a ${numeroTexto(it.anguloVisible)}° ${it.color}" }

/**
 * Red en la que se dibujó una figura, deducida de sus ángulos visibles: los
 * favoritos de Supabase no guardan la red, pero los ángulos de cada red no se
 * solapan (45/90/135 frente a 60/120). Si todos son de la triangular, es
 * triangular; en cualquier otro caso (vacío o mezcla), cuadrada.
 */
fun redDeAngulos(angulosVisibles: List<Double>): Red =
    if (angulosVisibles.isNotEmpty() && angulosVisibles.all { it in Red.TRIANGULAR.angulosPermitidos }) Red.TRIANGULAR
    else Red.CUADRADA

/** La misma configuración con la red deducida de sus ángulos. */
fun Config.conRedDeducida(): Config =
    copy(red = redDeAngulos(if (complejo) grupos.map { it.anguloVisible } else angulosEntrada))

fun generarFigura(config: Config): Figura =
    if (config.complejo) generarPatronComplejo(config.grupos, config.red)
    else generarEspirolateral(config.patron, config.angulos, config.red)

private fun gruposIguales(a: List<Grupo>, b: List<Grupo>): Boolean =
    a.size == b.size && a.indices.all { a[it].angulo == b[it].angulo && a[it].longitudes == b[it].longitudes }

/**
 * "Misma" figura geométrica = mismo modo y mismo patrón/ángulos o grupos, con
 * independencia de color, grosor o tipo de esquina.
 */
fun configsIguales(a: Config, b: Config): Boolean {
    return !(a.complejo != b.complejo || a.red != b.red) && if (a.complejo) gruposIguales(a.grupos, b.grupos)
    else a.patron == b.patron && a.angulos == b.angulos
}

/** «45, 90 o 135» / «60 o 120». */
fun textoAngulos(red: Red): String {
    val textos = red.angulosPermitidos.map { numeroTexto(it) }
    return if (textos.size == 1) textos[0] else textos.dropLast(1).joinToString(", ") + " o " + textos.last()
}

/**
 * Por qué no se puede pintar [c] (mensaje para el usuario), o null si es
 * válida. La usan el editor y la pestaña Comparar.
 */
fun validarConfig(c: Config): String? {
    if (c.complejo) {
        if (c.grupos.isEmpty()) {
            val ejemplo = numeroTexto(c.red.angulosPermitidos.first())
            return "Añade al menos un grupo con longitudes válidas (p. ej. 1,2 a $ejemplo°)."
        }
        return null
    }
    if (c.patron.isEmpty() || c.angulosEntrada.isEmpty()) {
        return "Escribe un patrón (p. ej. 1,1,2) y al menos un ángulo."
    }
    val invalidos = angulosInvalidos(c.angulosEntrada, c.red)
    if (invalidos.isNotEmpty()) {
        val lista = invalidos.joinToString(", ") { numeroTexto(it) }
        return "Los ángulos deben ser ${textoAngulos(c.red)} (no válido: $lista)."
    }
    return null
}
