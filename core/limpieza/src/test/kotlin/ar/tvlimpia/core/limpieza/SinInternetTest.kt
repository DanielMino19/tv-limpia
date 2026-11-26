package ar.tvlimpia.core.limpieza

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// La app no debe poder hablar con internet. Este test recorre todo el código que va dentro del APK
// y falla si aparece una URL, un cliente HTTP o una resolución de nombres. Las únicas URLs
// permitidas son las de las licencias en los encabezados.
class SinInternetTest {
    private val raiz = File(System.getProperty("tvlimpia.repoRoot") ?: error("falta tvlimpia.repoRoot"))
    private val modulos = listOf("core/model", "core/spec", "core/ops", "core/probe", "core/planner", "core/limpieza", "adb/wire", "adb/session", "tv/app")
    private val prohibido = Regex("""https?://|HttpURLConnection|openConnection\(|\bURL\(|InetAddress\.getByName|DatagramSocket|^\s*import\s+(com\.google\.firebase|io\.sentry|com\.crashlytics|okhttp3|retrofit2|io\.ktor|com\.google\.android\.gms)""")
    private val licencia = Regex("""^\s*\*?\s*https?://www\.apache\.org/licenses/LICENSE-2\.0\s*$""")

    @Test
    fun ningunArchivoDelApkMencionaRedExterna() {
        val fuentes = modulos.flatMap { m -> File(raiz, "$m/src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }.toList() }
        assertTrue(fuentes.size > 50, "no encontré las fuentes (${fuentes.size})")
        val hallazgos = fuentes.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                if (prohibido.containsMatchIn(l) && !licencia.matches(l) && !l.contains("schemas.android.com")) "${f.relativeTo(raiz)}:${i + 1}: ${l.trim()}" else null
            }
        }
        assertEquals(emptyList(), hallazgos)
    }

    @Test
    fun elManifiestoSoloPideInternetParaElSocketLocal() {
        val manifiesto = File(raiz, "tv/app/src/main/AndroidManifest.xml").readText()
        val permisos = Regex("""uses-permission android:name="([^"]+)"""").findAll(manifiesto).map { it.groupValues[1] }.toList()
        assertEquals(listOf("android.permission.INTERNET"), permisos)
    }
}
