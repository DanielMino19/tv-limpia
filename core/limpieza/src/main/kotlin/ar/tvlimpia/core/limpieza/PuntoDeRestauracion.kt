package ar.tvlimpia.core.limpieza

import ar.tvlimpia.core.model.ChangeRecord
import ar.tvlimpia.core.model.EnabledState
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.PlanId
import ar.tvlimpia.core.model.Prior
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Lo que la app apagó y cómo estaba antes, para poder volver todo atrás. Se guarda en la app y
// una copia en la TV (/sdcard/tvlimpia), así sobrevive aunque se borren los datos de la app.
@Serializable
data class PuntoDeRestauracion(
    val version: Int = 1,
    val tv: String,
    val marca: String,
    val modelo: String,
    val cambios: List<Cambio>,
) {
    @Serializable
    data class Cambio(val plan: String, val paso: Int, val paquete: String, val antes: String, val cuandoMs: Long)

    fun registros(): List<ChangeRecord> = cambios.map {
        ChangeRecord(PlanId(it.plan), it.paso, Op.Disable(PackageName(it.paquete)), Prior(packageState = EnabledState.valueOf(it.antes)), it.cuandoMs)
    }

    fun paquetes(): List<String> = cambios.map { it.paquete }.distinct()

    fun mas(registros: List<ChangeRecord>): PuntoDeRestauracion {
        val nuevos = registros.mapNotNull { r ->
            val pkg = (r.op as? Op.Disable)?.pkg ?: return@mapNotNull null
            val antes = r.prior?.packageState ?: return@mapNotNull null
            Cambio(r.planId.value, r.step, pkg.value, antes.name, r.atMs)
        }
        // Si una app ya figuraba, vale el primer estado guardado: es el de fábrica.
        val conocidos = cambios.map { it.paquete }.toSet()
        return copy(cambios = cambios + nuevos.filter { it.paquete !in conocidos })
    }

    // Suma lo que figura en otra copia (por ejemplo la de la TV, que también se actualiza desde una PC
    // con tools/). Si una app está en las dos, vale la de esta copia.
    fun unir(otro: PuntoDeRestauracion?): PuntoDeRestauracion {
        if (otro == null) return this
        val conocidos = cambios.map { it.paquete }.toSet()
        return copy(cambios = cambios + otro.cambios.filter { it.paquete !in conocidos })
    }

    fun sin(paquetes: Set<String>): PuntoDeRestauracion = copy(cambios = cambios.filter { it.paquete !in paquetes })

    fun aJson(): String = JSON.encodeToString(serializer(), this)

    // Lista simple, una app por línea, para restaurar a mano desde una PC (tools/restaurar.sh).
    fun aTexto(): String = buildString {
        appendLine("# TV Limpia: apps apagadas en $marca $modelo. Para volver a encenderlas:")
        appendLine("#   adb shell pm enable <paquete>")
        for (p in paquetes()) appendLine(p)
    }

    companion object {
        private val JSON = Json { prettyPrint = true; ignoreUnknownKeys = true }
        fun deJson(texto: String): PuntoDeRestauracion = JSON.decodeFromString(serializer(), texto)
        fun vacio(tv: String, marca: String, modelo: String) = PuntoDeRestauracion(tv = tv, marca = marca, modelo = modelo, cambios = emptyList())
    }
}
