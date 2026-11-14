package com.espirolateros.app

import android.animation.ObjectAnimator
import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.animation.doOnEnd
import androidx.core.content.getSystemService
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.espirolateros.app.ui.AppEspirolateros
import com.espirolateros.app.ui.EspiroViewModel
import com.espirolateros.app.ui.ModoTema
import com.espirolateros.app.ui.TemaEspirolateros

class MainActivity : ComponentActivity() {

    private val vm: EspiroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Antes de super.onCreate: muestra la pantalla de carga
        // (Theme.Espirolateros.Arranque) y después aplica el tema normal.
        installSplashScreen().setOnExitAnimationListener { pantalla ->
            // La app ya está lista, pero se espera a que la espiral termine de
            // dibujarse (en Android 8-11 no hay animación: la duración es 0).
            // iconAnimationStartMillis va en hora de reloj (epoch, viene de un
            // Instant), NO en uptimeMillis. Y la espera se limita a la duración
            // de la animación: un valor raro nunca debe dejar la app tapada.
            val duracion = pantalla.iconAnimationDurationMillis
            val finAnimacion = pantalla.iconAnimationStartMillis + duracion
            val espera = (finAnimacion - System.currentTimeMillis()).coerceIn(0L, duracion.coerceAtLeast(0L))
            // Después, un fundido corto en vez del corte seco del sistema.
            ObjectAnimator.ofFloat(pantalla.view, View.ALPHA, 1f, 0f).apply {
                startDelay = espera
                duration = 200L
                doOnEnd { pantalla.remove() }
                start()
            }
        }
        super.onCreate(savedInstanceState)
        setContent {
            val oscuro = when (vm.modoTema) {
                ModoTema.SISTEMA -> isSystemInDarkTheme()
                ModoTema.CLARO -> false
                ModoTema.OSCURO -> true
            }
            // El tema puede no ser el del sistema, así que los iconos de las
            // barras del sistema lo siguen; el VM ajusta el color del trazo.
            // También al cambiar uiMode: el cambio de configuración que provoca
            // recordarTemaParaArranque() llega después y deja el estilo antiguo.
            val modoUi = LocalConfiguration.current.uiMode
            LaunchedEffect(oscuro, modoUi) {
                vm.aplicarModoOscuro(oscuro)
                val estilo = if (oscuro) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
            }
            LaunchedEffect(vm.modoTema) { recordarTemaParaArranque(vm.modoTema) }
            TemaEspirolateros(oscuro) {
                AppEspirolateros(vm)
            }
        }
    }

    /**
     * La pantalla de carga la pinta el sistema antes de que arranque la app,
     * así que no puede leer nuestras preferencias: hay que decirle al sistema
     * qué tema eligió el usuario (Android 12+; antes sigue al del sistema).
     * El cambio de configuración no recrea la actividad (configChanges="uiMode"
     * en el manifiesto): Compose ya se adapta solo.
     */
    private fun recordarTemaParaArranque(modo: ModoTema) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService<UiModeManager>() ?: return
        uiModeManager.setApplicationNightMode(
            when (modo) {
                ModoTema.SISTEMA -> UiModeManager.MODE_NIGHT_AUTO
                ModoTema.CLARO -> UiModeManager.MODE_NIGHT_NO
                ModoTema.OSCURO -> UiModeManager.MODE_NIGHT_YES
            }
        )
    }
}
