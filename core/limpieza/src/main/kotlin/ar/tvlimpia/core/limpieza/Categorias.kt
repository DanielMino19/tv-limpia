package ar.tvlimpia.core.limpieza

// Cómo se muestra cada app en la pantalla del plan. La categoría sale de facts.tsv (la tabla de
// paquetes conocidos); `preseleccion` dice si la casilla arranca marcada. Voz, cast, actualizaciones
// y streaming arrancan sin marcar: se apagan solo si la persona lo elige.
enum class Categoria(val titulo: String, val preseleccion: Boolean) {
    PUBLICIDAD("Publicidad", true),
    RASTREO("Rastreo y telemetría", true),
    DEMO("Demos de tienda", true),
    PRECARGADAS("Apps que nadie pidió", true),
    MARCA("Extras del fabricante", true),
    PROTECTOR("Protector de pantalla", false),
    STREAMING("Apps de streaming", false),
    VOZ("Asistente de voz y micrófono", false),
    CAST("Transmitir desde el celular", false),
    ACTUALIZACIONES("Actualizaciones", false),
    OTRAS("Otras", false);

    companion object {
        fun de(categoria: String?): Categoria = when (categoria) {
            "ads" -> PUBLICIDAD
            "tracking" -> RASTREO
            "demo" -> DEMO
            "preloads" -> PRECARGADAS
            "brand" -> MARCA
            "screensaver" -> PROTECTOR
            "streaming" -> STREAMING
            "voice" -> VOZ
            "casting" -> CAST
            "updates" -> ACTUALIZACIONES
            else -> OTRAS
        }

        // Categorías que nunca se marcan solas, aunque la lista de la TV las apague.
        val SOLO_SI_SE_ELIGE: Set<Categoria> = setOf(VOZ, CAST, ACTUALIZACIONES, STREAMING)
    }
}
