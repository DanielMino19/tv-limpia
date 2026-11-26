package ar.tvlimpia.core.limpieza

import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.Snapshot
import ar.tvlimpia.core.spec.ProfileResolution

// Una app que se puede apagar, tal como la muestra la pantalla del plan.
data class Candidato(
    val pkg: PackageName,
    val nombre: String,
    val descripcion: String,
    val categoria: Categoria,
    val preseleccionado: Boolean,
)

// Una app que la app no toca nunca, con el motivo.
data class Protegida(val pkg: PackageName, val nombre: String, val motivo: String)

enum class Origen { LISTA_PROBADA, LISTA_DE_LA_MARCA, LISTA_GENERICA }

data class Analisis(
    val snapshot: Snapshot,
    val resolucion: ProfileResolution,
    val origen: Origen,
    val nombreLista: String?,
    val candidatos: List<Candidato>,
    val protegidas: List<Protegida>,
) {
    val marca: String get() = snapshot.facts.brand
    val modelo: String get() = snapshot.facts.model
    val android: String get() = snapshot.facts.release
    val apagadasYa: Int get() = snapshot.packages.values.count { it.enabled.name.startsWith("DISABLED") }

    fun porCategoria(): Map<Categoria, List<Candidato>> =
        candidatos.groupBy { it.categoria }.toSortedMap(compareBy { it.ordinal })
}
