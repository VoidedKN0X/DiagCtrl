# Changelog

What changed in each DiagCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/DiagCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.2.6 (2027-01-01)

Checked before this release was published, with builds shrunk like the released one, without internet, and without a crash. **On a Samsung Galaxy S9:** updated from 0.2.5 with the app lock on, where a wrong PIN was refused and the right one opened the app; a new PIN, with Back tapped twice while it was being saved; the lock off and on again, with restarts; the display test done by hand, and its report, with a long name and a note, saved and found again after a restart; seven settings changed, kept as well; and a panel that fills the screen on its side, when to lock again, in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. **Not tried:** the other tests of a phone, and a real fingerprint; nothing in them changed.

### Fixed
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. DiagCtrl has the same kind of panel; a narrow strip above it stays free now.
- With large text or the phone on its side, the question about settings that can't be read scrolls to its end, like the other questions.

## v0.2.5 (2026-12-29)

Checked before this release was published, with test copies shrunk like the released one that can't use the network, and without a crash of DiagCtrl. On a Samsung Galaxy S9: updated from 0.2.4 with the app lock on, the PIN was kept; the lock was turned off and on again, each with a restart; the display test was done and saved as a report; "Forgot PIN?" could be read to its end and had whole buttons, in four languages at the largest text and in English at the normal size, upright and on its side; the status bar behind an open list followed a change between light and dark; the icon in the list of apps and on the home page, by day and by night, and in Android's themed icons. On an Android emulator: the question for the business name in three text sizes, on its side and with the keyboard open. **Not tried:** a real finger, the other tests of a phone, and other home screens than the one of the test phone.

### Fixed
- With the phone on its side, or with large text, a question uses more of the screen and scrolls as a whole, so that a long one can be read to its end. Buttons that don't fit beside each other stand under each other.
- While a list is open at the bottom of the screen, the letters of the status bar follow a change between light and dark.
- The app's icon stands in the middle of the round shape that Android cuts out.

## v0.2.4 (2026-12-27)

Checked before this release was published. On a Samsung Galaxy S9 with a build like the released one: updated from 0.2.3 with the app lock on, where the PIN and the settings were kept and a wrong PIN was refused; Back pressed twice while a new PIN was being saved; the lock turned off, and on again after a restart; the PIN page on its side in German at the largest text, also turned in the middle of a PIN; the main pages opened; the settings saved to a file and taken back. On an Android emulator with a test build: settings saved after Android had ended DiagCtrl behind its file page; settings that can't be read, where no file was written and an earlier one stayed as it was; damaged settings with "Try again" and "Start over"; a damaged lock file, where the PIN still worked, and its copy damaged as well, where DiagCtrl stayed locked; a setting that couldn't be saved; a pretended fingerprint in Android's own prompt, where the switch asked for the PIN first; "Forgot PIN?" with a real screen lock, which changed nothing until the screen lock was given; and a report saved as a PDF, also after Android had ended DiagCtrl behind the file page. **Not tried:** a real finger, "Forgot PIN?" on a phone with a screen lock, a phone with full storage, the tests themselves.

### Changed
- **Turning on fingerprint unlock asks for your PIN first.** That way nobody can add their own finger while the app happens to be open. If it is on already, nothing changes.

### Fixed
- A setting that can't be saved, for example because the phone's storage is full, says so. Before, the switch only jumped back.
- Turning the lock off is refused when the app locks at that same moment.
- Back and Cancel no longer leave a PIN page while your PIN is being checked or saved. The page says "Saving…" meanwhile.
- The PIN keys no longer move when a longer message comes or goes.
- After a wrong PIN, some of the keys you had pressed lost their background.
- With the phone on its side, the PIN keys were below the edge of the screen. They now stand beside the dots.
- When your settings can't be read, saving them to a file leaves no empty file behind.

## v0.2.3 (2026-12-25)

Some phones no longer give apps the keys they keep in the phone's separate security chip after a system update. DiagCtrl then called a right PIN wrong, and couldn't open your saved reports.

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones, made-up reports, and stand-ins for a busy and a lost key and for the fingerprint, without internet and without a crash: updating from 0.2.2 with the app lock on, where the reports stayed; turning the lock off and on again; a busy key, after which the reports were back; a lost key, where new reports were saved and the old ones joined them when the key worked again; the way back in with a fingerprint when the PIN's key was lost; damaged settings, which 0.2.2 silently replaced by the standard ones and this version says and keeps, with "Try again" and "Start over"; a damaged lock file, where the PIN still worked; and "Forgot PIN?" to the end. **Only in automatic tests:** a full storage, a lock that can't be turned off or reset because nothing can be saved, and both lock files damaged. **Only read in the code:** what the page with your reports says while some can't be opened. **Not tried:** the tests of the phone themselves, a phone that really lost its keys and a real fingerprint.

### Fixed
- **Your PIN is no longer called wrong when the phone's key is the problem.** The lock screen says what is going on, such a try doesn't count, and after your fingerprint, or after resetting the lock with your phone's screen lock, you choose a PIN again. Your reports stay.
- **When the phone's secure storage is only busy for a moment,** DiagCtrl tries again by itself, and your reports open without a restart. Before, they were put aside until the next start.
- **A report is never saved unencrypted any more.** If it can't be encrypted, DiagCtrl says so, keeps it as long as it is open, and keeps trying to save it.
- **A damaged settings file no longer silently turns your settings back to the standard ones.** DiagCtrl now says that it can't read them, with "Try again" and "Start over", and changes nothing meanwhile. Until then "Hide in screenshots" and "Hide in recent apps" are on.
- **A save that can't be put in its place no longer removes the copy that was there.**
- Turning the app lock off only counts once that is saved. When it can't be, the lock stays on, your PIN keeps working and DiagCtrl says so.

### Changed
- Keys that still work move by themselves to new ones that aren't in the separate security chip, one step per start, and your PIN's the next time you enter it, so another system update can't lock them the same way.

### Good to know
- Reports encrypted with a key the phone really lost can't be opened by any version of DiagCtrl. They are kept on the phone, and join the new ones if the key ever works again. "Delete all reports" deletes them too.

## v0.2.2 (2026-12-23)

Checked before this release was published, with test builds on a Samsung Galaxy S9: updating from 0.2.1 with the app lock on, and the proximity and light test, watched in the phone's own sensor log: in 0.2.1 both sensors stayed on after you left the app; in this version they go off when you leave and on again when you come back.

### Fixed
- **The proximity and light sensors stop when you leave DiagCtrl** with their test open.
- **The connector test and the Device page** only refresh while they're on screen.

## v0.2.1 (2026-12-23)

Seen on a Galaxy S9 with the code of this version, in English: the update from 0.2.0 with a saved report and its note kept and the PIN still working, also at the second start; the report's note in the list; the reset with both questions, after which nothing was left; and a reset that was cut off, finished at the next start. Not tried: a phone with its own screen lock (you then confirm with that first), and the other languages on the phone.

### Changed
- **"Forgot PIN?" erases everything DiagCtrl keeps on the phone:** your saved reports, this session's results and settings. Until now the reports were deleted in the background, so an app closed at that moment could leave them behind without a lock. The page lists what goes and asks twice. The reset is written down first, and one that was cut off is finished at the next start.
- **Saved reports are easier to tell apart:** in the list, and when you compare two, the first line of a report's note stands before its date.

## v0.2.0 (2026-12-22)

Checked on a phone with a debug build before this release was published: the update from the previous version keeps the saved reports, comparing two reports, exporting settings (the file was read back: no app lock, no PIN) and importing them, also when the phone is turned while the question is open, the port page with the phone connected to a computer, and Tests, Reports, Compare and Settings in four languages, light and dark, with large text and in landscape. Not checked on a phone: the port test with real headphones or with a USB device plugged in, and the fixes for 0 charge cycles and for a silent speaker (unit tests only).

### Added
- **Headphone and USB port test.** Plug in wired headphones (3.5 mm or USB-C), connect the phone to a computer or plug in a USB device: the page shows what the phone notices. With headphones a tone plays in them and you say whether you heard it; a computer or USB device the phone recognises proves the port's data pins by itself. It's the 23rd test, under Battery and charging, and part of the full test.
- **Compare two reports.** Open a saved report and tap **Compare with another report**: every test shows its result before and after, with what got fixed, what got worse and what stayed the same counted at the top. It warns when the two reports look like they are from different phones.
- **Export and import settings.** Settings › Export and import saves the business name, technician, contact line and privacy switches as a JSON file in a place you pick, and reads them back on another phone. The file never holds the app lock, its PIN or a report; the question stays open when the phone is turned, and importing can turn Hide in screenshots and Hide in recent apps on but never off, and never touches the app lock.
- **Tap the tab you're on to go back to the top** of Tests, Reports or Device (the side rail in landscape does the same).

### Changed
- **The blur behind the tab bar** is the app's own code now, drawn only when what's behind it changes, instead of a library's. It looks the same.
- **The glowing ring on Tests** no longer needs a blur in every frame, and stays round in landscape.

### Fixed
- **"0 charge cycles" on phones that don't count them.** Android reports 0 when the battery has no cycle counter; the Battery test and the Device page now say "Not available" instead of showing a count nobody measured.
- **A speaker or earpiece test can no longer pass on silence.** A recording next to digital silence could show a "clear" tone by accident of rounding; the tone must now really be there.
- **A quick check test that broke off** ends as skipped (as on its own page) instead of staying on "Waiting", and can be opened to finish by hand.
- **Long values on the Device page** (a build number, memory sizes in large text) wrap within their half of the row instead of squeezing the name beside them to one letter.
- **Turning the phone no longer resets the page you're on.** On phones wide enough for the side rail in landscape, turning the phone went back to the Tests tab and lost the scroll position.
- **Landscape:** the labels in the side rail keep a margin and never run into the edge.
- **Landscape with large text:** the tabs in the side rail scroll when they don't all fit, instead of being squeezed into each other.

### Security and privacy
- **The keyboard is asked not to learn** from what you type in DiagCtrl (report names, notes, your business details).
- **Releases are signed with APK Signature Scheme v3** as well as v2 (same key, so it installs as a normal update), and every build now checks the app's permission list, its libraries against known vulnerabilities, and that the app writes nothing to the system log.

## v0.1.6 (2026-12-16)

Checked on phones with a debug build before this release was published: the tests list, the storage, memory and battery tests, reports, the device page, Back, the app being closed by Android in the background, large text and display size, landscape, light theme and every language. The camera, microphone, sound, Wi-Fi, Bluetooth, NFC, GPS and fingerprint tests were not run for this release.

### Fixed
- **Back tapped twice quickly** (for example on Settings or the profile page) no longer closes the main screen too: it used to leave an empty screen with only the tab bar until you switched tabs.
- **Switch explanations in Settings are never cut short.** With larger text or a longer translation they ended in "…" after three lines; they now show in full.

### Changed
- **Large text and display size:** every tab in the tab bar keeps its full size, and the selected tab shows its name only when it fits whole (otherwise just its icon). Empty and error messages keep clear of the tab bar and scroll when they don't fit.
- **Landscape:** screens keep clear of side navigation buttons and the camera cutout on phones that have them at the side.

## v0.1.5 (2026-12-15)

The new position of the tab bar was checked on a phone with a debug build before this release was published; the rest is built and checked by CI.

### Changed
- **The floating tab bar sits lower.** It is now 12 dp above the navigation bar instead of 28 dp, so it sits closer to the bottom edge and covers less of the screen. Everything that floats above it (buttons and pop-up messages) and the room left at the end of lists move down with it, so the gaps stay the same.

### Documentation
- README: the Ctrl series table now lists AuthCtrl, the new offline two-factor authenticator (TOTP, HOTP, Steam, Yandex and mOTP codes in an encrypted vault, with Aegis-compatible backups). Docs only; the app itself is unchanged.

## v0.1.4 (2026-12-13)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **Give permissions back.** When you're done testing someone's phone, tap **Give permissions back** at the bottom of the Tests tab (after at least one test) or on a saved report. DiagCtrl then hands back its camera, microphone, location and nearby-devices access on that phone: Android takes it back as soon as you leave DiagCtrl (the app closes then), and the row says so until then. Your reports stay; the next test simply asks for access again. Before, DiagCtrl kept that access on the customer's phone until it was uninstalled. Uninstalling afterwards is still the best, and the README now says both. In English, Dutch, French and German.

### Security
- **The shared PDF doesn't stay in the cache any more.** "Share PDF" has to write an unencrypted copy of the report (with its title, note and your business and contact details) to DiagCtrl's private cache so the other app can read it. That copy used to stay until the next share, even after **Delete all reports** or **Forgot PIN?**. Now it is deleted 10 minutes after the share, at the next start of DiagCtrl, and right away by Delete all reports and Forgot PIN?. If you ever share to an app that only picks the file up much later, share it again.
- **Nearby-devices scans are declared as never used for location.** The Wi-Fi and Bluetooth scans only count networks and devices, and Android is now told so (`neverForLocation`), so it doesn't treat them as location access. Location is still asked for the GPS test and because Android needs it for the Wi-Fi scan results. **Check on a phone:** with this flag Android leaves some beacon-type Bluetooth devices out of scans, so the Bluetooth device count can be a little lower than before.
- Removed unused app-lock code copied from SumCtrl (the "Calculate pop-up" side trip). It was never used in DiagCtrl, so nothing changes for you; it just can't be wired up by mistake later.

### Documentation
- README: the permission table now mentions "change Wi-Fi state" (used to start the Wi-Fi scan).

## v0.1.3 (2026-12-13)

### Changed
- **Camera megapixels say when they're the app size:** some phone makers (Fairphone, for one) keep a camera's full resolution for their own camera app and only give other apps a reduced size. The 0.1.2 fix can't see past that, so on those phones a 50 MP camera still reads as about 13 MP. The cameras test now labels such a number "13 MP for apps", so a report doesn't suggest the camera is worse than its spec sheet. Phones that do report the full resolution show the plain megapixels as before.

## v0.1.2 (2026-12-13)

Fixes from the first full hands-on test (all 22 tests) on a Fairphone 6.

### Fixed
- **Camera megapixels:** cameras with a "Quad-Bayer" sensor (most 48 and 50 MP cameras) report a binned picture size to apps, so a 50 MP camera was listed as about 13 MP. The cameras test now uses the sensor's full resolution when the phone reports it, so the number matches the one on the box.

### Changed
- **Fingerprint and face result:** a successful scan now says "Finger recognised: Yes". The "Not recognised: 0" line, which read like a failure, is renamed to "Missed scans" and only shows when a scan actually missed.

## v0.1.1 (2026-12-13)

Fixes from the first test runs on a phone (Fairphone 6, Android 17).

### Fixed
- **Earpiece test:** some phones quietly play "earpiece" sound through the loudspeaker, which made the earpiece pass without being tested. The tone is now sent to the earpiece more firmly, and the test checks where Android really played it; if it went to another speaker, the test asks you to listen instead of passing.
- **Memory size:** a phone that reports a little more than its memory size (for example 12.04 GB on a 12 GB phone) was shown as the next size up (16 GB). It now shows the size it's sold with.
- **Charging current:** the current was read as milliamperes while Android gives microamperes, so a full battery showed thousands of milliamperes. It now shows the right value, on the Device tab and in the charging test.

### Changed
- **Tone over noise** in the speaker and earpiece results is shown in decibels (up to 60 dB, which means plainly clear) instead of a huge multiplier.
- **Skipped tests say why in the list:** the Tests tab and the quick check now show a skipped or failed test's note (for example "Turn on Bluetooth to test it") instead of its first measurement.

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
