# Changelog

What changed in each DiagCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/DiagCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.0 (2026-12-13)

The first release of DiagCtrl: an offline app that tests every part of a phone and turns the results into a report.

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **Quick check:** every test that needs nobody runs in a row in about two minutes, with the screen kept on. Tests that can't decide by themselves end as skipped, and you can finish them by hand from the list.
- **Full test:** goes through all 22 tests one after the other and ends on saving the report.
- **Screen tests:** full-screen colours at full brightness (red, green, blue, white, black, two greys and a gradient) for dead pixels, lines, tints and burn-in; a touch grid that has to turn fully green; a multi-touch counter.
- **Sound tests:** the loudspeaker and the earpiece play a tone and the microphone listens for it, so they pass without anyone listening. Each microphone the phone lets apps choose records the tone (or the main and video microphones). If the tone isn't heard, you can play it again and judge it yourself, or record your voice and hear it back.
- **Camera tests:** every camera opens in turn, including separate lenses of a multi-camera where the phone allows it. A black-and-white frame from each is shown on screen (never saved) and checked for a real picture. Each flash can be turned on and off.
- **Sensor tests:** accelerometer, gyroscope, compass, barometer, gravity and rotation readings checked against what makes sense; proximity and light pass by themselves when you cover the top of the screen; fingerprint and face unlock with a real scan.
- **Buttons and vibration:** volume up and down are caught without changing the volume, and the power button is detected by the screen turning off and on. The vibration motor is felt by the accelerometer, with the phone on a table.
- **Wireless tests:** Wi-Fi bands, standard and a network scan; a Bluetooth scan; NFC, with an optional card read; GPS satellites and time to a fix; SIM state, eSIM support and mobile signal. Buttons take you straight to turning on Wi-Fi, Bluetooth, location or NFC when a test needs it.
- **Battery and charging:** health, temperature, voltage, charge cycles (Android 14+ phones that report them) and an estimate of the full capacity; with a charger plugged in, ten seconds of charging current and power.
- **Storage and memory:** writes up to 256 MB of test data, syncs it, reads it back and compares every byte, and reports the write speed; a quick check of a block of memory.
- **Device tab:** model, Android version, security update, chipset, CPU cores, memory, storage, display resolution and refresh rates, a live battery readout, every camera and every sensor.
- **Reports:** save a session with a name and a note. Each report lists the phone's model and specifications and every result with its measurements. Share it as a PDF or as text, or save the PDF to a folder. Your business name, technician and a contact line go on every report if you set them under Settings > Reports.
- **Private by design:** no internet permission; saved reports encrypted on the phone; recordings and camera frames only in memory; Wi-Fi, Bluetooth and GPS only count what they find. Nothing that identifies the phone's owner goes in a report.
- **App lock** with its own PIN and optional fingerprint unlock, **Hide in screenshots** and **Hide in recent apps**, like every Ctrl app.
- **English, Dutch, French and German**, following the phone's language.
- **Ctrl Tonal look** in green, dark and light following the phone, with colours from the wallpaper if you turn that on.
- **Easter eggs:** a small celebration when everything passes, and one more for whoever taps the ring enough.
