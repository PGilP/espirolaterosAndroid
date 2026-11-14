package com.espirolateros.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.espirolateros.app.ui.AppEspirolateros
import com.espirolateros.app.ui.EspiroViewModel
import com.espirolateros.app.ui.ModoTema
import com.espirolateros.app.ui.TemaEspirolateros

class MainActivity : ComponentActivity() {

    private val vm: EspiroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val oscuro = when (vm.modoTema) {
                ModoTema.SISTEMA -> isSystemInDarkTheme()
                ModoTema.CLARO -> false
                ModoTema.OSCURO -> true
            }
            // El tema puede no ser el del sistema, así que los iconos de las
            // barras del sistema lo siguen; el VM ajusta el color del trazo.
            LaunchedEffect(oscuro) {
                vm.aplicarModoOscuro(oscuro)
                val estilo = if (oscuro) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
            }
            TemaEspirolateros(oscuro) {
                AppEspirolateros(vm)
            }
        }
    }
}
