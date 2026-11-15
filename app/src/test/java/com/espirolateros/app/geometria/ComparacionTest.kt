package com.espirolateros.app.geometria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt

class ComparacionTest {

    private fun simple(patron: List<Int>, angulos: List<Double>) = Config(
        complejo = false, patron = patron, angulosEntrada = angulos,
        color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6,
    ).conRedDeducida()

    @Test
    fun alinearPorOrigenNoMueveLaFigura() {
        val f = generarFigura(simple(listOf(1, 1, 2), listOf(45.0)))
        assertEquals(f.segmentos, alinear(f.segmentos, Red.CUADRADA, Alineacion.ORIGEN))
    }

    @Test
    fun alinearPorCentroLlevaElCentroCercaDelOrigenSobreLaRed() {
        val f = generarFigura(simple(listOf(1, 2, 3), listOf(90.0)))
        val alineados = alinear(f.segmentos, Red.CUADRADA, Alineacion.CENTRO)
        val l = limites(alineados)
        // Centro a menos de medio paso del (0,0)...
        assertTrue(abs((l.minX + l.maxX) / 2) <= 0.5)
        assertTrue(abs((l.minY + l.maxY) / 2) <= 0.5)
        // ...y los vértices siguen en coordenadas enteras.
        assertTrue(alineados.all { it.x1 == round(it.x1) && it.y1 == round(it.y1) })
    }

    @Test
    fun elNodoTriangularMasCercanoEsUnNodoDeLaRed() {
        val p = nodoCercano(1.0, 2.3, Red.TRIANGULAR)
        // x = -b·√3/2 con b entero; y - b/2 entero.
        val b = -p.x / (sqrt(3.0) / 2)
        assertEquals(round(b), b, 1e-9)
        assertEquals(round(p.y - b / 2), p.y - b / 2, 1e-9)
        assertTrue(abs(p.x - 1.0) < 1 && abs(p.y - 2.3) < 1)
    }

    @Test
    fun colocarConLimitesComunesRespetaLasPosicionesRelativas() {
        val a = listOf(Segmento(0.0, 0.0, 1.0, 0.0))
        val b = listOf(Segmento(2.0, 0.0, 3.0, 0.0))
        val comunes = limites(a + b)
        val pa = colocar(a, 10.0, 100.0, 100.0, comunes)
        val pb = colocar(b, 10.0, 100.0, 100.0, comunes)
        assertEquals(85.0, pa[0].x1, 1e-9)
        assertEquals(105.0, pb[0].x1, 1e-9)
        // Sin límites, cada figura se centra por su cuenta (como antes).
        assertEquals(95.0, colocar(b, 10.0, 100.0, 100.0)[0].x1, 1e-9)
    }

    @Test
    fun diferenciasMarcaSoloLoQueCambia() {
        val d = diferenciasConfig(simple(listOf(1, 1, 2), listOf(45.0)), simple(listOf(1, 1, 2), listOf(90.0)))
        assertEquals(listOf("Tipo", "Red", "Patrón", "Ángulos"), d.map { it.campo })
        assertEquals(listOf(false, false, false, true), d.map { it.distinta })
        assertEquals("45°", d[3].a)
    }

    @Test
    fun diferenciasDeRedYDeComplejo() {
        val complejo = Config(
            complejo = true, grupos = listOf(Grupo(listOf(1, 2), 60.0, "#ff0000"), Grupo(listOf(3), 120.0, "#00ff00")),
            color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6,
        ).conRedDeducida()
        val d = diferenciasConfig(simple(listOf(1), listOf(90.0)), complejo)
        assertEquals("Complejo", d[0].b)
        assertEquals("Triangular", d[1].b)
        assertEquals("1,2 | 3", d[2].b)
        assertEquals("60°, 120°", d[3].b)
        assertTrue(d.all { it.distinta })
    }

    @Test
    fun validarConfig() {
        assertNull(validarConfig(simple(listOf(1, 1, 2), listOf(45.0))))
        assertNotNull(validarConfig(simple(emptyList(), listOf(45.0))))
        // 60 y 90 mezclados: la red deducida es cuadrada y 60 no vale.
        val mezcla = validarConfig(simple(listOf(1), listOf(60.0, 90.0)))
        assertTrue(mezcla!!.contains("no válido: 60"))
        assertFalse(validarConfig(simple(listOf(1), listOf(60.0))) != null)
    }
}
