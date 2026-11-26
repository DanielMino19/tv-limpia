package ar.tvlimpia.core.limpieza

import ar.tvlimpia.core.model.BlobRef
import ar.tvlimpia.core.model.ChangeRecord
import ar.tvlimpia.core.model.Component
import ar.tvlimpia.core.model.EnabledState
import ar.tvlimpia.core.model.GroupDefault
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageEntry
import ar.tvlimpia.core.model.PackageGroup
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.Profile
import ar.tvlimpia.core.model.RemoteDir
import ar.tvlimpia.core.model.RemotePath
import ar.tvlimpia.core.model.Sha256
import ar.tvlimpia.core.model.SnapshotReason
import ar.tvlimpia.core.ops.ShellRenderer
import ar.tvlimpia.core.ops.VerifyResult
import ar.tvlimpia.core.planner.DefaultPlanner
import ar.tvlimpia.core.planner.Plan
import ar.tvlimpia.core.planner.PlanRequest
import ar.tvlimpia.core.planner.PlanResult
import ar.tvlimpia.core.planner.SwitchOffRule
import ar.tvlimpia.core.probe.AdbProber
import ar.tvlimpia.core.probe.ProbeStage
import ar.tvlimpia.core.session.ExecSpec
import ar.tvlimpia.core.session.RetryClass
import ar.tvlimpia.core.session.TvSession
import ar.tvlimpia.core.spec.BundledFactsTable
import ar.tvlimpia.core.spec.BundledProfileSource
import ar.tvlimpia.core.spec.ProfileResolution
import ar.tvlimpia.core.spec.resolveFor
import ar.tvlimpia.core.store.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.File
import java.security.MessageDigest

// El corazón de la app: lee la TV, arma la lista de apps a apagar (con las listas probadas por la
// comunidad, la de la marca o una genérica), la pasa por el planner (que protege todo lo que Android
// y la TV necesitan) y la ejecuta. Nada se desinstala: cada app se apaga para el usuario 0 y se
// guarda cómo estaba, para poder volver atrás.
class Limpiador(
    private val clock: Clock = RelojDelSistema,
    // Las listas propias (listas-propias/) se usan sin preguntar: están probadas en TVs reales.
    private val perfiles: BundledProfileSource = BundledProfileSource(consent = { true }),
    private val datos: BundledFactsTable = BundledFactsTable(),
) {
    private val renderer = ShellRenderer()
    private val prober = AdbProber(clock)
    private val planner = DefaultPlanner(clock, IdsSeguros(clock), renderer, SinTemas, VERSION, profiles = perfiles)

    suspend fun analizar(session: TvSession, onEtapa: (ProbeStage) -> Unit = {}): Analisis {
        val snapshot = prober.snapshot(session, SnapshotReason.BASELINE, onEtapa)
        val resolucion = perfiles.resolveFor(snapshot)
        data class Fuente(val origen: Origen, val nombre: String?, val grupos: List<PackageGroup>, val stock: List<Component>, val perfil: Profile?)
        val fuente = when (resolucion) {
            is ProfileResolution.Exact -> Fuente(Origen.LISTA_PROBADA, resolucion.profile.id, resolucion.profile.groups, resolucion.profile.stockLaunchers, resolucion.profile)
            is ProfileResolution.BrandSureSet -> Fuente(Origen.LISTA_DE_LA_MARCA, resolucion.brand, resolucion.sureSet + genericos(), resolucion.stockLaunchers, null)
            is ProfileResolution.None -> Fuente(Origen.LISTA_GENERICA, null, genericos(), resolucion.stockLaunchers, null)
        }
        val candidatos = LinkedHashMap<PackageName, Candidato>()
        val protegidas = LinkedHashMap<PackageName, Protegida>()
        for (grupo in fuente.grupos) {
            if (grupo.default == GroupDefault.KEEP) continue
            for (entrada in grupo.packages) {
                val pkg = entrada.name
                if (pkg in candidatos || pkg in protegidas || pkg.value == PAQUETE_PROPIO) continue
                val estado = snapshot.packages[pkg] ?: continue                       // no está en esta TV
                if (estado.enabled != EnabledState.ENABLED && estado.enabled != EnabledState.DEFAULT) continue   // ya apagada
                val hechos = datos.lookup(pkg)
                val nombre = hechos?.friendlyName ?: estado.label ?: pkg.value
                val motivo = SwitchOffRule.reason(pkg, estado, fuente.perfil, snapshot, fuente.stock)
                if (motivo != null) { protegidas[pkg] = Protegida(pkg, nombre, motivo); continue }
                val categoria = Categoria.de(hechos?.category)
                val marcada = when {
                    categoria in Categoria.SOLO_SI_SE_ELIGE -> false
                    grupo.id == GRUPO_GENERICO -> categoria in GENERICAS_MARCADAS
                    else -> grupo.default == GroupDefault.DISABLE
                }
                candidatos[pkg] = Candidato(pkg, nombre, hechos?.description ?: entrada.note.orEmpty(), categoria, marcada)
            }
        }
        return Analisis(snapshot, resolucion, fuente.origen, fuente.nombre, candidatos.values.toList(), protegidas.values.toList())
    }

    // El plan para apagar las apps elegidas. Si el planner rechaza alguna (por ejemplo, porque
    // depende de otra que queda encendida), se sigue con las demás y se informa cuáles quedaron.
    fun planificar(analisis: Analisis, elegidas: Set<PackageName>): Planificado {
        require(elegidas.isNotEmpty()) { "no hay apps elegidas" }
        fun intentar(pkgs: Set<PackageName>) = planner.plan(PlanRequest.SwitchOff(pkgs), analisis.snapshot, datos, emptyList())
        when (val r = intentar(elegidas)) {
            is PlanResult.Ok -> return Planificado(r.plan, emptyList())
            is PlanResult.Refused -> {
                val aceptadas = elegidas.filter { intentar(setOf(it)) is PlanResult.Ok }.toSet()
                val rechazadas = (elegidas - aceptadas).map { it.value }
                if (aceptadas.isEmpty()) return Planificado(null, rechazadas, r.reasons)
                return when (val r2 = intentar(aceptadas)) {
                    is PlanResult.Ok -> Planificado(r2.plan, rechazadas)
                    is PlanResult.Refused -> Planificado(null, rechazadas + aceptadas.map { it.value }, r2.reasons)
                }
            }
        }
    }

    // Ejecuta un plan paso a paso. Devuelve lo que cambió (para el punto de restauración) y lo que falló.
    suspend fun ejecutar(session: TvSession, plan: Plan, onPaso: (hecho: Int, total: Int, texto: String) -> Unit = { _, _, _ -> }): Ejecucion {
        val registros = mutableListOf<ChangeRecord>()
        val fallos = mutableListOf<String>()
        val total = plan.steps.size
        for ((i, paso) in plan.steps.withIndex()) {
            onPaso(i, total, paso.narration)
            val op = paso.op
            if (op is Op.Settle) { delay(op.seconds * 1000L); continue }
            val r = paso.rendered
            if (r.transfer != null) { fallos += "paso ${paso.index}: transferencia no soportada"; continue }
            var corrio = true
            try {
                for (linea in r.lines) {
                    val res = session.exec(linea, ExecSpec(timeoutMs = r.timeoutMs, stdoutCap = r.stdoutCap, retry = RetryClass.IDEMPOTENT_WRITE))
                    if (res.exit != 0) { corrio = false; fallos += "${objetivo(op)}: ${res.stderr.ifBlank { res.stdout }.trim().take(160)}"; break }
                }
                if (corrio && op is Op.Disable) registros += ChangeRecord(plan.id, paso.index, op, paso.prior, clock.nowMs())
                val verificar = r.verify
                if (corrio && verificar != null) {
                    val vr = renderer.render(verificar)
                    val salida = StringBuilder()
                    for (l in vr.lines) salida.append(session.exec(l, ExecSpec(timeoutMs = vr.timeoutMs, stdoutCap = vr.stdoutCap, retry = RetryClass.IDEMPOTENT_READ)).stdout)
                    val chequeo = renderer.check(op, salida.toString(), paso.prior)
                    if (chequeo is VerifyResult.Mismatch) fallos += "${objetivo(op)}: quedó ${chequeo.actual}, se esperaba ${chequeo.expected}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fallos += "${objetivo(op)}: ${e.message?.take(160) ?: e.javaClass.simpleName}"
            }
        }
        onPaso(total, total, "Listo")
        return Ejecucion(registros, fallos)
    }

    // Plan para volver a encender todo lo que figura en el punto de restauración.
    suspend fun planRestaurarTodo(session: TvSession, punto: PuntoDeRestauracion): PlanResult {
        val snapshot = prober.snapshot(session, SnapshotReason.MANUAL) {}
        val registros = punto.registros()
        return planner.plan(PlanRequest.UndoEverything(registros, removeLauncher = false), snapshot, datos, registros)
    }

    // Plan para volver a encender una sola app.
    suspend fun planRestaurarUna(session: TvSession, punto: PuntoDeRestauracion, pkg: PackageName): PlanResult {
        val snapshot = prober.snapshot(session, SnapshotReason.MANUAL) {}
        return planner.plan(PlanRequest.PutBack(pkg), snapshot, datos, punto.registros())
    }

    // Copia del punto de restauración en la TV (/sdcard/tvlimpia/), además de la que guarda la app.
    suspend fun guardarEnTv(session: TvSession, punto: PuntoDeRestauracion, carpetaTemporal: File) {
        for (linea in renderer.render(Op.Mkdir(RemoteDir.RESTORE)).lines) session.exec(linea)
        for ((nombre, texto) in listOf(ARCHIVO_JSON to punto.aJson(), ARCHIVO_TXT to punto.aTexto())) {
            val bytes = texto.encodeToByteArray()
            val local = File(carpetaTemporal, nombre).apply { writeBytes(bytes) }
            session.push(BlobRef(Sha256(sha256(bytes)), bytes.size.toLong(), local.absolutePath), RemotePath(RemoteDir.RESTORE, listOf(nombre)))
            local.delete()
        }
    }

    suspend fun leerDeTv(session: TvSession): PuntoDeRestauracion? = try {
        PuntoDeRestauracion.deJson(session.pull(RemotePath(RemoteDir.RESTORE, listOf(ARCHIVO_JSON)), 1_000_000).decodeToString())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    // La lista genérica para una TV sin lista propia: las apps que apagan al menos MIN_LISTAS de
    // las listas probadas. Arrancan marcadas solo la publicidad, el rastreo y las demos.
    private suspend fun genericos(): List<PackageGroup> {
        val cuenta = HashMap<PackageName, Int>()
        for (perfil in perfiles.all()) {
            perfil.groups.filter { it.default == GroupDefault.DISABLE }.flatMap { g -> g.packages.map { it.name } }.toSet()
                .forEach { cuenta[it] = (cuenta[it] ?: 0) + 1 }
        }
        val comunes = cuenta.filter { it.value >= MIN_LISTAS }.keys.sortedBy { it.value }.map { PackageEntry(it, null) }
        return listOf(PackageGroup(GRUPO_GENERICO, "Comunes en muchas TVs", GroupDefault.ASK, comunes))
    }

    // Nombre legible de una app conocida (facts.tsv), o el paquete.
    fun nombre(pkg: PackageName): String = datos.lookup(pkg)?.friendlyName ?: pkg.value

    private fun objetivo(op: Op): String = when (op) {
        is Op.Disable -> op.pkg.value
        is Op.Enable -> op.pkg.value
        is Op.DefaultState -> op.pkg.value
        else -> op.javaClass.simpleName
    }

    companion object {
        const val VERSION = "1.0.0"
        const val PAQUETE_PROPIO = "ar.tvlimpia"
        const val ARCHIVO_JSON = "punto-de-restauracion.json"
        const val ARCHIVO_TXT = "apps-apagadas.txt"
        const val GRUPO_GENERICO = "generica"
        const val MIN_LISTAS = 5
        private val GENERICAS_MARCADAS = setOf(Categoria.PUBLICIDAD, Categoria.RASTREO, Categoria.DEMO)

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

data class Planificado(val plan: Plan?, val rechazadas: List<String>, val motivos: List<String> = emptyList())
data class Ejecucion(val registros: List<ChangeRecord>, val fallos: List<String>)
