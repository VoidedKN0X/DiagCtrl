# Security policy

Thank you for helping keep DiagCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/DiagCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of DiagCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

DiagCtrl has no server and no internet permission: everything stays on your phone. So these count:

- Any way for DiagCtrl to send your data off the phone, or for a report to end up somewhere you didn't choose
- A report, the Device page or a test keeping or showing something personal: a serial number, IMEI, account, network or device name, your position, a recording or a camera frame
- Ways around the app lock, or protected screens showing up in screenshots when they shouldn't
- Another app on the phone being able to read DiagCtrl's data or make DiagCtrl do something you didn't ask for
- Weaknesses in the app lock PIN
- Anything that lets someone run code or read files they shouldn't

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
9C:91:E8:6E:9B:E7:67:81:89:8E:34:ED:44:AB:24:D9:06:F7:03:A9:1F:EE:35:BE:94:27:55:1B:92:68:7C:ED
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
