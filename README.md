# Anon Privacy (Android / Kotlin + Jetpack Compose)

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
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease   # needs key.properties / secrets
```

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
- Agent loop, NativeHost, accessibility + notification listener services

Compose is the only build path.
