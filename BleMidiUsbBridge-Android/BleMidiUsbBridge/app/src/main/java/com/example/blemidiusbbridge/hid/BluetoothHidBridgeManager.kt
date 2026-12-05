package com.example.blemidiusbbridge.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.blemidiusbbridge.midi.HidConnectionState
import com.example.blemidiusbbridge.midi.MidiBridgeRepository
import java.util.concurrent.Executors

/**
 * Android を Bluetooth HID（キーボード + マウス複合デバイス）として動作させ、
 * Windows PC 等へドライバレスでキー入力・マウス操作を送信するクラス。
 */
class BluetoothHidBridgeManager(context: Context) {

    companion object {
        const val REPORT_ID_KEYBOARD: Int = 1
        const val REPORT_ID_MOUSE: Int = 2

        // キーボード(Report ID 1) + マウス(Report ID 2) 複合 HID Report Descriptor
        val HID_REPORT_DESCRIPTOR = byteArrayOf(
            // === Keyboard (Report ID = 1) ===
            0x05, 0x01,          // Usage Page (Generic Desktop)
            0x09, 0x06,          // Usage (Keyboard)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), REPORT_ID_KEYBOARD.toByte(), // Report ID (1)
            0x05, 0x07,          //   Usage Page (Key Codes)
            0x19, 0xE0.toByte(), //   Usage Minimum (224: Left Control)
            0x29, 0xE7.toByte(), //   Usage Maximum (231: Right GUI)
            0x15, 0x00,          //   Logical Minimum (0)
            0x25, 0x01,          //   Logical Maximum (1)
            0x75, 0x01,          //   Report Size (1)
            0x95.toByte(), 0x08, //   Report Count (8)
            0x81.toByte(), 0x02, //   Input (Data, Variable, Absolute) - Modifier byte
            0x95.toByte(), 0x01, //   Report Count (1)
            0x75, 0x08,          //   Report Size (8)
            0x81.toByte(), 0x01, //   Input (Constant) - Reserved byte
            0x95.toByte(), 0x06, //   Report Count (6)
            0x75, 0x08,          //   Report Size (8)
            0x15, 0x00,          //   Logical Minimum (0)
            0x25, 0x65,          //   Logical Maximum (101)
            0x05, 0x07,          //   Usage Page (Key Codes)
            0x19, 0x00,          //   Usage Minimum (0)
            0x29, 0x65,          //   Usage Maximum (101)
            0x81.toByte(), 0x00, //   Input (Data, Array) - Key arrays (6 keys)
            0xC0.toByte(),       // End Collection

            // === Mouse / Trackpad (Report ID = 2) ===
            0x05, 0x01,          // Usage Page (Generic Desktop)
            0x09, 0x02,          // Usage (Mouse)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), REPORT_ID_MOUSE.toByte(), // Report ID (2)
            0x09, 0x01,          //   Usage (Pointer)
            0xA1.toByte(), 0x00, //   Collection (Physical)
            0x05, 0x09,          //     Usage Page (Buttons)
            0x19, 0x01,          //     Usage Minimum (1)
            0x29, 0x03,          //     Usage Maximum (3)
            0x15, 0x00,          //     Logical Minimum (0)
            0x25, 0x01,          //     Logical Maximum (1)
            0x95.toByte(), 0x03, //     Report Count (3)
            0x75, 0x01,          //     Report Size (1)
            0x81.toByte(), 0x02, //     Input (Data, Variable, Absolute) - 3 buttons
            0x95.toByte(), 0x01, //     Report Count (1)
            0x75, 0x05,          //     Report Size (5)
            0x81.toByte(), 0x01, //     Input (Constant) - 5 bit padding
            0x05, 0x01,          //     Usage Page (Generic Desktop)
            0x09, 0x30,          //     Usage (X)
            0x09, 0x31,          //     Usage (Y)
            0x09, 0x38,          //     Usage (Wheel)
            0x15, 0x81.toByte(), //     Logical Minimum (-127)
            0x25, 0x7F,          //     Logical Maximum (127)
            0x75, 0x08,          //     Report Size (8)
            0x95.toByte(), 0x03, //     Report Count (3)
            0x81.toByte(), 0x06, //     Input (Data, Variable, Relative) - X, Y, Wheel
            0xC0.toByte(),       //   End Collection
            0xC0.toByte()        // End Collection
        )
    }

    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedHost: BluetoothDevice? = null
    private var isAppRegistered = false

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = proxy as BluetoothHidDevice
                registerHidApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                connectedHost = null
                isAppRegistered = false
                MidiBridgeRepository.updateHidState(HidConnectionState.Idle)
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            isAppRegistered = registered
            if (registered) {
                if (pluggedDevice != null) {
                    connectedHost = pluggedDevice
                    val name = runCatching { pluggedDevice.name }.getOrNull() ?: pluggedDevice.address
                    MidiBridgeRepository.updateHidState(HidConnectionState.Connected(pluggedDevice.address, name))
                } else {
                    MidiBridgeRepository.updateHidState(HidConnectionState.ReadyForPairing)
                    autoReconnectBondedHost()
                }
            } else {
                connectedHost = null
                MidiBridgeRepository.updateHidState(HidConnectionState.Idle)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedHost = device
                    val name = runCatching { device.name }.getOrNull() ?: device.address
                    MidiBridgeRepository.updateHidState(HidConnectionState.Connected(device.address, name))
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedHost?.address == device.address) {
                        connectedHost = null
                    }
                    if (isAppRegistered) {
                        MidiBridgeRepository.updateHidState(HidConnectionState.ReadyForPairing)
                    } else {
                        MidiBridgeRepository.updateHidState(HidConnectionState.Idle)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            MidiBridgeRepository.updateHidState(HidConnectionState.Error("Bluetoothが無効です"))
            return false
        }
        if (hidDevice != null) {
            if (!isAppRegistered) registerHidApp()
            return true
        }
        return adapter.getProfileProxy(appContext, serviceListener, BluetoothProfile.HID_DEVICE)
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val device = hidDevice
        if (device != null) {
            runCatching {
                connectedHost?.let { device.disconnect(it) }
                if (isAppRegistered) device.unregisterApp()
            }
            bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, device)
        }
        hidDevice = null
        connectedHost = null
        isAppRegistered = false
        MidiBridgeRepository.updateHidState(HidConnectionState.Idle)
    }

    @SuppressLint("MissingPermission")
    private fun registerHidApp() {
        val device = hidDevice ?: return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "Chromebook Bridge HID",
            "Wireless Keyboard & Trackpad Bridge",
            "UnifiedBridge",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HID_REPORT_DESCRIPTOR
        )
        val qos = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800, 9, 0, 11250, BluetoothHidDeviceAppQosSettings.MAX
        )
        val ok = device.registerApp(sdp, null, qos, executor, hidCallback)
        if (!ok) {
            MidiBridgeRepository.updateHidState(HidConnectionState.Error("HIDアプリの登録に失敗しました"))
        }
    }

    /**
     * 既にペアリング済みのPCがあれば自動再接続を試みる
     */
    @SuppressLint("MissingPermission")
    fun autoReconnectBondedHost() {
        val device = hidDevice ?: return
        if (!isAppRegistered || connectedHost != null) return
        val bonded = bluetoothAdapter?.bondedDevices ?: return
        for (host in bonded) {
            if (device.connect(host)) break
        }
    }

    /**
     * キーのワンショット送信（押下 -> 15ms後に離す）
     */
    @SuppressLint("MissingPermission")
    fun sendKeyTap(modifier: Byte, keyCode: Byte): Boolean {
        val device = hidDevice ?: return false
        val host = connectedHost ?: return false
        if (!isAppRegistered) return false

        val pressReport = byteArrayOf(modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
        val releaseReport = ByteArray(8)

        val sent = device.sendReport(host, REPORT_ID_KEYBOARD, pressReport)
        if (sent) {
            mainHandler.postDelayed({
                runCatching { device.sendReport(host, REPORT_ID_KEYBOARD, releaseReport) }
            }, 15L)
        }
        return sent
    }

    /**
     * キー状態の直接送信（長押し・修飾キー保持用）
     */
    @SuppressLint("MissingPermission")
    fun sendKeyRaw(modifier: Byte, keyCode: Byte): Boolean {
        val device = hidDevice ?: return false
        val host = connectedHost ?: return false
        if (!isAppRegistered) return false

        val report = byteArrayOf(modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
        return device.sendReport(host, REPORT_ID_KEYBOARD, report)
    }

    /**
     * マウス／トラックパッドの相対移動・クリック・ホイール送信
     */
    @SuppressLint("MissingPermission")
    fun sendMouseReport(buttons: Byte, dx: Byte, dy: Byte, wheel: Byte): Boolean {
        val device = hidDevice ?: return false
        val host = connectedHost ?: return false
        if (!isAppRegistered) return false

        val report = byteArrayOf(buttons, dx, dy, wheel)
        return device.sendReport(host, REPORT_ID_MOUSE, report)
    }
}
