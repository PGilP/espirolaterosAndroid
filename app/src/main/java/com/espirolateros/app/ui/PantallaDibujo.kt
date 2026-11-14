package com.espirolateros.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatColorReset
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.espirolateros.app.datos.DibujoGuardado
import com.espirolateros.app.geometria.LADO_MAYOR_DIBUJO
import com.espirolateros.app.geometria.MARGEN_DIBUJO
import com.espirolateros.app.geometria.colocar
import com.espirolateros.app.geometria.construirTrazado
import com.espirolateros.app.geometria.generarFigura
import com.espirolateros.app.geometria.lienzoPng
import com.espirolateros.app.geometria.limites
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.min

// === PESTAÑA DIBUJO (MANDALAS) ===
// Colorea por zonas la figura del editor: toca una zona para rellenarla, con
// simetría opcional (todas las zonas equivalentes a la vez). Los dibujos se
// guardan solos en el móvil y se recuperan desde «Mis dibujos».

private const val ZOOM_MAX_DIBUJO = 8f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaDibujo(vm: EspiroViewModel) {
    val dvm: DibujoViewModel = viewModel()
    val alcance = rememberCoroutineScope()
    val exportador = rememberExportadorPng(vm)

    // Siempre la figura del editor.
    LaunchedEffect(vm.config, vm.figura) { dvm.usarFigura(vm.config, vm.figura) }

    // Guardado automático al salir de la pestaña y al dejar la app en segundo plano.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_STOP) dvm.guardarSiHaceFalta()
        }
        ciclo.addObserver(observador)
        onDispose {
            ciclo.removeObserver(observador)
            dvm.guardarSiHaceFalta()
        }
    }

    var misDibujosAbierto by remember { mutableStateOf(false) }
    var confirmarBorrarTodo by remember { mutableStateOf(false) }

    // El dibujo en curso se exporta con una copia de su capa de color: así se
    // puede seguir coloreando mientras se genera la imagen.
    fun exportarActual(destino: DestinoPng) {
        val f = dvm.figura ?: return
        val c = dvm.config ?: return
        val r = dvm.rellenoActual()?.copy(Bitmap.Config.ARGB_8888, false) ?: return
        exportador.exportar(f, c, destino, FormatoExportacion.PNG, r)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Dibujo") },
            actions = {
                BotonHerramienta(Icons.Outlined.Collections, "Mis dibujos", onClick = {
                    dvm.guardarSiHaceFalta()
                    dvm.refrescarDibujos()
                    misDibujosAbierto = true
                })
                MenuExportarDibujo(habilitado = dvm.lienzo != null, alExportar = ::exportarActual)
                BotonCuenta(vm)
            },
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val lz = dvm.lienzo
            val imagen = dvm.imagenRelleno
            val c = dvm.config
            when {
                vm.config == null || vm.figura?.segmentos.isNullOrEmpty() -> SinFigura { vm.cambiarVista(Vista.EDITOR) }
                lz == null || imagen == null || c == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> LienzoColorear(dvm, lz, imagen, c.grosor, c.curvas)
            }
        }

        BarraDibujo(dvm, alBorrarTodo = { confirmarBorrarTodo = true })
    }

    if (confirmarBorrarTodo) {
        AlertDialog(
            onDismissRequest = { confirmarBorrarTodo = false },
            title = { Text("¿Borrar todos los colores?") },
            text = { Text("Se quitan todos los rellenos de este dibujo. Puedes deshacerlo.") },
            confirmButton = { TextButton(onClick = { dvm.borrarTodo(); confirmarBorrarTodo = false }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { confirmarBorrarTodo = false }) { Text("Cancelar") } },
        )
    }

    if (misDibujosAbierto) {
        HojaMisDibujos(
            dvm = dvm,
            alCerrar = { misDibujosAbierto = false },
            alAbrir = { d ->
                misDibujosAbierto = false
                dvm.abrir(d) { config -> vm.cargarParaDibujo(config) }
            },
            alExportar = { d, destino ->
                alcance.launch {
                    val c = d.figura.aConfig()
                    val f = withContext(Dispatchers.Default) { generarFigura(c) }
                    val r = dvm.rellenoGuardado(d.id)
                    if (r == null) vm.mostrarMensaje("No se pudo abrir el dibujo.", TipoMensaje.ERROR)
                    else exportador.exportar(f, c, destino, FormatoExportacion.PNG, r)
                }
            },
        )
    }
}

@Composable
private fun SinFigura(alIrAlEditor: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.FormatColorFill, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Colorea tu espirolateral", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pinta una figura en el editor y vuelve aquí: toca cada zona para rellenarla de color, como un mandala.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = alIrAlEditor) { Text("Ir al editor") }
    }
}

/**
 * La figura con su capa de color. Toque: rellenar (o borrar con la goma);
 * pellizco: zoom y desplazamiento; doble toque: volver a la vista completa.
 */
@Composable
private fun LienzoColorear(dvm: DibujoViewModel, lz: LienzoDibujo, imagen: ImageBitmap, grosor: Int, curvas: Boolean) {
    var tamano by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(lz.ancho, lz.alto) { mutableFloatStateOf(1f) }
    var desplazamiento by remember(lz.ancho, lz.alto) { mutableStateOf(Offset.Zero) }

    // Encaje de la imagen de relleno en el hueco disponible (sin zoom).
    val escala = if (tamano.width == 0) 1f else min(tamano.width.toFloat() / lz.ancho, tamano.height.toFloat() / lz.alto)
    val base = Offset((tamano.width - lz.ancho * escala) / 2, (tamano.height - lz.alto * escala) / 2)
    val escalaActual by rememberUpdatedState(escala)
    val baseActual by rememberUpdatedState(base)

    // Pantalla -> píxel de la imagen de relleno.
    fun aImagen(p: Offset): Offset = (p - baseActual - desplazamiento) / (escalaActual * zoom)

    val tinta = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged { tamano = it }
            .pointerInput(lz) {
                detectTransformGestures { centro, arrastre, factor, _ ->
                    val nuevo = (zoom * factor).coerceIn(1f, ZOOM_MAX_DIBUJO)
                    // El punto bajo los dedos se queda donde está.
                    val k = nuevo / zoom
                    desplazamiento = (desplazamiento + baseActual - centro) * k + centro - baseActual + arrastre
                    zoom = nuevo
                    if (zoom == 1f) desplazamiento = Offset.Zero
                }
            }
            .pointerInput(lz) {
                detectTapGestures(
                    onTap = { p -> aImagen(p).let { dvm.tocar(it.x, it.y) } },
                    onDoubleTap = { zoom = 1f; desplazamiento = Offset.Zero },
                )
            }
    ) {
        dvm.version // se repinta cada vez que cambia el relleno
        withTransform({
            translate(base.x + desplazamiento.x, base.y + desplazamiento.y)
            scale(escala * zoom, escala * zoom, pivot = Offset.Zero)
        }) {
            drawImage(imagen)
            val estilo = Stroke(
                width = grosor.dp.toPx() / (escala * zoom),
                cap = if (curvas) StrokeCap.Round else StrokeCap.Butt,
                join = if (curvas) StrokeJoin.Round else StrokeJoin.Miter,
            )
            for (r in lz.rutas) drawPath(r.ruta, if (r.color == Color.Unspecified) tinta else r.color, style = estilo)
        }
    }
}

/** Herramientas y paleta, al pie de la pestaña. */
@Composable
private fun BarraDibujo(dvm: DibujoViewModel, alBorrarTodo: () -> Unit) {
    var eligiendoColor by remember { mutableStateOf(false) }
    val orden = dvm.lienzo?.simetria?.orden ?: 1
    val activo = dvm.lienzo != null
    val elegido = MaterialTheme.colorScheme.secondaryContainer

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BotonHerramienta(
                    Icons.Outlined.FormatColorFill, "Rellenar",
                    onClick = { dvm.fijarHerramienta(HerramientaDibujo.RELLENO) },
                    habilitado = activo,
                    contenedor = if (dvm.herramienta == HerramientaDibujo.RELLENO) elegido else Color.Transparent,
                )
                BotonHerramienta(
                    Icons.Outlined.FormatColorReset, "Goma",
                    onClick = { dvm.fijarHerramienta(HerramientaDibujo.GOMA) },
                    habilitado = activo,
                    contenedor = if (dvm.herramienta == HerramientaDibujo.GOMA) elegido else Color.Transparent,
                )
                BotonHerramienta(
                    Icons.Outlined.Flare,
                    when {
                        orden == 1 -> "Simetría (esta figura no tiene)"
                        dvm.simetriaActiva -> "Simetría ×$orden activada"
                        else -> "Simetría ×$orden desactivada"
                    },
                    onClick = dvm::alternarSimetria,
                    habilitado = activo && orden > 1,
                    contenedor = if (dvm.simetriaActiva && orden > 1) elegido else Color.Transparent,
                )
                BotonHerramienta(Icons.AutoMirrored.Outlined.Undo, "Deshacer", onClick = dvm::deshacer, habilitado = dvm.puedeDeshacer)
                BotonHerramienta(Icons.AutoMirrored.Outlined.Redo, "Rehacer", onClick = dvm::rehacer, habilitado = dvm.puedeRehacer)
                BotonHerramienta(Icons.Outlined.DeleteSweep, "Borrar todos los colores", onClick = alBorrarTodo, habilitado = dvm.hayColor)
            }
            if (orden > 1 && dvm.simetriaActiva) {
                Text(
                    "Simetría ×$orden: cada toque colorea las $orden zonas equivalentes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            // Paleta: el color personalizado (si no es de la paleta), las muestras y el botón de elegir.
            val personalizado = MUESTRAS_COLOR.none { it.first.equals(dvm.color, ignoreCase = true) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (personalizado) {
                    item {
                        Muestra(
                            color = dvm.color, nombre = "Color personalizado",
                            seleccionada = dvm.herramienta == HerramientaDibujo.RELLENO,
                            onClick = { dvm.fijarColor(dvm.color) }, modifier = Modifier.size(40.dp),
                        )
                    }
                }
                items(MUESTRAS_COLOR) { (hex, nombre) ->
                    Muestra(
                        color = hex, nombre = nombre,
                        seleccionada = dvm.herramienta == HerramientaDibujo.RELLENO && hex.equals(dvm.color, ignoreCase = true),
                        onClick = { dvm.fijarColor(hex) }, modifier = Modifier.size(40.dp),
                    )
                }
                item {
                    BotonHerramienta(Icons.Outlined.Palette, "Elegir otro color", onClick = { eligiendoColor = true })
                }
            }
        }
    }

    if (eligiendoColor) {
        AlertDialog(
            onDismissRequest = { eligiendoColor = false },
            title = { Text("Color de relleno") },
            text = { SelectorColor(dvm.color, dvm::fijarColor) },
            confirmButton = { TextButton(onClick = { eligiendoColor = false }) { Text("Listo") } },
        )
    }
}

@Composable
private fun MenuExportarDibujo(habilitado: Boolean, alExportar: (DestinoPng) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        BotonHerramienta(Icons.Outlined.FileDownload, "Exportar dibujo", onClick = { abierto = true }, habilitado = habilitado)
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(
                text = { Text("Compartir imagen") },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = { abierto = false; alExportar(DestinoPng.COMPARTIR) },
            )
            DropdownMenuItem(
                text = { Text("Guardar en la galería") },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                onClick = { abierto = false; alExportar(DestinoPng.GALERIA) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaMisDibujos(
    dvm: DibujoViewModel,
    alCerrar: () -> Unit,
    alAbrir: (DibujoGuardado) -> Unit,
    alExportar: (DibujoGuardado, DestinoPng) -> Unit,
) {
    var porBorrar by remember { mutableStateOf<DibujoGuardado?>(null) }
    ModalBottomSheet(onDismissRequest = alCerrar) {
        Text("Mis dibujos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, bottom = 12.dp))
        if (dvm.dibujos.isEmpty()) {
            Text(
                "Aún no hay dibujos guardados. Se guardan solos en cuanto coloreas una zona.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(dvm.dibujos, key = { it.id }) { d ->
                    TarjetaDibujo(
                        dvm, d,
                        alAbrir = { alAbrir(d) },
                        alExportar = { destino -> alExportar(d, destino) },
                        alBorrar = { porBorrar = d },
                    )
                }
            }
        }
    }
    porBorrar?.let { d ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text("¿Borrar este dibujo?") },
            text = { Text("Se borra del móvil y no se puede recuperar.") },
            confirmButton = { TextButton(onClick = { dvm.borrarGuardado(d.id); porBorrar = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { porBorrar = null }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TarjetaDibujo(
    dvm: DibujoViewModel,
    d: DibujoGuardado,
    alAbrir: () -> Unit,
    alExportar: (DestinoPng) -> Unit,
    alBorrar: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.combinedClickable(onClick = alAbrir, onLongClick = { menu = true }),
        ) {
            MiniaturaDibujo(dvm, d, Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp))
            Text(
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(d.modificado)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Compartir imagen") },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = { menu = false; alExportar(DestinoPng.COMPARTIR) },
            )
            DropdownMenuItem(
                text = { Text("Guardar en la galería") },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                onClick = { menu = false; alExportar(DestinoPng.GALERIA) },
            )
            DropdownMenuItem(
                text = { Text("Borrar") },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = { menu = false; alBorrar() },
            )
        }
    }
}

/** Miniatura de un dibujo guardado: su capa de color reducida y las líneas encima. */
@Composable
private fun MiniaturaDibujo(dvm: DibujoViewModel, d: DibujoGuardado, modifier: Modifier = Modifier) {
    class Datos(val color: ImageBitmap?, val ancho: Int, val alto: Int, val rutas: List<RutaColor>)
    val datos by produceState<Datos?>(null, d.id, d.modificado) {
        value = withContext(Dispatchers.Default) {
            val c = d.figura.aConfig()
            val f = generarFigura(c)
            if (f.segmentos.isEmpty()) return@withContext null
            val geo = lienzoPng(limites(f.segmentos), LADO_MAYOR_DIBUJO, MARGEN_DIBUJO)
            val colocados = colocar(f.segmentos, geo.factor, geo.ancho / 2.0, geo.alto / 2.0)
            val rutas = construirRutas(construirTrazado(colocados, c.curvas, c.radioEsquina, c.color))
            Datos(dvm.miniatura(d.id)?.asImageBitmap(), geo.ancho, geo.alto, rutas)
        }
    }
    // Como en la galería: el negro y el blanco por defecto se ven con el color del texto del tema.
    val tinta = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val x = datos ?: return@Canvas
        val escala = min(size.width / x.ancho, size.height / x.alto)
        val origen = Offset((size.width - x.ancho * escala) / 2, (size.height - x.alto * escala) / 2)
        x.color?.let {
            drawImage(
                it,
                dstOffset = IntOffset(origen.x.toInt(), origen.y.toInt()),
                dstSize = IntSize((x.ancho * escala).toInt(), (x.alto * escala).toInt()),
            )
        }
        withTransform({
            translate(origen.x, origen.y)
            scale(escala, escala, pivot = Offset.Zero)
        }) {
            for (r in x.rutas) {
                val c = if (r.color == Color.Black || r.color == Color.White) tinta else r.color
                drawPath(r.ruta, c, style = Stroke(width = 1.dp.toPx() / escala))
            }
        }
    }
}
