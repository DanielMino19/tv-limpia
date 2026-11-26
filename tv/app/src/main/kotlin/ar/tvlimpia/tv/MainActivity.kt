package ar.tvlimpia.tv

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import ar.tvlimpia.tv.ui.Pantallas
import ar.tvlimpia.tv.ui.TemaTv

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = (application as TvLimpiaApp).controlador
        setContent {
            val pantalla by c.pantalla.collectAsState()
            BackHandler(enabled = pantalla !is Pantalla.Inicio && pantalla !is Pantalla.Trabajando) { c.volverAlInicio() }
            TemaTv {
                Pantallas(
                    pantalla = pantalla,
                    controlador = c,
                    abrirAjustes = { abrir(Settings.ACTION_DEVICE_INFO_SETTINGS) },
                    abrirDesarrollador = { abrir(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) },
                )
            }
        }
    }

    private fun abrir(accion: String) {
        runCatching { startActivity(Intent(accion)) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }
}
