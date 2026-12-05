package com.example.blemidiusbbridge.midi

import android.media.midi.MidiReceiver
import com.example.blemidiusbbridge.hid.BluetoothHidBridgeManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BridgeOutputMode {
    USB_MIDI,       // 有線 USB-MIDI 出力のみ（DTM・ボカロ向け）
    BLUETOOTH_HID,  // Bluetooth HID 出力のみ（PCキーボード・マウス操作向け）
    BOTH            // 両方有効（届いたデータ種別に応じて自動ルーティング）
}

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

sealed interface HidConnectionState {
    data object Idle : HidConnectionState
    data object ReadyForPairing : HidConnectionState
    data class Connected(val deviceAddress: String, val deviceName: String?) : HidConnectionState
    data class Error(val message: String) : HidConnectionState
}

data class MidiLogEntry(
    val id: Long,
    val timestamp: String,
    val rawBleHex: String,
    val pureMidiHex: String,
    val summary: String,
    val sentToUsb: Boolean,
    val destinationLabel: String = "USB"
)

data class MidiBridgeUiState(
    val outputMode: BridgeOutputMode = BridgeOutputMode.BOTH,
    val bleState: BleConnectionState = BleConnectionState.Idle,
    val usbPortState: UsbMidiPortState = UsbMidiPortState.WaitingForUsb,
    val hidState: HidConnectionState = HidConnectionState.Idle,
    val isBleActive: Boolean = false,
    val lastPureMidiHex: String = "-- -- --",
    val lastRawBleHex: String = "--",
    val lastMidiSummary: String = "データ待機中",
    val forwardedPacketCount: Long = 0L,
    val logs: List<MidiLogEntry> = emptyList()
)

object MidiBridgeRepository {

    private val _uiState = MutableStateFlow(MidiBridgeUiState())
    val uiState: StateFlow<MidiBridgeUiState> = _uiState.asStateFlow()

    @Volatile
    private var usbOutputReceiver: MidiReceiver? = null

    @Volatile
    private var hidBridgeManager: BluetoothHidBridgeManager? = null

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

    fun attachHidBridge(manager: BluetoothHidBridgeManager?) {
        hidBridgeManager = manager
    }

    fun setOutputMode(mode: BridgeOutputMode) {
        _uiState.update { it.copy(outputMode = mode) }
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

    fun updateHidState(newState: HidConnectionState) {
        _uiState.update { it.copy(hidState = newState) }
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

    fun onDebugMessage(message: String) {
        _uiState.update { current ->
            current.copy(lastMidiSummary = message)
        }
    }

    fun sendTestHidKeyTap(modifier: Byte, keyCode: Byte, label: String) {
        val hid = hidBridgeManager
        val sent = hid?.sendKeyTap(modifier, keyCode) ?: false
        val hex = "%02X %02X".format(modifier, keyCode)
        val now = synchronized(timeFormat) { timeFormat.format(Date()) }
        val entry = MidiLogEntry(
            id = ++logSequence,
            timestamp = now,
            rawBleHex = "TEST",
            pureMidiHex = hex,
            summary = "[TEST HID] $label",
            sentToUsb = sent,
            destinationLabel = if (sent) "BT HID OK" else "BT NO HOST"
        )
        _uiState.update { current ->
            current.copy(
                lastPureMidiHex = hex,
                lastRawBleHex = "TEST",
                lastMidiSummary = "[TEST HID] $label -> ${if (sent) "送信OK" else "PC未接続"}",
                logs = (listOf(entry) + current.logs).take(50)
            )
        }
    }

    fun onBleMidiPacketReceived(blePacket: ByteArray) {
        if (blePacket.size < 3) return
        if (_uiState.value.outputMode == BridgeOutputMode.BLUETOOTH_HID) return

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
            sentToUsb = sent,
            destinationLabel = if (sent) "USB TX" else "USB NO PORT"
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
     * HID コマンド受信処理
     * [0x01, modifier, keyCode] -> キー単発タップ
     * [0x02, modifier, keyCode] -> キー状態直接送信（長押し・解放）
     * [0x03, buttons, dx, dy, wheel] -> マウス/トラックパッド相対操作
     */
    fun onBleHidPacketReceived(packet: ByteArray) {
        if (packet.isEmpty()) return
        if (_uiState.value.outputMode == BridgeOutputMode.USB_MIDI) return

        val hid = hidBridgeManager ?: return
        val cmd = packet[0].toInt() and 0xFF
        var sent = false
        var summary = "Unknown HID"

        when (cmd) {
            0x01 -> if (packet.size >= 3) {
                val mod = packet[1]
                val key = packet[2]
                sent = hid.sendKeyTap(mod, key)
                summary = "HID Key Tap · Mod=0x%02X · Key=0x%02X".format(mod, key)
            }
            0x02 -> if (packet.size >= 3) {
                val mod = packet[1]
                val key = packet[2]
                sent = hid.sendKeyRaw(mod, key)
                summary = "HID Key Raw · Mod=0x%02X · Key=0x%02X".format(mod, key)
            }
            0x03 -> if (packet.size >= 5) {
                val btn = packet[1]
                val dx = packet[2]
                val dy = packet[3]
                val wheel = packet[4]
                sent = hid.sendMouseReport(btn, dx, dy, wheel)
                summary = "HID Mouse · Btn=$btn · dx=$dx, dy=$dy, wh=$wheel"
            }
        }

        val hex = packet.toHexString()
        val now = synchronized(timeFormat) { timeFormat.format(Date()) }
        val entry = MidiLogEntry(
            id = ++logSequence,
            timestamp = now,
            rawBleHex = hex,
            pureMidiHex = hex,
            summary = summary,
            sentToUsb = sent,
            destinationLabel = if (sent) "BT HID" else "BT NO HOST"
        )

        _uiState.update { current ->
            current.copy(
                lastPureMidiHex = hex,
                lastRawBleHex = hex,
                lastMidiSummary = summary,
                forwardedPacketCount = if (sent) current.forwardedPacketCount + 1 else current.forwardedPacketCount,
                logs = (listOf(entry) + current.logs).take(50)
            )
        }
    }

    fun extractPureMidiBytes(blePacket: ByteArray): ByteArray {
        if (blePacket.size < 3) return ByteArray(0)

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

        val out = ArrayList<Byte>(blePacket.size - 2)
        var i = 2
        while (i < blePacket.size) {
            val b = blePacket[i].toInt() and 0xFF
            val isHighBitSet = (b and 0x80) != 0
            val nextIsHighBitSet = (i + 1 < blePacket.size) && ((blePacket[i + 1].toInt() and 0x80) != 0)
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
