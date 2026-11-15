package com.espirolateros.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Alto aproximado de la barra flotante del editor, para que el snackbar quede encima. */
private val ALTO_BARRA_EDITOR = 96.dp

/** Raíz de la interfaz: la vista activa con sus transiciones y las pestañas al fondo. */
@Composable
fun AppEspirolateros(vm: EspiroViewModel) {
    val soloDibujo = vm.soloDibujo && vm.vista == Vista.EDITOR
    // El botón Atrás sale primero del modo «ver solo el dibujo».
    BackHandler(enabled = soloDibujo) { vm.fijarSoloDibujo(false) }

    // Transición entre vistas que el gesto de atrás puede ir «arrastrando».
    val estadoVista = remember { SeekableTransitionState(vm.vista) }
    val transicion = rememberTransition(estadoVista, label = "vista")
    val alcance = rememberCoroutineScope()
    LaunchedEffect(vm.vista) {
        if (estadoVista.targetState != vm.vista || estadoVista.currentState != vm.vista) {
            estadoVista.animateTo(vm.vista)
        }
    }

    // Atrás predictivo: desde Galería o Favoritos se vuelve al editor, que
    // asoma mientras se desliza el dedo.
    PredictiveBackHandler(enabled = vm.vista != Vista.EDITOR) { progreso ->
        try {
            progreso.collect { evento -> estadoVista.seekTo(evento.progress, targetState = Vista.EDITOR) }
            vm.cambiarVista(Vista.EDITOR)
        } catch (e: CancellationException) {
            // Gesto cancelado: la vista actual vuelve a su sitio.
            alcance.launch { estadoVista.animateTo(vm.vista) }
            throw e
        }
    }

    val avisos = remember { SnackbarHostState() }
    Avisos(vm, avisos)

    Scaffold(
        bottomBar = { if (!soloDibujo) Pestanas(vm) },
        snackbarHost = {
            SnackbarHost(
                avisos,
                Modifier.padding(bottom = if (vm.vista == Vista.EDITOR && !soloDibujo) ALTO_BARRA_EDITOR else 0.dp),
            ) { datos ->
                val esError = (datos.visuals as? VisualAviso)?.tipo == TipoMensaje.ERROR
                Snackbar(
                    datos,
                    containerColor = if (esError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.inverseSurface,
                    contentColor = if (esError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
        // Cada pantalla gestiona sus márgenes del sistema: el editor dibuja
        // bajo la barra de estado y las demás usan su barra superior.
        contentWindowInsets = WindowInsets(0),
    ) { relleno ->
        SharedTransitionLayout(
            Modifier
                .fillMaxSize()
                .padding(relleno)
                .consumeWindowInsets(relleno)
        ) {
            CompositionLocalProvider(LocalAmbitoCompartido provides this) {
                transicion.AnimatedContent(
                    transitionSpec = {
                        // Desplazamiento corto hacia el lado de la pestaña de destino.
                        val sentido = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(220, delayMillis = 60)) + slideInHorizontally(tween(280)) { it / 10 * sentido })
                            .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(280)) { -it / 10 * sentido })
                    },
                ) { vista ->
                    CompositionLocalProvider(LocalAmbitoVisibilidad provides this) {
                        when (vista) {
                            Vista.EDITOR -> PantallaEditor(vm)
                            Vista.DIBUJO -> PantallaDibujo(vm)
                            Vista.COMPARAR -> PantallaComparar(vm)
                            Vista.GALERIA -> PantallaGaleria(vm)
                            Vista.FAVORITOS -> PantallaFavoritos(vm)
                        }
                    }
                }
            }
        }
    }

    if (vm.authAbierto) DialogoAuth(vm)
}

/** Lo que muestra el snackbar de un [Mensaje], con su tipo para el color. */
private class VisualAviso(val mensaje: Mensaje) : SnackbarVisuals {
    val tipo get() = mensaje.tipo
    override val message get() = mensaje.texto
    override val actionLabel get() = mensaje.accion?.etiqueta
    override val withDismissAction get() = false
    override val duration get() = if (mensaje.accion != null) SnackbarDuration.Long else SnackbarDuration.Short
}

// Cada mensaje nuevo del VM se muestra como snackbar; uno nuevo sustituye
// al anterior. La acción («Deshacer») vuelve al VM.
@Composable
private fun Avisos(vm: EspiroViewModel, avisos: SnackbarHostState) {
    val mensaje = vm.mensaje
    LaunchedEffect(mensaje?.id) {
        val m = mensaje ?: return@LaunchedEffect
        val resultado = avisos.showSnackbar(VisualAviso(m))
        if (resultado == SnackbarResult.ActionPerformed) vm.ejecutarAccion(m)
        vm.ocultarMensaje(m.id)
    }
}

/** Espiral del logo de la web (M12 4v8h8v8H4V8h8 sobre un lienzo de 24). */
@Composable
fun LogoEspiral(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val ruta = Path().apply {
            moveTo(12 * u, 4 * u)
            lineTo(12 * u, 12 * u)
            lineTo(20 * u, 12 * u)
            lineTo(20 * u, 20 * u)
            lineTo(4 * u, 20 * u)
            lineTo(4 * u, 8 * u)
            lineTo(12 * u, 8 * u)
        }
        drawPath(ruta, color, style = Stroke(width = 2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun Pestanas(vm: EspiroViewModel) {
    @Composable
    fun Pestana(vista: Vista, texto: String, relleno: ImageVector, contorno: ImageVector) {
        val elegida = vm.vista == vista
        ShortNavigationBarItem(
            selected = elegida,
            onClick = { vm.cambiarVista(vista) },
            icon = { Icon(if (elegida) relleno else contorno, contentDescription = null) },
            label = { Text(texto) },
        )
    }

    ShortNavigationBar {
        Pestana(Vista.EDITOR, "Editor", Icons.Filled.Edit, Icons.Outlined.Edit)
        Pestana(Vista.DIBUJO, "Dibujo", Icons.Filled.Palette, Icons.Outlined.Palette)
        Pestana(Vista.COMPARAR, "Comparar", Icons.Filled.Compare, Icons.Outlined.Compare)
        Pestana(Vista.GALERIA, "Galería", Icons.Filled.GridView, Icons.Outlined.GridView)
        Pestana(Vista.FAVORITOS, "Favoritos", Icons.Filled.Star, Icons.Outlined.StarBorder)
    }
}

@Composable
private fun DialogoAuth(vm: EspiroViewModel) {
    var email by rememberSaveable { mutableStateOf("") }
    // La contraseña no se guarda en el estado de la actividad.
    var contrasena by remember { mutableStateOf("") }
    val mensaje = vm.authMensaje

    AlertDialog(
        onDismissRequest = vm::cerrarAuth,
        title = { Text("Iniciar sesión") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mensaje != null) {
                    Text(
                        mensaje.texto,
                        color = if (mensaje.tipo == TipoMensaje.ERROR) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = contrasena,
                    onValueChange = { contrasena = it },
                    label = { Text("Contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { vm.iniciarSesion(email, contrasena) }, enabled = !vm.authOcupado) {
                Text("Entrar")
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.registrarCuenta(email, contrasena) }, enabled = !vm.authOcupado) {
                Text("Crear cuenta")
            }
        },
    )
}
