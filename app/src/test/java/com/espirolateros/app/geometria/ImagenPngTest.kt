package com.espirolateros.app.geometria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagenPngTest {

    @Test
    fun colorSegunElFondo() {
        assertEquals("#000000", colorParaFondo("#FFFFFF", FondoPng.BLANCO))
        assertEquals("#000000", colorParaFondo("#ffffff", FondoPng.BLANCO))
        assertEquals("#FFFFFF", colorParaFondo("#000000", FondoPng.NEGRO))
        // El resto de colores no cambia.
        assertEquals("#F97316", colorParaFondo("#F97316", FondoPng.BLANCO))
        assertEquals("#000000", colorParaFondo("#000000", FondoPng.BLANCO))
        assertEquals("#FFFFFF", colorParaFondo("#FFFFFF", FondoPng.NEGRO))
        // Sobre transparente, nada cambia.
        assertEquals("#FFFFFF", colorParaFondo("#FFFFFF", FondoPng.TRANSPARENTE))
        assertEquals("#000000", colorParaFondo("#000000", FondoPng.TRANSPARENTE))
    }

    @Test
    fun ladoMayorFijoYProporcionesDeLaFigura() {
        // Figura de 4 × 2 unidades: el ancho manda.
        val l = lienzoPng(Limites(0.0, 4.0, 0.0, 2.0))
        assertEquals(LADO_MAYOR_PNG, l.ancho)
        assertEquals((2 * l.factor + 2 * MARGEN_PNG).toInt(), l.alto)
        assertEquals((LADO_MAYOR_PNG - 2 * MARGEN_PNG) / 4, l.factor, 1e-9)

        // Más alta que ancha: el alto manda.
        val alta = lienzoPng(Limites(-1.0, 1.0, 0.0, 10.0))
        assertEquals(LADO_MAYOR_PNG, alta.alto)
        assertTrue(alta.ancho < alta.alto)
    }

    @Test
    fun unaLineaRectaTieneTamanoValido() {
        val l = lienzoPng(Limites(0.0, 0.0, 0.0, 5.0))
        assertEquals(LADO_MAYOR_PNG, l.alto)
        assertEquals(2 * MARGEN_PNG.toInt(), l.ancho)
    }

    @Test
    fun ajustarColoresSoloTocaLosQueDesaparecerian() {
        val subtrazados = listOf(
            listOf(
                Linea(Punto(0.0, 0.0), Punto(1.0, 0.0), "#FFFFFF"),
                Curva(Punto(1.0, 0.0), Punto(1.0, 1.0), Punto(0.0, 1.0), "#F97316"),
            ),
        )
        val sobreBlanco = ajustarColoresAlFondo(subtrazados, FondoPng.BLANCO)
        assertEquals(listOf("#000000", "#F97316"), sobreBlanco.flatten().map { it.color })
        // Las coordenadas no cambian.
        assertEquals(subtrazados.flatten().map { it.de }, sobreBlanco.flatten().map { it.de })
        // Transparente devuelve lo mismo.
        assertSame(subtrazados, ajustarColoresAlFondo(subtrazados, FondoPng.TRANSPARENTE))
    }
}
