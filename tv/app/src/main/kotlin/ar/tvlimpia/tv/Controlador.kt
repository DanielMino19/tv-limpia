package ar.tvlimpia.tv

import android.content.Context
import ar.tvlimpia.adb.session.AdbSessionManager
import ar.tvlimpia.core.limpieza.Analisis
import ar.tvlimpia.core.limpieza.Limpiador
import ar.tvlimpia.core.limpieza.PuntoDeRestauracion
import ar.tvlimpia.core.limpieza.RelojDelSistema
import ar.tvlimpia.core.model.AdbError
import ar.tvlimpia.core.model.Endpoint
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.planner.Plan
import ar.tvlimpia.core.planner.PlanResult
import ar.tvlimpia.core.probe.ProbeStage
import ar.tvlimpia.core.session.OpenResult
import ar.tvlimpia.core.session.TvSession
import ar.tvlimpia.tv.adb.KeystoreAdbSigner
import ar.tvlimpia.tv.adb.LoopbackSocketFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Pantalla {
    data object Inicio : Pantalla
    data class Conectando(val huella: String?) : Pantalla
    data class SinConexion(val titulo: String, val detalle: String) : Pantalla
    data class Analizando(val etapa: String) : Pantalla
    data class Eleccion(val analisis: Analisis, val elegidas: Set<PackageName>, val hayPunto: Boolean) : Pantalla
    data class Trabajando(val titulo: String, val hecho: Int, val total: Int, val texto: String) : Pantalla
    data class Listo(val titulo: String, val cambiadas: Int, val fallos: List<String>, val rechazadas: List<String>) : Pantalla
    data class Restaurar(val punto: PuntoDeRestauracion) : Pantalla
    data class Error(val mensaje: String) : Pantalla
}

// El estado de la app y lo que hace cada botón. Vive mientras vive el proceso.
class Controlador(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val limpiador = Limpiador()
    private var manager: AdbSessionManager? = null
    private var session: TvSession? = null
    private var analisis: Analisis? = null
    private var trabajo: Job? = null

    private val _pantalla = MutableStateFlow<Pantalla>(Pantalla.Inicio)
    val pantalla: StateFlow<Pantalla> = _pantalla.asStateFlow()

    private val archivoPunto get() = File(app.filesDir, Limpiador.ARCHIVO_JSON)

    fun hayPuntoGuardado(): Boolean = archivoPunto.isFile

    fun nombre(pkg: String): String = limpiador.nombre(PackageName(pkg))

    private fun lanzar(bloque: suspend CoroutineScope.() -> Unit) {
        if (trabajo?.isActive == true) return
        trabajo = scope.launch {
            try { bloque() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _pantalla.value = Pantalla.Error(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun conectar(): TvSession? {
        session?.let { s -> if (runCatching { s.state.value }.isSuccess) return s }
        _pantalla.value = Pantalla.Conectando(null)
        val m = manager ?: AdbSessionManager(LoopbackSocketFactory(), KeystoreAdbSigner.create(app), null, RelojDelSistema).also { manager = it }
        return when (val r = m.open(Endpoint.PlainTcp(LoopbackSocketFactory.HOST, PUERTO), null) { huella -> _pantalla.value = Pantalla.Conectando(huella) }) {
            is OpenResult.Ok -> r.session.also { session = it }
            is OpenResult.Failed -> { _pantalla.value = sinConexion(r.error); null }
        }
    }

    private fun sinConexion(e: AdbError): Pantalla.SinConexion = when (e) {
        AdbError.Transport.Refused, AdbError.Transport.Unreachable, is AdbError.Transport.Timeout -> Pantalla.SinConexion(
            "La depuración no está activada",
            "Activá las Opciones de desarrollador y la depuración por red (o USB) y volvé a intentar. Los pasos están en la pantalla de inicio. " +
                "Si tu TV solo tiene \"Depuración inalámbrica\" (con código), hay que habilitarla una vez desde una PC: ver LEEME.txt en el pendrive.",
        )
        AdbError.Auth.Denied -> Pantalla.SinConexion("La TV no dio permiso", "Cuando aparezca \"¿Permitir la depuración?\", marcá \"Permitir siempre\" y elegí Aceptar.")
        AdbError.Auth.PendingTooLong -> Pantalla.SinConexion("Se acabó el tiempo", "La TV no respondió al pedido de permiso. Volvé a intentar y aceptá el cartel con el control remoto.")
        AdbError.Transport.NoShellV2 -> Pantalla.SinConexion("TV no compatible", "Esta TV no ofrece el tipo de conexión que la app necesita (shell v2).")
        else -> Pantalla.SinConexion("No me pude conectar", e.toString())
    }

    fun empezar() = lanzar {
        val s = conectar() ?: return@lanzar
        _pantalla.value = Pantalla.Analizando("Leyendo la TV…")
        val a = limpiador.analizar(s) { etapa -> _pantalla.value = Pantalla.Analizando(textoEtapa(etapa)) }
        analisis = a
        _pantalla.value = Pantalla.Eleccion(a, a.candidatos.filter { it.preseleccionado }.map { it.pkg }.toSet(), hayPuntoGuardado())
    }

    fun alternar(pkg: PackageName) {
        val p = _pantalla.value as? Pantalla.Eleccion ?: return
        _pantalla.value = p.copy(elegidas = if (pkg in p.elegidas) p.elegidas - pkg else p.elegidas + pkg)
    }

    fun limpiar() = lanzar {
        val p = _pantalla.value as? Pantalla.Eleccion ?: return@lanzar
        val s = conectar() ?: return@lanzar
        if (p.elegidas.isEmpty()) { _pantalla.value = Pantalla.Listo("No elegiste ninguna app", 0, emptyList(), emptyList()); return@lanzar }
        val planificado = withContext(Dispatchers.Default) { limpiador.planificar(p.analisis, p.elegidas) }
        val plan = planificado.plan ?: run {
            _pantalla.value = Pantalla.Listo("No se pudo armar el plan", 0, planificado.motivos, planificado.rechazadas); return@lanzar
        }
        val ejecucion = correr(s, plan, "Limpiando")
        val anterior = cargarPunto() ?: PuntoDeRestauracion.vacio(s.tvId.value, p.analisis.marca, p.analisis.modelo)
        val punto = anterior.mas(ejecucion.registros)
        guardarPunto(s, punto)
        _pantalla.value = Pantalla.Listo("¡Listo! Tu TV quedó más liviana", ejecucion.registros.size, ejecucion.fallos, planificado.rechazadas)
    }

    fun abrirRestaurar() = lanzar {
        // La copia de la app y la de la TV pueden diferir: la de la TV también se actualiza desde una PC.
        val local = cargarPunto()
        val enTv = conectar()?.let { limpiador.leerDeTv(it) }
        val punto = local?.unir(enTv) ?: enTv
        _pantalla.value = if (punto == null || punto.cambios.isEmpty()) Pantalla.Error("No hay nada para restaurar: la app todavía no apagó ninguna app en esta TV.")
        else Pantalla.Restaurar(punto)
    }

    fun restaurarTodo() = lanzar {
        val p = _pantalla.value as? Pantalla.Restaurar ?: return@lanzar
        val s = conectar() ?: return@lanzar
        val plan = (limpiador.planRestaurarTodo(s, p.punto) as? PlanResult.Ok)?.plan
            ?: run { _pantalla.value = Pantalla.Error("No se pudo armar el plan para restaurar."); return@lanzar }
        val ejecucion = correr(s, plan, "Restaurando")
        val restauradas = encendidas(plan) - ejecucion.fallos.map { it.substringBefore(':') }.toSet()
        guardarPunto(s, p.punto.sin(restauradas + p.punto.paquetes().filter { it !in encendidas(plan) }.toSet()))
        _pantalla.value = Pantalla.Listo("Todo volvió a como estaba", restauradas.size, ejecucion.fallos, emptyList())
    }

    fun restaurarUna(pkg: String) = lanzar {
        val p = _pantalla.value as? Pantalla.Restaurar ?: return@lanzar
        val s = conectar() ?: return@lanzar
        val resultado = limpiador.planRestaurarUna(s, p.punto, PackageName(pkg))
        if (resultado is PlanResult.Refused) { _pantalla.value = Pantalla.Error(resultado.reasons.joinToString("\n")); return@lanzar }
        val ejecucion = correr(s, (resultado as PlanResult.Ok).plan, "Restaurando")
        val nuevo = if (ejecucion.fallos.isEmpty()) p.punto.sin(setOf(pkg)) else p.punto
        guardarPunto(s, nuevo)
        _pantalla.value = if (nuevo.cambios.isEmpty()) Pantalla.Listo("Todo volvió a como estaba", 1, ejecucion.fallos, emptyList()) else Pantalla.Restaurar(nuevo)
    }

    fun volverAlInicio() {
        trabajo?.cancel()
        _pantalla.value = Pantalla.Inicio
    }

    private suspend fun correr(s: TvSession, plan: Plan, titulo: String) =
        limpiador.ejecutar(s, plan) { hecho, total, texto -> _pantalla.value = Pantalla.Trabajando(titulo, hecho, total, traducir(texto)) }

    private fun encendidas(plan: Plan): Set<String> = plan.steps.mapNotNull {
        when (val op = it.op) { is Op.Enable -> op.pkg.value; is Op.DefaultState -> op.pkg.value; else -> null }
    }.toSet()

    private fun cargarPunto(): PuntoDeRestauracion? =
        runCatching { PuntoDeRestauracion.deJson(archivoPunto.readText()) }.getOrNull()

    private suspend fun guardarPunto(s: TvSession, punto: PuntoDeRestauracion) {
        withContext(Dispatchers.IO) { archivoPunto.writeText(punto.aJson()) }
        runCatching { limpiador.guardarEnTv(s, punto, app.cacheDir) }   // la copia en la TV es un extra: si falla, queda la local
    }

    private fun textoEtapa(e: ProbeStage) = when (e) {
        ProbeStage.FACTS -> "Leyendo marca y modelo…"
        ProbeStage.PACKAGES -> "Revisando las apps instaladas…"
        ProbeStage.HOME -> "Revisando la pantalla de inicio…"
        ProbeStage.INPUTS -> "Revisando las entradas HDMI…"
        ProbeStage.SETTINGS -> "Revisando la configuración…"
        ProbeStage.LAUNCHER -> "Revisando el launcher…"
        ProbeStage.DONE -> "Listo"
    }

    // El planner narra en inglés; lo pasamos a castellano para la pantalla.
    private fun traducir(t: String): String = t
        .replace("Switching off", "Apagando")
        .replace("Switching", "Encendiendo")
        .replace("back on", "de nuevo")
        .replace("Putting back", "Restaurando")

    companion object {
        const val PUERTO = 5555
    }
}
