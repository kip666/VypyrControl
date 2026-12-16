# Vypyr Control (Android USB-MIDI Controller for Peavey Vypyr)

An open-source Android controller for **Peavey Vypyr** modeling amplifiers over **USB-MIDI** (OTG) — giving you full hands-on access to the built-in **30-second looper**, **presets (PC 0–127)**, **amp models & EQ**, **stompboxes/FX**, **tuner**, and **tap tempo** directly from your Android phone, without needing a physical Sanpera foot controller.

Tested on **Peavey Vypyr VIP-3** + **OnePlus 12** (Android / OxygenOS).

---

## Interface Preview

| Looper | Presets | Amp & FX |
| :---: | :---: | :---: |
| <img src="docs/screenshots/looper.png" width="240" alt="Looper Screen" /> | <img src="docs/screenshots/presets.png" width="240" alt="Presets Screen" /> | <img src="docs/screenshots/amp_fx.png" width="240" alt="Amp & FX Screen" /> |

---

## Features

- **Stage-Ready 30s Looper (`Note 0x00` / `0x02`)**
  - Giant low-latency **REC / PLAY / OVERDUB** stomp pad that fires immediately on touch-down (`ACTION_DOWN`) with haptic feedback.
  - Live state indicator (`READY`, `COUNT-IN`, `RECORDING`, `PLAYING`, `OVERDUBBING`, `STOPPED`, `CLEARING`), live timer, and 30-second loop progress bar.
  - Optional **Count-In (`Off` / `2s` / `4s`)** so you can tap REC with your hand and grab your guitar before recording starts.
  - Dedicated **STOP** pad (tap to pause, hold 2s to erase) plus a one-tap **CLEAR LOOP** button that automatically holds the MIDI reset for 1.8 seconds.
  - Built-in **Live Mix (`Post-Gain` / `UNITY 127`)** slider right on the Looper screen to balance your live guitar with loop playback (see the [Looper Volume Tip](#looper-volume-balance-tip-vypyr-vip) below).
  - **Keep Screen Awake** toggle so your phone never sleeps mid-jam.
- **Presets & Custom Naming (`Program Change 0–127`)**
  - Authentic Peavey color-coded **A–D (Red / Orange / Yellow / Green)** pad layout with bank pagination across all 128 MIDI presets.
  - **Long-press any preset pad** (or tap `RENAME`) to save custom preset names locally on your phone.
  - Large **`◄ PREV PRESET` / `NEXT PRESET ►`** live performance buttons.
  - Live sync when switching presets physically on the amp.
- **Amp & FX Editor (`CC`)**
  - Switch **Amp Channel** (Clean / Crunch / Lead) and all 12 **Amp Models** (Butcher, Classic, XXX, 6534, 6505, Budda, Twin, Trace Acs, Ecoustic, Trace Bass, Peavey Bass, British).
  - Real-time sliders for **Pre-Gain, Low, Mid, High, Post-Gain**, **Delay Level & Feedback**, **Reverb Level**, and **Wah / Expression** (`CC 5` + `CC 6`).
  - Selector for 23 **Stompbox / Instrument** models (`CC 10`).
  - Bi-directional sync: turning physical knobs on the amp updates sliders in the app.
- **Always-On Top Bar**: Instant **TUNER** toggle (`Note 21`), **TAP TEMPO** with live BPM readout, connection LED, and one-tap reconnect.
- **MIDI Lab**: Switch between **Amp Model Profiles** (`Vypyr VIP`, `Vypyr X`, `Vypyr Gen 1`), customize MIDI channel & Tap Tempo format, send raw `PC / CC / Note` messages, and inspect live color-coded **TX / RX** hex traffic.

---

## Amplifier Compatibility

| Peavey Vypyr Model | Direct USB-MIDI | Compatibility | Notes |
| :--- | :---: | :---: | :--- |
| **Vypyr VIP-3** | Yes | **Full (Tested)** | All features verified on hardware |
| **Vypyr VIP-2** | Yes | **Full** | Same USB-MIDI / DSP architecture as VIP-3 |
| **Vypyr VIP-1** | Yes | **High** | Presets, looper, tuner, EQ/Gain work; some `CC 10` stompbox slots may differ |
| **Vypyr X1 / X2 / X3** | Yes | **High** | Bi-directional USB-MIDI + Sanpera I/II protocol; especially useful on **X1** (no Bluetooth) |
| **Vypyr Pro 100** | Yes | **Partial** | Basic Program Changes work; Pro uses a different 4-bay / `CC 1` Bank Select architecture |
| **Vypyr Gen 1 (30 / 75 / 100 / Tube 60 / 120)** | **No** *(Audio only or no USB)* | **Via USB-MIDI Adapter** | Use a USB-to-5-pin MIDI adapter plugged into the rear DIN-8 Sanpera jack (pins 4 & 5) and select the **`Vypyr Gen 1 (MIDI Adapter)`** profile in *MIDI Lab* |
| **Vypyr 15 (Gen 1)** | No | **Not Supported** | No USB and no Sanpera MIDI port |

---

## Quick Start & Hardware Setup

### 1. What You Need
- An Android phone running **Android 8.0 (API 26) or newer** with USB OTG / Host support.
- Either a **USB-C to USB-B** data cable (standard MIDI/printer cable), **or** a **USB-C OTG adapter + USB-A to USB-B cable**. *(Avoid charge-only cables.)*

### 2. Important Android Settings (Prevent Speaker Mute!)
Peavey Vypyr VIP/X amps act as a **composite USB Audio + USB MIDI** device. By default, Android may route phone audio to the amp's USB Audio interface, which causes the **Vypyr to mute its internal speaker** (for silent USB recording).

To keep your amplifier's speaker playing normally:
1. Enable **Developer Options** on Android (*Settings → About phone → tap Build number 7 times*).
2. Open **Developer Options** and enable **"Disable USB audio routing"**.
3. **OnePlus / OxygenOS / Oppo / Realme users:** Enable **"OTG connection"** in *Settings → Additional / System settings* before plugging in the cable (tip: add the **OTG** tile to your Quick Settings panel, as OxygenOS auto-disables OTG after 10 minutes of inactivity).

### 3. Install the App
- **Option A (Recommended):** Download the latest `VypyrControl-v*.apk` from the [**Releases**](../../releases) page on GitHub and install it on your Android device.
- **Option B (Build from Source):**
  ```powershell
  # Requires JDK 17 and Android SDK (API 34)
  .\build.ps1            # Builds app\build\outputs\apk\debug\app-debug.apk
  .\build.ps1 -Install   # Builds and installs to connected adb device
  ```
  Or open the repository directly in **Android Studio** and click **Run**.

---

## Looper Volume Balance Tip (Vypyr VIP)

If your recorded loop plays back **much louder** than your live guitar on a Vypyr VIP, this is a hardware quirk of the amp's internal DSP routing:

```text
Guitar → Stompbox → Preamp (Pre-Gain CC 16 + EQ) ──┬──► Post-Gain (CC 20) ──┐
                                                   │                        ├──► Master Volume (Analog) → Speaker
                                                   └──► LOOPER (Rec/Play) ──┘
```

Because the looper records **before** `Post-Gain (CC 20)` and injects playback **after** `Post-Gain` straight into the analog `Master Volume`, a low `Post-Gain` makes your live guitar quiet while the loop plays at 100%.

**How to fix it:**
- Tap the **`UNITY 127`** button on the **Looper** tab (sets `Post-Gain (CC 20)` to `127`) and control overall room loudness using the physical **Master Volume** and **Power Sponge** knobs on the amp.
- To make your backing loop sit slightly *under* a lead solo, roll down your guitar's volume knob slightly while recording the loop (or record with a cleaner/lower `Pre-Gain` patch), then play at full guitar volume on playback.

---

## MIDI Implementation Reference (Vypyr VIP)

| Function | MIDI Message | Values |
| :--- | :--- | :--- |
| Select Preset | `Program Change` (`0xC0`) | `0–127` (`0–15` = Banks A–D × Red/Org/Yel/Grn) |
| Looper Record / Play / Overdub | `Note On / Off` (`0x90` / `0x80`) | Note `0` (`0x00`) |
| Looper Stop / Hold Clear (~1.8s) | `Note On / Off` (`0x90` / `0x80`) | Note `2` (`0x02`) |
| Tuner Toggle | `Note On` (`0x90`) | Note `21` (`0x15`), vel `127` = On, `0` = Off |
| Tap Tempo | `CC 56` (VIP) / `Note 11` (Sanpera) | Pulse `127` → `0` |
| Wah / Pitch Enable | `CC 5` | `127` = On, `0` = Off |
| Wah / Expression Pedal | `CC 6` | `0–127` |
| Amp Model | `CC 8` | `1–12` |
| Stompbox / Instrument Model | `CC 10` | `0–22` (`10` = Bypass) |
| Amp Channel | `CC 12` | `0` = Red (Lead), `1` = Amber (Crunch), `2` = Green (Clean) |
| Pre-Gain / Low / Mid / High | `CC 16 / 17 / 18 / 19` | `0–127` |
| Post-Gain (VIP / X) | `CC 20` | `0–127` |
| Volume / Post-Gain (Gen 1) | `CC 7` / `CC 22` | `0–127` |
| Delay Feedback / Delay Level | `CC 21` / `CC 23` | `0–127` |
| Reverb Level | `CC 31` | `0–127` |

---

## Credits & License

- Inspired by community reverse-engineering efforts including [PySanpera](https://github.com/AgentSpyname/PySanpera) and [vypyr-connector](https://github.com/KUNszg/vypyr-connector).
- Peavey, Vypyr, and Sanpera are trademarks of Peavey Electronics Corporation. This project is an independent, unofficial open-source controller.
- Licensed under the [MIT License](LICENSE).
