package ar.tvlimpia.core.limpieza

import ar.tvlimpia.core.model.BlobRef
import ar.tvlimpia.core.model.FileRoute
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PlanId
import ar.tvlimpia.core.model.RunToken
import ar.tvlimpia.core.model.Sha256
import ar.tvlimpia.core.ops.ConfigTransport
import ar.tvlimpia.core.ops.ConfigTransportKind
import ar.tvlimpia.core.session.TvSession
import ar.tvlimpia.core.store.Clock
import ar.tvlimpia.core.store.IdGen
import java.security.SecureRandom

object RelojDelSistema : Clock {
    override fun nowMs(): Long = System.currentTimeMillis()
    override fun monotonicMs(): Long = System.nanoTime() / 1_000_000
}

// Ids del planner: un ULID por plan y un token hex de 16 por corrida.
class IdsSeguros(private val clock: Clock, private val random: SecureRandom = SecureRandom()) : IdGen {
    override fun planId(): PlanId {
        val alfabeto = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        val sb = StringBuilder(26)
        var t = clock.nowMs()
        val tiempo = CharArray(10)
        for (i in 9 downTo 0) { tiempo[i] = alfabeto[(t and 31).toInt()]; t = t ushr 5 }
        sb.append(tiempo)
        repeat(16) { sb.append(alfabeto[random.nextInt(32)]) }
        return PlanId(sb.toString())
    }

    override fun runToken(): RunToken {
        val b = ByteArray(8).also(random::nextBytes)
        return RunToken(b.joinToString("") { "%02x".format(it) })
    }
}

// TV Limpia no instala launcher ni temas: el planner nunca pide estos pasos en los planes que usamos.
object SinTemas : ConfigTransport {
    override val kind: ConfigTransportKind = ConfigTransportKind.FILE_OVERLAY
    override suspend fun readDigest(session: TvSession): Sha256? = null
    override fun writePlanSteps(config: BlobRef, wallpaper: BlobRef?, route: FileRoute): List<Op> = error("TV Limpia no aplica temas")
    override fun resetPlanSteps(route: FileRoute): List<Op> = emptyList()
}
