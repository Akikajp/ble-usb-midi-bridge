[English README is here](README.md)

# BLE-MIDI Bridge & Web Keyboard 🎹

Chromebook やブラウザから Web Bluetooth API を使って MIDI 信号を送信し、Android 端末（USB MIDI ブリッジ）経由で PC の DAW に低遅延で入力するための軽量ツールです。PC 側に専用ドライバや常駐ソフトを入れる必要はありません。

## ✨ 主な機能
- **Chromebookでインストール不要**: ブラウザで ble_midi.html を開くだけで、スペックを抑えた Chromebook でも軽快に動作します
- **レイアウトのカスタマイズ**: タッチ操作やマウス操作に合わせて、鍵盤の幅やオクターブ範囲をリアルタイムで調整できます。
- **ドライバ不要の USB-MIDI ブリッジ**: Android 端末を中継器（BLE MIDI 受信 → 標準 USB MIDI 送信）として使うことで、Windows や macOS のあらゆる DAW（Cakewalk Sonar など）とプラグ＆プレイで連携できます。

## 🚀 使い方
1. Android 端末を PC に USB 接続し、USB の接続用途を **「MIDI」** に切り替えます。
2. Android 側のブリッジアプリを起動し、BLE アドバタイズを開始します。
3. Chromebook（または Chrome ブラウザ）で `ble_midi.html`（または GitHub Pages のリンク）を開き、**Connect** をクリックします。
4. PC 側の DAW で MIDI 入力デバイスとして Android 端末を選択すれば演奏できます！

## 🤖 開発者について & AI 活用の明記
こんにちは！日本在住の中学3年生（15歳）です。自分の音楽制作環境（Chromebook・Android スマホ・Windows DAW の連携）の課題を解決するためにこのプロジェクトを作成しました。  
まだプログラミングを勉強中の身であるため、コードの設計・実装にあたっては生成 AI（**Gemini**）の支援を受けて作成し、実機環境で動作検証と調整を重ねています。個人制作の学習プロジェクトという点をご理解いただいたうえで、アドバイスやフィードバックをいただけると嬉しいです！なお、本ツールは無保証（AS-IS）での提供となります。

## 💖 支援について
完全無料・オープンソースで公開しています。  
「便利だった！」「面白い！」と思ってもらえたら、リポジトリへのスター（⭐）や GitHub Sponsors でのご支援をいただけると開発の大きな励みになります！

## 📄 ライセンス
[MIT License](LICENSE) のもとで公開されています。
