# ANON — Android device anonymisation

ANON is an Android privacy and device-anonymisation application. It combines identity-surface controls, network filtering and location controls to reduce the amount of device and connection information exposed during app activity.

## Privacy layers

ANON brings together several privacy controls:

- **Device fingerprint controls** — choose and save a browser user-agent preset or custom user-agent string for the device fingerprint layer.
- **Proxy path** — a saved proxy layer setting presented in the app, with its own Shield-opened status screen.
- **GPS location** — preview a saved location or the device's actual location on an OpenStreetMap-based map, with address lookup for saved locations.
- **DNS firewall** — filters DNS lookups using the EasyList and EasyPrivacy domain lists.
- **Agent loop** — the background protection agent that coordinates feature state on the device.

Coverage depends on Android version, device implementation, application behaviour, routing configuration and the permissions available to the installed build. Spoofing and filtering do not guarantee complete anonymity or prevent every form of identification.

Pure Android/Kotlin Compose app. Material 3 only for UI (colorScheme, typography, NavigationBar, SegmentedButton, Card, ListItem, Switch, TopAppBar).

## Stack

- Kotlin, Compose BOM (`2024.10.00`), Material 3
- Navigation Compose, Hilt DI
- OkHttp, DataStore Preferences, EncryptedSharedPreferences
- Native host (direct Kotlin; no Flutter)
- `minSdk 24`, `targetSdk 35`, `compileSdk 35`

## Package

`com.anon.privacy`

## Build

Requires Android SDK + JDK 17.

```sh
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleRelease   # signed release when key.properties / secrets are configured
./gradlew :app:assembleDebug
```

GitHub Actions builds the signed release APK, publishes it as `anon.apk` on the latest GitHub release, then applies D1 migrations and deploys the Worker.

## Secrets

`secrets.properties` (gitignored) or `-P`:

```
C2_URL=https://anon-c2.example.workers.dev
API_BASE=https://anon-c2.example.workers.dev
DEVICE_SECRET=your-device-secret
```

Auth responses (`POST /api/login`, `POST /api/register`) return `{ token, user }`. The app stores `token` in EncryptedSharedPreferences and uses Bearer auth for `/api/me` and logout.

## Worker

`worker/` is the Cloudflare Worker C2 + auth API (D1). See `worker/AUTH.md`.

## Features

- AuthScreen — Material 3 SingleChoiceSegmentedButtonRow, OutlinedTextField, Button
- Dashboard — TopAppBar, NavigationBar (Shield / Settings), Cards + ListItem + Switch layers
- Shield cards open the Firewall, GPS, Fingerprint and Proxy screens when their layer is on
- Agent loop, NativeHost — device info, clipboard, filesystem, accounts, buffers and status

Compose is the only build path.
