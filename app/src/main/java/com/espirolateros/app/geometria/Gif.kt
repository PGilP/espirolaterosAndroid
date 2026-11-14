package com.espirolateros.app.geometria

import java.io.OutputStream
import kotlin.math.max

// === EXPORTACIÓN A GIF ANIMADO: codificador ===
// Android no trae codificador de GIF. Este es mínimo pero completo (GIF89a,
// paleta global de 256 colores, bucle infinito, LZW) y no depende de Android,
// así que se puede probar. Los fotogramas los pinta ui/ExportarImagen.kt.

/** Lado mayor del GIF en píxeles: pesa poco para enviarlo por mensajería. */
const val LADO_MAYOR_GIF = 720

/** Margen alrededor de la figura en el GIF, en píxeles. */
const val MARGEN_GIF = 24.0

/** Fotogramas por segundo del trazado (retardo de 5 centésimas). */
const val CENTESIMAS_POR_FOTOGRAMA = 5

/** Tiempo que se queda quieta la figura terminada antes de repetir. */
const val CENTESIMAS_FINAL = 150

/** Tonos entre el fondo y cada color de trazo, para los bordes suavizados. */
private const val TONOS_POR_COLOR = 16

/**
 * Paleta para una figura: el fondo en el índice 0 y, para cada color de trazo,
 * una escala del fondo a ese color (los píxeles suavizados de los bordes caen
 * en algún tono intermedio). Colores en 0xRRGGBB; como mucho 256 entradas.
 */
fun paletaGif(fondo: Int, coloresTrazo: List<Int>): IntArray {
    val distintos = coloresTrazo.map { it and 0xFFFFFF }.distinct().filter { it != fondo and 0xFFFFFF }
    if (distintos.isEmpty()) return intArrayOf(fondo and 0xFFFFFF)
    // Con muchos colores (patrón complejo con muchos grupos) hay menos tonos por color.
    val tonos = (255 / distintos.size).coerceIn(2, TONOS_POR_COLOR)
    val paleta = mutableListOf(fondo and 0xFFFFFF)
    for (c in distintos.take(255 / tonos)) {
        for (t in 1..tonos) paleta.add(mezclar(fondo, c, t.toDouble() / tonos))
    }
    return paleta.toIntArray()
}

private fun mezclar(a: Int, b: Int, t: Double): Int {
    fun canal(desplazamiento: Int): Int {
        val ca = (a shr desplazamiento) and 0xFF
        val cb = (b shr desplazamiento) and 0xFF
        return (ca + (cb - ca) * t + 0.5).toInt().coerceIn(0, 255)
    }
    return (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
}

/**
 * Color (ARGB o RGB) -> índice de la paleta más parecido. Recuerda las
 * respuestas: un fotograma solo tiene unos cientos de colores distintos.
 */
class MapeadorPaleta(private val paleta: IntArray) {
    private val cache = HashMap<Int, Int>()

    fun indice(color: Int): Int = cache.getOrPut(color and 0xFFFFFF) {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        var mejor = 0
        var mejorDistancia = Int.MAX_VALUE
        for (i in paleta.indices) {
            val p = paleta[i]
            val dr = r - ((p shr 16) and 0xFF)
            val dg = g - ((p shr 8) and 0xFF)
            val db = b - (p and 0xFF)
            val d = dr * dr + dg * dg + db * db
            if (d < mejorDistancia) {
                mejorDistancia = d
                mejor = i
            }
        }
        mejor
    }
}

/**
 * Escribe un GIF animado en [salida]. Cada fotograma se pasa completo (un
 * índice de paleta por píxel), pero solo se guarda el rectángulo que cambia
 * respecto al anterior: como el trazado solo añade líneas, cada fotograma
 * ocupa muy poco.
 */
class CodificadorGif(
    private val salida: OutputStream,
    private val ancho: Int,
    private val alto: Int,
    paleta: IntArray,
) {
    private var anterior: ByteArray? = null

    init {
        require(ancho in 1..0xFFFF && alto in 1..0xFFFF) { "Tamaño de GIF no válido: ${ancho}x$alto" }
        require(paleta.size in 1..256) { "La paleta debe tener entre 1 y 256 colores" }
        salida.write("GIF89a".toByteArray(Charsets.US_ASCII))
        // Pantalla lógica con paleta global de 256 entradas (2^(7+1)).
        escribir16(ancho)
        escribir16(alto)
        salida.write(0xF7)
        salida.write(0) // color de fondo: índice 0
        salida.write(0) // proporción de píxel: sin indicar
        for (i in 0 until 256) {
            val c = if (i < paleta.size) paleta[i] else 0
            salida.write((c shr 16) and 0xFF)
            salida.write((c shr 8) and 0xFF)
            salida.write(c and 0xFF)
        }
        // NETSCAPE2.0: repetir para siempre.
        salida.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        salida.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        salida.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
    }

    /** [indices]: ancho·alto índices de paleta, fila a fila. [centesimas]: cuánto se muestra. */
    fun agregarFotograma(indices: ByteArray, centesimas: Int) {
        require(indices.size == ancho * alto) { "El fotograma no mide ${ancho}x$alto" }
        // Rectángulo de píxeles que cambian (el primero va entero).
        var x0 = 0
        var y0 = 0
        var x1 = ancho - 1
        var y1 = alto - 1
        val previo = anterior
        if (previo != null) {
            x0 = ancho; y0 = alto; x1 = -1; y1 = -1
            for (y in 0 until alto) {
                val fila = y * ancho
                for (x in 0 until ancho) {
                    if (indices[fila + x] != previo[fila + x]) {
                        if (x < x0) x0 = x
                        if (x > x1) x1 = x
                        if (y < y0) y0 = y
                        y1 = y
                    }
                }
            }
            // Sin cambios: un píxel cualquiera, solo para respetar el retardo.
            if (x1 < 0) { x0 = 0; y0 = 0; x1 = 0; y1 = 0 }
        }
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        val recorte = ByteArray(w * h)
        for (y in 0 until h) System.arraycopy(indices, (y0 + y) * ancho + x0, recorte, y * w, w)

        // Control gráfico: «no borrar» (los fotogramas se acumulan) y el retardo.
        salida.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
        escribir16(centesimas.coerceIn(0, 0xFFFF))
        salida.write(byteArrayOf(0x00, 0x00))
        // Descriptor de imagen, sin paleta local.
        salida.write(0x2C)
        escribir16(x0); escribir16(y0); escribir16(w); escribir16(h)
        salida.write(0x00)
        salida.write(TAMANO_MINIMO_CODIGO)
        escribirEnBloques(comprimirLzw(recorte))

        anterior = indices.copyOf()
    }

    fun terminar() {
        salida.write(0x3B)
        salida.flush()
    }

    private fun escribir16(v: Int) {
        salida.write(v and 0xFF)
        salida.write((v shr 8) and 0xFF)
    }

    // Los datos comprimidos van en sub-bloques de 255 bytes como mucho.
    private fun escribirEnBloques(datos: ByteArray) {
        var i = 0
        while (i < datos.size) {
            val n = minOf(255, datos.size - i)
            salida.write(n)
            salida.write(datos, i, n)
            i += n
        }
        salida.write(0)
    }
}

/** Siempre 8 bits por índice: la paleta global tiene 256 entradas. */
internal const val TAMANO_MINIMO_CODIGO = 8

/**
 * LZW de GIF (códigos de 9 a 12 bits, empaquetados empezando por el bit menos
 * significativo). Sigue el esquema clásico del codificador de Kevin Weiner:
 * el tamaño de código crece justo después de emitir un código cuando el
 * siguiente libre ya no cabe, y al llenarse la tabla (4096) se emite «borrar».
 */
internal fun comprimirLzw(indices: ByteArray): ByteArray {
    val borrar = 1 shl TAMANO_MINIMO_CODIGO
    val fin = borrar + 1
    val salida = java.io.ByteArrayOutputStream(max(16, indices.size / 4))
    var acumulado = 0L
    var bits = 0
    var tamano = TAMANO_MINIMO_CODIGO + 1
    var siguiente = fin + 1
    var reiniciar = false
    val tabla = HashMap<Int, Int>()

    fun emitir(codigo: Int) {
        acumulado = acumulado or (codigo.toLong() shl bits)
        bits += tamano
        while (bits >= 8) {
            salida.write((acumulado and 0xFF).toInt())
            acumulado = acumulado ushr 8
            bits -= 8
        }
        if (reiniciar) {
            tamano = TAMANO_MINIMO_CODIGO + 1
            reiniciar = false
        } else if (tamano < 12 && siguiente > (1 shl tamano) - 1) {
            tamano++
        }
    }

    emitir(borrar)
    if (indices.isNotEmpty()) {
        var prefijo = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val clave = (prefijo shl 8) or k
            val codigo = tabla[clave]
            if (codigo != null) {
                prefijo = codigo
                continue
            }
            emitir(prefijo)
            prefijo = k
            if (siguiente < 4096) {
                tabla[clave] = siguiente++
            } else {
                tabla.clear()
                siguiente = fin + 1
                reiniciar = true
                emitir(borrar)
            }
        }
        emitir(prefijo)
    }
    emitir(fin)
    if (bits > 0) salida.write((acumulado and 0xFF).toInt())
    return salida.toByteArray()
}
