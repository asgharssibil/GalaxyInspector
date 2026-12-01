# Galaxy Inspector V5 — Local ADB (uncompiled alpha source)

این پروژه از رابط و مراحل تست نسخه ۴ استفاده می‌کند. مسیر Shizuku با Local ADB جایگزین شده است. این بسته سورس است، APK نیست. به علت نبود SDK و دسترسی شبکه در محیط ساخت، کامپایل جاوا و نصب واقعی انجام نشده است.

## Build
JDK 17, Android SDK 35, Gradle 8.9, AGP 8.7.3. Run `gradle :app:assembleDebug` or upload the project root (including `.github/workflows/build.yml`) to a GitHub repository and run the workflow. The workflow builds and verifies the APK and uploads an Actions artifact. It has not been run. Third-party dependencies: LibADB Android 3.1.1 (https://github.com/MuntashirAkon/libadb-android), Conscrypt and Bouncy Castle. LibADB documentation notes that it is not security audited. Review dependencies before distribution.

## Use after successful build
Enable Developer options and Wireless debugging, on trusted Wi-Fi. Keep the system pairing dialog open using split screen. Enter its port and six-digit code in the app, then enter the separate connection port shown on the main Wireless debugging screen. Only loopback (127.0.0.1) is used. Pairing keys are held in memory; re-pair after app process restart. No arbitrary shell input or remote addresses. The diagnostic command reads system properties, battery report and selected sysfs files only. It does not retrieve personal files or change Android settings. The connection is closed after the scan; turn Wireless debugging off and forget the paired device afterward. If Samsung Auto Blocker prevents debugging, the app cannot bypass it. Do not disable safeguards on a device you do not own or have permission to inspect.

## Limitations
The scan checks Shell UID 2000, model and start/end markers, but cannot prove originality of a component or guarantee reading Samsung-protected values. The test wizard retains manual steps that require user confirmation. APK build, pairing/TLS interoperability and real-device operation are not verified; the dependency has known reports of stream errors. JS syntax and shell syntax checked locally only.
