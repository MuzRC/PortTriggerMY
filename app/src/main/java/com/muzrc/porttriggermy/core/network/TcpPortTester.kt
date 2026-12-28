package com.muzrc.porttriggermy.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

sealed class TcpPingResult {
    data class Reachable(
        val host: String,
        val port: Int,
        val latencyMs: Long
    ) : TcpPingResult()

    data class Unreachable(
        val host: String,
        val port: Int,
        val reason: String
    ) : TcpPingResult()
}

/**
 * Menguji sama ada port TCP ADB sasaran (cth: 192.168.0.107:5555)
 * benar-benar terbuka dan boleh dicapai melalui Wi-Fi selepas kabel OTG dicabut.
 */
object TcpPortTester {

    private const val DEFAULT_TIMEOUT_MS = 2_500

    suspend fun testPort(
        host: String,
        port: Int,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): TcpPingResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return@withContext TcpPingResult.Unreachable(cleanHost, port, "Alamat IP kosong.")
        }

        val start = System.currentTimeMillis()
        var socket: Socket? = null
        try {
            socket = Socket()
            socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            TcpPingResult.Reachable(cleanHost, port, latency)
        } catch (e: Exception) {
            val reason = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            TcpPingResult.Unreachable(cleanHost, port, reason)
        } finally {
            runCatching { socket?.close() }
        }
    }
}
