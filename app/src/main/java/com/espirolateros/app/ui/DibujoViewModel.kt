package com.espirolateros.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.espirolateros.app.datos.AlmacenDibujos
import com.espirolateros.app.datos.DibujoGuardado
import com.espirolateros.app.datos.FiguraGuardada
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.GROSOR_MASCARA
import com.espirolateros.app.geometria.LADO_MAYOR_DIBUJO
import com.espirolateros.app.geometria.MARGEN_DIBUJO
import com.espirolateros.app.geometria.MapaZonas
import com.espirolateros.app.geometria.Segmento
import com.espirolateros.app.geometria.Simetria
import com.espirolateros.app.geometria.colocar
import com.espirolateros.app.geometria.configsIguales
import com.espirolateros.app.geometria.construirTrazado
import com.espirolateros.app.geometria.etiquetarZonas
import com.espirolateros.app.geometria.generarFigura
import com.espirolateros.app.geometria.lienzoPng
import com.espirolateros.app.geometria.limites
import com.espirolateros.app.geometria.puntosSimetricos
import com.espirolateros.app.geometria.simetria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

// === PESTAÑA DIBUJO (MANDALAS): estado ===
// Colorea por zonas la figura del editor. La imagen de relleno tiene su propio
// tamaño fijo (LADO_MAYOR_DIBUJO); las líneas se dibujan encima como vectores,
// con el color del editor (así siguen al tema). Cada zona tiene un color
// (0 = sin color); el relleno es «pintar todos los píxeles de esa zona».

enum class HerramientaDibujo { RELLENO, GOMA }

/** La figura preparada para colorear, en píxeles de la imagen de relleno. */
class LienzoDibujo(
    val ancho: Int,
    val alto: Int,
    /** Segmentos ya colocados en la imagen (para regenerar las líneas al cambiar de color). */
    val colocados: List<Segmento>,
    val rutas: List<RutaColor>,
    val zonas: MapaZonas,
    val simetria: Simetria,
    /** Un píxel de cada zona (índice), para leer su color de un dibujo guardado. */
    val primerPixel: IntArray,
)

/** Un relleno deshacible: la zona y sus colores antes y después (ARGB, 0 = sin color). */
private class Cambio(val zona: Int, val antes: Int, val despues: Int)

class DibujoViewModel(app: Application) : AndroidViewModel(app) {

    private val almacen = AlmacenDibujos(app.filesDir)

    /** Figura que se está coloreando (la del editor). */
    var config by mutableStateOf<Config?>(null)
        private set
    var lienzo by mutableStateOf<LienzoDibujo?>(null)
        private set
    var preparando by mutableStateOf(false)
        private set

    /** Capa de relleno (transparente donde no hay color). [version] cambia cada vez que se pinta. */
    var imagenRelleno by mutableStateOf<ImageBitmap?>(null)
        private set
    var version by mutableIntStateOf(0)
        private set

    var color by mutableStateOf("#F97316")
        private set
    var herramienta by mutableStateOf(HerramientaDibujo.RELLENO)
        private set
    var simetriaActiva by mutableStateOf(true)
        private set
    var puedeDeshacer by mutableStateOf(false)
        private set
    var puedeRehacer by mutableStateOf(false)
        private set
    var hayColor by mutableStateOf(false)
        private set

    /** Dibujos guardados en el móvil, del más reciente al más antiguo. */
    var dibujos by mutableStateOf<List<DibujoGuardado>>(emptyList())
        private set

    /** Figura generada de [config] (para exportar el dibujo). */
    var figura: Figura? = null
        private set
    private var relleno: Bitmap? = null
    private var pixeles = IntArray(0)
    private var colorZona = IntArray(0)
    private var idActual: String? = null
    private var cambiosSinGuardar = false
    private val historial = ArrayDeque<List<Cambio>>()
    private val rehacer = ArrayDeque<List<Cambio>>()
    private var preparacion: Job? = null

    init {
        refrescarDibujos()
    }

    fun fijarColor(nuevo: String) {
        color = nuevo
        herramienta = HerramientaDibujo.RELLENO
    }

    fun fijarHerramienta(h: HerramientaDibujo) { herramienta = h }
    fun alternarSimetria() { simetriaActiva = !simetriaActiva }

    /**
     * La figura del editor ha cambiado (o se entra en la pestaña). Si es la
     * misma forma, solo se actualiza el color de las líneas (p. ej. al cambiar
     * de tema) y se conserva lo coloreado; si es otra, se guarda el dibujo
     * anterior y se empieza uno nuevo.
     */
    fun usarFigura(c: Config?, f: Figura?) {
        val actual = config
        if (c == null || f == null || f.segmentos.isEmpty()) {
            guardarSiHaceFalta()
            reiniciar(null, null)
            return
        }
        if (actual != null && mismaForma(actual, c)) {
            if (c != actual) {
                config = c
                lienzo?.let { lienzo = it.conLineas(c) }
            }
            return
        }
        guardarSiHaceFalta()
        reiniciar(c, f)
        preparar(c, f, rellenoGuardado = null)
    }

    /** Abre un dibujo guardado. [alCargarEnEditor] pone su figura en el editor. */
    fun abrir(d: DibujoGuardado, alCargarEnEditor: (Config) -> Unit) {
        guardarSiHaceFalta()
        val c = d.figura.aConfig()
        val f = generarFigura(c)
        reiniciar(c, f)
        idActual = d.id
        alCargarEnEditor(c)
        preparacion = viewModelScope.launch {
            val guardado = withContext(Dispatchers.IO) { almacen.cargarRelleno(d.id) }
            preparar(c, f, guardado)
        }
    }

    fun borrarGuardado(id: String) {
        if (id == idActual) {
            // Lo que hay en pantalla deja de estar guardado: no se vuelve a
            // guardar salvo que se siga coloreando.
            idActual = null
            cambiosSinGuardar = false
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { almacen.borrar(id) }
            refrescarDibujos()
        }
    }

    /** Capa de relleno de un dibujo guardado, a tamaño completo (para exportarlo). */
    suspend fun rellenoGuardado(id: String): Bitmap? = withContext(Dispatchers.IO) { almacen.cargarRelleno(id) }

    suspend fun miniatura(id: String): Bitmap? = withContext(Dispatchers.IO) { almacen.cargarMiniatura(id) }

    /** Capa de relleno actual (para exportar el dibujo en curso). */
    fun rellenoActual(): Bitmap? = relleno

    /** Toque en (x, y), en píxeles de la imagen de relleno. */
    fun tocar(x: Float, y: Float) {
        val lz = lienzo ?: return
        val s = lz.simetria
        val puntos = if (simetriaActiva && s.orden > 1) puntosSimetricos(x.toDouble(), y.toDouble(), s.cx, s.cy, s.orden)
        else listOf(com.espirolateros.app.geometria.Punto(x.toDouble(), y.toDouble()))
        val zonas = puntos.map { lz.zonas.zonaEn(it.x.roundToInt(), it.y.roundToInt()) }.filter { it > 0 }.distinct()
        val nuevo = if (herramienta == HerramientaDibujo.GOMA) 0 else colorDeHex(color).toArgb()
        val cambios = zonas.filter { colorZona[it] != nuevo }.map { Cambio(it, colorZona[it], nuevo) }
        if (cambios.isEmpty()) return
        aplicar(cambios, adelante = true)
        historial.addLast(cambios)
        if (historial.size > HISTORIAL_DIBUJO) historial.removeFirst()
        rehacer.clear()
        actualizarBotones()
    }

    fun deshacer() {
        val cambios = historial.removeLastOrNull() ?: return
        aplicar(cambios, adelante = false)
        rehacer.addLast(cambios)
        actualizarBotones()
    }

    fun rehacer() {
        val cambios = rehacer.removeLastOrNull() ?: return
        aplicar(cambios, adelante = true)
        historial.addLast(cambios)
        actualizarBotones()
    }

    /** Quita todos los colores, como un solo paso que se puede deshacer. */
    fun borrarTodo() {
        val cambios = colorZona.indices.filter { colorZona[it] != 0 }.map { Cambio(it, colorZona[it], 0) }
        if (cambios.isEmpty()) return
        aplicar(cambios, adelante = true)
        historial.addLast(cambios)
        rehacer.clear()
        actualizarBotones()
    }

    /**
     * Guarda el dibujo en el móvil si ha cambiado. Si se le han quitado todos
     * los colores, se borra en vez de guardarse vacío.
     */
    fun guardarSiHaceFalta() {
        if (!cambiosSinGuardar) return
        val c = config ?: return
        val r = relleno ?: return
        cambiosSinGuardar = false
        val id = idActual
        if (colorZona.none { it != 0 }) {
            if (id != null) {
                idActual = null
                viewModelScope.launch {
                    withContext(Dispatchers.IO) { almacen.borrar(id) }
                    refrescarDibujos()
                }
            }
            return
        }
        val nuevoId = id ?: UUID.randomUUID().toString().also { idActual = it }
        // Copia: se puede seguir coloreando mientras se escribe el archivo.
        val copia = r.copy(Bitmap.Config.ARGB_8888, false)
        val datos = DibujoGuardado(nuevoId, System.currentTimeMillis(), FiguraGuardada.de(c))
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { almacen.guardar(datos, copia) } }
            refrescarDibujos()
        }
    }

    fun refrescarDibujos() {
        viewModelScope.launch { dibujos = withContext(Dispatchers.IO) { almacen.listar() } }
    }

    override fun onCleared() {
        // Último intento al cerrar: síncrono, porque viewModelScope ya no sirve.
        if (cambiosSinGuardar && colorZona.any { it != 0 }) {
            val c = config
            val r = relleno
            if (c != null && r != null) {
                val id = idActual ?: UUID.randomUUID().toString()
                runCatching { almacen.guardar(DibujoGuardado(id, System.currentTimeMillis(), FiguraGuardada.de(c)), r) }
            }
        }
    }

    // --- Interno ---

    private fun reiniciar(c: Config?, f: Figura?) {
        preparacion?.cancel()
        config = c
        figura = f
        lienzo = null
        imagenRelleno = null
        relleno = null
        pixeles = IntArray(0)
        colorZona = IntArray(0)
        idActual = null
        cambiosSinGuardar = false
        historial.clear()
        rehacer.clear()
        actualizarBotones()
    }

    private fun preparar(c: Config, f: Figura, rellenoGuardado: Bitmap?) {
        preparacion?.cancel()
        preparacion = viewModelScope.launch {
            preparando = true
            val listo = withContext(Dispatchers.Default) { construir(c, f, rellenoGuardado) }
            lienzo = listo.lienzo
            pixeles = listo.pixeles
            colorZona = listo.colorZona
            relleno = listo.bitmap
            imagenRelleno = listo.bitmap.asImageBitmap()
            version++
            preparando = false
            actualizarBotones()
        }
    }

    private class Preparado(val lienzo: LienzoDibujo, val bitmap: Bitmap, val pixeles: IntArray, val colorZona: IntArray)

    // Rasteriza las líneas sin suavizado (una máscara sin huecos), etiqueta las
    // zonas y, si es un dibujo guardado, recupera el color de cada zona.
    private fun construir(c: Config, f: Figura, guardado: Bitmap?): Preparado {
        val geo = lienzoPng(limites(f.segmentos), LADO_MAYOR_DIBUJO, MARGEN_DIBUJO)
        val colocados = colocar(f.segmentos, geo.factor, geo.ancho / 2.0, geo.alto / 2.0)
        val rutas = construirRutas(construirTrazado(colocados, c.curvas, c.radioEsquina, c.color))

        val mascara = createBitmap(geo.ancho, geo.alto)
        val pincel = Paint().apply {
            isAntiAlias = false
            style = Paint.Style.STROKE
            strokeWidth = GROSOR_MASCARA
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            setColor(android.graphics.Color.BLACK)
        }
        val canvas = Canvas(mascara)
        for (r in rutas) canvas.drawPath(r.ruta.asAndroidPath(), pincel)
        val n = geo.ancho * geo.alto
        val px = IntArray(n)
        mascara.getPixels(px, 0, geo.ancho, 0, 0, geo.ancho, geo.alto)
        mascara.recycle()
        val linea = BooleanArray(n) { px[it] != 0 }
        val zonas = etiquetarZonas(linea, geo.ancho, geo.alto)

        val primerPixel = IntArray(zonas.numZonas + 1) { -1 }
        for (i in 0 until n) {
            val z = zonas.zonas[i]
            if (primerPixel[z] == -1) primerPixel[z] = i
        }
        val colorZona = IntArray(zonas.numZonas + 1)
        // Un dibujo guardado con otro tamaño (otra versión de la app) se ignora.
        if (guardado != null && guardado.width == geo.ancho && guardado.height == geo.alto) {
            for (z in 1..zonas.numZonas) {
                val i = primerPixel[z]
                if (i >= 0) colorZona[z] = guardado[i % geo.ancho, i / geo.ancho]
            }
        }
        val pixeles = IntArray(n) { colorZona[zonas.zonas[it]] }
        val bitmap = createBitmap(geo.ancho, geo.alto)
        bitmap.setPixels(pixeles, 0, geo.ancho, 0, 0, geo.ancho, geo.alto)

        val lienzo = LienzoDibujo(geo.ancho, geo.alto, colocados, rutas, zonas, simetria(colocados), primerPixel)
        return Preparado(lienzo, bitmap, pixeles, colorZona)
    }

    private fun LienzoDibujo.conLineas(c: Config) = LienzoDibujo(
        ancho, alto, colocados,
        construirRutas(construirTrazado(colocados, c.curvas, c.radioEsquina, c.color)),
        zonas, simetria, primerPixel,
    )

    private fun aplicar(cambios: List<Cambio>, adelante: Boolean) {
        val lz = lienzo ?: return
        val r = relleno ?: return
        val afectada = BooleanArray(colorZona.size)
        for (c in cambios) {
            colorZona[c.zona] = if (adelante) c.despues else c.antes
            afectada[c.zona] = true
        }
        val zonas = lz.zonas.zonas
        for (i in pixeles.indices) {
            val z = zonas[i]
            if (afectada[z]) pixeles[i] = colorZona[z]
        }
        r.setPixels(pixeles, 0, lz.ancho, 0, 0, lz.ancho, lz.alto)
        version++
        cambiosSinGuardar = true
    }

    private fun actualizarBotones() {
        puedeDeshacer = historial.isNotEmpty()
        puedeRehacer = rehacer.isNotEmpty()
        hayColor = colorZona.any { it != 0 }
    }

    private companion object {
        const val HISTORIAL_DIBUJO = 200
    }
}

/** Misma forma (y misma máscara): el color y el grosor de las líneas no cuentan. */
private fun mismaForma(a: Config, b: Config): Boolean =
    configsIguales(a, b) && a.curvas == b.curvas && (!a.curvas || a.radioEsquina == b.radioEsquina)
