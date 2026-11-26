package ar.tvlimpia.tv

import android.app.Application

class TvLimpiaApp : Application() {
    val controlador: Controlador by lazy { Controlador(this) }
}
