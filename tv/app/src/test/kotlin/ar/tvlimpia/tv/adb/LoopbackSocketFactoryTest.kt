package ar.tvlimpia.tv.adb

import ar.tvlimpia.core.model.AdbException
import ar.tvlimpia.core.model.Endpoint
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoopbackSocketFactoryTest {
    @Test
    fun soloAceptaLaPropiaTv() {
        assertTrue(LoopbackSocketFactory.esLocal("127.0.0.1"))
        for (h in listOf("192.168.0.10", "10.0.0.1", "8.8.8.8", "localhost", "::1", "github.com", "127.0.0.2")) {
            assertFalse(LoopbackSocketFactory.esLocal(h), h)
        }
    }

    @Test
    fun rechazaOtraDireccionSinAbrirSocket() = runBlocking {
        assertFailsWith<AdbException> { LoopbackSocketFactory().connect(Endpoint.PlainTcp("192.168.0.10"), 1000) }
        Unit
    }
}
