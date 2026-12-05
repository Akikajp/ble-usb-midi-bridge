package com.example.blemidiusbbridge.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.ParcelUuid
import com.example.blemidiusbbridge.midi.BleConnectionState
import com.example.blemidiusbbridge.midi.MidiBridgeRepository
import java.util.UUID

/**
 * 標準BLE MIDI + カスタムHID GATTサーバー（Peripheral）およびアドバタイズ制御クラス。
 */
class BleMidiServerManager(private val context: Context) {

    companion object {
        // 標準 BLE MIDI Service UUID
        val BLE_MIDI_SERVICE_UUID: UUID =
            UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700")

        // 標準 BLE MIDI Characteristic UUID
        val BLE_MIDI_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("7772E5DB-3868-4112-A1A9-F2669D106BF3")

        // 拡張 Bluetooth HID コマンド用 Characteristic UUID
        val BLE_HID_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("7772E5DC-3868-4112-A1A9-F2669D106BF3")

        // Client Characteristic Configuration Descriptor (CCCD)
        val CCCD_UUID: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var isRunning = false

    private val advertiseCallback = object : AdvertiseCallback() {
        @SuppressLint("MissingPermission")
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            val deviceName = bluetoothAdapter?.name ?: "Android BLE Bridge"
            MidiBridgeRepository.updateBleState(BleConnectionState.Advertising(deviceName))
        }

        override fun onStartFailure(errorCode: Int) {
            val reason = when (errorCode) {
                ADVERTISE_FAILED_DATA_TOO_LARGE -> "アドバタイズデータサイズ超過 (Error $errorCode)"
                ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "アドバタイザ上限到達 (Error $errorCode)"
                ADVERTISE_FAILED_ALREADY_STARTED -> "既に開始済み (Error $errorCode)"
                ADVERTISE_FAILED_INTERNAL_ERROR -> "内部エラー (Error $errorCode)"
                ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "BLE Peripheral非対応端末 (Error $errorCode)"
                else -> "アドバタイズ開始失敗 (Error $errorCode)"
            }
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error(reason))
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val name = runCatching { device.name }.getOrNull()
                    MidiBridgeRepository.updateBleState(
                        BleConnectionState.Connected(
                            deviceAddress = device.address,
                            deviceName = name
                        )
                    )
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (isRunning) {
                        val localName = runCatching { bluetoothAdapter?.name }.getOrNull() ?: "Android BLE Bridge"
                        MidiBridgeRepository.updateBleState(BleConnectionState.Advertising(localName))
                    } else {
                        MidiBridgeRepository.updateBleState(BleConnectionState.Idle)
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == BLE_MIDI_CHARACTERISTIC_UUID ||
                characteristic.uuid == BLE_HID_CHARACTERISTIC_UUID
            ) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, byteArrayOf())
            } else {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            when {
                characteristic.uuid == BLE_MIDI_CHARACTERISTIC_UUID && value != null -> {
                    MidiBridgeRepository.onBleMidiPacketReceived(value)
                    if (responseNeeded) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                    }
                }
                characteristic.uuid == BLE_HID_CHARACTERISTIC_UUID && value != null -> {
                    MidiBridgeRepository.onBleHidPacketReceived(value)
                    if (responseNeeded) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                    }
                }
                responseNeeded -> {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error("Bluetoothが無効です"))
            return false
        }

        if (!adapter.isMultipleAdvertisementSupported) {
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error("この端末はBLE Peripheralアドバタイズに非対応です"))
            return false
        }

        stop()

        val server = bluetoothManager?.openGattServer(context, gattServerCallback)
        if (server == null) {
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error("GATTサーバーの起動に失敗しました"))
            return false
        }

        val midiService = BluetoothGattService(
            BLE_MIDI_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )

        val midiCharacteristic = BluetoothGattCharacteristic(
            BLE_MIDI_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_READ or
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_WRITE or
                BluetoothGattCharacteristic.PERMISSION_READ
        )

        val cccd = BluetoothGattDescriptor(
            CCCD_UUID,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
        )
        midiCharacteristic.addDescriptor(cccd)
        midiService.addCharacteristic(midiCharacteristic)

        // HIDコマンド受信用 Characteristic を追加
        val hidCharacteristic = BluetoothGattCharacteristic(
            BLE_HID_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_WRITE or
                BluetoothGattCharacteristic.PERMISSION_READ
        )
        midiService.addCharacteristic(hidCharacteristic)

        if (!server.addService(midiService)) {
            server.close()
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error("BLE サービスの登録に失敗しました"))
            return false
        }

        val bleAdvertiser = adapter.bluetoothLeAdvertiser
        if (bleAdvertiser == null) {
            server.close()
            MidiBridgeRepository.setBleActive(false)
            MidiBridgeRepository.updateBleState(BleConnectionState.Error("BluetoothLeAdvertiserを取得できません"))
            return false
        }

        gattServer = server
        advertiser = bleAdvertiser
        isRunning = true

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()

        val advertiseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(BLE_MIDI_SERVICE_UUID))
            .build()

        val scanResponseData = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        MidiBridgeRepository.setBleActive(true)
        bleAdvertiser.startAdvertising(settings, advertiseData, scanResponseData, advertiseCallback)
        return true
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        isRunning = false
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        runCatching { gattServer?.close() }
        advertiser = null
        gattServer = null
        MidiBridgeRepository.setBleActive(false)
        MidiBridgeRepository.updateBleState(BleConnectionState.Idle)
    }
}
