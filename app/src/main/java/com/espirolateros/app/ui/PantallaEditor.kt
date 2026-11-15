package com.espirolateros.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.espirolateros.app.geometria.textoAngulos
import com.espirolateros.app.geometria.numeroTexto
import kotlin.math.roundToInt

private val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")

// Hueco que dejan los controles flotantes, para que no tapen la figura.
private val HUECO_SUPERIOR = 68.dp
private val HUECO_INFERIOR = 96.dp

/**
 * Vista Editor: el lienzo ocupa toda la pantalla. Arriba flotan el resumen
 * del patrón (abre la hoja de ajustes) y la cuenta; abajo, una barra de
 * herramientas en píldora y el botón grande de pintar.
 */
@Composable
fun PantallaEditor(vm: EspiroViewModel) {
    val contexto = LocalContext.current
    var hojaAbierta by rememberSaveable { mutableStateOf(false) }

    // Exportar: el sistema pregunta dónde guardar y aquí se escribe el SVG.
    var svgPendiente by remember { mutableStateOf<String?>(null) }
    val guardarSvg = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/svg+xml")
    ) { uri ->
        val svg = svgPendiente
        svgPendiente = null
        if (uri != null && svg != null) {
            val correcto = runCatching {
                val salida = contexto.contentResolver.openOutputStream(uri) ?: error("Sin flujo de salida")
                salida.use { it.write(svg.toByteArray(Charsets.UTF_8)) }
            }.isSuccess
            vm.avisarExportado(correcto)
        }
    }
    val exportarSvg = {
        val svg = vm.svgParaExportar()
        if (svg != null) {
            svgPendiente = svg
            guardarSvg.launch("espirolatero.svg")
        }
    }
    val exportadorPng = rememberExportadorPng(vm)
    val exportarPng = { destino: DestinoPng, formato: FormatoExportacion ->
        val f = vm.figura
        val c = vm.config
        if (f != null && c != null && vm.hayFigura()) exportadorPng.exportar(f, c, destino, formato)
    }

    val solo = vm.soloDibujo
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Lienzo(
            figura = vm.figura,
            config = vm.config,
            escalaDeseada = vm.escalaDeseada,
            pintadoId = vm.pintadoId,
            animar = vm.animar,
            velocidad = vm.velocidad,
            mostrarCuadricula = vm.mostrarCuadricula,
            alTerminar = vm::finPintado,
            alCambiarEscalaEfectiva = vm::informarEscalaEfectiva,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (solo) Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    else Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = HUECO_SUPERIOR, bottom = HUECO_INFERIOR)
                )
                .figuraCompartida(vm.claveOrigen),
        )

        if (!vm.hayFigura()) EstadoVacio(Modifier.align(Alignment.Center))

        if (solo) {
            BotonHerramienta(
                Icons.Outlined.FullscreenExit, "Mostrar los controles",
                onClick = { vm.fijarSoloDibujo(false) },
                contenedor = MaterialTheme.colorScheme.surfaceContainerHigh, elevacion = 3.dp, tamano = 44.dp,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            )
        } else {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ResumenPatron(vm, alTocar = { hojaAbierta = true }, modifier = Modifier.weight(1f, fill = false))
                Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonHerramienta(
                        Icons.Outlined.Fullscreen, "Ver solo el dibujo",
                        onClick = { vm.fijarSoloDibujo(true) },
                        contenedor = MaterialTheme.colorScheme.surfaceContainerHigh, elevacion = 3.dp, tamano = 44.dp,
                    )
                    BotonCuenta(vm, flotante = true)
                    MenuMas(
                        vm, flotante = true,
                        opciones = if (!vm.hayFigura()) emptyList() else listOf(
                            OpcionMenu("Comparar como A", Icons.Outlined.Compare) { vm.compararFiguraActual(Lado.A) },
                            OpcionMenu("Comparar como B", Icons.Outlined.Compare) { vm.compararFiguraActual(Lado.B) },
                        ),
                    )
                }
            }

            // Pista para descubrir el gesto de saltar el trazado (arriba, para
            // que no la tape el aviso que sale abajo al pintar).
            if (vm.bloqueado && vm.animar) {
                Text(
                    "Toca para completar",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = HUECO_SUPERIOR + 4.dp),
                )
            }

            BarraHerramientas(vm, exportarSvg, exportarPng, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }

    if (hojaAbierta) HojaEditor(vm) { hojaAbierta = false }
}

@Composable
private fun EstadoVacio(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LogoEspiral(MaterialTheme.colorScheme.primary, Modifier.size(64.dp))
        Text("Crea tu espirolateral", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "Pulsa el pincel para pintar el patrón, o toca el resumen de arriba para cambiarlo.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

// Píldora con el patrón escrito («1,1,2 · 45°»); al tocarla se abre la hoja.
@Composable
private fun ResumenPatron(vm: EspiroViewModel, alTocar: () -> Unit, modifier: Modifier = Modifier) {
    val f = vm.formulario
    val resumen = if (f.complejo) {
        val n = f.grupos.count { it.longitudes.isNotBlank() }
        "Patrón complejo · $n ${if (n == 1) "grupo" else "grupos"}"
    } else {
        val grados = f.grados.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") { "$it°" }
        "${f.patron.ifBlank { "—" }} · ${grados.ifBlank { "—" }}"
    } + if (f.triangular) " · △" else ""
    val interaccion = remember { MutableInteractionSource() }
    Surface(
        onClick = alTocar,
        modifier = modifier
            .height(44.dp)
            .conMuelle(interaccion)
            .semantics { contentDescription = "Patrón $resumen. Toca para editar el patrón y los ajustes." },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        interactionSource = interaccion,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(resumen, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Barra flotante en píldora con las acciones secundarias y, a su lado, el
// botón principal de pintar.
@Composable
private fun BarraHerramientas(
    vm: EspiroViewModel,
    alExportarSvg: () -> Unit,
    alExportarPng: (DestinoPng, FormatoExportacion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hayFigura = vm.hayFigura()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                BotonHerramienta(
                    Icons.AutoMirrored.Outlined.Undo, "Deshacer",
                    onClick = vm::deshacer, habilitado = vm.hayHistorial && !vm.bloqueado,
                )
                BotonHerramienta(Icons.Outlined.Delete, "Limpiar", onClick = vm::limpiar, habilitado = hayFigura)
                MenuExportar(hayFigura, alExportarSvg, alExportarPng)
                BotonHerramienta(Icons.Outlined.Shuffle, "Aleatorio", onClick = vm::aleatorio, habilitado = !vm.bloqueado)
                // El icono muestra el estado actual: cuadrícula o cuadrícula tachada.
                BotonHerramienta(
                    if (vm.mostrarCuadricula) Icons.Outlined.GridOn else Icons.Outlined.GridOff,
                    if (vm.mostrarCuadricula) "Ocultar cuadrícula" else "Mostrar cuadrícula",
                    onClick = vm::alternarCuadricula,
                )
            }
        }
        BotonPintar(vm)
    }
}

// Botón de exportar: abre un menú con la imagen (PNG), la animación (GIF) y el SVG.
@Composable
private fun MenuExportar(
    habilitado: Boolean,
    alExportarSvg: () -> Unit,
    alExportarPng: (DestinoPng, FormatoExportacion) -> Unit,
) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        BotonHerramienta(Icons.Outlined.FileDownload, "Exportar", onClick = { abierto = true }, habilitado = habilitado)
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(
                text = { Text("Compartir imagen") },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = { abierto = false; alExportarPng(DestinoPng.COMPARTIR, FormatoExportacion.PNG) },
            )
            DropdownMenuItem(
                text = { Text("Guardar en la galería") },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                onClick = { abierto = false; alExportarPng(DestinoPng.GALERIA, FormatoExportacion.PNG) },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Compartir animación (GIF)") },
                leadingIcon = { Icon(Icons.Outlined.Gif, contentDescription = null) },
                onClick = { abierto = false; alExportarPng(DestinoPng.COMPARTIR, FormatoExportacion.GIF) },
            )
            DropdownMenuItem(
                text = { Text("Guardar animación (GIF)") },
                leadingIcon = { Icon(Icons.Outlined.VideoLibrary, contentDescription = null) },
                onClick = { abierto = false; alExportarPng(DestinoPng.GALERIA, FormatoExportacion.GIF) },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Guardar SVG") },
                leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                onClick = { abierto = false; alExportarSvg() },
            )
        }
    }
}

@Composable
private fun BotonPintar(vm: EspiroViewModel) {
    val interaccion = remember { MutableInteractionSource() }
    val ocupado = vm.bloqueado
    Surface(
        onClick = vm::pintar,
        enabled = !ocupado,
        modifier = Modifier
            .size(64.dp)
            .conMuelle(interaccion)
            .semantics { contentDescription = if (ocupado) "Pintando…" else "Pintar patrón" },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 4.dp,
        interactionSource = interaccion,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (ocupado) {
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            } else {
                Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
    }
}

// Hoja con todo lo editable: patrón, aspecto, animación y apariencia.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaEditor(vm: EspiroViewModel, alCerrar: () -> Unit) {
    val f = vm.formulario
    // Si la figura no cabe a la escala escrita, se pinta más pequeña: se
    // avisa aquí en vez de sobrescribir el campo.
    val efectiva = vm.escalaEfectiva
    val notaEscala: (@Composable () -> Unit)? =
        if (efectiva != null) {
            { Text("Ajustada a ${numeroTexto(efectiva)} para que quepa") }
        } else {
            null
        }
    ModalBottomSheet(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Seccion("Patrón") {
                FilaInterruptor("Patrón complejo", f.complejo, vm::fijarComplejo)
                FilaInterruptor("Cuadrícula triangular", f.triangular, vm::fijarTriangular)
                if (f.complejo) {
                    EditorGrupos(vm)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = f.patron,
                            onValueChange = vm::fijarPatron,
                            label = { Text("Patrón") },
                            placeholder = { Text("1,1,2") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = f.grados,
                            onValueChange = vm::fijarGrados,
                            label = { Text("Grados") },
                            placeholder = { Text(textoAngulos(vm.red)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Button(
                    onClick = {
                        alCerrar()
                        vm.pintar()
                    },
                    enabled = !vm.bloqueado,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pintar patrón")
                }
            }

            HorizontalDivider()

            Seccion("Aspecto") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = f.escala,
                        onValueChange = vm::fijarEscala,
                        label = { Text("Escala") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        supportingText = notaEscala,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = f.grosor,
                        onValueChange = vm::fijarGrosor,
                        label = { Text("Ancho de línea") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                // En modo complejo el color lo lleva cada grupo.
                if (!f.complejo) {
                    Etiqueta("Color")
                    SelectorColor(f.color, vm::fijarColor)
                }
                FilaInterruptor("Esquinas curvas", f.curvas, vm::fijarCurvas)
                if (f.curvas) {
                    Etiqueta("Radio de curva: ${f.radioEsquina}%")
                    Slider(
                        value = f.radioEsquina.toFloat(),
                        onValueChange = { vm.fijarRadioEsquina((it / 5f).roundToInt() * 5) },
                        valueRange = 5f..100f,
                        steps = 18,
                    )
                }
            }

            HorizontalDivider()

            Seccion("Animación") {
                Selector(
                    opciones = VelocidadTrazado.entries,
                    elegida = vm.velocidad,
                    texto = { if (it == VelocidadTrazado.NINGUNA) "Ninguna" else it.etiqueta },
                    alElegir = vm::fijarVelocidad,
                )
            }
        }
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        contenido()
    }
}

/** Botones segmentados de una sola elección. */
@Composable
internal fun <T> Selector(opciones: List<T>, elegida: T, texto: (T) -> String, alElegir: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        opciones.forEachIndexed { i, opcion ->
            SegmentedButton(
                selected = elegida == opcion,
                onClick = { alElegir(opcion) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = opciones.size),
                icon = {},
                label = {
                    Text(texto(opcion), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                },
            )
        }
    }
}

@Composable
private fun Etiqueta(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FilaInterruptor(texto: String, activado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { alCambiar(!activado) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = activado, onCheckedChange = alCambiar)
    }
}

// Cada fila es un grupo: sus longitudes, «a», su ángulo y su color.
@Composable
private fun EditorGrupos(vm: EspiroViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (grupo in vm.formulario.grupos) {
            key(grupo.id) { FilaGrupo(vm, grupo) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = vm::anadirGrupo) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Añadir grupo")
            }
            TextButton(onClick = vm::restablecerColoresGrupos) { Text("Restablecer colores") }
        }
    }
}

@Composable
private fun FilaGrupo(vm: EspiroViewModel, grupo: GrupoEdicion) {
    var menuAngulo by remember { mutableStateOf(false) }
    var eligiendoColor by remember { mutableStateOf(false) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = grupo.longitudes,
            onValueChange = { vm.cambiarGrupo(grupo.copy(longitudes = it)) },
            // «p. ej.» para que no se confunda con un valor ya escrito.
            placeholder = { Text("p. ej. 1,2") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Text("a")
        Box {
            OutlinedButton(
                onClick = { menuAngulo = true },
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Text("${numeroTexto(grupo.anguloVisible)}°")
            }
            DropdownMenu(expanded = menuAngulo, onDismissRequest = { menuAngulo = false }) {
                for (angulo in vm.red.angulosPermitidos) {
                    DropdownMenuItem(
                        text = { Text("${numeroTexto(angulo)}°") },
                        onClick = {
                            vm.cambiarGrupo(grupo.copy(anguloVisible = angulo))
                            menuAngulo = false
                        },
                    )
                }
            }
        }
        Muestra(
            color = grupo.color, nombre = "Color de este grupo", seleccionada = false,
            onClick = { eligiendoColor = true }, modifier = Modifier.size(36.dp),
        )
        IconButton(onClick = { vm.quitarGrupo(grupo.id) }) {
            Icon(Icons.Outlined.Close, "Quitar este grupo")
        }
    }

    if (eligiendoColor) {
        AlertDialog(
            onDismissRequest = { eligiendoColor = false },
            title = { Text("Color del grupo") },
            text = { SelectorColor(grupo.color) { vm.cambiarGrupo(grupo.copy(color = it)) } },
            confirmButton = { TextButton(onClick = { eligiendoColor = false }) { Text("Listo") } },
        )
    }
}

// Android no trae un selector de color como el de los navegadores: aquí se
// elige con las muestras rápidas o escribiendo el código hexadecimal.
@Composable
internal fun SelectorColor(color: String, alElegir: (String) -> Unit) {
    // Texto propio mientras se escribe; se vuelve a sincronizar cuando el
    // color cambia desde fuera (una muestra, el cambio de tema).
    var texto by remember(color) { mutableStateOf(color.uppercase()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (fila in MUESTRAS_COLOR.chunked(5)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((hex, nombre) in fila) {
                    Muestra(
                        color = hex, nombre = nombre, seleccionada = hex.equals(color, ignoreCase = true),
                        onClick = { alElegir(hex) }, modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
        OutlinedTextField(
            value = texto,
            onValueChange = { nuevo ->
                texto = nuevo
                if (HEX_COLOR.matches(nuevo)) alElegir(nuevo.lowercase())
            },
            label = { Text("Hexadecimal") },
            singleLine = true,
            isError = !HEX_COLOR.matches(texto),
            leadingIcon = {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colorDeHex(color))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Muestra de color redonda; la elegida lleva un anillo del color primario.
@Composable
internal fun Muestra(
    color: String,
    nombre: String,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(CircleShape)
            .border(
                width = if (seleccionada) 3.dp else 1.dp,
                color = if (seleccionada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .padding(if (seleccionada) 5.dp else 0.dp)
            .clip(CircleShape)
            .background(colorDeHex(color))
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (seleccionada) "$nombre, seleccionado" else nombre }
    )
}
