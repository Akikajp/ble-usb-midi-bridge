# BLE-MIDI Bridge & Web Keyboard 🎹

[日本語版 README はこちら (Japanese)](README.ja.md)

A lightweight, browser-based MIDI keyboard and BLE-to-USB MIDI bridge designed for Chromebooks and Android devices. Play MIDI directly from your browser and route it to your PC's DAW with ultra-low latency—no desktop drivers or background software required.

### 🌍 Multi-Language Support & Developer Mode
* **7 Languages Supported**: Automatically detects your device/browser language and allows instant switching from the top menu:
  * English / 日本語 (Japanese) / 简体中文 (Simplified Chinese) / 繁體中文 (Traditional Chinese) / Español (Spanish) / Português (Portuguese) / Deutsch (German)
* **Developer / Test Mode**: Toggleable debug mode in the Android app to keep the main UI clean during normal use while providing:
  * Real-time Hex MIDI packet logs (`BLE Raw` & `USB TX`)
  * Built-in **USB-MIDI Test Triggers** (Send Test Note `C4` & `CC#1`) to verify PC/DAW connectivity independently before connecting via BLE


## ✨ Features
- **Zero Installation on Chromebook**: Runs smoothly directly in Chrome (ble_midi.html) on low-spec Chromebooks without heavy apps.
- **Customizable Layout**: Adjust key width and octave range in real time on touchscreens or with a mouse.
- **Driverless USB-MIDI Bridge**: Uses an Android device as a hardware bridge (receiving BLE MIDI and forwarding it via standard USB MIDI), making it plug-and-play with any DAW (e.g., Cakewalk Sonar) on Windows or macOS.

## 🚀 How to Use
1. Connect your Android device to your PC via USB and set the USB mode to **MIDI**.
2. Launch the Android bridge app to start BLE advertising.
3. Open `ble_midi.html` (or the GitHub Pages link) on your Chromebook and click **Connect**.
4. Select your Android device as the MIDI input in your PC's DAW and start playing!

## 🤖 About the Author & AI Disclosure
Hi! I'm a 15-year-old junior high school student (9th grade) in Japan, and I built this project to solve my own music production workflow challenge (bridging a Chromebook, Android phone, and Windows DAW).  
Since I'm still learning, the codebase was designed and implemented with the assistance of generative AI (**Gemini**), and thoroughly tested and refined on real hardware. Please keep that in mind—feedback and tips are always welcome! Provided as-is without warranty.

## 💖 Support
This project is completely free and open-source.  
If you find it useful or fun, giving this repository a ⭐ or supporting via GitHub Sponsors would mean a lot!
https://akikajp.booth.pm/items/9302134

## 📄 License
Distributed under the [MIT License](LICENSE).

### 🚧 Related Projects (In Development)
* **Web / Mobile Shortcut Pad & Trackpad Controller**: Currently developing a companion tool that turns a Chromebook, tablet, or smartphone into a customizable **PC macro/shortcut deck and wireless mouse/trackpad** for creative workflows and DAWs. Stay tuned!
