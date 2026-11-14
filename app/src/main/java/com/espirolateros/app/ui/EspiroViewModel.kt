package com.espirolateros.app.ui

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.espirolateros.app.datos.FilaFavorito
import com.espirolateros.app.datos.NuevoFavorito
import com.espirolateros.app.datos.RepositorioFavoritos
import com.espirolateros.app.datos.ResultadoAgregar
import com.espirolateros.app.datos.ResultadoRegistro
import androidx.core.content.edit
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.Grupo
import com.espirolateros.app.geometria.Red
import com.espirolateros.app.geometria.angulosInvalidos
import com.espirolateros.app.geometria.configsIguales
import com.espirolateros.app.geometria.conRedDeducida
import com.espirolateros.app.geometria.generarEspirolateral
import com.espirolateros.app.geometria.generarFigura
import com.espirolateros.app.geometria.generarPatronComplejo
import com.espirolateros.app.geometria.generarSVGDeFigura
import com.espirolateros.app.geometria.giroDesdeAnguloVisible
import com.espirolateros.app.geometria.numeroTexto
import com.espirolateros.app.geometria.parsearGruposTexto
import com.espirolateros.app.geometria.parsearLista
import com.espirolateros.app.geometria.parsearLongitudes
import com.espirolateros.app.geometria.parsearNumero
import com.espirolateros.app.geometria.serializarGrupos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.random.Random

// === APLICACIÓN === (port de js/main.js: estado y acciones, sin interfaz)

/** Pestañas, en el orden de la barra (las transiciones usan el ordinal para el sentido). */
enum class Vista { EDITOR, DIBUJO, GALERIA, FAVORITOS }

enum class TipoMensaje { EXITO, AVISO, ERROR }

/** Acción que ofrece un aviso (botón del snackbar). */
enum class AccionMensaje(val etiqueta: String) {
    DESHACER_LIMPIEZA("Deshacer"),
    DESHACER_BORRADO("Deshacer"),
}

/** Aviso (snackbar); `id` distingue dos avisos seguidos con el mismo texto. */
data class Mensaje(val texto: String, val tipo: TipoMensaje, val id: Int = 0, val accion: AccionMensaje? = null)

/** Apariencia elegida: la del sistema o una fija. */
enum class ModoTema(val etiqueta: String) { SISTEMA("Sistema"), CLARO("Claro"), OSCURO("Oscuro") }

/** Botón que muestra «Pintando...» mientras dura el trazado animado. */
enum class BotonPintado { PINTAR, ALEATORIO, DESHACER }

enum class EstadoFavoritos { LISTO, CARGANDO, ERROR }

/**
 * Velocidad del trazado progresivo: el «lápiz» avanza a velocidad constante
 * (unidades de la figura por segundo), con una duración mínima y un tope.
 */
enum class VelocidadTrazado(val etiqueta: String, val unidadesPorSegundo: Double, val minMs: Int, val maxMs: Int) {
    LENTA("Lenta", 8.0, 600, 8000),
    NORMAL("Normal", 25.0, 400, 3000),
    RAPIDA("Rápida", 80.0, 250, 1200),
    NINGUNA("Sin animación", 0.0, 0, 0),
}

/** Fila editable de un grupo del patrón complejo (texto tal cual se escribe). */
data class GrupoEdicion(val id: Long, val longitudes: String, val anguloVisible: Double, val color: String)

/** Lo que hay escrito en el formulario, se haya pintado o no. */
data class Formulario(
    val patron: String = "1,1,2",
    val grados: String = "45",
    val complejo: Boolean = false,
    /** Prototipo: cuadrícula triangular (60°/120°). No se guarda entre arranques. */
    val triangular: Boolean = false,
    val grupos: List<GrupoEdicion> = emptyList(),
    val escala: String = "1",
    val color: String = "#000000",
    val grosor: String = "1",
    val curvas: Boolean = false,
    /** 5-100, como el control deslizante de la web. */
    val radioEsquina: Int = 60,
)

/** Texto de patrón/grados con el que se generó una figura (lo que se guarda en Supabase). */
data class Entrada(val patron: String, val grados: String)

data class Instantanea(val config: Config?, val figura: Figura?, val entrada: Entrada?)

private val contadorElementos = AtomicLong()

class ElementoGaleria(val config: Config, val figura: Figura, val entrada: Entrada) {
    /** Clave estable para la rejilla. */
    val id: Long = contadorElementos.incrementAndGet()

    /** Se calcula una sola vez (normalmente en segundo plano, al crear el elemento). */
    val miniatura: DibujoMiniatura? by lazy { dibujoMiniatura(figura, config) }
}

const val COLOR_CLARO = "#000000"
const val COLOR_OSCURO = "#ffffff"

/** Colores rápidos: negro, blanco, los tres tonos de la interfaz y cinco más. */
val MUESTRAS_COLOR = listOf(
    "#000000" to "Negro", "#ffffff" to "Blanco",
    "#4f46e5" to "Índigo", "#f97316" to "Naranja", "#16a34a" to "Verde", "#dc2626" to "Rojo",
    "#eab308" to "Amarillo", "#06b6d4" to "Cian", "#a855f7" to "Violeta", "#ec4899" to "Rosa",
)

private const val HISTORIAL_MAX = 300
private const val GALERIA_MAX = 300
private const val INTENTOS_ALEATORIO_MAX = 300
/** Preferencia antigua (claro/oscuro como booleano); se borra al arrancar. */
private const val CLAVE_TEMA_ANTIGUA = "tema"
private const val CLAVE_MODO_TEMA = "modo_tema"
private const val CLAVE_VELOCIDAD = "velocidad"
private const val CLAVE_CUADRICULA = "mostrar_cuadricula"

class EspiroViewModel(app: Application) : AndroidViewModel(app) {

    private val preferencias = app.getSharedPreferences("espirolateros", Context.MODE_PRIVATE)
    private val repositorio = RepositorioFavoritos()

    var modoTema by mutableStateOf(modoTemaInicial())
        private set

    /** Si la interfaz se ve en oscuro ahora mismo (lo informa la actividad). */
    var temaOscuro by mutableStateOf(oscuroInicial(app))
        private set

    var formulario by mutableStateOf(Formulario(color = colorPorDefecto()))
        private set

    var velocidad by mutableStateOf(
        VelocidadTrazado.entries.firstOrNull { it.name == preferencias.getString(CLAVE_VELOCIDAD, null) }
            ?: VelocidadTrazado.NORMAL
    )
        private set

    /** Cuadrícula de fondo del lienzo (solo en pantalla: las exportaciones no la llevan). */
    var mostrarCuadricula by mutableStateOf(preferencias.getBoolean(CLAVE_CUADRICULA, true))
        private set

    // Figura pintada y la configuración con la que se generó.
    var config by mutableStateOf<Config?>(null)
        private set
    var figura by mutableStateOf<Figura?>(null)
        private set
    private var entrada: Entrada? = null

    // Pila de instantáneas para «Deshacer» (solo retroceso, sin rehacer).
    private val historial = ArrayDeque<Instantanea>()
    var hayHistorial by mutableStateOf(false)
        private set

    /** Lo pintado en esta sesión; no se vacía al limpiar ni al deshacer. */
    val galeria = mutableStateListOf<ElementoGaleria>()

    var vista by mutableStateOf(Vista.EDITOR)
        private set
    var soloDibujo by mutableStateOf(false)
        private set

    var mensaje by mutableStateOf<Mensaje?>(null)
        private set
    private var contadorMensajes = 0

    // Cada cambio de `pintadoId` pide al lienzo que repinte; `animar` dice si
    // con trazado progresivo. Mientras dura, los botones de pintado se bloquean.
    var pintadoId by mutableIntStateOf(0)
        private set
    var animar by mutableStateOf(false)
        private set
    var bloqueado by mutableStateOf(false)
        private set
    var botonPintando by mutableStateOf<BotonPintado?>(null)
        private set

    /** Escala realmente pintada cuando hubo que encoger la figura para que quepa; null si cabe. */
    var escalaEfectiva by mutableStateOf<Double?>(null)
        private set

    var emailSesion by mutableStateOf<String?>(null)
        private set
    var favoritos by mutableStateOf<List<FilaFavorito>>(emptyList())
        private set
    // Forma geométrica de cada favorito, para la estrella de la galería sin
    // volver a parsear textos en cada tarjeta.
    private var configsFavoritas by mutableStateOf<List<Pair<FilaFavorito, Config>>>(emptyList())
    // Figura y miniatura ya generadas de cada favorito (solo hilo principal).
    private var reconstruidas: Map<FilaFavorito, ElementoGaleria> = emptyMap()
    var estadoFavoritos by mutableStateOf(EstadoFavoritos.LISTO)
        private set

    var authAbierto by mutableStateOf(false)
        private set
    var authMensaje by mutableStateOf<Mensaje?>(null)
        private set
    var authOcupado by mutableStateOf(false)
        private set

    private var contadorGrupos = 0L

    init {
        viewModelScope.launch {
            repositorio.emailSesion.collect { email ->
                emailSesion = email
                // El diálogo siempre se cierra al cambiar de estado, para no
                // dejarlo abierto con un formulario que ya no aplica.
                if (email != null) cerrarAuth()
                refrescarFavoritos()
            }
        }
    }

    // === Tema ===

    // Por defecto se sigue el tema del sistema; solo cambia si se elige otro
    // en el menú. La preferencia del botón antiguo (claro/oscuro) se descarta.
    private fun modoTemaInicial(): ModoTema {
        if (preferencias.contains(CLAVE_TEMA_ANTIGUA)) {
            preferencias.edit { remove(CLAVE_TEMA_ANTIGUA) }
        }
        return ModoTema.entries.firstOrNull { it.name == preferencias.getString(CLAVE_MODO_TEMA, null) }
            ?: ModoTema.SISTEMA
    }

    private fun oscuroInicial(app: Application): Boolean = when (modoTema) {
        ModoTema.CLARO -> false
        ModoTema.OSCURO -> true
        ModoTema.SISTEMA -> {
            val modoNoche = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            modoNoche == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun fijarModoTema(modo: ModoTema) {
        modoTema = modo
        preferencias.edit { putString(CLAVE_MODO_TEMA, modo.name) }
    }

    // Negro sobre lienzo claro, blanco sobre lienzo oscuro.
    private fun colorPorDefecto(): String = if (temaOscuro) COLOR_OSCURO else COLOR_CLARO

    /** La actividad avisa de si la interfaz se ve en oscuro (por el modo elegido o por el sistema). */
    fun aplicarModoOscuro(oscuro: Boolean) {
        if (oscuro == temaOscuro) return
        temaOscuro = oscuro
        val color = colorPorDefecto()
        formulario = formulario.copy(color = color)
        // Una figura pintada antes del cambio se quedaría con el color del
        // tema anterior, invisible sobre el fondo nuevo: se actualiza y se
        // repinta al instante.
        if (hayFigura()) {
            config = config?.copy(color = color)
            repintarSinAnimar()
        }
    }

    fun fijarVelocidad(nueva: VelocidadTrazado) {
        velocidad = nueva
        preferencias.edit { putString(CLAVE_VELOCIDAD, nueva.name) }
    }

    fun alternarCuadricula() {
        mostrarCuadricula = !mostrarCuadricula
        preferencias.edit { putBoolean(CLAVE_CUADRICULA, mostrarCuadricula) }
    }

    // === Formulario ===

    fun fijarPatron(texto: String) { formulario = formulario.copy(patron = texto) }
    fun fijarGrados(texto: String) { formulario = formulario.copy(grados = texto) }
    fun fijarEscala(texto: String) { formulario = formulario.copy(escala = texto) }
    fun fijarColor(color: String) { formulario = formulario.copy(color = color) }
    fun fijarGrosor(texto: String) { formulario = formulario.copy(grosor = texto) }
    fun fijarCurvas(curvas: Boolean) { formulario = formulario.copy(curvas = curvas) }
    fun fijarRadioEsquina(radio: Int) { formulario = formulario.copy(radioEsquina = radio.coerceIn(5, 100)) }

    fun fijarComplejo(complejo: Boolean) {
        // La primera vez arranca con un grupo ya relleno con el patrón y el
        // primer ángulo del modo simple: una fila vacía solo mostraba el
        // texto de ejemplo en gris, que parecía un valor de verdad.
        val grupos = if (complejo && formulario.grupos.isEmpty()) listOf(grupoDesdeModoSimple()) else formulario.grupos
        formulario = formulario.copy(complejo = complejo, grupos = grupos)
    }

    /** Red del formulario actual. */
    val red: Red get() = if (formulario.triangular) Red.TRIANGULAR else Red.CUADRADA

    // Al cambiar de red, los ángulos que no valen en la nueva pasan al primero
    // que sí vale (45 o 60), para que «Pintar» funcione a la primera.
    fun fijarTriangular(triangular: Boolean) {
        val nuevaRed = if (triangular) Red.TRIANGULAR else Red.CUADRADA
        val porDefecto = nuevaRed.angulosPermitidos.first()
        val grados = parsearLista(formulario.grados)
        val gradosValidos = grados.isNotEmpty() && angulosInvalidos(grados, nuevaRed).isEmpty()
        formulario = formulario.copy(
            triangular = triangular,
            grados = if (gradosValidos) formulario.grados else numeroTexto(porDefecto),
            grupos = formulario.grupos.map {
                if (it.anguloVisible in nuevaRed.angulosPermitidos) it else it.copy(anguloVisible = porDefecto)
            },
        )
    }

    private fun nuevoGrupo(longitudes: String = "", anguloVisible: Double = red.angulosPermitidos.first(), color: String? = null) =
        GrupoEdicion(contadorGrupos++, longitudes, anguloVisible, color ?: formulario.color)

    private fun grupoDesdeModoSimple(): GrupoEdicion {
        val longitudes = parsearLongitudes(formulario.patron).ifEmpty { listOf(1, 2) }
        val angulo = parsearLista(formulario.grados).firstOrNull { it in red.angulosPermitidos }
            ?: red.angulosPermitidos.first()
        return nuevoGrupo(longitudes.joinToString(","), angulo)
    }

    fun anadirGrupo() { formulario = formulario.copy(grupos = formulario.grupos + nuevoGrupo()) }

    fun quitarGrupo(id: Long) { formulario = formulario.copy(grupos = formulario.grupos.filter { it.id != id }) }

    fun cambiarGrupo(grupo: GrupoEdicion) {
        formulario = formulario.copy(grupos = formulario.grupos.map { if (it.id == grupo.id) grupo else it })
    }

    // Si ya hay una figura compleja pintada, se regenera con los colores
    // nuevos para que se note al instante.
    fun restablecerColoresGrupos() {
        val color = colorPorDefecto()
        formulario = formulario.copy(grupos = formulario.grupos.map { it.copy(color = color) })
        val actual = config
        if (actual != null && actual.complejo && hayFigura()) {
            val grupos = actual.grupos.map { it.copy(color = color) }
            config = actual.copy(grupos = grupos, color = color)
            figura = generarPatronComplejo(grupos, actual.red)
            repintarSinAnimar()
        }
    }

    /** Última escala escrita por el usuario (no la efectiva si hubo que encoger). */
    val escalaDeseada: Double
        get() = parsearNumero(formulario.escala)?.takeIf { it > 0 } ?: 1.0

    // Descarta filas sin longitudes válidas (fila en blanco, p. ej.).
    private fun leerGrupos(): List<Grupo> = formulario.grupos
        .map { Grupo(parsearLongitudes(it.longitudes), it.anguloVisible, it.color) }
        .filter { it.longitudes.isNotEmpty() }

    private fun leerConfiguracion(): Config {
        val f = formulario
        val grosor = parsearNumero(f.grosor)?.toInt()?.takeIf { it > 0 } ?: 1
        val radio = f.radioEsquina / 100.0
        return if (f.complejo) {
            Config(complejo = true, grupos = leerGrupos(), color = f.color, grosor = grosor, curvas = f.curvas, radioEsquina = radio, red = red)
        } else {
            Config(
                complejo = false,
                patron = parsearLongitudes(f.patron),
                angulosEntrada = parsearLista(f.grados),
                color = f.color, grosor = grosor, curvas = f.curvas, radioEsquina = radio, red = red,
            )
        }
    }

    // En modo complejo el ángulo viaja pegado a cada grupo, así que se
    // serializa a texto y "grados" se guarda vacío: así se reconoce una fila
    // de favoritos en modo complejo sin columna nueva en Supabase.
    private fun textoEntradaActual(): Entrada =
        if (formulario.complejo) Entrada(serializarGrupos(leerGrupos()), "")
        else Entrada(formulario.patron, formulario.grados)

    // === Mensajes ===

    fun mostrarMensaje(texto: String, tipo: TipoMensaje, accion: AccionMensaje? = null) {
        mensaje = Mensaje(texto, tipo, ++contadorMensajes, accion)
    }

    fun ocultarMensaje(id: Int) {
        if (mensaje?.id == id) mensaje = null
    }

    /** El usuario pulsó la acción del aviso. */
    fun ejecutarAccion(m: Mensaje) {
        when (m.accion) {
            AccionMensaje.DESHACER_LIMPIEZA -> deshacer()
            AccionMensaje.DESHACER_BORRADO -> restaurarBorrado()
            null -> Unit
        }
    }

    // === Pintado ===

    fun hayFigura(): Boolean = figura?.segmentos?.isNotEmpty() == true

    private fun guardarEnHistorial() {
        if (figura != null) {
            historial.addLast(Instantanea(config, figura, entrada))
            if (historial.size > HISTORIAL_MAX) historial.removeFirst()
            hayHistorial = true
        }
    }

    // Cualquier figura con al menos un segmento, cerrada o no. Si el mismo
    // patrón+ángulos ya está en la galería, no se duplica la tarjeta.
    private fun agregarAGaleria() {
        val c = config ?: return
        val f = figura ?: return
        val e = entrada ?: return
        if (!hayFigura()) return
        if (galeria.any { configsIguales(it.config, c) }) return
        val elemento = ElementoGaleria(c, f, e)
        galeria.add(elemento)
        if (galeria.size > GALERIA_MAX) galeria.removeAt(0)
        // La miniatura se prepara ya, fuera del hilo principal, para que la
        // galería no tenga que calcularla mientras se desplaza.
        viewModelScope.launch(Dispatchers.Default) { elemento.miniatura }
    }

    private fun pintarConBloqueo(boton: BotonPintado?) {
        bloqueado = true
        botonPintando = boton
        // Sin animación el lienzo pinta completo y avisa al momento.
        animar = velocidad != VelocidadTrazado.NINGUNA
        pintadoId++
    }

    private fun repintarSinAnimar() {
        animar = false
        pintadoId++
    }

    /** Lo llama el lienzo cuando el dibujo ya está completo. */
    fun finPintado() {
        bloqueado = false
        botonPintando = null
        // Ya trazada: al volver al editor desde otra pestaña no se repite.
        animar = false
    }

    fun informarEscalaEfectiva(escala: Double?) { escalaEfectiva = escala }

    private fun aplicarFiguraGenerada(nuevaConfig: Config, nuevaFigura: Figura, boton: BotonPintado) {
        claveOrigen = null
        config = nuevaConfig
        figura = nuevaFigura
        entrada = textoEntradaActual()
        agregarAGaleria()

        val n = nuevaFigura.segmentos.size
        if (nuevaFigura.cerrada) {
            mostrarMensaje("Figura cerrada tras ${nuevaFigura.repeticiones} repeticiones ($n segmentos).", TipoMensaje.EXITO)
        } else {
            mostrarMensaje("La figura no se cierra: se ha cortado en $n segmentos.", TipoMensaje.AVISO)
        }

        pintarConBloqueo(boton)
    }

    fun pintar() {
        if (bloqueado) return
        val nueva = leerConfiguracion()

        if (nueva.complejo) {
            if (nueva.grupos.isEmpty()) {
                val ejemplo = numeroTexto(nueva.red.angulosPermitidos.first())
                mostrarMensaje("Añade al menos un grupo con longitudes válidas (p. ej. 1,2 a $ejemplo°).", TipoMensaje.ERROR)
                return
            }
        } else {
            if (nueva.patron.isEmpty() || nueva.angulosEntrada.isEmpty()) {
                mostrarMensaje("Escribe un patrón (p. ej. 1,1,2) y al menos un ángulo.", TipoMensaje.ERROR)
                return
            }
            val invalidos = angulosInvalidos(nueva.angulosEntrada, nueva.red)
            if (invalidos.isNotEmpty()) {
                val lista = invalidos.joinToString(", ") { numeroTexto(it) }
                mostrarMensaje("Los ángulos deben ser ${textoAngulos(nueva.red)} (no válido: $lista).", TipoMensaje.ERROR)
                return
            }
        }

        guardarEnHistorial()
        aplicarFiguraGenerada(nueva, generarFigura(nueva), BotonPintado.PINTAR)
    }

    // Explora patrón+ángulos o grupos de patrón complejo según el modo. La
    // búsqueda puede generar cientos de figuras, así que va fuera del hilo
    // principal; mientras tanto los botones quedan bloqueados.
    fun aleatorio() {
        if (bloqueado) return
        bloqueado = true
        botonPintando = BotonPintado.ALEATORIO
        val complejo = formulario.complejo
        val colorBase = formulario.color
        val redActual = red
        viewModelScope.launch {
            if (complejo) {
                val (grupos, figura) = withContext(Dispatchers.Default) { buscarComplejo(colorBase, redActual) }
                guardarEnHistorial()
                formulario = formulario.copy(grupos = filasDeGrupos(grupos))
                aplicarFiguraGenerada(leerConfiguracion(), figura, BotonPintado.ALEATORIO)
            } else {
                val (patron, angulosEntrada, figura) = withContext(Dispatchers.Default) { buscarSimple(redActual) }
                guardarEnHistorial()
                formulario = formulario.copy(
                    patron = patron.joinToString(","),
                    grados = angulosEntrada.joinToString(",") { numeroTexto(it) },
                )
                aplicarFiguraGenerada(leerConfiguracion(), figura, BotonPintado.ALEATORIO)
            }
        }
    }

    // Si no hay suerte en INTENTOS_ALEATORIO_MAX intentos, recurre a un
    // polígono simple (patrón [1]: cuadrado a 90° o hexágono a 120°), que
    // siempre cierra.
    private fun buscarSimple(red: Red): Triple<List<Int>, List<Double>, Figura> {
        for (intento in 0 until INTENTOS_ALEATORIO_MAX) {
            val p = List(2 + Random.nextInt(7)) { 1 + Random.nextInt(7) }
            val a = List(1 + Random.nextInt(10)) { red.angulosPermitidos.random() }
            val f = generarEspirolateral(p, a.map(::giroDesdeAnguloVisible), red)
            if (f.cerrada && f.segmentos.isNotEmpty()) return Triple(p, a, f)
        }
        val patron = listOf(1)
        val angulosEntrada = listOf(if (red == Red.TRIANGULAR) 120.0 else 90.0)
        return Triple(patron, angulosEntrada, generarEspirolateral(patron, angulosEntrada.map(::giroDesdeAnguloVisible), red))
    }

    // Cada grupo con un ángulo DISTINTO; todos con el color actual del trazo.
    private fun gruposAleatorios(color: String, red: Red): List<Grupo> {
        val cantidad = 2 + Random.nextInt(2)
        return red.angulosPermitidos.shuffled().take(cantidad).map { anguloVisible ->
            Grupo(
                longitudes = List(1 + Random.nextInt(5)) { 1 + Random.nextInt(7) },
                anguloVisible = anguloVisible,
                color = color,
            )
        }
    }

    private fun buscarComplejo(colorBase: String, red: Red): Pair<List<Grupo>, Figura> {
        for (intento in 0 until INTENTOS_ALEATORIO_MAX) {
            val g = gruposAleatorios(colorBase, red)
            val f = generarPatronComplejo(g, red)
            if (f.cerrada && f.segmentos.isNotEmpty()) return g to f
        }
        val grupos = listOf(Grupo(listOf(1), if (red == Red.TRIANGULAR) 120.0 else 90.0, colorBase))
        return grupos to generarPatronComplejo(grupos, red)
    }

    private fun filasDeGrupos(grupos: List<Grupo>): List<GrupoEdicion> =
        grupos.map { nuevoGrupo(it.longitudes.joinToString(","), it.anguloVisible, it.color) }

    fun limpiar() {
        // También guarda instantánea: así «Deshacer» (o el del aviso)
        // recupera la figura si se limpió por error.
        guardarEnHistorial()
        config = null
        figura = null
        entrada = null
        claveOrigen = null
        mostrarMensaje("Lienzo limpio.", TipoMensaje.AVISO, AccionMensaje.DESHACER_LIMPIEZA)
        repintarSinAnimar()
    }

    // Deja el formulario como estaba cuando se generó la figura, sea cual sea
    // el modo.
    private fun aplicarConfigAlFormulario(c: Config, e: Entrada?) {
        val triangular = c.red == Red.TRIANGULAR
        formulario = if (c.complejo) {
            formulario.copy(complejo = true, triangular = triangular, grupos = filasDeGrupos(c.grupos))
        } else if (e != null) {
            formulario.copy(complejo = false, triangular = triangular, patron = e.patron, grados = e.grados)
        } else {
            formulario.copy(complejo = false, triangular = triangular)
        }
    }

    private fun restaurarFigura(instantanea: Instantanea) {
        instantanea.config?.let { aplicarConfigAlFormulario(it, instantanea.entrada) }
        config = instantanea.config
        figura = instantanea.figura
        entrada = instantanea.entrada
    }

    fun deshacer() {
        if (bloqueado || historial.isEmpty()) return
        val instantanea = historial.removeLast()
        hayHistorial = historial.isNotEmpty()
        claveOrigen = null
        restaurarFigura(instantanea)
        if (hayFigura()) mostrarMensaje("Recuperada la figura anterior.", TipoMensaje.EXITO)
        else mostrarMensaje("Deshecho: el lienzo vuelve a estar vacío.", TipoMensaje.AVISO)
        pintarConBloqueo(BotonPintado.DESHACER)
    }

    /**
     * Clave de la tarjeta (galería o favoritos) desde la que se cargó la
     * figura del editor; une ambas en la transición de elemento compartido.
     * null si la figura no viene de una tarjeta.
     */
    var claveOrigen by mutableStateOf<String?>(null)
        private set

    fun claveFavorito(fila: FilaFavorito): String = "f-" + (fila.id?.toString() ?: "${fila.patron}|${fila.grados}")

    // Cargar no es "deshacer", pero guarda la figura actual en el historial
    // antes de sustituirla, para que «Deshacer» pueda revertir la carga. La
    // figura llega ya completa (vuela desde la tarjeta), sin trazado.
    private fun cargarEnEditor(instantanea: Instantanea, clave: String) {
        guardarEnHistorial()
        claveOrigen = clave
        restaurarFigura(instantanea.copy(config = instantanea.config?.let(::adaptarAlTema)))
        repintarSinAnimar()
        mensaje = null
        vista = Vista.EDITOR
    }

    // Una figura pintada con el color por defecto del otro tema (blanco en
    // claro, negro en oscuro) sería invisible: se pasa al color del tema actual.
    private fun adaptarAlTema(c: Config): Config {
        val otro = if (temaOscuro) COLOR_CLARO else COLOR_OSCURO
        val actual = colorPorDefecto()
        fun ajustar(color: String) = if (color.equals(otro, ignoreCase = true)) actual else color
        return c.copy(color = ajustar(c.color), grupos = c.grupos.map { it.copy(color = ajustar(it.color)) })
    }

    /**
     * Pone [c] en el editor sin cambiar de pestaña: lo usa la pestaña Dibujo
     * al abrir un dibujo guardado, porque siempre colorea la figura del editor.
     */
    fun cargarParaDibujo(c: Config) {
        val entrada = if (c.complejo) Entrada(serializarGrupos(c.grupos), "")
        else Entrada(c.patron.joinToString(","), c.angulosEntrada.joinToString(",") { numeroTexto(it) })
        guardarEnHistorial()
        claveOrigen = null
        restaurarFigura(Instantanea(adaptarAlTema(c), generarFigura(c), entrada))
        repintarSinAnimar()
    }

    fun cargarDesdeGaleria(elemento: ElementoGaleria) {
        cargarEnEditor(Instantanea(elemento.config, elemento.figura, elemento.entrada), "g-${elemento.id}")
    }

    fun cargarFavorito(fila: FilaFavorito) {
        val elemento = reconstruirDesdeFila(fila)
        cargarEnEditor(Instantanea(elemento.config, elemento.figura, elemento.entrada), claveFavorito(fila))
    }

    /** SVG de la figura actual, o null (con aviso) si no hay nada que exportar. */
    fun svgParaExportar(): String? {
        val c = config
        val f = figura
        if (c == null || f == null || !hayFigura()) {
            mostrarMensaje("Pinta un patrón antes de exportarlo.", TipoMensaje.ERROR)
            return null
        }
        return generarSVGDeFigura(f, c, escalaDeseada)
    }

    fun avisarExportado(correcto: Boolean) {
        if (correcto) mostrarMensaje("SVG guardado.", TipoMensaje.EXITO)
        else mostrarMensaje("No se pudo guardar el SVG.", TipoMensaje.ERROR)
    }

    // === Vistas ===

    fun cambiarVista(nueva: Vista) {
        // Un aviso de otra pestaña (p. ej. «Figura borrada · Deshacer») ya no aplica.
        if (nueva != vista) mensaje = null
        vista = nueva
        if (nueva == Vista.FAVORITOS) entrarEnFavoritos()
    }

    fun fijarSoloDibujo(activo: Boolean) { soloDibujo = activo }

    // Último borrado de la galería, para el «Deshacer» del aviso.
    private var ultimoBorrado: Pair<Int, ElementoGaleria>? = null

    fun borrarDeGaleria(elemento: ElementoGaleria) {
        val indice = galeria.indexOf(elemento)
        if (indice < 0) return
        galeria.removeAt(indice)
        ultimoBorrado = indice to elemento
        mostrarMensaje("Figura borrada.", TipoMensaje.AVISO, AccionMensaje.DESHACER_BORRADO)
    }

    private fun restaurarBorrado() {
        val (indice, elemento) = ultimoBorrado ?: return
        ultimoBorrado = null
        if (galeria.none { it === elemento }) galeria.add(indice.coerceAtMost(galeria.size), elemento)
    }

    fun vaciarGaleria() { galeria.clear() }

    // === Favoritos ===

    private fun filaEsComplejo(fila: FilaFavorito) = fila.grados.isEmpty()

    /** Figura de un favorito; normalmente ya preparada al cargar la lista. */
    fun reconstruirDesdeFila(fila: FilaFavorito): ElementoGaleria = reconstruidas[fila] ?: construirDesdeFila(fila)

    // La tabla solo guarda patrón/ángulos como texto y el aspecto visual; los
    // segmentos se recalculan aquí con las mismas funciones del resto de la app.
    private fun construirDesdeFila(fila: FilaFavorito): ElementoGaleria {
        val curvas = fila.esquinas == "curvas"
        val radio = fila.radioEsquina / 100.0
        val c = if (filaEsComplejo(fila)) {
            Config(
                complejo = true, grupos = parsearGruposTexto(fila.patron, fila.color),
                color = fila.color, grosor = fila.grosor, curvas = curvas, radioEsquina = radio,
            )
        } else {
            Config(
                complejo = false, patron = parsearLongitudes(fila.patron), angulosEntrada = parsearLista(fila.grados),
                color = fila.color, grosor = fila.grosor, curvas = curvas, radioEsquina = radio,
            )
        }.conRedDeducida()
        return ElementoGaleria(c, generarFigura(c), Entrada(fila.patron, fila.grados))
    }

    // Solo lo que define la forma; el aspecto no cuenta para comparar.
    // La red no se guarda en Supabase: se deduce de los ángulos.
    private fun reconstruirConfigGeometrica(fila: FilaFavorito): Config =
        if (filaEsComplejo(fila)) {
            Config(complejo = true, grupos = parsearGruposTexto(fila.patron), color = "", grosor = 1, curvas = false, radioEsquina = 0.0)
        } else {
            Config(
                complejo = false, patron = parsearLongitudes(fila.patron), angulosEntrada = parsearLista(fila.grados),
                color = "", grosor = 1, curvas = false, radioEsquina = 0.0,
            )
        }.conRedDeducida()

    private fun filaFavoritaDe(c: Config): FilaFavorito? =
        configsFavoritas.firstOrNull { configsIguales(it.second, c) }?.first

    fun esFavorito(c: Config): Boolean = filaFavoritaDe(c) != null

    // Las figuras y miniaturas se generan fuera del hilo principal antes de
    // publicar la lista; las de filas que ya estaban se reaprovechan.
    private suspend fun fijarFavoritos(lista: List<FilaFavorito>) {
        val previas = reconstruidas
        val nuevas = withContext(Dispatchers.Default) {
            lista.associateWith { fila ->
                (previas[fila] ?: construirDesdeFila(fila)).also { it.miniatura }
            }
        }
        reconstruidas = nuevas
        configsFavoritas = lista.map { it to reconstruirConfigGeometrica(it) }
        favoritos = lista
    }

    /** Devuelve true si la lista se pudo traer. */
    private suspend fun refrescarFavoritos(): Boolean {
        if (emailSesion == null) {
            fijarFavoritos(emptyList())
            return true
        }
        val resultado = repositorio.cargar()
        fijarFavoritos(resultado.getOrDefault(emptyList()))
        return resultado.isSuccess
    }

    // Los favoritos pueden cambiar desde fuera (la web, otro dispositivo): cada
    // visita pide la lista fresca.
    fun entrarEnFavoritos() {
        if (emailSesion == null) {
            estadoFavoritos = EstadoFavoritos.LISTO
            return
        }
        estadoFavoritos = EstadoFavoritos.CARGANDO
        viewModelScope.launch {
            estadoFavoritos = if (refrescarFavoritos()) EstadoFavoritos.LISTO else EstadoFavoritos.ERROR
        }
    }

    // Estrella de las tarjetas de la galería: alterna sin confirmación.
    fun alternarFavorito(elemento: ElementoGaleria) {
        if (emailSesion == null) {
            mostrarMensaje("Inicia sesión para guardar favoritos.", TipoMensaje.AVISO)
            return
        }
        viewModelScope.launch {
            val existente = filaFavoritaDe(elemento.config)
            if (existente != null) {
                val error = repositorio.quitar(existente)
                if (error != null) mostrarMensaje("No se pudo actualizar el favorito: $error", TipoMensaje.ERROR)
                else refrescarFavoritos()
                return@launch
            }

            val nuevo = NuevoFavorito(
                patron = elemento.entrada.patron,
                grados = elemento.entrada.grados,
                color = elemento.config.color,
                grosor = elemento.config.grosor,
                esquinas = if (elemento.config.curvas) "curvas" else "rectas",
                radioEsquina = (elemento.config.radioEsquina * 100).roundToInt(),
            )
            when (val resultado = repositorio.agregar(nuevo)) {
                ResultadoAgregar.Ok -> refrescarFavoritos()
                // Ya era favorita de verdad: se recarga la lista para que la
                // estrella quede marcada.
                ResultadoAgregar.YaExiste -> {
                    mostrarMensaje("Ya tienes esta figura en favoritos.", TipoMensaje.AVISO)
                    refrescarFavoritos()
                }
                is ResultadoAgregar.Error ->
                    mostrarMensaje("No se pudo actualizar el favorito: ${resultado.mensaje}", TipoMensaje.ERROR)
            }
        }
    }

    fun quitarFavorito(fila: FilaFavorito) {
        viewModelScope.launch {
            val error = repositorio.quitar(fila)
            if (error != null) mostrarMensaje("No se pudo quitar el favorito: $error", TipoMensaje.ERROR)
            else refrescarFavoritos()
        }
    }

    // === Sesión ===

    fun abrirAuth() {
        authMensaje = null
        authAbierto = true
    }

    fun cerrarAuth() {
        authAbierto = false
        authMensaje = null
    }

    private fun mensajeAuth(texto: String, tipo: TipoMensaje) {
        authMensaje = Mensaje(texto, tipo)
    }

    fun iniciarSesion(email: String, contrasena: String) {
        val correo = email.trim()
        if (correo.isEmpty() || contrasena.isEmpty()) {
            mensajeAuth("Escribe tu email y tu contraseña.", TipoMensaje.ERROR)
            return
        }
        authOcupado = true
        viewModelScope.launch {
            val error = repositorio.iniciarSesion(correo, contrasena)
            authOcupado = false
            if (error != null) {
                mensajeAuth("No se pudo iniciar sesión: $error", TipoMensaje.ERROR)
            } else {
                cerrarAuth()
                mostrarMensaje("Sesión iniciada.", TipoMensaje.EXITO)
            }
        }
    }

    fun registrarCuenta(email: String, contrasena: String) {
        val correo = email.trim()
        if (correo.isEmpty() || contrasena.isEmpty()) {
            mensajeAuth("Escribe un email y una contraseña para crear la cuenta.", TipoMensaje.ERROR)
            return
        }
        authOcupado = true
        viewModelScope.launch {
            val resultado = repositorio.registrar(correo, contrasena)
            authOcupado = false
            when (resultado) {
                is ResultadoRegistro.Error ->
                    mensajeAuth("No se pudo crear la cuenta: ${resultado.mensaje}", TipoMensaje.ERROR)
                ResultadoRegistro.NecesitaConfirmar ->
                    mensajeAuth("Cuenta creada. Revisa tu correo para confirmarla antes de iniciar sesión.", TipoMensaje.AVISO)
                ResultadoRegistro.Listo -> {
                    cerrarAuth()
                    mostrarMensaje("Cuenta creada e iniciada sesión.", TipoMensaje.EXITO)
                }
            }
        }
    }

    fun cerrarSesion() {
        viewModelScope.launch {
            repositorio.cerrarSesion()
            mostrarMensaje("Sesión cerrada.", TipoMensaje.EXITO)
        }
    }
}

/** «45, 90 o 135» / «60 o 120». */
fun textoAngulos(red: Red): String {
    val textos = red.angulosPermitidos.map { numeroTexto(it) }
    return if (textos.size == 1) textos[0] else textos.dropLast(1).joinToString(", ") + " o " + textos.last()
}
