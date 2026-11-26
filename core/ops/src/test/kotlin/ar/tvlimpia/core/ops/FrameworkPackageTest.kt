package ar.tvlimpia.core.ops

import ar.tvlimpia.core.model.Component
import ar.tvlimpia.core.model.InstallFlag
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.ProbeKind
import ar.tvlimpia.core.model.ReadArg
import ar.tvlimpia.core.model.RemoteDir
import ar.tvlimpia.core.model.RemotePath
import ar.tvlimpia.core.model.Sha256
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

// The RFC-W1-2 ruling: `android` is a valid PackageName but protected.
class FrameworkPackageTest {
    private val android = PackageName("android")
    private val r = ShellRenderer()
    private val sha = Sha256("a".repeat(64))

    @Test fun theValueIsTheFrameworkPackage() = assertEquals(Denylist.FRAMEWORK, android.value)

    @Test fun protectedNamesIt() {
        assertNotNull(Protected.isProtected(android, null, null))
        assertNotNull(Denylist.staticReason(android.value))
    }

    @Test fun theRendererRefusesEveryOpThatTargetsIt() {
        val comp = Component(android, ".ResolverActivity")
        val ops = listOf(
            Op.Disable(android), Op.Enable(android), Op.DefaultState(android), Op.Uninstall(android),
            Op.Install(RemotePath(RemoteDir.TMP, listOf("a.apk")), sha, android, 1, sha, setOf(InstallFlag.REPLACE)),
            Op.SetHome(comp), Op.VerifyHome(comp), Op.StartActivity(comp, wait = true), Op.RestartHome(comp),
            Op.ArmHomeWatchdog(comp, 120, ar.tvlimpia.core.model.RunToken("0123456789abcdef")),
        )
        for (op in ops) {
            val e = assertFailsWith<RenderRefused>(op.toString()) { r.render(op) }
            assertEquals(op, e.op)
        }
    }

    @Test fun itsPackageDumpCanStillBeRead() {
        // The executor's live denylist check reads the package at hand; reading is not a write.
        val line = r.render(Op.Read(ProbeKind.PACKAGE_DUMP, ReadArg.Pkg(android))).lines.single().text
        assertEquals("'dumpsys' 'package' 'android'", line)
    }
}
