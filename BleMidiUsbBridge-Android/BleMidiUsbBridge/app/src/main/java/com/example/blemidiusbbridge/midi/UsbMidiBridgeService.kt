package com.example.blemidiusbbridge.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Androidシステムが提供するUSB MIDIポート（PC側から「MIDI function」等として見えるポート）を
 * MidiManager経由で自動検出し、InputPortを開いてBLE MIDIデータをリアルタイム転送するマネージャー。
 */
class UsbMidiHostBridge(context: Context) {

    private val appContext = context.applicationContext
    private val midiManager = appContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var openedDevice: MidiDevice? = null
    private var inputPort: MidiInputPort? = null
    private var targetDeviceId: Int = -1

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            if (isTargetUsbMidiPort(device)) {
                connectToUsbPort(device)
            }
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            if (device.id == targetDeviceId) {
                closeCurrentPort()
            }
        }
    }

    fun start() {
        val manager = midiManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.registerDeviceCallback(
                MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
                { command -> mainHandler.post(command) },
                deviceCallback
            )
            val devices = manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            devices.firstOrNull { isTargetUsbMidiPort(it) }?.let { connectToUsbPort(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.registerDeviceCallback(deviceCallback, mainHandler)
            @Suppress("DEPRECATION")
            val devices = manager.devices
            devices.firstOrNull { isTargetUsbMidiPort(it) }?.let { connectToUsbPort(it) }
        }
    }

    fun stop() {
        try {
            midiManager?.unregisterDeviceCallback(deviceCallback)
        } catch (_: Exception) {
        }
        closeCurrentPort()
    }

    private fun isTargetUsbMidiPort(info: MidiDeviceInfo): Boolean {
        // PC側から「MIDI function」として見えるUSBポートは TYPE_USB かつ inputPortCount >= 1
        return info.type == MidiDeviceInfo.TYPE_USB && info.inputPortCount > 0
    }

    private fun connectToUsbPort(info: MidiDeviceInfo) {
        if (targetDeviceId == info.id && inputPort != null) return
        closeCurrentPort()

        val manager = midiManager ?: return
        manager.openDevice(info, { device ->
            if (device == null) return@openDevice
            val port = device.openInputPort(0)
            if (port != null) {
                openedDevice = device
                inputPort = port
                targetDeviceId = info.id
                MidiBridgeRepository.attachUsbReceiver(port)
                MidiBridgeRepository.updateUsbHostOpenCount(1)
            } else {
                try {
                    device.close()
                } catch (_: Exception) {
                }
            }
        }, mainHandler)
    }

    private fun closeCurrentPort() {
        MidiBridgeRepository.attachUsbReceiver(null)
        try {
            inputPort?.close()
        } catch (_: Exception) {
        }
        try {
            openedDevice?.close()
        } catch (_: Exception) {
        }
        inputPort = null
        openedDevice = null
        targetDeviceId = -1
    }
}
