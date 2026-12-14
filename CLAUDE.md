# NextManager

Android client for NextDNS: Kotlin, Jetpack Compose, Material 3, single `app` module, official API only (API key login).

## Build and run
- `local.properties` must set `sdk.dir`. JDK 17+.
- `gradlew assembleDebug`: applicationId `app.nextmanager.debug`, so it installs next to the release build.
- `gradlew assembleRelease`: R8 + resource shrinking. Signed when `~/.gradle/gradle.properties` defines `NEXTMANAGER_STORE_FILE`, `NEXTMANAGER_STORE_PASSWORD`, `NEXTMANAGER_KEY_ALIAS` and `NEXTMANAGER_KEY_PASSWORD`; otherwise unsigned. Never commit those values.
- Bump `versionCode` and `versionName` in `app/build.gradle.kts` before shipping a release.
- Install: `adb install -r app/build/outputs/apk/release/app-release.apk`. From Git Bash, set `MSYS_NO_PATHCONV=1` for device paths such as `/sdcard`.

## Layout (`app/src/main/java/app/nextmanager`)
- `Api.kt`: `NextDnsApi` (OkHttp + org.json), models, and the test.nextdns.io check.
- `Store.kt`: API key encrypted with AES-GCM using an Android Keystore key; theme prefs.
- `MainActivity.kt`: `AppVm`, the `Screen` enum (bottom navigation), theme and language menu, login screen.
- Screens: `StatusScreen`, `AnalyticsScreen`, `ListsScreen`, `LogsScreen`, `SettingsScreen`.
- `Ui.kt`: shared components (`SectionCard`, `StatTile`, `CountTiles`, `guard()`, `str()`, `compact()`).
- `Theme.kt`: light/dark schemes, `StatusColors`, `ChartColors`.

## Conventions
- UI text lives only in `res/values/strings.xml` (English, default) and `res/values-fr/strings.xml`, kept sorted by key.
  - Use `stringResource()` in composables and `str()` elsewhere.
  - A new language is just a new `values-xx` folder: `generateLocaleConfig` adds it to the language menu.
- README, comments and commit messages are in English.
- Chart colors come from `ChartColors`. The dark values are separate steps, checked for contrast and color-blind separation; re-check them if they change.

## NextDNS API notes
- Base `https://api.nextdns.io`, header `X-Api-Key`. Docs: https://docs.nextdns.io/.
- Errors can come with HTTP 200 inside an `errors` array.
- Bare test.nextdns.io returns HTML, so query a random subdomain. Its `profile` field is the profile fingerprint, not the id.
- Profile settings use a partial PATCH with nested JSON. Array children are addressed by id.
- Analytics:
  - Time series use the `<breakdown>;series` path.
  - `destinations` needs `type=countries|gafam`.
  - `domains` accepts `status=blocked`.
  - The unidentified device id is `__UNIDENTIFIED__`.
- Rate limits: 300 reads and 60 writes per minute per profile.

## Not built yet
Create/delete profile, recreation schedules (parental control), SSE live logs (the Logs "Live" mode polls every 5 s).
