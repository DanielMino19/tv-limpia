package ar.tvlimpia.core.spec

import kotlinx.coroutines.runBlocking
import org.junit.Test
import ar.tvlimpia.core.model.DeviceFacts
import ar.tvlimpia.core.model.GroupDefault
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.testing.fixtures.Fixtures
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// Las listas propias de TV Limpia (core/spec/listas-propias): entran en todo build sin la propiedad
// cyt.candidates y la app las usa sin preguntar.
class ListasPropiasTest {
    private val examples = File(Fixtures.upstreamDir, "examples")
    private val meta = File(Fixtures.repoRoot, "core/spec/src/main/resources/ar/tvlimpia/core/spec/profile-meta.json")
    private val unconverted = ProfileConverter.readUnconverted(File(Fixtures.repoRoot, "core/spec/upstream-feedback/unconverted.txt"))
    private val dir = File(Fixtures.repoRoot, "core/spec/listas-propias")

    private fun convertir() = ProfileConverter.convert(examples, meta, "b06ab21", unconverted, dir, File(dir, "lista-meta.json"))

    private val enova = DeviceFacts(
        brand = "ENOVA", manufacturer = "KTC", model = "4K SMART TV", device = "elliniko", serialLast4 = "0000", sdk = 34, release = "14",
        fingerprint = "ENOVA/elliniko/elliniko:14/X/1:user/release-keys", abis = listOf("armeabi-v7a"), ramMb = 1797, hasGms = true,
        adbSecure = true, adbFeatures = setOf("shell_v2"), installRefusal = false, locale = "es",
    )

    @Test fun seConviertenSinProblemasYSonLasQueViajanEnLaApp() {
        val (bundle, problemas) = convertir()
        assertEquals(emptyList(), problemas)
        assertEquals(bundle, BundledProfileSource.bundled)
    }

    @Test fun laEnovaUsaSuListaYLoOpcionalArrancaSinMarcar() = runBlocking {
        val perfil = (BundledProfileSource(consent = { true }).resolve(enova) as ProfileResolution.Exact).profile
        assertEquals("enova-4k-smart-tv", perfil.id)
        fun grupoDe(pkg: String) = perfil.groups.first { g -> g.packages.any { it.name == PackageName(pkg) } }
        assertEquals(GroupDefault.DISABLE, grupoDe("tv.anoki.acr.controller").default)
        assertEquals(GroupDefault.DISABLE, grupoDe("com.android.adservices.api").default)
        for (p in listOf("com.spotify.tv.android", "com.google.android.katniss", "com.google.android.apps.mediashell", "com.google.android.apps.tv.dreamx"))
            assertEquals(GroupDefault.ASK, grupoDe(p).default, p)
        // Lo que la TV necesita no está en ningún grupo.
        val todas = perfil.groups.flatMap { g -> g.packages.map { it.name.value } }.toSet()
        for (p in listOf("tv.mopa.ginga", "com.google.android.tungsten.setupwraith", "com.mediatek.tv.oneworld.tvcenter", "com.google.android.youtube.tv"))
            assertTrue(p !in todas, p)
    }

    @Test fun otraTeleNoAgarraLaListaDeLaEnova() = runBlocking {
        val otra = enova.copy(brand = "Otra", manufacturer = "Otra", model = "X", device = "y")
        val r = BundledProfileSource(consent = { true }).resolve(otra)
        assertTrue(r !is ProfileResolution.Exact || r.profile.id != "enova-4k-smart-tv")
    }
}
