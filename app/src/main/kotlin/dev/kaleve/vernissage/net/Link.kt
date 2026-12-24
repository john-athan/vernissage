package dev.kaleve.vernissage.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import dev.kaleve.vernissage.core.boundedLines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * Two phones on the same network: one hosts, the other joins. Found by mDNS
 * (Android's own NsdManager), talked to over one plain TCP socket, one JSON
 * object per line. Nothing leaves the local network.
 */
private const val TYPE = "_vernissage._tcp"
private const val TAG = "Link"

/** A fixed port, so a test can forward it into an emulator; any free one if it is taken. */
const val PORT = 47123

/** One open connection. Messages arrive in [incoming], which closes when the other side is gone. */
class Link(private val socket: Socket, scope: CoroutineScope) {
    val incoming = Channel<JSONObject>(Channel.UNLIMITED)
    private val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
    private val out = Executors.newSingleThreadExecutor()

    init {
        socket.tcpNoDelay = true
        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                for (l in reader.boundedLines()) if (l.isNotBlank()) incoming.send(JSONObject(l))
            } catch (t: Throwable) { Log.i(TAG, "closed: $t") }
            incoming.close(); close()
        }
    }

    fun send(o: JSONObject) {
        val line = o.toString() + "\n"
        runCatching { out.execute { runCatching { writer.write(line); writer.flush() } } }
    }

    fun close() { runCatching { socket.close() }; out.shutdown() }
}

/** The host's side: listens, announces itself under [name], hands out the first phone that connects. */
class Hosting(private val ctx: Context, private val name: String) {
    private val server = runCatching { ServerSocket(PORT) }.getOrElse { ServerSocket(0) }
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val registration = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) { Log.i(TAG, "announced ${info.serviceName}") }
        override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { Log.w(TAG, "announce failed $code") }
        override fun onServiceUnregistered(info: NsdServiceInfo) {}
        override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
    }

    init {
        nsd.registerService(NsdServiceInfo().apply { serviceName = name; serviceType = TYPE; port = server.localPort },
            NsdManager.PROTOCOL_DNS_SD, registration)
    }

    suspend fun accept(scope: CoroutineScope): Link = withContext(Dispatchers.IO) { Link(server.accept(), scope) }

    fun close() { runCatching { nsd.unregisterService(registration) }; runCatching { server.close() } }
}

/** An exhibition someone announced on the network. */
data class Found(val name: String, val host: String, val port: Int)

/** Looks for hosts while it is open; [found] fills in as they answer. */
class Finder(ctx: Context) {
    val found = mutableStateListOf<Found>()
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    // Resolving one service at a time is what older NsdManagers can do.
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    private val discovery = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) { main.post { queue.add(info); next() } }
        override fun onServiceLost(info: NsdServiceInfo) { main.post { found.removeAll { it.name == info.serviceName } } }
        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStartDiscoveryFailed(type: String, code: Int) { Log.w(TAG, "discovery failed $code") }
        override fun onStopDiscoveryFailed(type: String, code: Int) {}
    }

    init { nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, discovery) }

    @Suppress("DEPRECATION") // resolveService is the call that works from API 33 on; its successor needs 34.
    private fun next() {
        if (resolving) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onServiceResolved(r: NsdServiceInfo) {
                main.post {
                    val host = r.host?.hostAddress
                    if (host != null) { found.removeAll { it.name == r.serviceName }; found.add(Found(r.serviceName, host, r.port)) }
                    resolving = false; next()
                }
            }
            override fun onResolveFailed(r: NsdServiceInfo, code: Int) { main.post { resolving = false; next() } }
        })
    }

    fun close() { runCatching { nsd.stopServiceDiscovery(discovery) } }
}

suspend fun connect(to: Found, scope: CoroutineScope): Link {
    val socket = Socket()
    // Leaving the page cancels this while it connects; a socket left open would keep the host waiting on a phone that is gone.
    try { withContext(Dispatchers.IO) { socket.connect(InetSocketAddress(to.host, to.port), 6000) } }
    catch (t: Throwable) { socket.close(); throw t }
    return Link(socket, scope)
}
