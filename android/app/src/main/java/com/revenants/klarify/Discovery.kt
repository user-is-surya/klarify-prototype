package com.revenants.klarify

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicReference

/** Finds the board on the local network: mDNS first answer or the board's own broadcast, whichever comes first. Blocking. */
object Discovery {
    fun find(c: Context, timeoutMs: Int = 7000): String? {
        val found = AtomicReference<String?>()
        val nsd = c.getSystemService(NsdManager::class.java)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(s: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    nsd.resolveService(s, object : NsdManager.ResolveListener {
                        override fun onServiceResolved(r: NsdServiceInfo) { r.host?.hostAddress?.takeIf { '.' in it }?.let { found.compareAndSet(null, it) } }
                        override fun onResolveFailed(s: NsdServiceInfo, e: Int) {}
                    })
                }
            }
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        }
        val started = runCatching { nsd.discoverServices("_klarify._tcp", NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess
        val lock = c.getSystemService(WifiManager::class.java).createMulticastLock("klarify")
        lock.acquire()
        try {
            DatagramSocket(null).use { s ->
                s.reuseAddress = true
                s.bind(InetSocketAddress(4210))
                s.soTimeout = 300
                val end = System.currentTimeMillis() + timeoutMs
                val p = DatagramPacket(ByteArray(256), 256)
                while (found.get() == null && System.currentTimeMillis() < end) {
                    try {
                        p.length = 256
                        s.receive(p)
                        val j = JSONObject(String(p.data, 0, p.length))
                        if (j.has("klarify")) found.compareAndSet(null, p.address.hostAddress)  // the sender, not a claimed address
                    } catch (_: SocketTimeoutException) {
                    } catch (_: org.json.JSONException) {}
                }
            }
        } catch (_: java.io.IOException) {
        } finally {
            lock.release()
            if (started) runCatching { nsd.stopServiceDiscovery(listener) }
        }
        return found.get()
    }
}
