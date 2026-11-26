package ar.tvlimpia.testing.fixtures

import ar.tvlimpia.core.model.BlobRef
import ar.tvlimpia.core.model.ChangeRecord
import ar.tvlimpia.core.model.Component
import ar.tvlimpia.core.model.DeviceFacts
import ar.tvlimpia.core.model.HomeResolution
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.Profile
import ar.tvlimpia.core.model.RemotePath
import ar.tvlimpia.core.model.RunToken
import ar.tvlimpia.core.model.SettingKey
import ar.tvlimpia.core.model.Sha256
import ar.tvlimpia.core.model.Snapshot
import ar.tvlimpia.core.model.SnapshotReason
import ar.tvlimpia.core.model.Tv
import ar.tvlimpia.core.planner.PlanRequest
import ar.tvlimpia.core.planner.PlanResult
import ar.tvlimpia.core.planner.Planner
import ar.tvlimpia.core.probe.AccessibilityNow
import ar.tvlimpia.core.probe.AccessibilityRead
import ar.tvlimpia.core.probe.LaunchableApps
import ar.tvlimpia.core.probe.ProbeException
import ar.tvlimpia.core.probe.ProbeStage
import ar.tvlimpia.core.probe.Prober
import ar.tvlimpia.core.session.TvSession
import ar.tvlimpia.core.spec.FactsTable
import ar.tvlimpia.core.spec.HomeAwareProfileSource
import ar.tvlimpia.core.spec.PackageFacts
import ar.tvlimpia.core.spec.Picture
import ar.tvlimpia.core.spec.PictureSource
import ar.tvlimpia.core.spec.ProfileResolution
import ar.tvlimpia.core.spec.Theme
import ar.tvlimpia.core.spec.ThemeSource
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

// Prober with settable answers; snapshot() reports every stage in order like the real one.
class FakeProber(
    @Volatile var facts: DeviceFacts = Samples.miTvFacts(),
    @Volatile var snapshotFor: (SnapshotReason) -> Snapshot = { Samples.miTvSnapshot(reason = it) },
    @Volatile var home: HomeResolution = Samples.miTvSnapshot().home,
    @Volatile var focus: Component? = null,
    @Volatile var screenshotPng: ByteArray? = null,
    @Volatile var freeMb: Int = 900,
    @Volatile var refusesInstall: Boolean = false,
    @Volatile var bootIdValue: String = "fake-boot-1",
    // 0.4.8: the helper's two settings now (AccessibilityRead); null: those of snapshotFor's MANUAL read.
    @Volatile var accessibilityNow: AccessibilityNow? = null,
    // 0.4.8: the apps a launcher would show (LaunchableApps); null: the TV cannot say (ProbeException).
    @Volatile var launchableApps: Set<PackageName>? = null,
) : Prober, AccessibilityRead, LaunchableApps {
    val fileHashes = ConcurrentHashMap<String, Sha256>()
    val installedHashes = ConcurrentHashMap<PackageName, Sha256>()
    val liveWatchdogs: MutableSet<RunToken> = ConcurrentHashMap.newKeySet()
    val calls = CopyOnWriteArrayList<String>()

    override suspend fun facts(session: TvSession): DeviceFacts { calls += "facts"; return facts }
    override suspend fun snapshot(session: TvSession, reason: SnapshotReason, onStage: (ProbeStage) -> Unit): Snapshot {
        calls += "snapshot $reason"
        ProbeStage.entries.forEach(onStage)
        return snapshotFor(reason)
    }
    override suspend fun homeNow(session: TvSession): HomeResolution { calls += "homeNow"; return home }
    override suspend fun homeFocus(session: TvSession): Component? { calls += "homeFocus"; return focus }
    override suspend fun screenshot(session: TvSession): ByteArray? { calls += "screenshot"; return screenshotPng }
    override suspend fun fileSha256(session: TvSession, path: RemotePath): Sha256? { calls += "fileSha256 ${path.absolute}"; return fileHashes[path.absolute] }
    override suspend fun installedSha256(session: TvSession, pkg: PackageName): Sha256? { calls += "installedSha256 ${pkg.value}"; return installedHashes[pkg] }
    override suspend fun freeDataMb(session: TvSession): Int { calls += "freeDataMb"; return freeMb }
    override suspend fun installRefusal(session: TvSession, noopApk: BlobRef): Boolean { calls += "installRefusal"; return refusesInstall }
    override suspend fun watchdogAlive(session: TvSession, token: RunToken): Boolean { calls += "watchdogAlive"; return token in liveWatchdogs }
    override suspend fun bootId(session: TvSession): String { calls += "bootId"; return bootIdValue }
    override suspend fun launchable(session: TvSession): Set<PackageName> {
        calls += "launchable"
        return launchableApps ?: throw ProbeException(ProbeStage.LAUNCHER, "no answer")
    }
    override suspend fun accessibility(session: TvSession): AccessibilityNow {
        calls += "accessibility"
        return accessibilityNow ?: snapshotFor(SnapshotReason.MANUAL).settings.let {
            AccessibilityNow(it[SettingKey.ACCESSIBILITY_ENABLED], it[SettingKey.ENABLED_ACCESSIBILITY])
        }
    }
}

// Profiles from a list; resolve() is an exact model match, else None with no stock launchers.
// `homeResolver`, when set, answers the resolution that weighs the snapshot's Home (issue #114);
// otherwise that one is resolve() too.
class FakeProfileSource(
    private val profiles: List<Profile> = emptyList(),
    var resolver: (DeviceFacts, List<Profile>) -> ProfileResolution = { facts, all ->
        all.firstOrNull { facts.model in it.match.models }?.let { ProfileResolution.Exact(it) } ?: ProfileResolution.None(emptyList())
    },
    var homeResolver: ((DeviceFacts, HomeResolution?) -> ProfileResolution)? = null,
) : HomeAwareProfileSource {
    override suspend fun all(): List<Profile> = profiles
    override suspend fun resolve(facts: DeviceFacts): ProfileResolution = resolver(facts, profiles)
    override suspend fun resolve(facts: DeviceFacts, home: HomeResolution?, packages: Map<PackageName, ar.tvlimpia.core.model.PackageState>?): ProfileResolution =
        homeResolver?.invoke(facts, home) ?: resolver(facts, profiles)
}

class MapFactsTable(private val facts: Map<PackageName, PackageFacts> = emptyMap()) : FactsTable {
    override fun lookup(pkg: PackageName): PackageFacts? = facts[pkg]
}

class FakeThemeSource(private val themes: List<Theme> = emptyList(), private val gallery: List<Picture> = emptyList()) : ThemeSource, PictureSource {
    override fun bundled(): List<Theme> = themes
    override fun pictures(): List<Picture> = gallery
}

// Planner that answers from a lambda and logs requests.
class FakePlanner(
    var respond: (PlanRequest, Snapshot) -> PlanResult = { _, _ -> PlanResult.Refused(listOf("fake planner: no response set")) },
) : Planner {
    val requests = CopyOnWriteArrayList<PlanRequest>()
    override fun plan(request: PlanRequest, snapshot: Snapshot, facts: FactsTable, journals: List<ChangeRecord>): PlanResult {
        requests += request
        return respond(request, snapshot)
    }
}

