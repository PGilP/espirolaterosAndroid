package com.espirolateros.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.espirolateros.app.geometria.Comando
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Curva
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.Limites
import com.espirolateros.app.geometria.Linea
import com.espirolateros.app.geometria.PIXELES_POR_UNIDAD
import com.espirolateros.app.geometria.Red
import com.espirolateros.app.geometria.Segmento
import com.espirolateros.app.geometria.colocar
import com.espirolateros.app.geometria.construirTrazado
import com.espirolateros.app.geometria.factorParaEncajar
import com.espirolateros.app.geometria.limites
import com.espirolateros.app.geometria.lineasCuadriculaTriangular
import com.espirolateros.app.geometria.rangoCuadricula
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// === RENDER === (port de js/render.js sobre el Canvas de Compose)

private const val MARGEN_CUADRICULA = 1.0 // unidades de margen alrededor de la figura

fun colorDeHex(hex: String, porDefecto: Color = Color.Black): Color = try {
    Color(hex.toColorInt())
} catch (e: Exception) {
    porDefecto
}

class RutaColor(val color: Color, val ruta: Path)

/**
 * Subtrazados -> un [Path] por cada tramo de color. Cada subtrazado empieza su
 * propio subcamino (moveTo) aunque no cambie de color, porque no es continuo
 * con el anterior; un cambio de color abre una ruta nueva.
 */
fun construirRutas(subtrazados: List<List<Comando>>): List<RutaColor> {
    val rutas = mutableListOf<RutaColor>()
    var colorActual: String? = null
    var rutaActual: Path? = null
    for (comandos in subtrazados) {
        if (comandos.isEmpty()) continue
        var necesitaMoveTo = true
        for (c in comandos) {
            var ruta = rutaActual
            if (ruta == null || c.color != colorActual) {
                ruta = Path()
                rutas.add(RutaColor(colorDeHex(c.color), ruta))
                rutaActual = ruta
                colorActual = c.color
                necesitaMoveTo = true
            }
            if (necesitaMoveTo) {
                ruta.moveTo(c.de.x.toFloat(), c.de.y.toFloat())
                necesitaMoveTo = false
            }
            when (c) {
                is Linea -> ruta.lineTo(c.a.x.toFloat(), c.a.y.toFloat())
                is Curva -> ruta.quadraticTo(
                    c.control.x.toFloat(), c.control.y.toFloat(),
                    c.a.x.toFloat(), c.a.y.toFloat(),
                )
            }
        }
    }
    return rutas
}

/** Un tramo continuo de un solo color (un único contorno) y su longitud. */
internal class Contorno(val color: Color, val ruta: Path, val longitud: Float)

// Como construirRutas(), pero con un Path por contorno: PathMeasure solo mide
// y corta el contorno en curso, y el trazado progresivo necesita ambas cosas.
// También lo usa el GIF animado, para dibujarse en el mismo orden.
internal fun construirContornos(subtrazados: List<List<Comando>>): List<Contorno> {
    val medidor = PathMeasure()
    val contornos = mutableListOf<Contorno>()
    var ruta: Path? = null
    var color: String? = null
    fun cerrarContorno() {
        val r = ruta ?: return
        medidor.setPath(r, false)
        contornos.add(Contorno(colorDeHex(color!!), r, medidor.length))
        ruta = null
    }
    for (comandos in subtrazados) {
        cerrarContorno()
        for (c in comandos) {
            if (ruta == null || c.color != color) {
                cerrarContorno()
                ruta = Path().apply { moveTo(c.de.x.toFloat(), c.de.y.toFloat()) }
                color = c.color
            }
            val r = ruta!!
            when (c) {
                is Linea -> r.lineTo(c.a.x.toFloat(), c.a.y.toFloat())
                is Curva -> r.quadraticTo(
                    c.control.x.toFloat(), c.control.y.toFloat(),
                    c.a.x.toFloat(), c.a.y.toFloat(),
                )
            }
        }
    }
    cerrarContorno()
    return contornos
}

/**
 * Una figura del lienzo: sus segmentos en unidades (ya alineados si se
 * superpone con otra) y el estilo con el que se pinta.
 */
class CapaLienzo(val segmentos: List<Segmento>, val config: Config)

// Una capa ya colocada en píxeles.
private class TrazadoCapa(
    val config: Config,
    val rutas: List<RutaColor>,
    val contornos: List<Contorno>,
    val longitud: Float,
)

// Todo lo que hace falta para pintar las capas en un lienzo de un tamaño dado.
private class Trazado(
    /** Rectángulo común de todas las capas, en unidades. */
    val limites: Limites,
    val factor: Double,
    val centroX: Double,
    val centroY: Double,
    val capas: List<TrazadoCapa>,
    /** La capa más larga: las capas se trazan a la vez y marca la duración. */
    val longitudMax: Float,
    /** Escala realmente pintada si hubo que encoger; null si la figura cabe. */
    val escalaEfectiva: Double?,
)

/**
 * Lienzo del editor: cuadrícula de fondo + figura centrada, encogida si no
 * cabe. Cada cambio de [pintadoId] repinta; con [animar], con trazado
 * progresivo. [alTerminar] se llama cuando el dibujo ya está completo.
 */
@Composable
fun Lienzo(
    figura: Figura?,
    config: Config?,
    escalaDeseada: Double,
    pintadoId: Int,
    animar: Boolean,
    velocidad: VelocidadTrazado,
    mostrarCuadricula: Boolean,
    alTerminar: () -> Unit,
    alCambiarEscalaEfectiva: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    reinicioZoom: Any? = null,
) {
    val capas = remember(figura, config) {
        if (figura == null || config == null) emptyList() else listOf(CapaLienzo(figura.segmentos, config))
    }
    LienzoCapas(
        capas, config?.red, escalaDeseada, pintadoId, animar, velocidad, mostrarCuadricula,
        alTerminar, alCambiarEscalaEfectiva, modifier, reinicioZoom,
    )
}

/**
 * Como [Lienzo], pero con varias figuras en el mismo marco (pestaña Comparar,
 * superpuestas): comparten escala y se trazan a la vez. [red]: la de la
 * cuadrícula de fondo; null si las capas no comparten red (sin cuadrícula).
 * El zoom vuelve a ×1 con cada [pintadoId] y cada cambio de [reinicioZoom]
 * (en Comparar, cambiar una figura deja enteras las dos vistas).
 */
@Composable
fun LienzoCapas(
    capas: List<CapaLienzo>,
    red: Red?,
    escalaDeseada: Double,
    pintadoId: Int,
    animar: Boolean,
    velocidad: VelocidadTrazado,
    mostrarCuadricula: Boolean,
    alTerminar: () -> Unit,
    alCambiarEscalaEfectiva: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    reinicioZoom: Any? = null,
) {
    // Casi transparente: guía la vista sin competir con la figura.
    val colorCuadricula = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    // La web trabaja en píxeles CSS; aquí su equivalente es el dp.
    val pxPorDp = LocalDensity.current.density
    var tamano by remember { mutableStateOf(IntSize.Zero) }

    val trazado = remember(capas, escalaDeseada, tamano, pxPorDp) {
        val conSegmentos = capas.filter { it.segmentos.isNotEmpty() }
        if (conSegmentos.isEmpty() || tamano.width == 0 || tamano.height == 0) {
            null
        } else {
            val ancho = tamano.width.toDouble()
            val alto = tamano.height.toDouble()
            val pxPorUnidad = PIXELES_POR_UNIDAD * pxPorDp
            val limitesComunes = limites(conSegmentos.flatMap { it.segmentos })
            val factorDeseado = pxPorUnidad * escalaDeseada
            val factor = factorParaEncajar(limitesComunes, MARGEN_CUADRICULA, ancho, alto, factorDeseado)
            val trazadas = conSegmentos.map { capa ->
                val segmentos = colocar(capa.segmentos, factor, ancho / 2, alto / 2, limitesComunes)
                val c = capa.config
                val subtrazados = construirTrazado(segmentos, c.curvas, c.radioEsquina, c.color)
                val contornos = construirContornos(subtrazados)
                TrazadoCapa(c, construirRutas(subtrazados), contornos, contornos.fold(0f) { suma, k -> suma + k.longitud })
            }
            Trazado(
                limites = limitesComunes,
                factor = factor,
                centroX = ancho / 2,
                centroY = alto / 2,
                capas = trazadas,
                longitudMax = trazadas.maxOf { it.longitud },
                // Redondeada hacia abajo, para no anunciar más de lo que cupo.
                escalaEfectiva = if (factor < factorDeseado) floor(factor / pxPorUnidad * 100) / 100 else null,
            )
        }
    }

    val escalaEfectiva = trazado?.escalaEfectiva
    LaunchedEffect(escalaEfectiva) { alCambiarEscalaEfectiva(escalaEfectiva) }

    val trazadoActual by rememberUpdatedState(trazado)
    val animarActual by rememberUpdatedState(animar)
    val velocidadActual by rememberUpdatedState(velocidad)
    val alTerminarActual by rememberUpdatedState(alTerminar)
    val avance = remember { Animatable(1f) }
    // pintadoId cuyo pintado ya arrancó. Hasta entonces, si toca animar, solo
    // se dibuja la cuadrícula: sin esto se colaba un frame con la figura
    // nueva completa antes de empezar el trazado progresivo.
    var idArrancado by remember { mutableIntStateOf(-1) }
    val rutaParcial = remember { Path() }
    val medidor = remember { PathMeasure() }
    // Tocar el lienzo durante el trazado lo completa al instante.
    val saltar = remember { Channel<Unit>(Channel.CONFLATED) }
    var animando by remember { mutableStateOf(false) }

    // Hasta conocer el tamaño no hay trazado: si se pinta nada más entrar
    // (cargar desde la galería), el pintado espera a la primera medida en
    // vez de darse por terminado sin animación.
    val medido = tamano.width > 0 && tamano.height > 0
    LaunchedEffect(pintadoId, medido) {
        if (!medido) return@LaunchedEffect
        val t = trazadoActual
        val v = velocidadActual
        if (animarActual && t != null && v != VelocidadTrazado.NINGUNA) {
            avance.snapTo(0f)
            idArrancado = pintadoId
            // Velocidad constante del «lápiz»: los contornos están en px y
            // `factor` son px por unidad.
            val unidades = t.longitudMax / t.factor
            val duracion = (unidades / v.unidadesPorSegundo * 1000).toInt().coerceIn(v.minMs, v.maxMs)
            saltar.tryReceive() // un toque de un trazado anterior no cuenta
            animando = true
            try {
                coroutineScope {
                    val animacion = launch {
                        avance.animateTo(1f, tween(durationMillis = duracion, easing = LinearEasing))
                    }
                    // snapTo interrumpe el animateTo: esa cancelación solo
                    // termina el hijo `animacion`, no este efecto.
                    val salto = launch {
                        saltar.receive()
                        avance.snapTo(1f)
                    }
                    animacion.join()
                    salto.cancel()
                }
            } finally {
                animando = false
            }
        } else {
            avance.snapTo(1f)
            idArrancado = pintadoId
        }
        alTerminarActual()
    }
    // Si el lienzo desaparece a mitad de un trazado (cambio de pestaña), los
    // botones no deben quedarse bloqueados esperando un final que no llega.
    DisposableEffect(Unit) {
        onDispose { alTerminarActual() }
    }

    // --- Zoom y desplazamiento ---
    // Transformación de pantalla: primero se escala desde la esquina y
    // luego se desplaza. Con zoom 1 no hay desplazamiento.
    var zoom by remember { mutableFloatStateOf(1f) }
    var desplazamiento by remember { mutableStateOf(Offset.Zero) }
    val alcance = rememberCoroutineScope()

    // Cada figura nueva se ve entera.
    LaunchedEffect(pintadoId, reinicioZoom) {
        zoom = 1f
        desplazamiento = Offset.Zero
    }

    // El lienzo ampliado siempre cubre todo el hueco: no se puede arrastrar
    // la figura fuera de la vista.
    fun limitar(o: Offset, z: Float): Offset = Offset(
        o.x.coerceIn(tamano.width * (1 - z), 0f),
        o.y.coerceIn(tamano.height * (1 - z), 0f),
    )

    // Lleva el zoom a [objetivo] manteniendo quieto el punto [foco].
    suspend fun animarZoom(objetivo: Float, foco: Offset) {
        val z0 = zoom
        val o0 = desplazamiento
        val o1 = if (objetivo <= 1f) Offset.Zero else limitar((o0 - foco) * (objetivo / z0) + foco, objetivo)
        animate(0f, 1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { f, _ ->
            zoom = z0 + (objetivo - z0) * f
            desplazamiento = o0 + (o1 - o0) * f
        }
    }

    val gestos = Modifier
        .pointerInput(Unit) {
            detectTapGestures(
                // Tocar durante el trazado lo completa al instante.
                onTap = { if (animando) saltar.trySend(Unit) },
                // Doble toque: acercar en ese punto, o volver a ver la figura entera.
                onDoubleTap = { punto ->
                    alcance.launch { animarZoom(if (zoom > 1.05f) 1f else ZOOM_DOBLE_TOQUE, punto) }
                },
            )
        }
        .pointerInput(Unit) {
            // Pellizcar para acercar/alejar (el punto entre los dedos queda
            // quieto) y arrastrar para moverse.
            detectTransformGestures { centroide, arrastre, factor, _ ->
                val anterior = zoom
                val nuevo = (anterior * factor).coerceIn(1f, ZOOM_MAX)
                zoom = nuevo
                desplazamiento = limitar((desplazamiento - centroide) * (nuevo / anterior) + centroide + arrastre, nuevo)
            }
        }
        .semantics {
            if (animando) {
                onClick(label = "Completar el dibujo") { saltar.trySend(Unit); true }
            }
        }

    Box(modifier) {
        // Recortado a su hueco: ampliado no debe pintar fuera (en Comparar,
        // apiladas, invadía el lienzo del otro lado).
        Canvas(Modifier.fillMaxSize().clipToBounds().onSizeChanged { tamano = it }.then(gestos)) {
            val t = trazado ?: return@Canvas
            withTransform({
                translate(desplazamiento.x, desplazamiento.y)
                scale(zoom, zoom, pivot = Offset.Zero)
            }) {
                dibujarTrazado(
                    t, red, progresoDe(idArrancado, pintadoId, animar, avance.value),
                    if (mostrarCuadricula) colorCuadricula else null, zoom, medidor, rutaParcial,
                )
            }
        }
        if (zoom > 1.01f) {
            Surface(
                onClick = { alcance.launch { animarZoom(1f, Offset.Zero) } },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .semantics { contentDescription = "Zoom ${"%.1f".format(zoom)} aumentos. Toca para ver la figura entera." },
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.FitScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("×${"%.1f".format(zoom)}", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private const val ZOOM_MAX = 8f
private const val ZOOM_DOBLE_TOQUE = 2.5f

// Hasta que arranca el pintado pedido, si toca animar solo se ve la
// cuadrícula; sin animación, la figura completa.
private fun progresoDe(idArrancado: Int, pintadoId: Int, animar: Boolean, avance: Float): Float = when {
    idArrancado == pintadoId -> avance
    animar -> 0f
    else -> 1f
}

/**
 * Cuadrícula + figura (completa o hasta [progreso]). Se dibuja dentro de la
 * transformación de zoom; los grosores se dividen entre [zoom] para que las
 * líneas se vean igual de finas al acercar.
 */
private fun DrawScope.dibujarTrazado(
    t: Trazado,
    red: Red?,
    progreso: Float,
    /** null: cuadrícula oculta. */
    colorCuadricula: Color?,
    zoom: Float,
    medidor: PathMeasure,
    rutaParcial: Path,
) {
    val grosorCuadricula = 1.dp.toPx() / zoom

    // Misma transformación que colocar(), para que los vértices caigan
    // sobre las intersecciones de la cuadrícula.
    val medioX = (t.limites.minX + t.limites.maxX) / 2
    val medioY = (t.limites.minY + t.limites.maxY) / 2
    fun tx(x: Double) = (t.centroX + (x - medioX) * t.factor).toFloat()
    fun ty(y: Double) = (t.centroY + (y - medioY) * t.factor).toFloat()
    if (colorCuadricula == null) {
        // Cuadrícula oculta por el usuario: solo la figura.
    } else if (red == null) {
        // Capas de redes distintas: ninguna cuadrícula vale para las dos.
    } else if (red == Red.TRIANGULAR) {
        // Red de triángulos recortada al rectángulo figura + margen.
        val l = t.limites
        clipRect(
            left = tx(l.minX - MARGEN_CUADRICULA), top = ty(l.minY - MARGEN_CUADRICULA),
            right = tx(l.maxX + MARGEN_CUADRICULA), bottom = ty(l.maxY + MARGEN_CUADRICULA),
        ) {
            for ((x1, y1, x2, y2) in lineasCuadriculaTriangular(l, MARGEN_CUADRICULA)) {
                drawLine(colorCuadricula, Offset(tx(x1), ty(y1)), Offset(tx(x2), ty(y2)), grosorCuadricula)
            }
        }
    } else {
        val rango = rangoCuadricula(t.limites, MARGEN_CUADRICULA)
        var x = rango.minX
        while (x <= rango.maxX) {
            drawLine(colorCuadricula, Offset(tx(x), ty(rango.minY)), Offset(tx(x), ty(rango.maxY)), grosorCuadricula)
            x += 1
        }
        var y = rango.minY
        while (y <= rango.maxY) {
            drawLine(colorCuadricula, Offset(tx(rango.minX), ty(y)), Offset(tx(rango.maxX), ty(y)), grosorCuadricula)
            y += 1
        }
    }

    for (capa in t.capas) dibujarCapa(capa, progreso, zoom, medidor, rutaParcial)
}

// Cada capa avanza en proporción a su longitud: todas terminan a la vez.
private fun DrawScope.dibujarCapa(capa: TrazadoCapa, progreso: Float, zoom: Float, medidor: PathMeasure, rutaParcial: Path) {
    val cfg = capa.config
    // El mismo estilo durante y después del trazado, para que al terminar
    // no cambien de golpe las puntas ni las esquinas.
    val estilo = Stroke(
        width = cfg.grosor.dp.toPx() / zoom,
        cap = if (cfg.curvas) StrokeCap.Round else StrokeCap.Butt,
        join = if (cfg.curvas) StrokeJoin.Round else StrokeJoin.Miter,
    )

    if (progreso >= 1f) {
        for (r in capa.rutas) drawPath(r.ruta, r.color, style = estilo)
    } else {
        // Trazado progresivo: contornos completos hasta este instante y
        // un trozo del contorno en curso.
        val meta = capa.longitud * progreso
        var recorrido = 0f
        for (c in capa.contornos) {
            if (recorrido + c.longitud <= meta) {
                drawPath(c.ruta, c.color, style = estilo)
            } else {
                val parcial = meta - recorrido
                if (parcial > 0f) {
                    medidor.setPath(c.ruta, false)
                    rutaParcial.reset()
                    medidor.getSegment(0f, parcial, rutaParcial, true)
                    drawPath(rutaParcial, c.color, style = estilo)
                }
                break
            }
            recorrido += c.longitud
        }
    }
}

/**
 * Geometría de una miniatura en unidades, centrada en el origen. No depende
 * del tamaño de la tarjeta: se calcula una vez por figura y se escala al
 * dibujar, así desplazarse por la galería no repite el cálculo.
 */
class DibujoMiniatura(val rutas: List<RutaColor>, val anchoUnidades: Float, val altoUnidades: Float)

fun dibujoMiniatura(figura: Figura, config: Config): DibujoMiniatura? {
    if (figura.segmentos.isEmpty()) return null
    val l = limites(figura.segmentos)
    val segmentos = colocar(figura.segmentos, 1.0, 0.0, 0.0)
    val rutas = construirRutas(construirTrazado(segmentos, config.curvas, config.radioEsquina, config.color))
    // Medio paso de margen a cada lado para que el trazo no toque el borde.
    return DibujoMiniatura(rutas, (l.maxX - l.minX + 1).toFloat(), (l.maxY - l.minY + 1).toFloat())
}

/** Miniatura de una figura, ajustada al hueco (tarjetas de galería y favoritos). */
@Composable
fun Miniatura(dibujo: DibujoMiniatura?, config: Config, modifier: Modifier = Modifier) {
    // El negro y el blanco son los colores por defecto de cada tema: una
    // figura pintada en el otro tema se vería negro sobre negro o blanco
    // sobre blanco, así que se dibujan con el color de texto del tema actual.
    val tinta = MaterialTheme.colorScheme.onSurface
    fun colorVisible(c: Color) = if (c == Color.Black || c == Color.White) tinta else c
    Canvas(modifier) {
        val d = dibujo ?: return@Canvas
        val factor = min(size.width / d.anchoUnidades, size.height / d.altoUnidades)
        if (factor <= 0f) return@Canvas
        // El grosor se reduce en la misma proporción que la figura; dentro de
        // la transformación hay que deshacer la escala para que salga en px.
        val grosor = max(1.0, config.grosor * factor.toDouble() / PIXELES_POR_UNIDAD).toFloat()
        val estilo = Stroke(
            width = grosor / factor,
            cap = if (config.curvas) StrokeCap.Round else StrokeCap.Butt,
            join = if (config.curvas) StrokeJoin.Round else StrokeJoin.Miter,
        )
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(factor, factor, pivot = Offset.Zero)
        }) {
            for (r in d.rutas) drawPath(r.ruta, colorVisible(r.color), style = estilo)
        }
    }
}
