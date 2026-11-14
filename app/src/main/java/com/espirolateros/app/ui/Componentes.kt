package com.espirolateros.app.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// === COMPONENTES ===
// Piezas de interfaz compartidas por las pantallas: botones con respuesta
// de muelle (estilo Material 3 Expressive, hechos con componentes estables),
// el botón de cuenta y la transición de elemento compartido de las figuras.

/** Encoge un poco el elemento al pulsarlo y lo suelta con un rebote. */
@Composable
fun Modifier.conMuelle(interaccion: InteractionSource): Modifier {
    val pulsado by interaccion.collectIsPressedAsState()
    val escala by animateFloatAsState(
        targetValue = if (pulsado) 0.9f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "muelle",
    )
    return graphicsLayer {
        scaleX = escala
        scaleY = escala
    }
}

/**
 * Botón de icono redondo con muelle; al pulsarlo, el círculo se vuelve un
 * cuadrado redondeado. [contenedor] transparente para ir dentro de una barra,
 * o un color tonal para flotar solo sobre el lienzo.
 */
@Composable
fun BotonHerramienta(
    icono: ImageVector,
    descripcion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    contenedor: Color = Color.Transparent,
    contenido: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    elevacion: Dp = 0.dp,
    tamano: Dp = 48.dp,
) {
    val interaccion = remember { MutableInteractionSource() }
    val pulsado by interaccion.collectIsPressedAsState()
    val radio by animateIntAsState(
        targetValue = if (pulsado) 30 else 50,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "forma",
    )
    Surface(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier.size(tamano).conMuelle(interaccion),
        shape = RoundedCornerShape(percent = radio),
        color = contenedor,
        contentColor = contenido.copy(alpha = if (habilitado) 1f else 0.38f),
        shadowElevation = elevacion,
        interactionSource = interaccion,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icono, contentDescription = descripcion)
        }
    }
}

/**
 * Avatar de la cuenta: la inicial del email con sesión iniciada (al tocar,
 * menú con el email y «Cerrar sesión») o un icono de persona sin ella (al
 * tocar, el diálogo de inicio de sesión).
 */
@Composable
fun BotonCuenta(vm: EspiroViewModel, modifier: Modifier = Modifier, flotante: Boolean = false) {
    val email = vm.emailSesion
    var menuAbierto by remember { mutableStateOf(false) }
    val esquema = MaterialTheme.colorScheme
    val interaccion = remember { MutableInteractionSource() }

    Box(modifier) {
        Surface(
            onClick = { if (email == null) vm.abrirAuth() else menuAbierto = true },
            modifier = Modifier
                .size(44.dp)
                .conMuelle(interaccion)
                .semantics { contentDescription = if (email == null) "Iniciar sesión" else "Cuenta: $email" },
            shape = CircleShape,
            color = when {
                email != null -> esquema.primaryContainer
                flotante -> esquema.surfaceContainerHigh
                else -> Color.Transparent
            },
            contentColor = if (email != null) esquema.onPrimaryContainer else esquema.onSurfaceVariant,
            shadowElevation = if (flotante) 3.dp else 0.dp,
            interactionSource = interaccion,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (email != null) {
                    Text(email.first().uppercase(), style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(Icons.Outlined.Person, contentDescription = null)
                }
            }
        }
        DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
            DropdownMenuItem(
                text = { Text(email ?: "", style = MaterialTheme.typography.bodyMedium) },
                onClick = {},
                enabled = false,
            )
            DropdownMenuItem(
                text = { Text("Cerrar sesión") },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null) },
                onClick = {
                    menuAbierto = false
                    vm.cerrarSesion()
                },
            )
        }
    }
}

/** Opción propia de una pantalla en el menú de tres puntos (p. ej. «Vaciar galería»). */
class OpcionMenu(val texto: String, val icono: ImageVector, val alPulsar: () -> Unit)

/**
 * Menú de tres puntos junto al botón de cuenta: las [opciones] de la
 * pantalla y, debajo, la elección de tema (Sistema / Claro / Oscuro).
 */
@Composable
fun MenuMas(
    vm: EspiroViewModel,
    modifier: Modifier = Modifier,
    flotante: Boolean = false,
    opciones: List<OpcionMenu> = emptyList(),
) {
    var abierto by remember { mutableStateOf(false) }
    Box(modifier) {
        if (flotante) {
            BotonHerramienta(
                Icons.Outlined.MoreVert, "Más opciones",
                onClick = { abierto = true },
                contenedor = MaterialTheme.colorScheme.surfaceContainerHigh, elevacion = 3.dp, tamano = 44.dp,
            )
        } else {
            IconButton(onClick = { abierto = true }) { Icon(Icons.Outlined.MoreVert, "Más opciones") }
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (opcion in opciones) {
                DropdownMenuItem(
                    text = { Text(opcion.texto) },
                    leadingIcon = { Icon(opcion.icono, contentDescription = null) },
                    onClick = {
                        abierto = false
                        opcion.alPulsar()
                    },
                )
            }
            if (opciones.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(
                "Tema",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            for (modo in ModoTema.entries) {
                val elegido = vm.modoTema == modo
                DropdownMenuItem(
                    text = { Text(modo.etiqueta) },
                    leadingIcon = {
                        Icon(
                            when (modo) {
                                ModoTema.SISTEMA -> Icons.Outlined.BrightnessAuto
                                ModoTema.CLARO -> Icons.Outlined.LightMode
                                ModoTema.OSCURO -> Icons.Outlined.DarkMode
                            },
                            contentDescription = null,
                        )
                    },
                    trailingIcon = { if (elegido) Icon(Icons.Outlined.Check, contentDescription = "Elegido") },
                    onClick = {
                        abierto = false
                        vm.fijarModoTema(modo)
                    },
                )
            }
        }
    }
}

// --- Transición de elemento compartido (tarjeta <-> lienzo) ---

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalAmbitoCompartido = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalAmbitoVisibilidad = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Une este elemento con el de otra pantalla que tenga la misma [clave]: al
 * cambiar de pantalla, uno se transforma en el otro. Sin clave o fuera de
 * una transición (previews), no hace nada.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.figuraCompartida(clave: String?): Modifier {
    val compartido = LocalAmbitoCompartido.current
    val visibilidad = LocalAmbitoVisibilidad.current
    if (clave == null || compartido == null || visibilidad == null) return this
    return with(compartido) {
        this@figuraCompartida.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "figura-$clave"),
            animatedVisibilityScope = visibilidad,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit),
        )
    }
}
