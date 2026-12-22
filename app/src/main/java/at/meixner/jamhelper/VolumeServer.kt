package at.meixner.jamhelper

import android.content.Context
import android.media.AudioManager
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import kotlin.concurrent.thread

/** Android's media volume (what Spotify plays at). */
class AndroidVolume(context: Context) : VolumeControl {
    private val am = context.getSystemService(AudioManager::class.java)
    override val maxIndex: Int get() = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    override fun index(): Int = am.getStreamVolume(AudioManager.STREAM_MUSIC)
    override fun setIndex(index: Int) = am.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
    override fun isMuted(): Boolean = am.isStreamMute(AudioManager.STREAM_MUSIC)
    override fun setMuted(muted: Boolean) = am.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
        0,
    )
}

object LanAddress {
    /** The tablet's IPv4 address on the home network (prefers Wi-Fi), or null when offline. */
    fun current(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    } catch (e: Exception) {
        null
    }

    fun isLocal(a: InetAddress): Boolean = a.isSiteLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress
}

/** A deliberately tiny HTTP/1.1 server: one request per connection, small headers only. */
class VolumeServer(private val port: Int, private val api: VolumeApi) {
    companion object {
        const val PORT = 8765
        private const val TAG = "JamVolume"
    }

    @Volatile private var socket: ServerSocket? = null
    private var pool: ExecutorService? = null

    val isRunning: Boolean get() = socket?.isClosed == false

    @Synchronized
    fun start(): Boolean {
        if (isRunning) return true
        return try {
            val s = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port))
            }
            socket = s
            val p = Executors.newFixedThreadPool(4) as ThreadPoolExecutor
            pool = p
            thread(name = "JamVolumeAccept", isDaemon = true) {
                while (!s.isClosed) {
                    val client = try {
                        s.accept()
                    } catch (e: Exception) {
                        break
                    }
                    if (p.activeCount >= 4) {
                        client.close()
                        continue
                    }
                    p.execute { serve(client) }
                }
            }
            Log.i(TAG, "Listening on $port")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not start on $port", e)
            stop()
            false
        }
    }

    @Synchronized
    fun stop() {
        try {
            socket?.close()
        } catch (e: Exception) {
            // already closed
        }
        socket = null
        pool?.shutdownNow()
        pool = null
    }

    private fun serve(client: Socket) {
        client.use { c ->
            try {
                c.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.ISO_8859_1), 8192)
                val requestLine = reader.readLine()?.take(4096) ?: return
                val headers = mutableListOf<String>()
                while (headers.size < 50) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    headers += line.take(4096)
                }
                val req = MiniHttp.parse(requestLine, headers)
                val res = if (req == null) HttpResponse.text(400, "Bad request")
                else api.handle(req, LanAddress.isLocal(c.inetAddress))
                write(c, res)
            } catch (e: Exception) {
                Log.w(TAG, "Request failed: $e")
            }
        }
    }

    private fun write(c: Socket, res: HttpResponse) {
        val reason = when (res.status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = "HTTP/1.1 ${res.status} $reason\r\n" +
            "Content-Type: ${res.contentType}\r\n" +
            "Content-Length: ${res.body.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "X-Frame-Options: DENY\r\n" +
            "Referrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'\r\n" +
            "Connection: close\r\n\r\n"
        val out = c.getOutputStream()
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(res.body)
        out.flush()
    }
}
