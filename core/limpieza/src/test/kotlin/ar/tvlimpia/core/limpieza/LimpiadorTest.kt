package ar.tvlimpia.core.limpieza

import ar.tvlimpia.adb.session.AdbSessionManager
import ar.tvlimpia.adb.wire.SoftwareRsaAdbSigner
import ar.tvlimpia.core.model.Endpoint
import ar.tvlimpia.core.planner.PlanResult
import ar.tvlimpia.core.session.OpenResult
import ar.tvlimpia.core.session.TvSession
import ar.tvlimpia.testing.fakeadbd.FakeAdbd
import ar.tvlimpia.testing.fakeadbd.FakeAdbdSocketFactory
import ar.tvlimpia.testing.fakeadbd.Personas
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// De punta a punta contra el adbd falso con la Mi TV de la captura: analizar, limpiar, guardar el
// punto de restauración en la TV, leerlo y volver todo atrás.
class LimpiadorTest {
    private val signer = SoftwareRsaAdbSigner(SoftwareRsaAdbSigner.generateKeyPair())

    private fun conTv(bloque: suspend (FakeAdbd, TvSession) -> Unit) = runTest {
        val tv = Personas.miTv().also { it.files["/proc/meminfo"] = "MemTotal:        1535000 kB\n".encodeToByteArray() }
        val adbd = FakeAdbd(tv, scope = backgroundScope).also { it.trust(signer) }
        val manager = AdbSessionManager(FakeAdbdSocketFactory(mapOf("127.0.0.1" to adbd)), signer, null, RelojDelSistema, backgroundScope, EmptyCoroutineContext)
        val session = assertIs<OpenResult.Ok>(manager.open(Endpoint.PlainTcp("127.0.0.1"), null) {}).session
        bloque(adbd, session)
    }

    @Test
    fun analizaLimpiaYRestaura() = conTv { adbd, session ->
        val limpiador = Limpiador()
        val analisis = limpiador.analizar(session)
        assertEquals(Origen.LISTA_PROBADA, analisis.origen)
        val elegidas = analisis.candidatos.filter { it.preseleccionado }.map { it.pkg }.toSet()
        assertTrue(elegidas.isNotEmpty(), "la Mi TV tiene apps para apagar")
        // Nada protegido entra en la lista de candidatos.
        assertTrue(analisis.protegidas.none { p -> analisis.candidatos.any { it.pkg == p.pkg } })

        val planificado = limpiador.planificar(analisis, elegidas)
        val plan = assertNotNull(planificado.plan)
        val ejecucion = limpiador.ejecutar(session, plan)
        assertEquals(emptyList(), ejecucion.fallos)
        for (pkg in elegidas - planificado.rechazadas.map { ar.tvlimpia.core.model.PackageName(it) }.toSet()) {
            assertEquals("disabled-user", adbd.tv.packages.getValue(pkg.value).state, pkg.value)
        }

        val punto = PuntoDeRestauracion.vacio(session.tvId.value, analisis.marca, analisis.modelo).mas(ejecucion.registros)
        assertEquals(ejecucion.registros.size, punto.cambios.size)
        val tmp = Files.createTempDirectory("tvlimpia").toFile()
        limpiador.guardarEnTv(session, punto, tmp)
        val leido = assertNotNull(limpiador.leerDeTv(session))
        assertEquals(punto, leido)

        val restaurar = assertIs<PlanResult.Ok>(limpiador.planRestaurarTodo(session, leido))
        val vuelta = limpiador.ejecutar(session, restaurar.plan)
        assertEquals(emptyList(), vuelta.fallos)
        for (c in punto.cambios) {
            val estado = adbd.tv.packages.getValue(c.paquete).state
            assertTrue(estado == "enabled" || estado == "default", "${c.paquete} quedó $estado")
        }
    }

    @Test
    fun elPuntoDeRestauracionGuardaElPrimerEstado() {
        val p = PuntoDeRestauracion(tv = "0123456789abcdef", marca = "X", modelo = "Y",
            cambios = listOf(PuntoDeRestauracion.Cambio("P1", 0, "com.a.b", "ENABLED", 1)))
        val r = PuntoDeRestauracion.deJson(p.aJson())
        assertEquals(p, r)
        assertEquals(listOf("com.a.b"), r.paquetes())
        assertTrue(r.aTexto().lines().contains("com.a.b"))
    }
}
