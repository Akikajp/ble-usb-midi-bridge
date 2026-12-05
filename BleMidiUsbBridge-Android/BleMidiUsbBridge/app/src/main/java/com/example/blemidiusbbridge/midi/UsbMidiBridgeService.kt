package com.example.blemidiusbbridge.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.Looper

class UsbMidiHostBridge(context: Context) {

    private val appContext = context.applicationContext
    private val midiManager = appContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var openedDevice: MidiDevice? = null
    private var inputPort: MidiInputPort? = null
    private var targetDeviceId: Int = -1

    @Suppress("DEPRECATION")
    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            scanAndReport("Added")
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            if (device.id == targetDeviceId) {
                closeCurrentPort()
            }
            scanAndReport("Removed")
        }
    }

    @Suppress("DEPRECATION")
    fun start() {
        val manager = midiManager
        if (manager == null) {
            reportDebug("MidiManagerがnull（非対応）")
            return
        }
        manager.registerDeviceCallback(deviceCallback, mainHandler)
        scanAndReport("Start")
    }

    @Suppress("DEPRECATION")
    fun stop() {
        try {
            midiManager?.unregisterDeviceCallback(deviceCallback)
        } catch (_: Exception) {
        }
        closeCurrentPort()
    }

    fun sendTestMidi(midiBytes: ByteArray, summary: String) {
        val port = inputPort
        val sent = if (port != null) {
            try {
                port.send(midiBytes, 0, midiBytes.size)
                true
            } catch (e: Exception) {
                reportDebug("テスト送信エラー: ${e.message}")
                false
            }
        } else {
            false
        }
        val hexStr = midiBytes.joinToString(" ") { "%02X".format(it) }
        reportDebug("[TEST TX] $hexStr ($summary) -> ${if (sent) "USB送信OK" else "USBポート未接続"}")
    }

    @Suppress("DEPRECATION")
    private fun scanAndReport(trigger: String) {
        val manager = midiManager ?: return

        val map = LinkedHashMap<Int, MidiDeviceInfo>()
        manager.devices?.forEach { map[it.id] = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
                .forEach { map[it.id] = it }
            manager.getDevicesForTransport(MidiManager.TRANSPORT_UNIVERSAL_MIDI_PACKETS)
                .forEach { map[it.id] = it }
        }

        val allDevices = map.values.toList()
        if (allDevices.isEmpty()) {
            reportDebug("[$trigger] 検出デバイス0件（USB設定がMIDIか確認）")
            return
        }

        val summaryList = allDevices.joinToString(" / ") { d ->
            val name = d.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
                ?: d.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
                ?: "NoName"
            "id=${d.id},t=${d.type},in=${d.inputPortCount},out=${d.outputPortCount}($name)"
        }
        reportDebug("[$trigger] 検出(${allDevices.size}): $summaryList")

        if (inputPort == null) {
            val sorted = allDevices.sortedByDescending { it.type == MidiDeviceInfo.TYPE_USB }
            for (info in sorted) {
                val name = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: ""
                if (name.contains("BleMidi", ignoreCase = true)) continue
                if (info.inputPortCount > 0) {
                    tryOpenDevice(info, summaryList)
                    break
                }
            }
        }
    }

    private fun tryOpenDevice(info: MidiDeviceInfo, listLog: String) {
        val manager = midiManager ?: return
        manager.openDevice(info, { device ->
            if (device == null) {
                reportDebug("openDevice失敗(null): $listLog")
                return@openDevice
            }
            if (inputPort != null) {
                try { device.close() } catch (_: Exception) {}
                return@openDevice
            }

            var openedPort: MidiInputPort? = null
            for (portIndex in 0 until info.inputPortCount) {
                openedPort = device.openInputPort(portIndex)
                if (openedPort != null) break
            }

            if (openedPort != null) {
                openedDevice = device
                inputPort = openedPort
                targetDeviceId = info.id
                MidiBridgeRepository.attachUsbReceiver(openedPort)
                MidiBridgeRepository.updateUsbHostOpenCount(1)
                reportDebug("接続成功! id=${info.id} ($listLog)")
            } else {
                reportDebug("openInputPort失敗(null): $listLog")
                try { device.close() } catch (_: Exception) {}
            }
        }, mainHandler)
    }

    private fun closeCurrentPort() {
        MidiBridgeRepository.attachUsbReceiver(null)
        try { inputPort?.close() } catch (_: Exception) {}
        try { openedDevice?.close() } catch (_: Exception) {}
        inputPort = null
        openedDevice = null
        targetDeviceId = -1
    }

    private fun reportDebug(msg: String) {
        MidiBridgeRepository.onDebugMessage(msg)
    }
}
