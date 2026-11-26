package ar.tvlimpia.testing.fixtures

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import ar.tvlimpia.adb.wire.AuthToken
import ar.tvlimpia.core.discovery.DiscoveryEvent
import ar.tvlimpia.core.discovery.FoundTv
import ar.tvlimpia.core.model.AdbError
import ar.tvlimpia.core.model.AdbException
import ar.tvlimpia.core.model.ConnectionState
import ar.tvlimpia.core.model.Op
import ar.tvlimpia.core.model.PackageName
import ar.tvlimpia.core.model.RemoteDir
import ar.tvlimpia.core.model.RemotePath
import ar.tvlimpia.core.model.SnapshotReason
import ar.tvlimpia.core.store.GateMethod
import ar.tvlimpia.core.store.GateResult
import java.io.ByteArrayInputStream
import java.security.interfaces.RSAPublicKey
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakesTest {

    @Test fun fakeClockMovesOnlyWhenTold() {
        val c = FakeClock(wallMs = 1000, monotonicMs = 5)
        c.advance(250)
        assertEquals(1250, c.nowMs()); assertEquals(255, c.monotonicMs())
        c.setWall(0)
        assertEquals(0, c.nowMs()); assertEquals(255, c.monotonicMs())
    }

    @Test fun idGenIsDeterministicAndValid() {
        val g = FakeIdGen()
        assertEquals(26, g.planId().value.length)
        assertEquals("0000000000000002", g.runToken().value)
    }

    @Test fun memoryDocumentStoreIsAllOrNothing() = runBlocking<Unit> {
        val s = MemoryDocumentStore()
        s.write("tvs/a/tv.json", "one".encodeToByteArray())
        s.write("tvs/b/tv.json", "two".encodeToByteArray())
        s.failNextWrite = java.io.IOException("disk full")
        assertFailsWith<java.io.IOException> { s.write("tvs/a/tv.json", "broken".encodeToByteArray()) }
        assertEquals("one", s.read("tvs/a/tv.json") { it.decodeToString() })
        assertEquals(listOf("a", "b"), s.list("tvs"))
        assertFailsWith<IllegalArgumentException> { s.write("../escape", ByteArray(1)) }
        s.delete("tvs/a/tv.json")
        assertNull(s.read("tvs/a/tv.json") { it })
    }

    @Test fun signerSignsWhatAdbdVerifies() = runBlocking<Unit> {
        val signer = FakeAdbSigner()
        val token = AuthToken(ByteArray(20) { it.toByte() })
        val sig = signer.sign(token)
        assertTrue(AdbKeyFormat.verify(signer.keyPair.public as RSAPublicKey, token.bytes, sig))
        assertTrue(signer.publicKeyLine.endsWith(" cleanyourtv"))
        assertEquals(524, java.util.Base64.getDecoder().decode(signer.publicKeyLine.substringBefore(' ')).size)
        assertEquals(16, signer.fingerprint.split(':').size)
        assertFailsWith<IllegalArgumentException> { AuthToken(ByteArray(21)) }
    }

    @Test fun socketPairCarriesBytesBothWays() = runBlocking<Unit> {
        val (a, b) = FakeAdbSocket.pair()
        a.write("CNXN".encodeToByteArray(), 0, 4)
        val buf = ByteArray(8)
        assertEquals(4, b.read(buf, 0, 8))
        assertEquals("CNXN", buf.copyOf(4).decodeToString())
        a.close()
        assertEquals(-1, b.read(buf, 0, 8))
    }

    @Test fun sessionPushPullHoldAndFailures() = runBlocking<Unit> {
        val blobs = MemoryBlobStore()
        val ref = blobs.add("{}".encodeToByteArray())
        val s = FakeTvSession(blobs = blobs::bytes)
        val dest = RemotePath(RemoteDir.OVERLAY, listOf("config.json"))
        assertEquals(ref.sha256, s.push(ref, dest).remoteSha256)
        assertContentEquals("{}".encodeToByteArray(), s.pull(dest, 1024))
        val h = s.hold(); assertEquals(1, s.openHolds); h.close(); h.close(); assertEquals(0, s.openHolds)
        s.failNext = AdbError.Transport.Timeout("push")
        assertEquals(AdbError.Transport.Timeout("push"), assertFailsWith<AdbException> { s.push(ref, dest) }.error)
        s.setState(ConnectionState.Idle)
        assertEquals(AdbError.Transport.Closed, assertFailsWith<AdbException> { s.pull(dest, 10) }.error)
    }

    @Test fun sessionManagerRefusesTheWrongTv() = runBlocking<Unit> {
        val m = FakeSessionManager()
        val s = FakeTvSession()
        m.register("192.0.2.10", s)
        m.allowPromptFor["192.0.2.10"] = "AB:CD"
        var prompted: String? = null
        assertIs<ar.tvlimpia.core.session.OpenResult.Ok>(m.open(s.identity.let { ar.tvlimpia.core.model.Endpoint.PlainTcp("192.0.2.10") }, s.tvId) { prompted = it })
        assertEquals("AB:CD", prompted)
        val wrong = m.open(ar.tvlimpia.core.model.Endpoint.PlainTcp("192.0.2.10"), ar.tvlimpia.core.model.TvId("ffffffffffffffff")) {}
        assertIs<AdbError.Policy.WrongTv>((wrong as ar.tvlimpia.core.session.OpenResult.Failed).error)
    }

    @Test fun discoveryTracksCollectors() = runBlocking<Unit> {
        val d = FakeDiscovery()
        val tv = FoundTv("192.0.2.10", "Mi TV 4A", "MiTV-AXSO0", emptySet(), true, null, null, 0)
        d.emit(DiscoveryEvent.Found(tv))
        val job = launch { d.discover().take(2).toList() }
        yield()
        assertEquals(1, d.activeCollectors)
        d.emit(DiscoveryEvent.Lost("192.0.2.10"))
        job.join()
        assertEquals(0, d.activeCollectors)
    }

    @Test fun credentialGateMintsPasses() = runBlocking<Unit> {
        val clock = FakeClock()
        val gate = FakeCredentialGate(clock)
        val pass = (gate.confirm(Samples.miTvId(), "Confirm it's you", "Before we change anything on Mi TV 4A") as GateResult.Passed).pass
        assertEquals(clock.nowMs() + 600_000, pass.expiresAtMs)
        gate.mode = FakeCredentialGate.Mode.NO_SCREEN_LOCK
        assertEquals(GateMethod.NONE, (gate.confirm(Samples.miTvId(), "t", "s") as GateResult.NotAvailable).pass.method)
        assertEquals(2, gate.prompts.size)
    }

    @Test fun snapshotStoreKeepsBaselineAndPrunes() = runBlocking<Unit> {
        val store = MemorySnapshotStore()
        val base = Samples.snapshot(reason = SnapshotReason.BASELINE, takenAtMs = 1)
        store.save(base)
        (2L..30L).forEach { store.save(Samples.snapshot(reason = SnapshotReason.PRE_PLAN, takenAtMs = it)) }
        store.prune(base.tvId, keep = 20)
        assertEquals(base, store.baseline(base.tvId))
        assertEquals(30L, store.latest(base.tvId)?.takenAtMs)
        assertNull(store.load(base.tvId, Samples.snapshot(reason = SnapshotReason.PRE_PLAN, takenAtMs = 5).contentHash))
    }

}
