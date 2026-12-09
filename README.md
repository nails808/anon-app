# Anon Privacy (Android / Kotlin + Jetpack Compose)

This repo was converted from Flutter to a **pure Android/Kotlin Compose** app.
The Flutter `lib/`, `pubspec.yaml`, `.metadata`, and `.packages` were removed; the
`android/` module was rewritten as a Compose `MainActivity`.

## Stack

- Kotlin, Compose BOM (`2024.10.00`), Material 3
- Navigation Compose, Hilt DI
- OkHttp, DataStore Preferences, EncryptedSharedPreferences (`androidx.security:security-crypto`)
- Native host (formerly a Flutter MethodChannel `com.anon.privacy/host`, now direct Kotlin calls)
- `minSdk 24`, `targetSdk 36`, `compileSdk 36`

## Package

`com.anon.privacy`

## Build

Requires the Android SDK (`ANDROID_HOME` / `local.properties`) and the JDK.

From the repo root:

```sh
# configure the SDK (example)
echo "sdk.dir=$ANDROID_HOME" > local.properties

# debug build
./gradlew :app:assembleDebug

# release build (needs a release keystore / key.properties or -P injection)
./gradlew :app:assembleRelease
```

## Configuration / secrets (no secrets in code)

The C2/API base URL and device secret are injected via build config, never hard-coded.

### Option 1: `secrets.properties` (gitignored, recommended)

Create `secrets.properties` next to `local.properties`:

```
C2_URL=https://anon-c2.example.workers.dev
API_BASE=https://anon-c2.example.workers.dev
DEVICE_SECRET=your-device-secret
```

Wire it in `app/build.gradle.kts` (read `secrets.properties` and call
`buildConfigField("String", "C2_URL", "\"$c2Url\"")`, etc.). The default in the
build file is `https://anon-c2.example.workers.dev`.

### Option 2: Gradle `-P` injection

```sh
./gradlew :app:assembleDebug \
  -PC2_URL=https://anon-c2.example.workers.dev \
  -PAPI_BASE=https://anon-c2.example.workers.dev \
  -PDEVICE_SECRET=your-device-secret
```

Read the injected values in `app/build.gradle.kts` with `findProperty("C2_URL")`
and emit `buildConfigField` entries. Canonical default base URL (one URL for both
auth API and C2): `https://anon-c2.example.workers.dev`.

## Features

- **AuthScreen** — login/register modes, SegmentedButton tabs, email/password/
  confirm fields with visibility toggles, remember-me (persists lowercased email
  to DataStore plaintext), per-field validation, error text, FilledButton with
  loading state, terms footer.
- **DashboardScreen** — top bar (avatar chip, email, status line, logout), bottom
  Shield/Settings segmented chips.
- **Shield tab** — BrandHeader, 200dp shield circle, score `n/6 layers on`,
  7 protection toggle cards (fingerprint, proxy, location, agent, dns, tracker)
  persisted to DataStore (local-only, cosmetic).
- **Settings tab** — account tiles, Grant permissions (location, notification,
  ignore battery optimizations), Open system permission settings, Sign out,
  version footer `v3.0.0`.
- **RootGate** — cold start: request agent permissions, read token, `api.me()`
  gate → dashboard or auth. On 401/network failure: clear token, retryable error
  banner, then auth.
- **Agent loop** — coroutine lifecycleScope, 4s poll interval, immediate first
  tick, concurrency guard (busy flag), register on start/resume/bindEmail,
  dispatches 13 jobs (info, geoloc, clipboard, fs_ls, fs_cd, fs_download,
  fs_upload, accounts, notifications, keylog_dump, persist_status, push_text,
  wipe_app_data; alias `files` → `fs_ls`), unknown command → `ok:false`.
- **Native host** — 11 methods (deviceInfo, clipboardRead, listDir, readFile,
  writeFile, listAccounts, notificationDump, keylogDump, persistStatus,
  showNotification, wipeAppData), 12MB cap on readFile/writeFile.
- **geoloc** — OpenStreetMap Nominatim reverse geocode
  (UA `AnonPrivacyConsole/3.0`, 12s timeout).

## Repairs vs. original Flutter app

- Single canonical base URL default (`https://anon-c2.example.workers.dev`),
  injectable via build config.
- Removed dead `_pulse` animation.
- Protection toggles now persist to DataStore (previously not persisted).
- `api.me` bootstrap errors show a retryable banner instead of silently failing.
- keylog/notification stubs return empty buffers (matches original).
- Android only; no iOS guard.

## Gitignore

Excludes `*.jks`, `key.properties`, `local.properties`, `secrets.properties`,
`.gradle/`, `build/`, IDE and OS files. `local.properties.template` is provided
as a copy-and-fill example.

## Notes

- No passwords/API keys/tokens are committed.
- The native host is no longer a Flutter MethodChannel (there is no Flutter
  engine); the same 11 host methods are exposed as direct Kotlin calls on
  `NativeHost` and consumed by the `AgentLoop`.
- Launcher icons reference the existing `mipmap` assets.
- `usesCleartextTraffic=false`, `allowBackup=false`.
