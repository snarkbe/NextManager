# NextManager

Native Android client for [NextDNS](https://nextdns.io) (Kotlin, Jetpack Compose, Material 3), built on the official API (https://docs.nextdns.io/).

Independent project, not affiliated with or endorsed by NextDNS Inc.

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="19%" alt="Status">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="19%" alt="Analytics">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="19%" alt="Lists">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="19%" alt="Logs">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="19%" alt="Settings">
</p>

## Download
- APK: [GitHub Releases](https://github.com/snarkbe/NextManager/releases/latest). Requires Android 9 or later.
- Automatic updates: add `https://github.com/snarkbe/NextManager` to [Obtainium](https://github.com/ImranR98/Obtainium).

Every release is signed with the same key, so updates install over the previous version.

## Sign-in
With an API key (my.nextdns.io → Account → API), encrypted on the device with the Android Keystore. There is no email/password login: the API does not officially support it.

## Screens
- **Status**: whether NextDNS protects this phone (test.nextdns.io + Android Private DNS), profile in use, 24-hour stats, profile list, endpoints (DoT, DoH, IPv6, linked IP) and per-platform setup guides.
- **Analytics**: queries and blocked queries over time (24 h, 7 days, 30 days, 3 months, per device), top domains, top blocked domains, block reasons, devices, destination countries, protocols. Tap a domain to open its logs.
- **Lists**: allowlist and denylist (add, enable/disable, delete), rewrites.
- **Logs**: filters by status (blocked, allowed…) and by device, search, live mode, infinite scroll. Tap an entry to allow or block it.
- **Settings**: security, privacy (blocklists, native tracking), parental control (services, categories), logs (retention), block page, performance, profile rename, log clearing.

Light and dark themes, optional wallpaper colors (Android 12+).

## Build
```
gradlew assembleDebug
```
`local.properties` must point to the Android SDK (`sdk.dir`). APK: `app/build/outputs/apk/debug/app-debug.apk`.

Debug builds accept the API key `demo`: a made-up account answered locally, used for the screenshots. Release builds do not include it.

## Languages
UI text lives in `app/src/main/res/values/strings.xml` (English, default) and `values-fr/strings.xml` (French). To add a language, copy that file into `values-xx/`, translate it and rebuild: it shows up in the in-app language menu and in Android's per-app language settings (Android 13+) with no code change.

## License
[GPL-3.0](LICENSE)
