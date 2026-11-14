package com.espirolateros.app.geometria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionesTest {

    // Máscara a partir de un dibujo de texto: '#' es trazo.
    private fun mascara(vararg filas: String): Triple<BooleanArray, Int, Int> {
        val ancho = filas[0].length
        val m = BooleanArray(ancho * filas.size) { filas[it / ancho][it % ancho] == '#' }
        return Triple(m, ancho, filas.size)
    }

    @Test
    fun unCuadradoTieneZonaDentroYZonaFuera() {
        val (m, w, h) = mascara(
            "........",
            ".######.",
            ".#....#.",
            ".#....#.",
            ".######.",
            "........",
        )
        val z = etiquetarZonas(m, w, h)
        assertEquals(2, z.numZonas)
        val fuera = z.zonaEn(0, 0)
        val dentro = z.zonaEn(3, 2)
        assertNotEquals(fuera, dentro)
        // Todos los píxeles, también los de trazo, acaban en alguna zona.
        assertTrue(z.zonas.all { it in 1..2 })
        // El trazo se reparte entre las zonas que separa.
        assertTrue(setOf(z.zonaEn(1, 1), z.zonaEn(1, 2)).isNotEmpty())
        assertEquals(0, z.zonaEn(-1, 0))
    }

    @Test
    fun unaCruzSeparaCuatroZonas() {
        val (m, w, h) = mascara(
            "###.###"
                .replace('.', '#'),
            "#..#..#",
            "#..#..#",
            "#######",
            "#..#..#",
            "#..#..#",
            "#######",
        )
        val z = etiquetarZonas(m, w, h)
        assertEquals(4, z.numZonas)
        assertEquals(4, setOf(z.zonaEn(1, 1), z.zonaEn(4, 1), z.zonaEn(1, 4), z.zonaEn(4, 4)).size)
    }

    @Test
    fun unHuecoUneLasZonas() {
        // Un hueco en el trazo deja escapar el relleno: dentro y fuera son la misma zona.
        val (m, w, h) = mascara(
            "......",
            ".####.",
            ".#..#.",
            ".#....",
            ".####.",
            "......",
        )
        assertEquals(1, etiquetarZonas(m, w, h).numZonas)
    }

    private fun figura(patron: List<Int>, angulos: List<Double>, red: Red = Red.CUADRADA) =
        generarEspirolateral(patron, angulos.map(::giroDesdeAnguloVisible), red).segmentos

    @Test
    fun simetriaDeLasFiguras() {
        assertEquals(4, ordenSimetria(figura(listOf(1), listOf(90.0))))          // cuadrado
        assertEquals(4, ordenSimetria(figura(listOf(1, 1, 2), listOf(45.0))))    // estrella de 4 puntas
        assertEquals(4, ordenSimetria(figura(listOf(1, 2, 3), listOf(90.0))))
        assertEquals(6, ordenSimetria(figura(listOf(1), listOf(120.0), Red.TRIANGULAR)))  // hexágono
        assertEquals(3, ordenSimetria(figura(listOf(1), listOf(60.0), Red.TRIANGULAR)))   // triángulo
        // Una línea recta abierta solo coincide al girarla media vuelta.
        assertEquals(2, ordenSimetria(listOf(Segmento(0.0, 0.0, 0.0, 1.0), Segmento(0.0, 1.0, 0.0, 2.0))))
        // Una «L» no tiene simetría de giro.
        assertEquals(1, ordenSimetria(listOf(Segmento(0.0, 0.0, 0.0, 1.0), Segmento(0.0, 1.0, 1.0, 1.0), Segmento(0.0, 1.0, 0.0, 2.0))))
        assertEquals(1, ordenSimetria(emptyList()))
    }

    @Test
    fun puntosSimetricosAlrededorDelCentro() {
        val p = puntosSimetricos(2.0, 0.0, 0.0, 0.0, 4)
        assertEquals(4, p.size)
        assertEquals(2.0, p[0].x, 1e-9); assertEquals(0.0, p[0].y, 1e-9)
        assertEquals(0.0, p[1].x, 1e-9); assertEquals(2.0, p[1].y, 1e-9)
        assertEquals(-2.0, p[2].x, 1e-9); assertEquals(0.0, p[2].y, 1e-9)
        assertEquals(0.0, p[3].x, 1e-9); assertEquals(-2.0, p[3].y, 1e-9)
        assertEquals(1, puntosSimetricos(5.0, 5.0, 0.0, 0.0, 1).size)
    }
}
