package com.espirolateros.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.espirolateros.app.geometria.Alineacion
import com.espirolateros.app.geometria.diferenciasConfig

/**
 * Pestaña Comparar: dos figuras, A y B, apiladas (cada una en su lienzo) o
 * superpuestas (mismo marco y escala, con colores fijos). Cada lado tiene un
 * mini-editor de patrón + ángulos y un selector de la galería y favoritos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaComparar(vm: EspiroViewModel) {
    val comp = vm.comparacion
    val exportador = rememberExportadorPng(vm)
    var eligiendo by remember { mutableStateOf<Lado?>(null) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text("Comparar") },
            actions = {
                MenuExportarComparacion(
                    habilitado = comp.ambas,
                    alExportar = { destino ->
                        val a = comp.a.actual
                        val b = comp.b.actual
                        val modo = comp.modo
                        val alineacion = comp.alineacion
                        if (a != null && b != null) {
                            exportador.exportarPng(destino) { fondo -> renderizarComparacionPng(a, b, modo, alineacion, fondo) }
                        }
                    },
                )
                BotonCuenta(vm)
                MenuMas(vm)
            },
        )

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Selector(ModoComparacion.entries, comp.modo, { it.etiqueta }, comp::fijarModo)
            AnimatedVisibility(comp.modo == ModoComparacion.SUPERPUESTAS) {
                Selector(Alineacion.entries, comp.alineacion, { it.etiqueta }, comp::fijarAlineacion)
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            when (comp.modo) {
                ModoComparacion.APILADAS -> Column(Modifier.fillMaxSize()) {
                    PanelLado(vm, comp.a, Modifier.weight(1f))
                    HorizontalDivider()
                    PanelLado(vm, comp.b, Modifier.weight(1f))
                }
                ModoComparacion.SUPERPUESTAS -> PanelSuperpuesto(vm, Modifier.fillMaxSize())
            }
        }

        TablaDiferencias(comp)

        Column(
            Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilaEditorLado(comp, comp.a, alElegir = { eligiendo = Lado.A })
            FilaEditorLado(comp, comp.b, alElegir = { eligiendo = Lado.B })
        }
    }

    eligiendo?.let { lado ->
        HojaElegirFigura(vm, lado, alCerrar = { eligiendo = null })
    }
}

/** Letra del lado en un círculo; en superpuestas, del color fijo de ese lado. */
@Composable
private fun InsigniaLado(lado: Lado, conColor: Boolean) {
    val fondo = if (conColor) colorDeHex(if (lado == Lado.A) COLOR_A else COLOR_B)
    else MaterialTheme.colorScheme.secondaryContainer
    val texto = if (conColor) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSecondaryContainer
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center,
    ) {
        Text(lado.name, color = texto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

// Insignia + descripción de la figura, sobre el lienzo.
@Composable
private fun EtiquetaLado(l: LadoComparacion, conColor: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            InsigniaLado(l.lado, conColor)
            Spacer(Modifier.width(8.dp))
            val f = l.actual
            Text(
                if (f == null) "Vacía" else textoFigura(f.config) + if (f.figura.cerrada) "" else " · abierta",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Apiladas: el lienzo de un lado, con su zoom y su animación.
@Composable
private fun PanelLado(vm: EspiroViewModel, l: LadoComparacion, modifier: Modifier = Modifier) {
    val comp = vm.comparacion
    val f = l.actual
    Box(modifier.fillMaxWidth()) {
        Lienzo(
            figura = f?.figura,
            config = f?.config,
            escalaDeseada = 1.0,
            pintadoId = l.pintadoId,
            animar = l.animar,
            velocidad = vm.velocidad,
            mostrarCuadricula = vm.mostrarCuadricula,
            alTerminar = { comp.finPintado(l.lado) },
            alCambiarEscalaEfectiva = {},
            modifier = Modifier.fillMaxSize(),
            reinicioZoom = comp.reinicioZoom,
        )
        if (f == null) TextoVacio(Modifier.align(Alignment.Center))
        EtiquetaLado(l, conColor = false, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}

// Superpuestas: las dos figuras en el mismo marco, alineadas y a la misma escala.
@Composable
private fun PanelSuperpuesto(vm: EspiroViewModel, modifier: Modifier = Modifier) {
    val comp = vm.comparacion
    val a = comp.a.actual
    val b = comp.b.actual
    val capas = remember(a, b, comp.alineacion) { capasSuperpuestas(a, b, comp.alineacion) }
    // La cuadrícula solo si las dos figuras están en la misma red.
    val redes = capas.map { it.config.red }.distinct()
    Box(modifier) {
        LienzoCapas(
            capas = capas,
            red = redes.singleOrNull(),
            escalaDeseada = 1.0,
            pintadoId = comp.pintadoSuperpuesto,
            animar = comp.animarSuperpuesto,
            velocidad = vm.velocidad,
            mostrarCuadricula = vm.mostrarCuadricula,
            alTerminar = comp::finSuperpuesto,
            alCambiarEscalaEfectiva = {},
            modifier = Modifier.fillMaxSize(),
        )
        if (capas.isEmpty()) TextoVacio(Modifier.align(Alignment.Center))
        Column(
            Modifier.align(Alignment.TopStart).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EtiquetaLado(comp.a, conColor = true)
            EtiquetaLado(comp.b, conColor = true)
        }
    }
}

@Composable
private fun TextoVacio(modifier: Modifier = Modifier) {
    Text(
        "Elige una figura o escribe un patrón",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(16.dp),
    )
}

// Tipo, red, patrón y ángulos de A y B; plegable para dejar sitio al dibujo.
@Composable
private fun TablaDiferencias(comp: Comparacion) {
    val a = comp.a.actual ?: return
    val b = comp.b.actual ?: return
    var abierta by rememberSaveable { mutableStateOf(false) }
    val filas = remember(a, b) { diferenciasConfig(a.config, b.config) }
    val distintas = filas.count { it.distinta }

    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable { abierta = !abierta }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (distintas) {
                    0 -> "Misma configuración"
                    1 -> "1 diferencia"
                    else -> "$distintas diferencias"
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (abierta) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (abierta) "Ocultar diferencias" else "Ver diferencias",
            )
        }
        AnimatedVisibility(abierta) {
            Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (fila in filas) {
                    val color = if (fila.distinta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val peso = if (fila.distinta) FontWeight.Bold else FontWeight.Normal
                    Row(Modifier.fillMaxWidth()) {
                        Text(fila.campo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
                        Text(fila.a, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = peso, modifier = Modifier.weight(1.1f))
                        Text(fila.b, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = peso, modifier = Modifier.weight(1.1f))
                    }
                }
            }
        }
    }
}

// Mini-editor de un lado: patrón, ángulos, pintar y elegir de la galería.
@Composable
private fun FilaEditorLado(comp: Comparacion, l: LadoComparacion, alElegir: () -> Unit) {
    val compleja = l.actual?.config?.complejo == true && l.patron.isEmpty() && l.grados.isEmpty()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InsigniaLado(l.lado, conColor = comp.modo == ModoComparacion.SUPERPUESTAS)
        OutlinedTextField(
            value = l.patron,
            onValueChange = { l.patron = it },
            // Una figura compleja no cabe en el mini-editor: se avisa en la etiqueta.
            label = { Text(if (compleja) "Complejo" else "Patrón") },
            placeholder = { Text("1,1,2") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = l.grados,
            onValueChange = { l.grados = it },
            label = { Text("Grados") },
            placeholder = { Text("45") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { comp.pintar(l.lado) }),
            modifier = Modifier.weight(1f),
        )
        Row {
            IconButton(onClick = { comp.pintar(l.lado) }) {
                Icon(Icons.Outlined.Brush, contentDescription = "Pintar ${l.lado.name}")
            }
            IconButton(onClick = alElegir) {
                Icon(Icons.Outlined.ViewModule, contentDescription = "Elegir ${l.lado.name} de la galería o favoritos")
            }
        }
    }
}

@Composable
private fun MenuExportarComparacion(habilitado: Boolean, alExportar: (DestinoPng) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { abierto = true }, enabled = habilitado) {
            Icon(Icons.Outlined.Share, contentDescription = "Exportar la comparación")
        }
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

/** Hoja para elegir la figura de [lado]: la del editor, la galería y los favoritos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaElegirFigura(vm: EspiroViewModel, lado: Lado, alCerrar: () -> Unit) {
    val delEditor = remember(vm.config, vm.figura) {
        val c = vm.config
        val f = vm.figura
        if (c != null && f != null && vm.hayFigura()) ElementoGaleria(c, f, Entrada("", "")) else null
    }
    val favoritos = remember(vm.favoritos) { vm.favoritos.map { vm.reconstruirDesdeFila(it) } }
    val elegir = { e: ElementoGaleria ->
        alCerrar()
        vm.compararComo(lado, e)
    }

    ModalBottomSheet(onDismissRequest = alCerrar) {
        Text(
            "Elegir figura ${lado.name}",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            fun seccion(titulo: String) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(titulo, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (delEditor != null) {
                seccion("Editor")
                item { TarjetaElegir(delEditor) { elegir(delEditor) } }
            }
            seccion("Galería")
            if (vm.galeria.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { TextoSeccionVacia("Aún no has pintado nada en esta sesión.") }
            } else {
                items(vm.galeria.reversed(), key = { "g-${it.id}" }) { e -> TarjetaElegir(e) { elegir(e) } }
            }
            seccion("Favoritos")
            if (vm.emailSesion == null) {
                item(span = { GridItemSpan(maxLineSpan) }) { TextoSeccionVacia("Inicia sesión para ver tus favoritos.") }
            } else if (favoritos.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { TextoSeccionVacia("Sin favoritos todavía.") }
            } else {
                items(favoritos, key = { "f-${it.id}" }) { e -> TarjetaElegir(e) { elegir(e) } }
            }
        }
    }
}

@Composable
private fun TextoSeccionVacia(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TarjetaElegir(elemento: ElementoGaleria, alElegir: () -> Unit) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = alElegir)
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Miniatura(elemento.miniatura, elemento.config, Modifier.fillMaxSize().padding(10.dp))
        }
        Text(
            textoFigura(elemento.config),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}
