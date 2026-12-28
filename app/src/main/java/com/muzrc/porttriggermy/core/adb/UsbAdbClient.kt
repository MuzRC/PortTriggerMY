package com.muzrc.porttriggermy.core.adb

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.muzrc.porttriggermy.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Maklumat peranti USB yang mempunyai antaramuka ADB sah (0xFF/0x42/0x01).
 */
data class AdbUsbTarget(
    val device: UsbDevice,
    val usbInterface: UsbInterface,
    val endpointIn: UsbEndpoint,
    val endpointOut: UsbEndpoint,
    val displayName: String
)

sealed class AdbTriggerResult {
    data class Success(
        val port: Int,
        val deviceReply: String,
        val targetIp: String? = null
    ) : AdbTriggerResult()

    data class Failure(val reason: String) : AdbTriggerResult()
}

sealed class AdbCommandResult {
    data class Success(val output: String) : AdbCommandResult()
    data class Failure(val reason: String) : AdbCommandResult()
}

/**
 * Klien USB OTG ADB Host natif menggunakan Android UsbManager API.
 * Menyokong: tcpip:<port> + Auto-IP Wi-Fi, mula Shizuku, pm grant / appops,
 * pasang APK (ADB SYNC + pm install), dan kawalan Reboot.
 */
class UsbAdbClient(
    private val context: Context,
    private val keyManager: AdbKeyManager
) {
    private val usbManager: UsbManager =
        context.getSystemService(Context.USB_SERVICE) as UsbManager

    companion object {
        private const val IO_TIMEOUT_MS = 5_000
        private const val SHELL_TIMEOUT_MS = 12_000
        private const val INSTALL_TIMEOUT_MS = 120_000
        private const val AUTH_APPROVAL_TIMEOUT_MS = 60_000
        private const val POST_OPEN_TIMEOUT_MS = 4_000
        private const val MAX_USB_BULK_CHUNK = 16 * 1024 // Had selamat usbfs Android
        private const val REMOTE_TMP_APK_PATH = "/data/local/tmp/porttriggermy_install.apk"

        private val SAFE_IDENTIFIER_REGEX = Regex("^[a-zA-Z0-9._]+$")
        private val IP_ROUTE_SRC_REGEX = Regex("\\bsrc\\s+(\\d{1,3}(?:\\.\\d{1,3}){3})")
        private val IP_ADDR_INET_REGEX = Regex("\\binet\\s+(\\d{1,3}(?:\\.\\d{1,3}){3})/")
    }

    /**
     * Mengimbas semua peranti USB bersambung dan mengembalikan peranti pertama dengan antaramuka ADB.
     */
    fun findAdbDevice(): AdbUsbTarget? {
        val devices = usbManager.deviceList?.values ?: return null
        for (device in devices) {
            val target = inspectDeviceForAdb(device)
            if (target != null) return target
        }
        return null
    }

    /**
     * Memeriksa satu UsbDevice tertentu sama ada mempunyai antaramuka ADB.
     */
    fun inspectDeviceForAdb(device: UsbDevice): AdbUsbTarget? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (
                intf.interfaceClass == AdbProtocol.USB_CLASS_ADB &&
                intf.interfaceSubclass == AdbProtocol.USB_SUBCLASS_ADB &&
                intf.interfaceProtocol == AdbProtocol.USB_PROTOCOL_ADB
            ) {
                var epIn: UsbEndpoint? = null
                var epOut: UsbEndpoint? = null

                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) {
                            epIn = ep
                        } else if (ep.direction == UsbConstants.USB_DIR_OUT) {
                            epOut = ep
                        }
                    }
                }

                if (epIn != null && epOut != null) {
                    val label = buildDisplayName(device)
                    return AdbUsbTarget(
                        device = device,
                        usbInterface = intf,
                        endpointIn = epIn,
                        endpointOut = epOut,
                        displayName = label
                    )
                }
            }
        }
        return null
    }

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    /**
     * Mengambil IP Wi-Fi sasaran secara senyap, kemudian menghantar arahan `tcpip:<port>`.
     */
    suspend fun triggerTcpIp(
        target: AdbUsbTarget,
        port: Int,
        onLog: (String) -> Unit
    ): AdbTriggerResult = withContext(Dispatchers.IO) {
        try {
            withAdbSession(target, onLog) { session ->
                // 1. Cuba ambil IP Wi-Fi peranti sasaran sebelum adbd restart
                onLog(context.getString(R.string.log_fetch_ip_start))
                val detectedIp = runCatching {
                    val ipOutput = session.runShell(
                        command = "ip route 2>/dev/null; ip -f inet addr show wlan0 2>/dev/null",
                        timeoutMs = 3_000
                    )
                    extractLanIp(ipOutput)
                }.getOrNull()

                if (detectedIp != null) {
                    onLog(context.getString(R.string.log_fetch_ip_ok, detectedIp))
                } else {
                    onLog(context.getString(R.string.log_fetch_ip_none))
                }

                // 2. Hantar arahan OPEN tcpip:<port>
                onLog(context.getString(R.string.log_send_tcpip, port))
                val localId = session.nextStreamId()
                session.sendPacket(AdbProtocol.buildOpenPacket(localId, "tcpip:$port"))

                var gotOkay = false
                val replyBuilder = StringBuilder()

                for (step in 0 until 8) {
                    val msg = session.readMessage(POST_OPEN_TIMEOUT_MS)
                    if (msg == null) {
                        if (gotOkay || replyBuilder.isNotEmpty()) break
                        throw IOException("Tiada jawapan daripada peranti selepas menghantar tcpip:$port.")
                    }

                    when (msg.command) {
                        AdbProtocol.A_OKAY -> {
                            if (msg.arg1 == localId) gotOkay = true
                        }

                        AdbProtocol.A_WRTE -> {
                            if (msg.arg1 == localId) {
                                gotOkay = true
                                val chunk = msg.payloadAsUtf8()
                                if (chunk.isNotEmpty()) {
                                    if (replyBuilder.isNotEmpty()) replyBuilder.append(" ")
                                    replyBuilder.append(chunk)
                                }
                                runCatching {
                                    session.sendPacket(AdbProtocol.buildOkayPacket(localId, msg.arg0))
                                }
                            }
                        }

                        AdbProtocol.A_CLSE -> {
                            if (msg.arg1 == localId) {
                                runCatching {
                                    session.sendPacket(AdbProtocol.buildClosePacket(localId, msg.arg0))
                                }
                                break
                            }
                        }
                    }
                }

                val replyText = replyBuilder.toString().trim()
                if (!gotOkay && replyText.isEmpty()) {
                    throw IOException("Peranti sasaran menutup saluran tanpa mengaktifkan port $port.")
                }
                if (replyText.contains("invalid", ignoreCase = true) ||
                    replyText.contains("error", ignoreCase = true)
                ) {
                    throw IOException(replyText)
                }

                val finalReply = replyText.ifBlank { "restarting in TCP mode port: $port" }
                onLog(context.getString(R.string.log_tcpip_ok, finalReply))
                onLog(context.getString(R.string.log_tcpip_done, port))
                AdbTriggerResult.Success(
                    port = port,
                    deviceReply = finalReply,
                    targetIp = detectedIp
                )
            }
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbTriggerResult.Failure(errMsg)
        }
    }

    /**
     * Memulakan servis Shizuku pada peranti sasaran melalui skrip `start.sh` atau `libshizuku.so`.
     */
    suspend fun startShizuku(
        target: AdbUsbTarget,
        onLog: (String) -> Unit
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        try {
            withAdbSession(target, onLog) { session ->
                onLog(context.getString(R.string.log_shizuku_start))
                val script =
                    "if [ -f /sdcard/Android/data/moe.shizuku.privileged.api/start.sh ]; then " +
                        "sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh 2>&1; " +
                        "else " +
                        "APK=\$(pm path moe.shizuku.privileged.api 2>/dev/null | head -n 1 | cut -d: -f2 | tr -d '\\r'); " +
                        "if [ -z \"\$APK\" ]; then echo ERR_SHIZUKU_NOT_INSTALLED; " +
                        "else " +
                        "DIR=\$(dirname \"\$APK\"); " +
                        "BIN=\$(find \"\$DIR/lib\" -name 'libshizuku.so' 2>/dev/null | head -n 1); " +
                        "if [ -n \"\$BIN\" ]; then \"\$BIN\" 2>&1; else echo ERR_SHIZUKU_BIN_NOT_FOUND; fi; " +
                        "fi; fi"

                val output = session.runShell(script, timeoutMs = 18_000).trim()
                when {
                    output.contains("ERR_SHIZUKU_NOT_INSTALLED") -> {
                        val msg = context.getString(R.string.err_shizuku_not_installed)
                        onLog(context.getString(R.string.log_error_prefix, msg))
                        AdbCommandResult.Failure(msg)
                    }

                    output.contains("ERR_SHIZUKU_BIN_NOT_FOUND") -> {
                        val msg = context.getString(R.string.err_shizuku_bin_missing)
                        onLog(context.getString(R.string.log_error_prefix, msg))
                        AdbCommandResult.Failure(msg)
                    }

                    output.contains("Permission denied", ignoreCase = true) ||
                        output.contains("Exception", ignoreCase = true) ||
                        output.contains("Failure", ignoreCase = true) -> {
                        onLog(context.getString(R.string.log_error_prefix, output))
                        AdbCommandResult.Failure(output)
                    }

                    else -> {
                        val summary = output.ifBlank { context.getString(R.string.log_shizuku_ok) }
                        onLog(context.getString(R.string.log_shizuku_ok))
                        AdbCommandResult.Success(summary)
                    }
                }
            }
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbCommandResult.Failure(errMsg)
        }
    }

    /**
     * Memberikan kebenaran khas ADB (`pm grant` atau `appops set` bagi PACKAGE_USAGE_STATS)
     * kepada pakej sasaran tanpa perlukan Shizuku.
     */
    suspend fun grantPermission(
        target: AdbUsbTarget,
        packageName: String,
        permission: String,
        onLog: (String) -> Unit
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        val cleanPkg = packageName.trim()
        val cleanPerm = permission.trim()
        if (!SAFE_IDENTIFIER_REGEX.matches(cleanPkg) || !cleanPkg.contains(".")) {
            val msg = context.getString(R.string.err_invalid_package)
            return@withContext AdbCommandResult.Failure(msg)
        }
        if (!SAFE_IDENTIFIER_REGEX.matches(cleanPerm)) {
            val msg = context.getString(R.string.err_invalid_permission)
            return@withContext AdbCommandResult.Failure(msg)
        }

        try {
            withAdbSession(target, onLog) { session ->
                onLog(context.getString(R.string.log_grant_start, cleanPerm, cleanPkg))

                val cmd = if (cleanPerm == "android.permission.PACKAGE_USAGE_STATS") {
                    "appops set $cleanPkg GET_USAGE_STATS allow 2>&1 && echo OK_GRANTED"
                } else {
                    "pm grant $cleanPkg $cleanPerm 2>&1 && echo OK_GRANTED"
                }

                val output = session.runShell(cmd, timeoutMs = SHELL_TIMEOUT_MS).trim()
                if (output.contains("OK_GRANTED") &&
                    !output.contains("Exception", ignoreCase = true) &&
                    !output.contains("Unknown package", ignoreCase = true) &&
                    !output.contains("not a changeable permission", ignoreCase = true)
                ) {
                    val okMsg = context.getString(R.string.log_grant_ok, cleanPerm, cleanPkg)
                    onLog(okMsg)
                    AdbCommandResult.Success(okMsg)
                } else {
                    val cleanErr = output.replace("OK_GRANTED", "").trim()
                        .ifBlank { "pm grant gagal untuk $cleanPkg" }
                    onLog(context.getString(R.string.log_error_prefix, cleanErr))
                    AdbCommandResult.Failure(cleanErr)
                }
            }
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbCommandResult.Failure(errMsg)
        }
    }

    /**
     * Menghantar fail APK melalui protokol ADB SYNC ke `/data/local/tmp/`,
     * memasangnya guna `pm install -r -t`, dan memadam fail sementara selepas selesai.
     */
    suspend fun installApk(
        target: AdbUsbTarget,
        apkFileName: String,
        apkStream: InputStream,
        totalBytes: Long,
        onProgress: (bytesSent: Long, totalBytes: Long, installing: Boolean) -> Unit,
        onLog: (String) -> Unit
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        try {
            withAdbSession(target, onLog) { session ->
                onLog(context.getString(R.string.log_apk_push_start, apkFileName))
                session.pushFileViaSync(
                    inputStream = apkStream,
                    totalBytes = totalBytes,
                    remotePath = REMOTE_TMP_APK_PATH,
                    onProgress = { sent, total -> onProgress(sent, total, false) }
                )

                onLog(context.getString(R.string.log_apk_installing))
                onProgress(totalBytes.coerceAtLeast(1L), totalBytes.coerceAtLeast(1L), true)

                val installOutput = try {
                    session.runShell(
                        command = "pm install -r -t $REMOTE_TMP_APK_PATH 2>&1",
                        timeoutMs = INSTALL_TIMEOUT_MS
                    ).trim()
                } finally {
                    runCatching {
                        session.runShell("rm -f $REMOTE_TMP_APK_PATH", timeoutMs = 4_000)
                    }
                }

                if (installOutput.contains("Success", ignoreCase = true)) {
                    val okMsg = context.getString(R.string.log_apk_install_ok, apkFileName)
                    onLog(okMsg)
                    AdbCommandResult.Success(okMsg)
                } else {
                    val err = installOutput.ifBlank { "pm install tidak memulangkan Success." }
                    onLog(context.getString(R.string.log_error_prefix, err))
                    AdbCommandResult.Failure(err)
                }
            }
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbCommandResult.Failure(errMsg)
        }
    }

    /**
     * Menghantar arahan but semula terus melalui saluran rasmi ADB `reboot:`.
     */
    suspend fun rebootDevice(
        target: AdbUsbTarget,
        mode: RebootMode,
        onLog: (String) -> Unit
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        try {
            withAdbSession(target, onLog) { session ->
                onLog(context.getString(R.string.log_reboot_start, mode.adbDestination))
                val localId = session.nextStreamId()
                session.sendPacket(AdbProtocol.buildOpenPacket(localId, mode.adbDestination))

                // Peranti biasanya terus terputus USB sebaik menerima arahan reboot
                runCatching {
                    session.readMessage(timeoutMs = 2_000)
                }

                val okMsg = context.getString(R.string.log_reboot_ok, mode.adbDestination)
                onLog(okMsg)
                AdbCommandResult.Success(okMsg)
            }
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbCommandResult.Failure(errMsg)
        }
    }

    // =========================================================================
    // Pengurusan Sesi ADB & I/O USB Dalaman
    // =========================================================================

    private fun <T> withAdbSession(
        target: AdbUsbTarget,
        onLog: (String) -> Unit,
        block: (AdbSession) -> T
    ): T {
        if (!usbManager.hasPermission(target.device)) {
            throw IOException(context.getString(R.string.log_usb_perm_denied))
        }

        val connection = usbManager.openDevice(target.device)
            ?: throw IOException("Tidak dapat membuka sambungan UsbDevice.")

        var interfaceClaimed = false
        try {
            interfaceClaimed = connection.claimInterface(target.usbInterface, true)
            if (!interfaceClaimed) {
                throw IOException("Gagal menuntut antaramuka USB ADB.")
            }

            onLog(context.getString(R.string.log_usb_open_ok))

            keyManager.getOrCreateKeyPair()
            onLog(context.getString(R.string.log_rsa_ready))

            val session = AdbSession(connection, target.endpointIn, target.endpointOut)

            // 1. Hantar CNXN
            session.sendPacket(AdbProtocol.buildConnectPacket())

            // 2. Proses Handshake & AUTH RSA
            var sentSignature = false
            var sentPublicKey = false
            var connectedBanner: String? = null
            var readTimeout = IO_TIMEOUT_MS
            var attempts = 0

            while (connectedBanner == null && attempts < 20) {
                attempts++
                val msg = session.readMessage(readTimeout)
                    ?: throw IOException("Tamat masa menunggu balasan handshake ADB daripada peranti sasaran.")

                when (msg.command) {
                    AdbProtocol.A_CNXN -> {
                        val remoteMaxData = msg.arg1.coerceAtLeast(4096)
                        session.effectiveMaxData = minOf(AdbProtocol.CONNECT_MAXDATA, remoteMaxData)
                        connectedBanner = msg.payloadAsUtf8().ifBlank { "ADB Device" }
                        onLog(context.getString(R.string.log_cnxn_ok, connectedBanner))
                    }

                    AdbProtocol.A_AUTH -> {
                        if (msg.arg0 == AdbProtocol.AUTH_TYPE_TOKEN) {
                            if (!sentSignature) {
                                sentSignature = true
                                onLog(context.getString(R.string.log_auth_sign))
                                val signature = keyManager.signToken(msg.payload)
                                session.sendPacket(
                                    AdbProtocol.buildAuthPacket(AdbProtocol.AUTH_TYPE_SIGNATURE, signature)
                                )
                            } else if (!sentPublicKey) {
                                sentPublicKey = true
                                onLog(context.getString(R.string.log_auth_pubkey))
                                val pubKeyPayload = keyManager.getAdbPublicKeyPayload()
                                session.sendPacket(
                                    AdbProtocol.buildAuthPacket(AdbProtocol.AUTH_TYPE_RSAPUBLICKEY, pubKeyPayload)
                                )
                                readTimeout = AUTH_APPROVAL_TIMEOUT_MS
                            } else {
                                throw IOException("Pengesahan RSA ditolak oleh peranti sasaran.")
                            }
                        }
                    }

                    else -> {
                        // Abaikan paket sisa sesi terdahulu semasa menunggu CNXN
                    }
                }
            }

            if (connectedBanner == null) {
                throw IOException("Gagal melengkapkan handshake ADB.")
            }

            return block(session)
        } finally {
            if (interfaceClaimed) {
                runCatching { connection.releaseInterface(target.usbInterface) }
            }
            runCatching { connection.close() }
        }
    }

    private inner class AdbSession(
        private val connection: UsbDeviceConnection,
        private val epIn: UsbEndpoint,
        private val epOut: UsbEndpoint
    ) {
        private var streamCounter = 0
        var effectiveMaxData: Int = 4096

        fun nextStreamId(): Int {
            streamCounter++
            return streamCounter
        }

        fun sendPacket(packet: Pair<ByteArray, ByteArray>) {
            val (header, payload) = packet
            writeFully(header)
            if (payload.isNotEmpty()) {
                writeFully(payload)
            }
        }

        fun runShell(command: String, timeoutMs: Int = SHELL_TIMEOUT_MS): String {
            val localId = nextStreamId()
            sendPacket(AdbProtocol.buildOpenPacket(localId, "shell:$command"))

            var remoteId = 0
            val out = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs

            while (true) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) {
                    throw IOException("Tamat masa arahan shell ADB.")
                }

                val msg = readMessage(remaining) ?: break
                if (msg.arg1 != localId && msg.command != AdbProtocol.A_CLSE) {
                    continue
                }

                when (msg.command) {
                    AdbProtocol.A_OKAY -> {
                        if (msg.arg1 == localId) {
                            remoteId = msg.arg0
                        }
                    }

                    AdbProtocol.A_WRTE -> {
                        if (msg.arg1 == localId) {
                            remoteId = msg.arg0
                            if (msg.payload.isNotEmpty()) {
                                out.append(msg.payload.toString(Charsets.UTF_8))
                            }
                            sendPacket(AdbProtocol.buildOkayPacket(localId, remoteId))
                        }
                    }

                    AdbProtocol.A_CLSE -> {
                        if (msg.arg1 == localId) {
                            if (msg.arg0 != 0) {
                                runCatching { sendPacket(AdbProtocol.buildClosePacket(localId, msg.arg0)) }
                            }
                            break
                        }
                    }
                }
            }

            return out.toString()
        }

        fun pushFileViaSync(
            inputStream: InputStream,
            totalBytes: Long,
            remotePath: String,
            onProgress: (bytesSent: Long, totalBytes: Long) -> Unit
        ) {
            val localId = nextStreamId()
            sendPacket(AdbProtocol.buildOpenPacket(localId, "sync:"))

            // Tunggu OKAY pembukaan saluran sync:
            val remoteId = waitForStreamOkay(localId, IO_TIMEOUT_MS)

            try {
                // 1. Hantar SEND "<remotePath>,33188"
                val sendPayload = AdbProtocol.buildSyncSendPayload(remotePath)
                sendWriteAndWaitOkay(localId, remoteId, sendPayload)

                // 2. Hantar ketulan DATA (<= 64 KB dan muat dalam satu WRTE maxdata)
                val chunkLimit = minOf(AdbProtocol.SYNC_DATA_MAX, effectiveMaxData - 8).coerceAtLeast(1024)
                val buffer = ByteArray(chunkLimit)
                var totalSent = 0L

                while (true) {
                    val readCount = inputStream.read(buffer)
                    if (readCount <= 0) break

                    val dataPayload = AdbProtocol.buildSyncDataPayload(buffer, readCount)
                    sendWriteAndWaitOkay(localId, remoteId, dataPayload)

                    totalSent += readCount
                    onProgress(totalSent, totalBytes)
                }

                // 3. Hantar DONE + masa semasa & tunggu balasan SYNC OKAY / FAIL
                val nowSeconds = (System.currentTimeMillis() / 1000L).toInt()
                val donePayload = AdbProtocol.buildSyncDonePayload(nowSeconds)
                sendPacket(AdbProtocol.buildWritePacket(localId, remoteId, donePayload))

                waitForSyncCompletion(localId, remoteId)
            } finally {
                runCatching { sendPacket(AdbProtocol.buildClosePacket(localId, remoteId)) }
            }
        }

        private fun waitForStreamOkay(localId: Int, timeoutMs: Int): Int {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (true) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) throw IOException("Tamat masa membuka saluran ADB.")

                val msg = readMessage(remaining)
                    ?: throw IOException("Sambungan USB terputus semasa membuka saluran ADB.")

                when (msg.command) {
                    AdbProtocol.A_OKAY -> {
                        if (msg.arg1 == localId) return msg.arg0
                    }

                    AdbProtocol.A_CLSE -> {
                        if (msg.arg1 == localId) {
                            throw IOException("Peranti sasaran menolak pembukaan saluran ADB.")
                        }
                    }
                }
            }
        }

        private fun sendWriteAndWaitOkay(localId: Int, remoteId: Int, data: ByteArray) {
            sendPacket(AdbProtocol.buildWritePacket(localId, remoteId, data))
            val deadline = System.currentTimeMillis() + IO_TIMEOUT_MS

            while (true) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) throw IOException("Tamat masa menunggu pengesahan WRTE USB.")

                val msg = readMessage(remaining)
                    ?: throw IOException("Sambungan USB terputus semasa menghantar fail APK.")

                when (msg.command) {
                    AdbProtocol.A_OKAY -> {
                        if (msg.arg1 == localId) return
                    }

                    AdbProtocol.A_WRTE -> {
                        if (msg.arg1 == localId) {
                            runCatching { sendPacket(AdbProtocol.buildOkayPacket(localId, remoteId)) }
                            parseSyncReplyOrThrow(msg.payload)
                        }
                    }

                    AdbProtocol.A_CLSE -> {
                        if (msg.arg1 == localId) {
                            throw IOException("Saluran SYNC ditutup lebih awal oleh peranti sasaran.")
                        }
                    }
                }
            }
        }

        private fun waitForSyncCompletion(localId: Int, remoteId: Int) {
            val deadline = System.currentTimeMillis() + 15_000
            while (true) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) throw IOException("Tamat masa menunggu pengesahan akhir ADB SYNC.")

                val msg = readMessage(remaining)
                    ?: throw IOException("Sambungan terputus semasa melengkapkan muat naik APK.")

                when (msg.command) {
                    AdbProtocol.A_OKAY -> {
                        // Pengesahan aliran WRTE untuk paket DONE — teruskan tunggu balasan WRTE SYNC OKAY
                    }

                    AdbProtocol.A_WRTE -> {
                        if (msg.arg1 == localId) {
                            runCatching { sendPacket(AdbProtocol.buildOkayPacket(localId, remoteId)) }
                            if (parseSyncReplyOrThrow(msg.payload)) {
                                return
                            }
                        }
                    }

                    AdbProtocol.A_CLSE -> {
                        if (msg.arg1 == localId) {
                            throw IOException("Saluran SYNC ditutup sebelum pengesahan OKAY diterima.")
                        }
                    }
                }
            }
        }

        private fun parseSyncReplyOrThrow(payload: ByteArray): Boolean {
            if (payload.size < 4) return false
            val id = String(payload, 0, 4, Charsets.US_ASCII)
            return when (id) {
                AdbProtocol.SYNC_ID_OKAY -> true
                AdbProtocol.SYNC_ID_FAIL -> {
                    val errText = if (payload.size >= 8) {
                        val len = ByteBuffer.wrap(payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        val safeLen = len.coerceIn(0, payload.size - 8)
                        String(payload, 8, safeLen, Charsets.UTF_8).trim()
                    } else {
                        "ADB SYNC FAIL"
                    }
                    throw IOException("Gagal muat naik fail (SYNC): $errText")
                }

                else -> false
            }
        }

        private fun writeFully(data: ByteArray) {
            var offset = 0
            val maxChunk = minOf(epOut.maxPacketSize.coerceAtLeast(64) * 16, MAX_USB_BULK_CHUNK)
            while (offset < data.size) {
                val chunkSize = minOf(data.size - offset, maxChunk)
                val slice = if (offset == 0 && chunkSize == data.size) {
                    data
                } else {
                    data.copyOfRange(offset, offset + chunkSize)
                }
                val written = connection.bulkTransfer(epOut, slice, slice.size, IO_TIMEOUT_MS)
                if (written <= 0) {
                    throw IOException("Gagal menghantar data USB (kod: $written).")
                }
                offset += written
            }
        }

        fun readMessage(timeoutMs: Int): AdbProtocol.AdbMessage? {
            val headerBuf = readExact(AdbProtocol.HEADER_LENGTH, timeoutMs) ?: return null
            val headerMsg = AdbProtocol.parseHeader(headerBuf)
            if (!headerMsg.isValidHeader()) {
                throw IOException("Header paket ADB tidak sah (magic mismatch).")
            }

            val payload = if (headerMsg.dataLength > 0) {
                readExact(headerMsg.dataLength, IO_TIMEOUT_MS)
                    ?: throw IOException("Gagal membaca payload ADB (${headerMsg.dataLength} bait).")
            } else {
                ByteArray(0)
            }

            return headerMsg.copy(payload = payload)
        }

        private fun readExact(length: Int, timeoutMs: Int): ByteArray? {
            val result = ByteArray(length)
            var offset = 0
            val deadline = System.currentTimeMillis() + timeoutMs
            val maxPacket = minOf(epIn.maxPacketSize.coerceAtLeast(64) * 16, MAX_USB_BULK_CHUNK)

            while (offset < length) {
                val remainingTime = (deadline - System.currentTimeMillis()).toInt()
                if (remainingTime <= 0) {
                    return if (offset == 0) null else throw IOException("Tamat masa membaca data USB.")
                }

                val toRead = minOf(length - offset, maxPacket)
                val temp = ByteArray(toRead)
                val read = connection.bulkTransfer(epIn, temp, toRead, remainingTime)

                if (read < 0) return null
                if (read == 0) continue

                System.arraycopy(temp, 0, result, offset, read)
                offset += read
            }
            return result
        }
    }

    private fun extractLanIp(rawOutput: String): String? {
        val candidates = mutableListOf<String>()
        IP_ROUTE_SRC_REGEX.findAll(rawOutput).forEach { candidates.add(it.groupValues[1]) }
        IP_ADDR_INET_REGEX.findAll(rawOutput).forEach { candidates.add(it.groupValues[1]) }

        val valid = candidates.distinct().filter { ip -> isValidNonLoopbackIpv4(ip) }
        if (valid.isEmpty()) return null

        // Utamakan julat Wi-Fi/LAN peribadi dahulu (192.168.x.x, 10.x.x.x, 172.16-31.x.x)
        return valid.firstOrNull { ip ->
            ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")
        } ?: valid.first()
    }

    private fun isValidNonLoopbackIpv4(ip: String): Boolean {
        if (ip.startsWith("127.") || ip.startsWith("0.") || ip.startsWith("169.254.")) return false
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }
    }

    private fun buildDisplayName(device: UsbDevice): String {
        val manufacturer = runCatching { device.manufacturerName?.trim() }.getOrNull().orEmpty()
        val product = runCatching { device.productName?.trim() }.getOrNull().orEmpty()
        return when {
            manufacturer.isNotEmpty() && product.isNotEmpty() -> {
                if (product.startsWith(manufacturer, ignoreCase = true)) product else "$manufacturer $product"
            }
            product.isNotEmpty() -> product
            manufacturer.isNotEmpty() -> manufacturer
            else -> "Android USB (%04X:%04X)".format(device.vendorId, device.productId)
        }
    }
}
