package ar.tvlimpia.tv.adb

import ar.tvlimpia.adb.wire.AdbSocket
import ar.tvlimpia.adb.wire.SocketFactory
import ar.tvlimpia.core.model.AdbError
import ar.tvlimpia.core.model.AdbException
import ar.tvlimpia.core.model.Endpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

// La única conexión de red de la app: al adbd de la propia TV, en 127.0.0.1. Cualquier otra
// dirección se rechaza acá, así que la app no puede hablar con internet ni con otros equipos.
class LoopbackSocketFactory : SocketFactory {
    override suspend fun connect(endpoint: Endpoint, timeoutMs: Long): AdbSocket {
        if (endpoint !is Endpoint.PlainTcp) throw AdbException(AdbError.Transport.Protocol("solo TCP local"))
        if (!esLocal(endpoint.host)) throw AdbException(AdbError.Transport.Protocol("solo se permite 127.0.0.1"))
        return withContext(Dispatchers.IO) {
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.keepAlive = true
                socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), endpoint.port), timeoutMs.toInt())
                TcpAdbSocket(socket)
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }
    }

    companion object {
        const val HOST = "127.0.0.1"
        fun esLocal(host: String): Boolean = host == HOST
    }
}

// E/S bloqueante en Dispatchers.IO; close() desde cualquier hilo destraba una lectura pendiente.
class TcpAdbSocket(private val socket: Socket) : AdbSocket {
    private val input = socket.getInputStream()
    private val output = socket.getOutputStream()

    override suspend fun read(buf: ByteArray, off: Int, len: Int): Int = withContext(Dispatchers.IO) {
        try { input.read(buf, off, len) } catch (e: IOException) { if (socket.isClosed) -1 else throw e }
    }

    override suspend fun write(buf: ByteArray, off: Int, len: Int) = withContext(Dispatchers.IO) { output.write(buf, off, len) }

    override suspend fun flush() = withContext(Dispatchers.IO) { output.flush() }

    override fun close() {
        try { socket.close() } catch (_: IOException) { } catch (e: CancellationException) { throw e }
    }
}
