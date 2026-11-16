package com.espirolateros.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.espirolateros.app.geometria.Alineacion
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.Red
import com.espirolateros.app.geometria.alinear
import com.espirolateros.app.geometria.generarFigura
import com.espirolateros.app.geometria.numeroTexto
import com.espirolateros.app.geometria.parsearLista
import com.espirolateros.app.geometria.parsearLongitudes
import com.espirolateros.app.geometria.redDeAngulos
import com.espirolateros.app.geometria.validarConfig

// === PESTAÑA COMPARAR: estado ===
// Vive dentro de EspiroViewModel (no es un ViewModel aparte) para que la
// galería, los favoritos y el editor puedan mandar figuras a A o B. No se
// guarda entre arranques.

enum class Lado { A, B }

enum class ModoComparacion(val etiqueta: String) {
    APILADAS("Apiladas"),
    SUPERPUESTAS("Superpuestas"),
}

/**
 * Colores fijos de A y B al superponer, para distinguirlas aunque las dos
 * tengan el mismo color. Índigo y naranja (de las muestras del editor): se
 * leen en los dos temas y sobre fondo blanco o negro.
 */
const val COLOR_A = "#4f46e5"
const val COLOR_B = "#f97316"

/** Una figura de la comparación y la configuración con la que se generó. */
class FiguraComparada(val config: Config, val figura: Figura)

/**
 * Las dos figuras alineadas en el mismo marco, cada una de un solo color (el
 * fijo de su lado, aunque sea un patrón complejo). Las usan el lienzo
 * superpuesto y el PNG.
 */
fun capasSuperpuestas(a: FiguraComparada?, b: FiguraComparada?, alineacion: Alineacion): List<CapaLienzo> =
    listOfNotNull(a?.let { it to COLOR_A }, b?.let { it to COLOR_B }).map { (f, color) ->
        val segmentos = alinear(f.figura.segmentos, f.config.red, alineacion).map { it.copy(color = null) }
        CapaLienzo(segmentos, f.config.copy(color = color))
    }

/** «1,1,2 · 45°», «Complejo · 3 grupos»; con « · △» si es triangular. */
fun textoFigura(c: Config): String =
    if (c.complejo) {
        val n = c.grupos.size
        "Complejo · $n ${if (n == 1) "grupo" else "grupos"}"
    } else {
        "${c.patron.joinToString(",")} · ${c.angulosEntrada.joinToString(" ") { numeroTexto(it) + "°" }}"
    } + if (c.red == Red.TRIANGULAR) " · △" else ""

/** Uno de los dos lados: el mini-editor (patrón + ángulos) y la figura pintada. */
class LadoComparacion(val lado: Lado) {
    var patron by mutableStateOf("")
    var grados by mutableStateOf("")
    var actual by mutableStateOf<FiguraComparada?>(null)
        internal set

    // Como en el editor: cada cambio de `pintadoId` repinta el lienzo de este
    // lado (apiladas), con trazado progresivo si `animar`.
    var pintadoId by mutableIntStateOf(0)
        internal set
    var animar by mutableStateOf(false)
        internal set
}

/**
 * Estado de la pestaña Comparar. [colorPorDefecto]: el del tema (negro o
 * blanco) para las figuras del mini-editor; [animarAlPintar]: si la velocidad
 * elegida tiene animación.
 */
class Comparacion(
    private val colorPorDefecto: () -> String,
    private val animarAlPintar: () -> Boolean,
    private val avisar: (String, TipoMensaje) -> Unit,
) {
    val a = LadoComparacion(Lado.A)
    val b = LadoComparacion(Lado.B)

    fun lado(l: Lado): LadoComparacion = if (l == Lado.A) a else b

    var modo by mutableStateOf(ModoComparacion.APILADAS)
        private set
    var alineacion by mutableStateOf(Alineacion.CENTRO)
        private set

    // Lienzo superpuesto: su propio pintadoId, porque un cambio de alineación
    // lo repinta sin tocar los de A y B.
    var pintadoSuperpuesto by mutableIntStateOf(0)
        private set
    var animarSuperpuesto by mutableStateOf(false)
        private set

    // Cambia con cada figura nueva de cualquier lado: los dos lienzos de
    // apiladas vuelven a ×1 para comparar las figuras enteras.
    var reinicioZoom by mutableIntStateOf(0)
        private set

    val ambas: Boolean get() = a.actual != null && b.actual != null

    fun fijarModo(m: ModoComparacion) {
        if (m == modo) return
        modo = m
        // Al cambiar de modo la figura sale completa, sin repetir el trazado.
        a.animar = false
        b.animar = false
        repintarSuperpuesto(animar = false)
    }

    fun fijarAlineacion(al: Alineacion) {
        if (al == alineacion) return
        alineacion = al
        repintarSuperpuesto(animar = false)
    }

    private fun repintarSuperpuesto(animar: Boolean) {
        animarSuperpuesto = animar
        pintadoSuperpuesto++
    }

    /** Lo llama el lienzo superpuesto al terminar el trazado. */
    fun finSuperpuesto() { animarSuperpuesto = false }

    /** Lo llama el lienzo de un lado (apiladas) al terminar el trazado. */
    fun finPintado(l: Lado) { lado(l).animar = false }

    // Pone la figura en su lado y repinta el lienzo que se esté viendo.
    private fun poner(l: LadoComparacion, f: FiguraComparada, animar: Boolean) {
        l.actual = f
        l.animar = animar && modo == ModoComparacion.APILADAS
        l.pintadoId++
        reinicioZoom++
        repintarSuperpuesto(animar && modo == ModoComparacion.SUPERPUESTAS)
    }

    /**
     * Pinta lo escrito en el mini-editor de [l]. La red se deduce de los
     * ángulos (60/120 → triangular), como con los favoritos.
     */
    fun pintar(l: Lado) {
        val ladoActual = lado(l)
        val angulos = parsearLista(ladoActual.grados)
        val config = Config(
            complejo = false,
            patron = parsearLongitudes(ladoActual.patron),
            angulosEntrada = angulos,
            color = colorPorDefecto(), grosor = 1, curvas = false, radioEsquina = 0.6,
            red = redDeAngulos(angulos),
        )
        val error = validarConfig(config)
        if (error != null) {
            avisar("${l.name}: $error", TipoMensaje.ERROR)
            return
        }
        val figura = generarFigura(config)
        poner(ladoActual, FiguraComparada(config, figura), animarAlPintar())
        if (!figura.cerrada) {
            avisar("${l.name}: la figura no se cierra; se ha cortado en ${figura.segmentos.size} segmentos.", TipoMensaje.AVISO)
        }
    }

    /**
     * Pone en [l] una figura que llega de la galería, de favoritos o del
     * editor. Si es simple, su patrón y sus ángulos pasan al mini-editor; si
     * es compleja, el mini-editor se vacía (solo edita patrones simples).
     */
    fun cargar(l: Lado, config: Config, figura: Figura) {
        val ladoActual = lado(l)
        if (config.complejo) {
            ladoActual.patron = ""
            ladoActual.grados = ""
        } else {
            ladoActual.patron = config.patron.joinToString(",")
            ladoActual.grados = config.angulosEntrada.joinToString(",") { numeroTexto(it) }
        }
        // Llega ya pintada (como al cargar en el editor): sin trazado.
        poner(ladoActual, FiguraComparada(config, figura), animar = false)
    }

    /** Tras un cambio de tema: [adaptar] pasa el negro/blanco por defecto al color del tema nuevo. */
    fun adaptarColores(adaptar: (Config) -> Config) {
        for (l in listOf(a, b)) {
            val f = l.actual ?: continue
            l.actual = FiguraComparada(adaptar(f.config), f.figura)
            l.animar = false
            l.pintadoId++
        }
    }
}
