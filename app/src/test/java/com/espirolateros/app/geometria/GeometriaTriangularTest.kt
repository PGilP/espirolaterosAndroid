package com.espirolateros.app.geometria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

// Prototipo de cuadrícula triangular (solo Android): 60° y 120° visibles.
class GeometriaTriangularTest {

    private fun triangular(patron: List<Int>, angulosVisibles: List<Double>): Figura =
        generarEspirolateral(patron, angulosVisibles.map(::giroDesdeAnguloVisible), Red.TRIANGULAR)

    private fun assertPasosUnitarios(figura: Figura) {
        for (s in figura.segmentos) {
            assertEquals("longitud de $s", 1.0, hypot(s.x2 - s.x1, s.y2 - s.y1), 1e-9)
        }
    }

    @Test
    fun unoA60EsUnTrianguloEquilatero() {
        val f = triangular(listOf(1), listOf(60.0))
        assertTrue(f.cerrada)
        assertEquals(3, f.repeticiones)
        assertEquals(3, f.segmentos.size)
        assertPasosUnitarios(f)
    }

    @Test
    fun unoA120EsUnHexagono() {
        val f = triangular(listOf(1), listOf(120.0))
        assertTrue(f.cerrada)
        assertEquals(6, f.repeticiones)
        assertEquals(6, f.segmentos.size)
        assertPasosUnitarios(f)
    }

    @Test
    fun cierraSiLosTramosNoSonMultiploDeTres() {
        val f = triangular(listOf(1, 2), listOf(60.0))
        assertTrue(f.cerrada)
        assertEquals(3, f.repeticiones)
        assertPasosUnitarios(f)

        val g = triangular(listOf(1, 1, 2), listOf(120.0))
        assertTrue(g.cerrada)
        assertPasosUnitarios(g)
    }

    @Test
    fun noCierraConTramosMultiploDeTresSiSeDesplaza() {
        val f = triangular(listOf(1, 2, 3), listOf(60.0))
        assertFalse(f.cerrada)
        // El límite se comprueba al acabar cada repetición: puede pasarse un poco.
        assertTrue(f.segmentos.size >= MAX_SEGMENTOS)
    }

    @Test
    fun patronComplejoMezclando60y120() {
        val grupos = listOf(Grupo(listOf(1), 60.0, "#ff0000"), Grupo(listOf(2), 120.0, "#0000ff"))
        val f = generarPatronComplejo(grupos, Red.TRIANGULAR)
        assertTrue(f.cerrada)
        assertPasosUnitarios(f)
        assertEquals(setOf("#ff0000", "#0000ff"), f.segmentos.map { it.color }.toSet())
    }

    @Test
    fun angulosPorRed() {
        assertEquals(listOf(45.0), angulosInvalidos(listOf(60.0, 45.0, 120.0), Red.TRIANGULAR))
        assertEquals(listOf(60.0), angulosInvalidos(listOf(60.0, 45.0), Red.CUADRADA))
        assertEquals(ANGULOS_PERMITIDOS, Red.CUADRADA.angulosPermitidos)
    }

    @Test
    fun configsIgualesDistingueLaRed() {
        val cuadrada = Config(false, patron = listOf(1), angulosEntrada = listOf(120.0), color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6)
        val tri = cuadrada.copy(red = Red.TRIANGULAR)
        assertNotEquals(true, configsIguales(cuadrada, tri))
        assertTrue(configsIguales(tri, tri.copy(color = "#ffffff")))
    }

    @Test
    fun curvasYSvgFuncionanEnLaRedTriangular() {
        val f = triangular(listOf(1, 1, 2), listOf(120.0))
        val trazado = construirTrazado(f.segmentos, curvas = true, radioFraccion = 0.6, colorBase = "#000000")
        assertTrue(trazado.isNotEmpty())
        assertTrue(generarSVG(trazado, 2, true).startsWith("<svg"))
    }

    @Test
    fun cadaSegmentoCaeSobreUnaLineaDeLaCuadricula() {
        val f = triangular(listOf(1, 2), listOf(60.0))
        val lineas = lineasCuadriculaTriangular(limites(f.segmentos), 1.0)
        for (s in f.segmentos) {
            val sobreAlguna = lineas.any { l ->
                // Ambos extremos del segmento a distancia ~0 de la recta l.
                val dx = l.x2 - l.x1
                val dy = l.y2 - l.y1
                val largo = hypot(dx, dy)
                fun dist(x: Double, y: Double) = abs(dy * (x - l.x1) - dx * (y - l.y1)) / largo
                dist(s.x1, s.y1) < 1e-6 && dist(s.x2, s.y2) < 1e-6
            }
            assertTrue("segmento $s fuera de la cuadrícula", sobreAlguna)
        }
    }

    @Test
    fun redDeducidaDeLosAngulos() {
        assertEquals(Red.TRIANGULAR, redDeAngulos(listOf(60.0)))
        assertEquals(Red.TRIANGULAR, redDeAngulos(listOf(60.0, 120.0, 60.0)))
        assertEquals(Red.CUADRADA, redDeAngulos(listOf(45.0, 90.0)))
        assertEquals(Red.CUADRADA, redDeAngulos(listOf(60.0, 45.0)))
        assertEquals(Red.CUADRADA, redDeAngulos(emptyList()))
    }

    // Lo que se guarda en Supabase (texto de patrón y grados) basta para
    // recuperar la misma figura triangular, en modo simple y complejo.
    @Test
    fun favoritoTriangularSobreviveAlTextoDeSupabase() {
        val simple = Config(
            false, patron = listOf(1, 1, 2), angulosEntrada = listOf(120.0),
            color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6, red = Red.TRIANGULAR,
        )
        val simpleLeido = Config(
            false, patron = parsearLongitudes("1,1,2"), angulosEntrada = parsearLista("120"),
            color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6,
        ).conRedDeducida()
        assertEquals(Red.TRIANGULAR, simpleLeido.red)
        assertTrue(configsIguales(simple, simpleLeido))
        assertEquals(generarFigura(simple), generarFigura(simpleLeido))

        val grupos = listOf(Grupo(listOf(1), 60.0, "#ff0000"), Grupo(listOf(2), 120.0, "#0000ff"))
        val complejo = Config(true, grupos = grupos, color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6, red = Red.TRIANGULAR)
        val complejoLeido = Config(
            true, grupos = parsearGruposTexto(serializarGrupos(grupos)),
            color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6,
        ).conRedDeducida()
        assertEquals(Red.TRIANGULAR, complejoLeido.red)
        assertTrue(configsIguales(complejo, complejoLeido))
    }

    @Test
    fun favoritoCuadradoSigueSiendoCuadrado() {
        val leido = Config(
            false, patron = listOf(1, 1, 2), angulosEntrada = listOf(45.0),
            color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6,
        ).conRedDeducida()
        assertEquals(Red.CUADRADA, leido.red)
    }

    @Test
    fun laRedCuadradaNoCambia() {
        // Mismo resultado con el parámetro explícito que sin él.
        val a = generarEspirolateral(listOf(1, 1, 2), listOf(giroDesdeAnguloVisible(45.0)))
        val b = generarEspirolateral(listOf(1, 1, 2), listOf(giroDesdeAnguloVisible(45.0)), Red.CUADRADA)
        assertEquals(a, b)
    }
}
