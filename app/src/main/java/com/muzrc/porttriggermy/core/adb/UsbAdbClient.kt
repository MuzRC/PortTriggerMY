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
    data class Success(val port: Int, val deviceReply: String) : AdbTriggerResult()
    data class Failure(val reason: String) : AdbTriggerResult()
}

/**
 * Klien USB OTG ADB Host natif menggunakan Android UsbManager API.
 * Fokus khusus: handshake CNXN/AUTH dan tembak arahan `tcpip:<port>`.
 */
class UsbAdbClient(
    private val context: Context,
    private val keyManager: AdbKeyManager
) {
    private val usbManager: UsbManager =
        context.getSystemService(Context.USB_SERVICE) as UsbManager

    companion object {
        private const val IO_TIMEOUT_MS = 5_000
        private const val AUTH_APPROVAL_TIMEOUT_MS = 60_000
        private const val POST_OPEN_TIMEOUT_MS = 4_000
        private const val LOCAL_STREAM_ID = 1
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
     * Membuka saluran USB, menyempurnakan handshake ADB + AUTH RSA, dan menghantar arahan `tcpip:<port>`.
     */
    suspend fun triggerTcpIp(
        target: AdbUsbTarget,
        port: Int,
        onLog: (String) -> Unit
    ): AdbTriggerResult = withContext(Dispatchers.IO) {
        if (!usbManager.hasPermission(target.device)) {
            val msg = context.getString(R.string.log_usb_perm_denied)
            onLog(msg)
            return@withContext AdbTriggerResult.Failure(msg)
        }

        val connection = usbManager.openDevice(target.device)
            ?: return@withContext AdbTriggerResult.Failure("Tidak dapat membuka sambungan UsbDevice.")

        var interfaceClaimed = false
        try {
            interfaceClaimed = connection.claimInterface(target.usbInterface, true)
            if (!interfaceClaimed) {
                return@withContext AdbTriggerResult.Failure("Gagal menuntut antaramuka USB ADB.")
            }

            onLog(context.getString(R.string.log_usb_open_ok))

            // Pastikan pasangan kunci RSA 2048-bit tersedia
            keyManager.getOrCreateKeyPair()
            onLog(context.getString(R.string.log_rsa_ready))

            // 1. Hantar paket CNXN
            sendPacket(connection, target.endpointOut, AdbProtocol.buildConnectPacket())

            // 2. Proses Handshake & AUTH
            var sentSignature = false
            var sentPublicKey = false
            var connectedBanner: String? = null
            var readTimeout = IO_TIMEOUT_MS
            var attempts = 0

            while (connectedBanner == null && attempts < 20) {
                attempts++
                val msg = readMessage(connection, target.endpointIn, readTimeout)
                    ?: throw IOException("Tamat masa menunggu balasan handshake ADB daripada peranti sasaran.")

                when (msg.command) {
                    AdbProtocol.A_CNXN -> {
                        connectedBanner = msg.payloadAsUtf8().ifBlank { "ADB Device" }
                        onLog(context.getString(R.string.log_cnxn_ok, connectedBanner))
                    }

                    AdbProtocol.A_AUTH -> {
                        if (msg.arg0 == AdbProtocol.AUTH_TYPE_TOKEN) {
                            if (!sentSignature) {
                                sentSignature = true
                                onLog(context.getString(R.string.log_auth_sign))
                                val signature = keyManager.signToken(msg.payload)
                                sendPacket(
                                    connection,
                                    target.endpointOut,
                                    AdbProtocol.buildAuthPacket(AdbProtocol.AUTH_TYPE_SIGNATURE, signature)
                                )
                            } else if (!sentPublicKey) {
                                sentPublicKey = true
                                onLog(context.getString(R.string.log_auth_pubkey))
                                val pubKeyPayload = keyManager.getAdbPublicKeyPayload()
                                sendPacket(
                                    connection,
                                    target.endpointOut,
                                    AdbProtocol.buildAuthPacket(AdbProtocol.AUTH_TYPE_RSAPUBLICKEY, pubKeyPayload)
                                )
                                // Beri masa sehingga 60 saat untuk pengguna tekan OK di skrin Android sasaran
                                readTimeout = AUTH_APPROVAL_TIMEOUT_MS
                            } else {
                                throw IOException("Pengesahan RSA ditolak oleh peranti sasaran.")
                            }
                        }
                    }

                    else -> {
                        // Abaikan paket sisa daripada sesi terdahulu semasa menunggu CNXN
                    }
                }
            }

            if (connectedBanner == null) {
                throw IOException("Gagal melengkapkan handshake ADB.")
            }

            // 3. Hantar arahan OPEN tcpip:<port>
            onLog(context.getString(R.string.log_send_tcpip, port))
            sendPacket(
                connection,
                target.endpointOut,
                AdbProtocol.buildOpenPacket(LOCAL_STREAM_ID, "tcpip:$port")
            )

            // 4. Tunggu OKAY / WRTE daripada adbd (peranti biasanya terus restart adbd ke mod TCP)
            var gotOkay = false
            val replyBuilder = StringBuilder()

            for (step in 0 until 8) {
                val msg = readMessage(connection, target.endpointIn, POST_OPEN_TIMEOUT_MS)
                if (msg == null) {
                    // Jika sudah terima OKAY atau WRTE dan kabel/adbd terus terputus, itu tanda adbd sedang restart ke TCP!
                    if (gotOkay || replyBuilder.isNotEmpty()) break
                    throw IOException("Tiada jawapan daripada peranti selepas menghantar tcpip:$port.")
                }

                when (msg.command) {
                    AdbProtocol.A_OKAY -> {
                        if (msg.arg1 == LOCAL_STREAM_ID) {
                            gotOkay = true
                        }
                    }

                    AdbProtocol.A_WRTE -> {
                        if (msg.arg1 == LOCAL_STREAM_ID) {
                            gotOkay = true
                            val chunk = msg.payloadAsUtf8()
                            if (chunk.isNotEmpty()) {
                                if (replyBuilder.isNotEmpty()) replyBuilder.append(" ")
                                replyBuilder.append(chunk)
                            }
                            runCatching {
                                sendPacket(
                                    connection,
                                    target.endpointOut,
                                    AdbProtocol.buildOkayPacket(LOCAL_STREAM_ID, msg.arg0)
                                )
                            }
                        }
                    }

                    AdbProtocol.A_CLSE -> {
                        if (msg.arg1 == LOCAL_STREAM_ID) {
                            runCatching {
                                sendPacket(
                                    connection,
                                    target.endpointOut,
                                    AdbProtocol.buildClosePacket(LOCAL_STREAM_ID, msg.arg0)
                                )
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
            AdbTriggerResult.Success(port = port, deviceReply = finalReply)
        } catch (e: Exception) {
            val errMsg = e.message ?: e.javaClass.simpleName
            onLog(context.getString(R.string.log_error_prefix, errMsg))
            AdbTriggerResult.Failure(errMsg)
        } finally {
            if (interfaceClaimed) {
                runCatching { connection.releaseInterface(target.usbInterface) }
            }
            runCatching { connection.close() }
        }
    }

    private fun sendPacket(
        connection: UsbDeviceConnection,
        epOut: UsbEndpoint,
        packet: Pair<ByteArray, ByteArray>
    ) {
        val (header, payload) = packet
        writeFully(connection, epOut, header)
        if (payload.isNotEmpty()) {
            writeFully(connection, epOut, payload)
        }
    }

    private fun writeFully(
        connection: UsbDeviceConnection,
        epOut: UsbEndpoint,
        data: ByteArray
    ) {
        var offset = 0
        val maxChunk = epOut.maxPacketSize.coerceAtLeast(64)
        while (offset < data.size) {
            val chunkSize = minOf(data.size - offset, maxChunk * 16)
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

    private fun readMessage(
        connection: UsbDeviceConnection,
        epIn: UsbEndpoint,
        timeoutMs: Int
    ): AdbProtocol.AdbMessage? {
        val headerBuf = readExact(connection, epIn, AdbProtocol.HEADER_LENGTH, timeoutMs)
            ?: return null

        val headerMsg = AdbProtocol.parseHeader(headerBuf)
        if (!headerMsg.isValidHeader()) {
            throw IOException("Header paket ADB tidak sah (magic mismatch).")
        }

        val payload = if (headerMsg.dataLength > 0) {
            readExact(connection, epIn, headerMsg.dataLength, IO_TIMEOUT_MS)
                ?: throw IOException("Gagal membaca payload ADB (${headerMsg.dataLength} bait).")
        } else {
            ByteArray(0)
        }

        return headerMsg.copy(payload = payload)
    }

    private fun readExact(
        connection: UsbDeviceConnection,
        epIn: UsbEndpoint,
        length: Int,
        timeoutMs: Int
    ): ByteArray? {
        val result = ByteArray(length)
        var offset = 0
        val deadline = System.currentTimeMillis() + timeoutMs
        val maxPacket = epIn.maxPacketSize.coerceAtLeast(64)

        while (offset < length) {
            val remainingTime = (deadline - System.currentTimeMillis()).toInt()
            if (remainingTime <= 0) {
                return if (offset == 0) null else throw IOException("Tamat masa membaca data USB.")
            }

            val toRead = minOf(length - offset, maxPacket * 16)
            val temp = ByteArray(toRead)
            val read = connection.bulkTransfer(epIn, temp, toRead, remainingTime)

            if (read < 0) {
                return null
            }
            if (read == 0) {
                // Paket panjang sifar (ZLP) — teruskan membaca selagi belum tamat masa
                continue
            }

            System.arraycopy(temp, 0, result, offset, read)
            offset += read
        }

        return result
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
