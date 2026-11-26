package ar.tvlimpia.core.limpieza

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PuntoDeRestauracionTest {
    private fun cambio(pkg: String, antes: String = "DEFAULT", plan: String = "p") = PuntoDeRestauracion.Cambio(plan, 0, pkg, antes, 1L)
    private fun punto(vararg c: PuntoDeRestauracion.Cambio) = PuntoDeRestauracion(tv = "t", marca = "ENOVA", modelo = "4K SMART TV", cambios = c.toList())

    @Test fun unirSumaLoQueSoloEstaEnLaOtraCopia() {
        val app = punto(cambio("a"), cambio("b"))
        val tv = punto(cambio("b", antes = "ENABLED", plan = "pc"), cambio("c", plan = "pc"))
        val unido = app.unir(tv)
        assertEquals(listOf("a", "b", "c"), unido.paquetes())
        // Si está en las dos, vale la de esta copia.
        assertEquals("DEFAULT", unido.cambios.first { it.paquete == "b" }.antes)
    }

    @Test fun unirConNadaDejaTodoIgual() {
        val app = punto(cambio("a"))
        assertSame(app, app.unir(null))
    }

    @Test fun elJsonDeLaTvSeLeeIgualAunqueLoHayaEscritoUnaPc() {
        val tv = punto(cambio("tv.anoki.acr.controller", plan = "pc-adb-2026-11-26"))
        assertEquals(tv, PuntoDeRestauracion.deJson(tv.aJson()))
    }
}
