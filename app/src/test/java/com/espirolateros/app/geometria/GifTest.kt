package com.espirolateros.app.geometria

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

// Comprueba el codificador con un decodificador GIF independiente (abajo):
// lo que se escribe se tiene que poder leer igual, fotograma a fotograma.
class GifTest {

    private class GifLeido(
        val ancho: Int,
        val alto: Int,
        val paleta: IntArray,
        val bucleInfinito: Boolean,
        val fotogramas: List<ByteArray>,
        val retardos: List<Int>,
    )

    private fun leerGif(datos: ByteArray): GifLeido {
        var p = 0
        fun u8() = datos[p++].toInt() and 0xFF
        fun u16() = u8() or (u8() shl 8)
        assertEquals("GIF89a", String(datos, 0, 6, Charsets.US_ASCII)); p = 6
        val ancho = u16(); val alto = u16()
        val empaquetado = u8(); u8(); u8()
        assertTrue("falta paleta global", empaquetado and 0x80 != 0)
        val tamanoPaleta = 2 shl (empaquetado and 0x07)
        val paleta = IntArray(tamanoPaleta) { (u8() shl 16) or (u8() shl 8) or u8() }
        val lienzo = ByteArray(ancho * alto)
        val fotogramas = mutableListOf<ByteArray>()
        val retardos = mutableListOf<Int>()
        var bucle = false
        var retardo = 0
        fun subBloques(): ByteArray {
            val b = ByteArrayOutputStream()
            while (true) {
                val n = u8()
                if (n == 0) break
                b.write(datos, p, n); p += n
            }
            return b.toByteArray()
        }
        while (true) {
            when (u8()) {
                0x21 -> when (u8()) {
                    0xF9 -> { u8(); u8(); retardo = u16(); u8(); u8() }
                    0xFF -> {
                        val id = subBloques()
                        if (String(id, 0, minOf(11, id.size), Charsets.US_ASCII).startsWith("NETSCAPE2.0")) bucle = true
                    }
                    else -> subBloques()
                }
                0x2C -> {
                    val x = u16(); val y = u16(); val w = u16(); val h = u16()
                    assertEquals("no se esperaba paleta local", 0, u8() and 0x80)
                    val minimo = u8()
                    val pixeles = descomprimir(subBloques(), minimo, w * h)
                    for (fy in 0 until h) System.arraycopy(pixeles, fy * w, lienzo, (y + fy) * ancho + x, w)
                    fotogramas.add(lienzo.copyOf())
                    retardos.add(retardo)
                }
                0x3B -> return GifLeido(ancho, alto, paleta, bucle, fotogramas, retardos)
                else -> error("bloque desconocido en $p")
            }
        }
    }

    // LZW de GIF, al estilo de los decodificadores habituales.
    private fun descomprimir(datos: ByteArray, minimo: Int, n: Int): ByteArray {
        val borrar = 1 shl minimo
        val fin = borrar + 1
        val prefijo = IntArray(4096)
        val sufijo = IntArray(4096)
        for (i in 0 until borrar) sufijo[i] = i
        val salida = ByteArrayOutputStream(n)
        var tamano = minimo + 1
        var siguiente = fin + 1
        var anterior = -1
        var acumulado = 0L
        var bits = 0
        var i = 0
        fun cadena(c: Int): IntArray {
            val pila = ArrayList<Int>()
            var x = c
            while (x >= borrar + 2) { pila.add(sufijo[x]); x = prefijo[x] }
            pila.add(x)
            return pila.reversed().toIntArray()
        }
        while (true) {
            while (bits < tamano) {
                if (i >= datos.size) return salida.toByteArray()
                acumulado = acumulado or ((datos[i++].toLong() and 0xFF) shl bits); bits += 8
            }
            val codigo = (acumulado and ((1L shl tamano) - 1)).toInt()
            acumulado = acumulado ushr tamano; bits -= tamano
            if (codigo == borrar) { tamano = minimo + 1; siguiente = fin + 1; anterior = -1; continue }
            if (codigo == fin) break
            if (anterior == -1) { salida.write(codigo); anterior = codigo; continue }
            val entrada = if (codigo < siguiente) cadena(codigo) else cadena(anterior).let { it + it[0] }
            entrada.forEach { salida.write(it) }
            if (siguiente < 4096) {
                prefijo[siguiente] = anterior
                sufijo[siguiente] = entrada[0]
                siguiente++
                if (siguiente == (1 shl tamano) && tamano < 12) tamano++
            }
            anterior = codigo
        }
        return salida.toByteArray()
    }

    private fun codificar(ancho: Int, alto: Int, paleta: IntArray, fotogramas: List<ByteArray>, retardo: Int = 7): ByteArray {
        val b = ByteArrayOutputStream()
        val gif = CodificadorGif(b, ancho, alto, paleta)
        fotogramas.forEach { gif.agregarFotograma(it, retardo) }
        gif.terminar()
        return b.toByteArray()
    }

    @Test
    fun unFotogramaSeLeeIgual() {
        val paleta = intArrayOf(0xFFFFFF, 0x000000, 0x4F46E5)
        val f = ByteArray(10 * 6) { (it % 3).toByte() }
        val leido = leerGif(codificar(10, 6, paleta, listOf(f)))
        assertEquals(10, leido.ancho)
        assertEquals(6, leido.alto)
        assertEquals(256, leido.paleta.size)
        assertEquals(0x4F46E5, leido.paleta[2])
        assertTrue(leido.bucleInfinito)
        assertArrayEquals(f, leido.fotogramas.single())
        assertEquals(listOf(7), leido.retardos)
    }

    @Test
    fun datosAleatoriosLlenanLaTablaLzwYSeReinicia() {
        // 300×300 índices al azar: los códigos pasan de 9 a 12 bits y la
        // tabla se llena varias veces (código «borrar»).
        val r = Random(42)
        val f = ByteArray(300 * 300) { r.nextInt(256).toByte() }
        val paleta = IntArray(256) { it * 0x010101 }
        assertArrayEquals(f, leerGif(codificar(300, 300, paleta, listOf(f))).fotogramas.single())
    }

    @Test
    fun datosRepetitivosSeComprimen() {
        val f = ByteArray(400 * 400)
        val bytes = codificar(400, 400, intArrayOf(0xFFFFFF, 0), listOf(f))
        assertTrue("un fondo liso debería ocupar poco, ocupa ${bytes.size}", bytes.size < 4000)
        assertArrayEquals(f, leerGif(bytes).fotogramas.single())
    }

    @Test
    fun soloSeGuardaLoQueCambiaYLosFotogramasSeAcumulan() {
        val ancho = 50; val alto = 40
        val f1 = ByteArray(ancho * alto)
        val f2 = f1.copyOf().also { for (x in 10..20) it[5 * ancho + x] = 1 }
        val f3 = f2.copyOf().also { it[30 * ancho + 45] = 2 }
        val bytes = codificar(ancho, alto, intArrayOf(0xFFFFFF, 0, 0xFF0000), listOf(f1, f2, f3, f3))
        val leido = leerGif(bytes)
        assertEquals(4, leido.fotogramas.size)
        assertArrayEquals(f1, leido.fotogramas[0])
        assertArrayEquals(f2, leido.fotogramas[1])
        assertArrayEquals(f3, leido.fotogramas[2])
        assertArrayEquals(f3, leido.fotogramas[3]) // sin cambios: sigue igual
    }

    @Test
    fun paletaConFondoYTonosDeCadaColor() {
        val p = paletaGif(0xFFFFFF, listOf(0xFF000000.toInt(), 0x000000, 0xFF0000))
        assertEquals(0xFFFFFF, p[0])
        assertEquals(1 + 2 * 16, p.size) // fondo + 16 tonos × 2 colores distintos
        assertTrue(0x000000 in p)
        assertTrue(0xFF0000 in p)
        // Muchos colores: nunca más de 256 entradas.
        assertTrue(paletaGif(0, List(100) { it * 0x020305 + 1 }).size <= 256)
        // Sin trazo distinto del fondo: solo el fondo.
        assertArrayEquals(intArrayOf(0xFFFFFF), paletaGif(0xFFFFFF, listOf(0xFFFFFF)))
    }

    @Test
    fun mapeadorEligeElColorMasParecido() {
        val m = MapeadorPaleta(intArrayOf(0xFFFFFF, 0x000000, 0x808080))
        assertEquals(0, m.indice(0xFFFEFEFE.toInt()))
        assertEquals(1, m.indice(0x101010))
        assertEquals(2, m.indice(0x7A7A7A))
    }
}
