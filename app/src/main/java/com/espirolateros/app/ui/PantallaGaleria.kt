package com.espirolateros.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.espirolateros.app.datos.FilaFavorito
import com.espirolateros.app.geometria.Red

/** Figuras pintadas en esta sesión. */
@Composable
fun PantallaGaleria(vm: EspiroViewModel) {
    var confirmarVaciado by remember { mutableStateOf(false) }
    val exportadorPng = rememberExportadorPng(vm)

    PantallaConTitulo(
        titulo = "Galería",
        acciones = {
            BotonCuenta(vm)
            MenuMas(
                vm,
                opciones = if (vm.galeria.isEmpty()) emptyList()
                else listOf(OpcionMenu("Vaciar galería", Icons.Outlined.Delete) { confirmarVaciado = true }),
            )
        },
    ) {
        if (vm.galeria.isEmpty()) {
            EstadoLista(
                Icons.Outlined.GridView,
                "Tu galería está vacía",
                "Aquí aparecerán las figuras que pintes en esta sesión.",
            )
        } else {
            Rejilla {
                items(vm.galeria, key = { it.id }) { elemento ->
                    val favorita = vm.esFavorito(elemento.config)
                    TarjetaFigura(
                        elemento = elemento,
                        clave = "g-${elemento.id}",
                        favorita = favorita,
                        alCargar = { vm.cargarDesdeGaleria(elemento) },
                        acciones = listOf(
                            if (favorita) AccionTarjeta("Quitar de favoritos", Icons.Outlined.StarBorder) { vm.alternarFavorito(elemento) }
                            else AccionTarjeta("Añadir a favoritos", Icons.Filled.Star) { vm.alternarFavorito(elemento) },
                            *accionesImagen(exportadorPng, elemento),
                            *accionesComparar(vm, elemento),
                            AccionTarjeta("Borrar", Icons.Outlined.Delete) { vm.borrarDeGaleria(elemento) },
                        ),
                    )
                }
            }
        }
    }

    if (confirmarVaciado) {
        AlertDialog(
            onDismissRequest = { confirmarVaciado = false },
            title = { Text("¿Vaciar la galería?") },
            text = { Text("Se quitarán todas las figuras de esta sesión. Tus favoritos no se tocan.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarVaciado = false
                    vm.vaciarGaleria()
                }) { Text("Vaciar") }
            },
            dismissButton = { TextButton(onClick = { confirmarVaciado = false }) { Text("Cancelar") } },
        )
    }
}

/** Favoritos guardados en Supabase (los mismos que en la versión web). */
@Composable
fun PantallaFavoritos(vm: EspiroViewModel) {
    var porQuitar by remember { mutableStateOf<FilaFavorito?>(null) }
    val exportadorPng = rememberExportadorPng(vm)

    PantallaConTitulo(
        titulo = "Favoritos",
        acciones = {
            BotonCuenta(vm)
            MenuMas(vm)
        },
    ) {
        when {
            vm.emailSesion == null -> EstadoLista(
                Icons.Outlined.StarBorder,
                "Guarda tus favoritas",
                "Inicia sesión para guardar figuras y verlas también en la web.",
            ) {
                Button(onClick = vm::abrirAuth) { Text("Iniciar sesión") }
            }

            vm.estadoFavoritos == EstadoFavoritos.CARGANDO -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            // Error en el sitio de la rejilla, no un aviso que pase desapercibido.
            vm.estadoFavoritos == EstadoFavoritos.ERROR -> EstadoLista(
                Icons.Outlined.CloudOff,
                "No se pudieron cargar",
                "Comprueba la conexión e inténtalo de nuevo.",
            ) {
                Button(onClick = vm::entrarEnFavoritos) { Text("Reintentar") }
            }

            vm.favoritos.isEmpty() -> EstadoLista(
                Icons.Outlined.StarBorder,
                "Sin favoritos todavía",
                "Mantén pulsada una figura de la galería para añadirla a favoritos.",
            )

            else -> Rejilla {
                items(vm.favoritos, key = { vm.claveFavorito(it) }) { fila ->
                    val reconstruida = remember(fila) { vm.reconstruirDesdeFila(fila) }
                    TarjetaFigura(
                        elemento = reconstruida,
                        clave = vm.claveFavorito(fila),
                        favorita = false,
                        alCargar = { vm.cargarFavorito(fila) },
                        acciones = listOf(
                            *accionesImagen(exportadorPng, reconstruida),
                            *accionesComparar(vm, reconstruida),
                            AccionTarjeta("Quitar de favoritos", Icons.Outlined.StarBorder) { porQuitar = fila },
                        ),
                    )
                }
            }
        }
    }

    // Quitar un favorito es remoto y no tiene «Deshacer»: se confirma.
    porQuitar?.let { fila ->
        AlertDialog(
            onDismissRequest = { porQuitar = null },
            title = { Text("¿Quitar de favoritos?") },
            text = { Text("La figura dejará de estar en tus favoritos, también en la web.") },
            confirmButton = {
                TextButton(onClick = {
                    porQuitar = null
                    vm.quitarFavorito(fila)
                }) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { porQuitar = null }) { Text("Cancelar") } },
        )
    }
}

// Título grande que se pliega al desplazar la rejilla.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantallaConTitulo(
    titulo: String,
    acciones: @Composable RowScope.() -> Unit,
    contenido: @Composable () -> Unit,
) {
    val comportamiento = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(comportamiento.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(titulo) },
            actions = acciones,
            scrollBehavior = comportamiento,
        )
        Box(Modifier.weight(1f)) { contenido() }
    }
}

@Composable
private fun Rejilla(contenido: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
        content = contenido,
    )
}

@Composable
private fun EstadoLista(
    icono: ImageVector,
    titulo: String,
    texto: String,
    accion: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            texto,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        accion?.invoke()
    }
}

private class AccionTarjeta(val texto: String, val icono: ImageVector, val alPulsar: () -> Unit)

// «Compartir imagen» y «Guardar en la galería» de una tarjeta (PNG).
private fun accionesImagen(exportador: ExportadorPng, elemento: ElementoGaleria): Array<AccionTarjeta> = arrayOf(
    AccionTarjeta("Compartir imagen", Icons.Outlined.Share) {
        exportador.exportar(elemento.figura, elemento.config, DestinoPng.COMPARTIR)
    },
    AccionTarjeta("Guardar en la galería", Icons.Outlined.PhotoLibrary) {
        exportador.exportar(elemento.figura, elemento.config, DestinoPng.GALERIA)
    },
    AccionTarjeta("Compartir animación (GIF)", Icons.Outlined.Gif) {
        exportador.exportar(elemento.figura, elemento.config, DestinoPng.COMPARTIR, FormatoExportacion.GIF)
    },
    AccionTarjeta("Guardar animación (GIF)", Icons.Outlined.VideoLibrary) {
        exportador.exportar(elemento.figura, elemento.config, DestinoPng.GALERIA, FormatoExportacion.GIF)
    },
)

// «Comparar como A / B»: manda la figura a la pestaña Comparar.
private fun accionesComparar(vm: EspiroViewModel, elemento: ElementoGaleria): Array<AccionTarjeta> = arrayOf(
    AccionTarjeta("Comparar como A", Icons.Outlined.Compare) { vm.compararComo(Lado.A, elemento) },
    AccionTarjeta("Comparar como B", Icons.Outlined.Compare) { vm.compararComo(Lado.B, elemento) },
)

/** «1,1,2 · 45°», o «Complejo · 3 grupos» (el texto completo de un patrón complejo no cabe). */
private fun textoTarjeta(elemento: ElementoGaleria): String =
    if (elemento.config.complejo) {
        val n = elemento.config.grupos.size
        "Complejo · $n ${if (n == 1) "grupo" else "grupos"}"
    } else {
        val grados = elemento.entrada.grados.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        "${elemento.entrada.patron} · ${grados.joinToString(" ") { "$it°" }}"
    } + if (elemento.config.red == Red.TRIANGULAR) " · △" else ""

// El dibujo ocupa casi toda la tarjeta y debajo va una línea con el patrón.
// Tocar carga la figura en el editor; mantener pulsado abre las acciones
// (también disponibles como acciones de TalkBack).
@Composable
private fun TarjetaFigura(
    elemento: ElementoGaleria,
    clave: String,
    favorita: Boolean,
    alCargar: () -> Unit,
    acciones: List<AccionTarjeta>,
) {
    var menuAbierto by remember { mutableStateOf(false) }
    val haptica = LocalHapticFeedback.current
    val figura = elemento.figura
    val texto = textoTarjeta(elemento)
    val descripcion = buildString {
        append(texto)
        append(if (figura.cerrada) ". Cerrada, " else ". No se cerró, ")
        append("${figura.segmentos.size} segmentos")
        if (favorita) append(". Favorita")
    }

    Box {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(
                    onClick = alCargar,
                    onLongClick = {
                        haptica.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuAbierto = true
                    },
                    onLongClickLabel = "Más acciones",
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    customActions = acciones.map { a -> CustomAccessibilityAction(a.texto) { a.alPulsar(); true } }
                },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(8.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Miniatura(
                    elemento.miniatura, elemento.config,
                    Modifier.fillMaxSize().padding(14.dp).figuraCompartida(clave),
                )
                if (favorita) {
                    Icon(
                        Icons.Filled.Star, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    texto,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!figura.cerrada) {
                    Text("abierta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
        DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
            for (a in acciones) {
                DropdownMenuItem(
                    text = { Text(a.texto) },
                    leadingIcon = { Icon(a.icono, contentDescription = null) },
                    onClick = {
                        menuAbierto = false
                        a.alPulsar()
                    },
                )
            }
        }
    }
}
