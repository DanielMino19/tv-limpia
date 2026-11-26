package ar.tvlimpia.testing.fixtures

import ar.tvlimpia.core.model.BlobRef
import ar.tvlimpia.core.model.Component
import ar.tvlimpia.core.model.DebugState
import ar.tvlimpia.core.model.DeviceFacts
import ar.tvlimpia.core.model.Endpoint
import ar.tvlimpia.core.model.EnabledState
import ar.tvlimpia.core.model.HomeClaimant
import ar.tvlimpia.core.model.HomeResolution
import ar.tvlimpia.core.model.LauncherArtifact
import ar.tvlimpia.core.model.Level
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.PackageState
import ar.tvlimpia.core.model.PlanId
import ar.tvlimpia.core.model.Sha256
import ar.tvlimpia.core.model.Snapshot
import ar.tvlimpia.core.model.SnapshotReason
import ar.tvlimpia.core.model.TrustRecord
import ar.tvlimpia.core.model.Tv
import ar.tvlimpia.core.model.TvId
import ar.tvlimpia.core.ops.FailurePolicy
import ar.tvlimpia.core.ops.OpRenderer
import ar.tvlimpia.core.planner.GuardedSection
import ar.tvlimpia.core.planner.Plan
import ar.tvlimpia.core.planner.PlanKind
import ar.tvlimpia.core.planner.PlanSummary
import ar.tvlimpia.core.planner.Step
import ar.tvlimpia.core.store.SnapshotCodec

// Ready-made values built from the reference TV capture, so every stream's tests start from the
// same TV. All of them are plain data; nothing here talks to a device.
object Samples {
    const val NOW_MS = 1_760_000_000_000L
    val zeroHash = Sha256("0".repeat(64))
    val launcherComponent = Component(PackageName("com.gathin.tvhome"), ".MainActivity")
    val stockLauncher = Component(PackageName("com.google.android.tvlauncher"), ".MainActivity")

    fun miTvFacts(): DeviceFacts = Fixtures.miTv().facts()
    fun miTvId(): TvId = Fixtures.miTv().tvId()

    // The capture's packages: system when installed under /system or /product, disabled when the
    // after-debloat list says so (pass disabled = emptySet() for the pre-debloat TV). All 107,
    // including the framework package "android", which PackageName admits by name (RFC-W1-2).
    fun miTvPackages(disabled: Set<String> = Fixtures.miTv().disabledAfter.toSet()): Map<PackageName, PackageState> =
        Fixtures.miTv().packagesAllText.lines().filter { it.startsWith("package:") }.associate { line ->
            val path = line.removePrefix("package:").substringBeforeLast('=')
            val pkg = line.substringAfterLast('=')
            PackageName(pkg) to PackageState(
                enabled = if (pkg in disabled) EnabledState.DISABLED_USER else EnabledState.ENABLED,
                system = path.startsWith("/system/") || path.startsWith("/product/") || path.startsWith("/vendor/"),
                versionCode = 0, signer = null, persistent = false, tvInput = pkg == "com.droidlogic.tvinput",
                label = null, installedByUs = false,
            )
        }

    // A snapshot whose contentHash is the SnapshotCodec hash, so it survives every store.
    fun snapshot(
        tvId: TvId = miTvId(),
        facts: DeviceFacts = miTvFacts(),
        packages: Map<PackageName, PackageState> = miTvPackages(),
        home: HomeResolution = HomeResolution(stockLauncher, listOf(HomeClaimant(stockLauncher, 2))),
        reason: SnapshotReason = SnapshotReason.BASELINE,
        takenAtMs: Long = NOW_MS,
    ): Snapshot {
        val draft = Snapshot(tvId, takenAtMs, reason, facts, packages, home, emptyMap(), null, emptyList(), null, emptyList(), zeroHash)
        return draft.copy(contentHash = SnapshotCodec.hash(draft))
    }

    fun miTvSnapshot(reason: SnapshotReason = SnapshotReason.BASELINE): Snapshot = snapshot(reason = reason)

    fun tv(id: TvId = miTvId(), facts: DeviceFacts = miTvFacts()): Tv = Tv(
        id = id, nickname = "Mi TV 4A", room = "Living room", facts = facts,
        endpoints = listOf(Endpoint.PlainTcp("192.0.2.10")), lastSubnet = "192.0.2.0/24",
        trust = TrustRecord(adbKeyId = "fake-key", tlsCertSha256 = null, firstConnectedAt = NOW_MS, pairedAt = null),
        profileId = "xiaomi-mitv-axso0", level = Level.SIMPLE, launcher = null, wizard = null,
        lastSeenAt = NOW_MS, debugging = DebugState.ON,
    )

    fun launcherArtifact(blob: BlobRef = BlobRef(zeroHash, 260_000, "bundled:launcher.apk")): LauncherArtifact =
        LauncherArtifact(PackageName("com.gathin.tvhome"), 1, "0.1.0", blob.sha256, zeroHash, blob)

    // A plan the way the planner would hand it over: rendered with `renderer`, hash = planHash.
    fun plan(
        ops: List<Op>,
        tvId: TvId = miTvId(),
        renderer: OpRenderer = FakeOpRenderer(),
        kind: PlanKind = PlanKind.SETUP,
        id: PlanId = PlanId("01FAKEPLAN0000000000000001"),
        sections: List<GuardedSection> = emptyList(),
        base: Sha256 = zeroHash,
    ): Plan {
        val steps = ops.mapIndexed { i, op ->
            Step(i, op, renderer.render(op), prior = null, group = null, narration = "step $i", onFailure = FailurePolicy.STOP_AND_ROLLBACK)
        }
        return Plan(
            id = id, tvId = tvId, kind = kind, baseSnapshot = base, steps = steps, sections = sections,
            summary = PlanSummary(emptyList(), emptyList(), emptyList(), homeScreenPossible = true, replacesLauncher = false),
            hash = renderer.planHash(steps.map { it.rendered }), createdAtMs = NOW_MS, appVersion = "0.1.0",
        )
    }
}
