# Datum

**No ads. No tracking. No waiting 15 seconds for a fake "X" button just to check a damn compass.**

Datum is a fast, lightweight, all-in-one Android field instrumentation and sensor utility built with **Kotlin & Jetpack Compose**.

I built this app simply because I was sick and tired of existing compass, level, and sensor apps being bloated with full-screen ads, pop-ups, and subscriptions. When you need a quick bearing, altitude, or bubble level, you should get it instantly.

---

## Why GitHub Only?

Datum is distributed **exclusively on GitHub** because I have zero intention of paying Google's $25 Play Store developer registration fee just to give away a free, ad-free tool.

If anyone wants to fork it, package it, and publish it on the Google Play Store, F-Droid, or anywhere else, **you are more than welcome to do so**—just keep it free and clean.

---

## Features

All instruments feature a high-contrast, dark HUD interface designed for readability and low battery draw, with real-time sensor smoothing and multi-language support (English, Italian, with more coming).

* **Artificial Horizon:** Real-time pitch and roll attitude indicator with smooth exponential damping/inertia and upright portrait coordinate remapping.
* **Bubble Level & Inclination:** Precision 2-axis digital level with target tare/zeroing and instant reset.
* **Compass:** Clean, zero-latency heading and bearing readout (no ads blocking your North).
* **Solar & Dish Aligner:** Azimuth and tilt target alignment tool (Solar South, Solar North, Satellite Dish, Custom) with smoothed radar reticle and circular 0/360 wrap-around handling.
* **Dual Altimeter & Variometer:** Side-by-side barometric and GPS altitude readings, vertical speed (m/s and ft/min) with dead-zone stabilization, pressure trend indicator, and QNH calibration.
* **Seismograph & G-Meter:** Live acceleration waveform chart, current and peak magnitude (m/s² and G), selectable scale ranges, and configurable vibration alarm thresholds.
* **Sound Meter & FFT Analyzer:** Real-time decibel (dB) monitor with live spectrum/waveform display, MIN/MAX/PEAK tracking, and reset controls.
* **Cellular Signal Info:** Multi-SIM / Dual-SIM aware signal card displaying all active carriers, real dBm readings, and signal levels (0-4).
* **Lux Meter / Light Meter:** Ambient light sensor readout for quick exposure and illumination checks.
* **Data Logger:** Synchronized multi-sensor recording (GPS, Barometer, Compass, IMU, Lux) with configurable sampling frequency and export support.

---

## Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose (Material 3)
* **Architecture:** Local hardware sensor streams (SensorManager, LocationManager, SubscriptionManager, TelephonyManager)
* **Localization:** Android strings.xml resources (values/, values-it/)

---

## Build from Source

1. Clone the repository:
   git clone [https://github.com/gentuser/Datum.git](https://github.com/gentuser/Datum.git)
   cd Datum
2. Build the debug APK:
   ./gradlew assembleDebug
3. Install app/build/outputs/apk/debug/app-debug.apk on your Android device (make sure to grant location, microphone, and phone state permissions if you want full GPS, Sound Meter, and Dual-SIM cellular signal readings).

---

## License

Feel free to use, modify, redistribute, or publish it. Keep it ad-free.
