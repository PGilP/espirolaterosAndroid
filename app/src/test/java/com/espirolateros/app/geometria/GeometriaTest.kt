package com.espirolateros.app.geometria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Valores de referencia obtenidos ejecutando con Node el código original de
// la web (js/geometria.js, js/config.js y js/exportar.js): estas pruebas
// comprueban que el port a Kotlin da exactamente los mismos resultados.
class GeometriaTest {

    private fun simple(patron: List<Int>, angulosVisibles: List<Double>): Figura =
        generarEspirolateral(patron, angulosVisibles.map(::giroDesdeAnguloVisible))

    private fun comprobar(
        patron: List<Int>,
        angulos: List<Double>,
        segmentos: Int,
        repeticiones: Int,
        cerrada: Boolean,
        limitesEsperados: Limites,
    ) {
        val figura = simple(patron, angulos)
        assertEquals("segmentos de $patron", segmentos, figura.segmentos.size)
        assertEquals("repeticiones de $patron", repeticiones, figura.repeticiones)
        assertEquals("cerrada de $patron", cerrada, figura.cerrada)
        assertEquals("límites de $patron", limitesEsperados, limites(figura.segmentos))
    }

    @Test
    fun espirolateralesSimples() {
        comprobar(listOf(1), listOf(90.0), 4, 4, true, Limites(-1.0, 0.0, 0.0, 1.0))
        comprobar(listOf(1, 1, 2), listOf(45.0), 28, 8, true, Limites(-2.0, 2.0, 0.0, 4.0))
        comprobar(listOf(1, 2, 3), listOf(90.0), 20, 4, true, Limites(-4.0, 0.0, -2.0, 2.0))
        comprobar(listOf(3, 1, 4, 1, 5), listOf(135.0, 90.0), 140, 16, true, Limites(-10.0, 2.0, -5.0, 7.0))
        comprobar(listOf(2, 3), listOf(45.0, 90.0, 135.0), 30, 6, true, Limites(-3.0, 2.0, -3.0, 8.0))
        comprobar(listOf(1, 2), listOf(135.0), 12, 4, true, Limites(-5.0, 0.0, -2.0, 3.0))
    }

    @Test
    fun figuraQueNoCierraSeCortaEnElLimite() {
        comprobar(listOf(1, 2, 3, 4), listOf(90.0), 5000, 500, false, Limites(-2.0, 1000.0, -1000.0, 1.0))
    }

    @Test
    fun patronComplejoYTextoDeGrupos() {
        val texto = "1,2 a 45° #4f46e5 y 2,3 a 90° #f97316"
        val grupos = parsearGruposTexto(texto)
        assertEquals(2, grupos.size)
        assertEquals(texto, serializarGrupos(grupos))

        val figura = generarPatronComplejo(grupos)
        assertEquals(32, figura.segmentos.size)
        assertEquals(4, figura.repeticiones)
        assertTrue(figura.cerrada)

        val subtrazados = construirTrazado(colocar(figura.segmentos, 24.0, 0.0, 0.0), false, 0.6, "#000000")
        assertEquals(1, subtrazados.size)
        assertEquals(16, subtrazados.sumOf { it.size })
    }

    @Test
    fun gruposSinColorUsanElColorPorDefecto() {
        val grupos = parsearGruposTexto("1,2 a 45° y 3 a 135°", "#ffffff")
        assertEquals(listOf("#ffffff", "#ffffff"), grupos.map { it.color })
        assertEquals(listOf(45.0, 135.0), grupos.map { it.anguloVisible })
    }

    @Test
    fun listasComoParseFloat() {
        assertEquals(listOf(45.0, 90.0), parsearLista("45°, 90 , x,"))
        assertEquals(listOf(1, 2), parsearLongitudes("1, 2.4, 0, -3, abc"))
        assertEquals(listOf(30.0), angulosInvalidos(listOf(45.0, 30.0, 135.0)))
        assertFalse(configsIguales(
            Config(false, patron = listOf(1), angulosEntrada = listOf(90.0), color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6),
            Config(false, patron = listOf(1), angulosEntrada = listOf(45.0), color = "#000000", grosor = 1, curvas = false, radioEsquina = 0.6),
        ))
    }

    @Test
    fun svgDeUnCuadradoConEsquinasCurvas() {
        val config = Config(false, patron = listOf(1), angulosEntrada = listOf(90.0), color = "#000000", grosor = 2, curvas = true, radioEsquina = 0.6)
        val esperado = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="-14 -14 28 28" width="28" height="28">
            <g fill="none" stroke-width="2" stroke-linejoin="round" stroke-linecap="round">
              <path d="M 12 -4.8 L 12 4.8 Q 12 12 4.8 12 L -4.8 12 Q -12 12 -12 4.8 L -12 -4.8 Q -12 -12 -4.8 -12 L 4.8 -12 Q 12 -12 12 -4.8" stroke="#000000"/>
            </g>
            </svg>
        """.trimIndent()
        assertEquals(esperado, generarSVGDeFigura(generarFigura(config), config, 1.0))
    }

    @Test
    fun svgConCrucesSeDescomponeIgualQueEnLaWeb() {
        val config = Config(false, patron = listOf(1, 1, 2), angulosEntrada = listOf(45.0), color = "#000000", grosor = 2, curvas = false, radioEsquina = 0.6)
        val figura = generarFigura(config)
        val subtrazados = construirTrazado(colocar(figura.segmentos, 24.0, 0.0, 0.0), false, 0.6, "#000000")
        assertEquals(listOf(1, 2, 2, 1, 1, 1, 2, 2, 1, 1, 2, 2, 1, 1, 2, 2), subtrazados.map { it.size })

        val svg = generarSVGDeFigura(figura, config, 1.0)
        val lineas = svg.lines()
        assertEquals("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="-50 -50 100 100" width="100" height="100">""", lineas[0])
        assertEquals("""<g fill="none" stroke-width="2">""", lineas[1])
        assertEquals("""  <path d="M 0 -48 L 0 -24" stroke="#000000"/>""", lineas[2])
        assertEquals("""  <path d="M 0 -48 L -24 -48 L 0 -24" stroke="#000000"/>""", lineas[3])
        assertEquals("""  <path d="M -48 0 L -48 -24 L -24 0" stroke="#000000"/>""", lineas[17])

        val curvas = construirTrazado(colocar(figura.segmentos, 24.0, 0.0, 0.0), true, 0.6, "#000000")
        assertEquals(listOf(1, 3, 3, 1, 1, 1, 3, 3, 1, 1, 3, 3, 1, 1, 3, 3), curvas.map { it.size })
        val svgCurvas = generarSVGDeFigura(figura, config.copy(curvas = true), 1.0)
        assertEquals(
            """  <path d="M 0 -48 L -16.8 -48 Q -24 -48 -18.909 -42.909 L 0 -24" stroke="#000000"/>""",
            svgCurvas.lines()[3],
        )
    }
}
