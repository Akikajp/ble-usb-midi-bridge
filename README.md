# BLE-MIDI Bridge & Web Keyboard 🎹

[日本語版 README はこちら (Japanese)](README.ja.md)

A lightweight, browser-based MIDI keyboard and BLE-to-USB MIDI bridge designed for Chromebooks and Android devices. Play MIDI directly from your browser and route it to your PC's DAW with ultra-low latency—no desktop drivers or background software required.

## ✨ Features
- **Zero Installation on Chromebook**: Runs smoothly directly in Chrome (`ble_midi.html`), even on lightweight 4GB RAM Chromebooks.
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

## 📄 License
Distributed under the [MIT License](LICENSE).

