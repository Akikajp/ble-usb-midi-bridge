package com.example.blemidiusbbridge.midi

import android.media.midi.MidiReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface BleConnectionState {
    data object Idle : BleConnectionState
    data class Advertising(val deviceName: String) : BleConnectionState
    data class Connected(val deviceAddress: String, val deviceName: String?) : BleConnectionState
    data class Error(val message: String) : BleConnectionState
}

sealed interface UsbMidiPortState {
    data object WaitingForUsb : UsbMidiPortState
    data class ServiceBound(val hostOpenCount: Int) : UsbMidiPortState
}

data class MidiLogEntry(
    val id: Long,
    val timestamp: String,
    val rawBleHex: String,
    val pureMidiHex: String,
    val summary: String,
    val sentToUsb: Boolean
)

data class MidiBridgeUiState(
    val bleState: BleConnectionState = BleConnectionState.Idle,
    val usbPortState: UsbMidiPortState = UsbMidiPortState.WaitingForUsb,
    val isBleActive: Boolean = false,
    val lastPureMidiHex: String = "-- -- --",
    val lastRawBleHex: String = "--",
    val lastMidiSummary: String = "MIDIデータ待機中",
    val forwardedPacketCount: Long = 0L,
    val logs: List<MidiLogEntry> = emptyList()
)

/**
 * BLE GATTサーバーとUSB MidiDeviceService間のリアルタイムブリッジおよびUI状態管理を行うシングルトン。
 */
object MidiBridgeRepository {

    private val _uiState = MutableStateFlow(MidiBridgeUiState())
    val uiState: StateFlow<MidiBridgeUiState> = _uiState.asStateFlow()

    @Volatile
    private var usbOutputReceiver: MidiReceiver? = null

    @Volatile
    private var logSequence = 0L

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun attachUsbReceiver(receiver: MidiReceiver?) {
        usbOutputReceiver = receiver
        _uiState.update { state ->
            state.copy(
                usbPortState = if (receiver != null) {
                    UsbMidiPortState.ServiceBound(hostOpenCount = 0)
                } else {
                    UsbMidiPortState.WaitingForUsb
                }
            )
        }
    }

    fun updateUsbHostOpenCount(openCount: Int) {
        _uiState.update { state ->
            state.copy(
                usbPortState = if (usbOutputReceiver != null) {
                    UsbMidiPortState.ServiceBound(hostOpenCount = openCount)
                } else {
                    UsbMidiPortState.WaitingForUsb
                }
            )
        }
    }

    fun setBleActive(active: Boolean) {
        _uiState.update { it.copy(isBleActive = active) }
    }

    fun updateBleState(newState: BleConnectionState) {
        _uiState.update { it.copy(bleState = newState) }
    }

    fun clearLogs() {
        _uiState.update {
            it.copy(
                lastPureMidiHex = "-- -- --",
                lastRawBleHex = "--",
                lastMidiSummary = "ログをクリアしました",
                logs = emptyList()
            )
        }
    }

    /**
     * BLE MIDIパケットをパースし、USB MIDIへリアルタイムに送信する。
     * BLEスレッド（Binderスレッド）から直接呼び出され、メインスレッドを経由せずにUSBへ即時send()する。
     */
    fun onBleMidiPacketReceived(blePacket: ByteArray) {
        if (blePacket.size < 3) return

        val pureMidiBytes = extractPureMidiBytes(blePacket)
        if (pureMidiBytes.isEmpty()) return

        val sent = sendToUsbImmediate(pureMidiBytes)

        val pureHex = pureMidiBytes.toHexString()
        val rawHex = blePacket.toHexString()
        val summary = describeMidiMessage(pureMidiBytes)
        val now = synchronized(timeFormat) { timeFormat.format(Date()) }
        val entry = MidiLogEntry(
            id = ++logSequence,
            timestamp = now,
            rawBleHex = rawHex,
            pureMidiHex = pureHex,
            summary = summary,
            sentToUsb = sent
        )

        _uiState.update { current ->
            current.copy(
                lastPureMidiHex = pureHex,
                lastRawBleHex = rawHex,
                lastMidiSummary = summary,
                forwardedPacketCount = if (sent) current.forwardedPacketCount + 1 else current.forwardedPacketCount,
                logs = (listOf(entry) + current.logs).take(50)
            )
        }
    }

    /**
     * BLE MIDIパケットから先頭2バイト（ヘッダ + タイムスタンプ）を除去し、純粋なMIDIバイト列を抽出する。
     * 1パケット内に複数のタイムスタンプ付きイベントが含まれるケース（連続するMSB=1バイト）にも対応。
     */
    fun extractPureMidiBytes(blePacket: ByteArray): ByteArray {
        if (blePacket.size < 3) return ByteArray(0)

        // 単一メッセージの高速パス: [Header, Timestamp, Status, Data1, ...]
        // 3バイト目(Status)の次がデータバイト(MSB==0)のみで構成される標準パケットなら即座にスライス返却
        var hasEmbeddedTimestamp = false
        for (i in 3 until blePacket.size - 1) {
            val current = blePacket[i].toInt() and 0xFF
            val next = blePacket[i + 1].toInt() and 0xFF
            if ((current and 0x80) != 0 && (next and 0x80) != 0) {
                hasEmbeddedTimestamp = true
                break
            }
        }
        if (!hasEmbeddedTimestamp) {
            return blePacket.copyOfRange(2, blePacket.size)
        }

        // 複数イベント連結パケットのパース（先頭Headerと各イベント直前のTimestampバイトを除外）
        val out = ArrayList<Byte>(blePacket.size - 2)
        var i = 2
        while (i < blePacket.size) {
            val b = blePacket[i].toInt() and 0xFF
            val isHighBitSet = (b and 0x80) != 0
            val nextIsHighBitSet = (i + 1 < blePacket.size) && ((blePacket[i + 1].toInt() and 0x80) != 0)
            // 次のバイトもMSB==1の場合、現在のバイトはBLE MIDIタイムスタンプ低位バイト（ただし0xF7 SysEx終了を除く）
            if (isHighBitSet && nextIsHighBitSet && b != 0xF7) {
                i++
                continue
            }
            out.add(blePacket[i])
            i++
        }
        return out.toByteArray()
    }

    private fun sendToUsbImmediate(midiBytes: ByteArray): Boolean {
        val receiver = usbOutputReceiver ?: return false
        return try {
            receiver.send(midiBytes, 0, midiBytes.size, System.nanoTime())
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun ByteArray.toHexString(): String =
        joinToString(" ") { byte -> "%02X".format(byte.toInt() and 0xFF) }

    private fun describeMidiMessage(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "Empty"
        val status = bytes[0].toInt() and 0xFF
        val messageType = status and 0xF0
        val channel = (status and 0x0F) + 1
        val d1 = if (bytes.size > 1) bytes[1].toInt() and 0xFF else 0
        val d2 = if (bytes.size > 2) bytes[2].toInt() and 0xFF else 0

        return when (messageType) {
            0x90 -> if (d2 > 0) "Note On · Ch.$channel · Note $d1 · Vel $d2" else "Note Off · Ch.$channel · Note $d1"
            0x80 -> "Note Off · Ch.$channel · Note $d1 · Vel $d2"
            0xB0 -> "Control Change · Ch.$channel · CC#$d1 · Val $d2"
            0xC0 -> "Program Change · Ch.$channel · Program $d1"
            0xE0 -> "Pitch Bend · Ch.$channel · LSB $d1 MSB $d2"
            0xD0 -> "Channel Pressure · Ch.$channel · Val $d1"
            0xA0 -> "Poly Aftertouch · Ch.$channel · Note $d1 · Val $d2"
            0xF0 -> "System / SysEx (${bytes.size} bytes)"
            else -> "MIDI Data (${bytes.size} bytes)"
        }
    }
}
