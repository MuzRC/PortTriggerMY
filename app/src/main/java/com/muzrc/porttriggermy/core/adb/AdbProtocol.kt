package com.muzrc.porttriggermy.core.adb

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Mod but semula peranti melalui saluran rasmi ADB `reboot:`.
 */
enum class RebootMode(val adbDestination: String) {
    SYSTEM("reboot:"),
    RECOVERY("reboot:recovery"),
    BOOTLOADER("reboot:bootloader")
}

/**
 * Definisi pemalar dan pembina/penghurai paket protokol USB ADB (versi 1.0)
 * termasuk sokongan aliran WRTE, protokol SYNC (hantar APK), dan arahan Reboot.
 */
object AdbProtocol {

    const val HEADER_LENGTH = 24
    const val MAX_PAYLOAD_SAFE = 1024 * 1024 // 1 MB had keselamatan memori

    // Pemalar arahan ADB (little-endian ASCII)
    const val A_SYNC = 0x434e5953
    const val A_CNXN = 0x4e584e43
    const val A_OPEN = 0x4e45504f
    const val A_OKAY = 0x59414b4f
    const val A_CLSE = 0x45534c43
    const val A_WRTE = 0x45545257
    const val A_AUTH = 0x48545541

    // Versi protokol dan saiz data maksimum (dirunding dengan peranti sasaran semasa CNXN)
    const val A_VERSION = 0x01000000
    const val CONNECT_MAXDATA = 256 * 1024

    // Jenis AUTH
    const val AUTH_TYPE_TOKEN = 1
    const val AUTH_TYPE_SIGNATURE = 2
    const val AUTH_TYPE_RSAPUBLICKEY = 3

    // Antaramuka USB rasmi ADB
    const val USB_CLASS_ADB = 0xFF
    const val USB_SUBCLASS_ADB = 0x42
    const val USB_PROTOCOL_ADB = 0x01

    // Sub-arahan protokol ADB SYNC (4-bait ASCII)
    const val SYNC_ID_SEND = "SEND"
    const val SYNC_ID_DATA = "DATA"
    const val SYNC_ID_DONE = "DONE"
    const val SYNC_ID_OKAY = "OKAY"
    const val SYNC_ID_FAIL = "FAIL"
    const val SYNC_DATA_MAX = 64 * 1024 // 64 KB maksimum standard ADB SYNC

    data class AdbMessage(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val dataLength: Int,
        val dataChecksum: Int,
        val magic: Int,
        val payload: ByteArray = ByteArray(0)
    ) {
        fun isValidHeader(): Boolean {
            return magic == (command xor -1) && dataLength in 0..MAX_PAYLOAD_SAFE
        }

        fun payloadAsUtf8(): String {
            if (payload.isEmpty()) return ""
            return payload.toString(Charsets.UTF_8).trimEnd('\u0000', '\r', '\n', ' ')
        }

        fun commandName(): String = when (command) {
            A_SYNC -> "SYNC"
            A_CNXN -> "CNXN"
            A_OPEN -> "OPEN"
            A_OKAY -> "OKAY"
            A_CLSE -> "CLSE"
            A_WRTE -> "WRTE"
            A_AUTH -> "AUTH"
            else -> "0x%08X".format(command)
        }
    }

    fun calculateChecksum(payload: ByteArray): Int {
        var sum = 0
        for (b in payload) {
            sum += (b.toInt() and 0xFF)
        }
        return sum
    }

    fun buildHeader(command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(command)
        buffer.putInt(arg0)
        buffer.putInt(arg1)
        buffer.putInt(payload.size)
        buffer.putInt(calculateChecksum(payload))
        buffer.putInt(command xor -1)
        return buffer.array()
    }

    fun parseHeader(headerBytes: ByteArray): AdbMessage {
        require(headerBytes.size >= HEADER_LENGTH) { "Saiz header ADB tidak lengkap" }
        val buffer = ByteBuffer.wrap(headerBytes, 0, HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val dataLength = buffer.int
        val dataChecksum = buffer.int
        val magic = buffer.int
        return AdbMessage(
            command = command,
            arg0 = arg0,
            arg1 = arg1,
            dataLength = dataLength,
            dataChecksum = dataChecksum,
            magic = magic
        )
    }

    fun buildConnectPacket(): Pair<ByteArray, ByteArray> {
        val payload = "host::\u0000".toByteArray(Charsets.UTF_8)
        val header = buildHeader(A_CNXN, A_VERSION, CONNECT_MAXDATA, payload)
        return header to payload
    }

    fun buildAuthPacket(authType: Int, data: ByteArray): Pair<ByteArray, ByteArray> {
        val header = buildHeader(A_AUTH, authType, 0, data)
        return header to data
    }

    fun buildOpenPacket(localId: Int, destination: String): Pair<ByteArray, ByteArray> {
        val payload = "$destination\u0000".toByteArray(Charsets.UTF_8)
        val header = buildHeader(A_OPEN, localId, 0, payload)
        return header to payload
    }

    fun buildWritePacket(localId: Int, remoteId: Int, data: ByteArray): Pair<ByteArray, ByteArray> {
        val header = buildHeader(A_WRTE, localId, remoteId, data)
        return header to data
    }

    fun buildOkayPacket(localId: Int, remoteId: Int): Pair<ByteArray, ByteArray> {
        val header = buildHeader(A_OKAY, localId, remoteId)
        return header to ByteArray(0)
    }

    fun buildClosePacket(localId: Int, remoteId: Int): Pair<ByteArray, ByteArray> {
        val header = buildHeader(A_CLSE, localId, remoteId)
        return header to ByteArray(0)
    }

    /**
     * Membina payload arahan SYNC `SEND` ("SEND" + panjang + "<laluan>,<mod>").
     * Mod 33188 = 0100644 (fail biasa rw-r--r--).
     */
    fun buildSyncSendPayload(remotePath: String, unixMode: Int = 33188): ByteArray {
        val spec = "$remotePath,$unixMode".toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(8 + spec.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SYNC_ID_SEND.toByteArray(Charsets.US_ASCII))
        buf.putInt(spec.size)
        buf.put(spec)
        return buf.array()
    }

    /**
     * Membina payload ketulan SYNC `DATA` ("DATA" + panjang + bait data).
     */
    fun buildSyncDataPayload(source: ByteArray, length: Int): ByteArray {
        val buf = ByteBuffer.allocate(8 + length).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SYNC_ID_DATA.toByteArray(Charsets.US_ASCII))
        buf.putInt(length)
        buf.put(source, 0, length)
        return buf.array()
    }

    /**
     * Membina payload penutup SYNC `DONE` ("DONE" + cap masa Unix dalam saat).
     */
    fun buildSyncDonePayload(mtimeSeconds: Int): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SYNC_ID_DONE.toByteArray(Charsets.US_ASCII))
        buf.putInt(mtimeSeconds)
        return buf.array()
    }
}
