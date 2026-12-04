package com.example.blemidiusbbridge.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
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
            inspectAndConnect(device)
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            if (device.id == targetDeviceId) {
                closeCurrentPort()
                // 他に繋げるUSBポートが残っていれば再スキャン
                scanAllDevices()
            }
        }
    }

    @Suppress("DEPRECATION")
    fun start() {
        val manager = midiManager ?: return
        manager.registerDeviceCallback(deviceCallback, mainHandler)
        scanAllDevices()
    }

    @Suppress("DEPRECATION")
    fun stop() {
        try {
            midiManager?.unregisterDeviceCallback(deviceCallback)
        } catch (_: Exception) {
        }
        closeCurrentPort()
    }

    @Suppress("DEPRECATION")
    private fun scanAllDevices() {
        val manager = midiManager ?: return
        val devices = manager.devices ?: return
        // TYPE_USB を最優先で探し、無ければ他のデバイスも試す
        val sorted = devices.sortedByDescending { it.type == MidiDeviceInfo.TYPE_USB }
        for (info in sorted) {
            if (inputPort != null) break
            inspectAndConnect(info)
        }
    }

    private fun inspectAndConnect(info: MidiDeviceInfo) {
        if (inputPort != null) return
        if (info.inputPortCount <= 0) return

        val props = info.properties
        val name = props.getString(MidiDeviceInfo.PROPERTY_NAME) ?: ""
        // 自分自身の仮想サービスだけは除外
        if (name.contains("BleMidi", ignoreCase = true)) return

        val manager = midiManager ?: return
        manager.openDevice(info, { device ->
            if (device == null) return@openDevice
            if (inputPort != null) {
                try { device.close() } catch (_: Exception) {}
                return@openDevice
            }

            // 0番から順に開けるInputPortを探す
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
            } else {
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
}
