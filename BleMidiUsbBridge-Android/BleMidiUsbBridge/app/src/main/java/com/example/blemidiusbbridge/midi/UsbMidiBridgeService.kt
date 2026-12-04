package com.example.blemidiusbbridge.midi

import android.media.midi.MidiDeviceService
import android.media.midi.MidiDeviceStatus
import android.media.midi.MidiReceiver

/**
 * USB接続（MIDIモード）時にPCからMIDIデバイスとして認識されるMidiDeviceService実装。
 * res/xml/device_info.xml で定義された <output-port> 経由でPC側へMIDIバイト列を送信する。
 */
class UsbMidiBridgeService : MidiDeviceService() {

    override fun onCreate() {
        super.onCreate()
        // Android側の出力ポート（PC側のMIDI入力ポート）レシーバーをリポジトリへ登録
        val receiver = outputPortReceivers.firstOrNull()
        MidiBridgeRepository.attachUsbReceiver(receiver)
    }

    override fun onGetInputPortReceivers(): Array<MidiReceiver> {
        // PC -> Android方向の入力ポートは使用しないため空配列を返す
        // （双方向化する場合は device_info.xml に <input-port> を追加し MidiReceiver を返す）
        return emptyArray()
    }

    override fun onDeviceStatusChanged(status: MidiDeviceStatus) {
        super.onDeviceStatusChanged(status)
        // USBホスト（PCのDAWやChrome Web MIDI）がポートを開いているか監視
        val openCount = status.getOutputPortOpenCount(0)
        MidiBridgeRepository.updateUsbHostOpenCount(openCount)
    }

    override fun onDestroy() {
        MidiBridgeRepository.attachUsbReceiver(null)
        super.onDestroy()
    }
}
