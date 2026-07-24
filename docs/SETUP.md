# Setup & Run Guide — WiFi Mapper

Step-by-step instructions to get the project building and running from a clean machine, plus the exact commands for command-line builds.

## 1. Prerequisites

| Requirement | Version | Notes |
| --- | --- | --- |
| Android Studio | Koala (2024.1) or newer | Bundles a JDK (JBR 17/21) — no separate Java install needed |
| JDK (CLI builds only) | 17 or 21 | Android Studio's bundled JBR works fine |
| Android SDK | Platform 34+ installed | Installed via Android Studio's SDK Manager |
| Gradle | none needed | The Gradle 8.7 **wrapper is included** (`./gradlew`) |
| Device | Physical Android phone, Android 8.0 (API 26)+ | **An emulator will not work** — it has no real Wi-Fi radio, so scan results are always empty |

## 2. Open & run in Android Studio (easiest)

1. **File → Open** and select the project root (`mobile-wireless-app/`).
2. Wait for **Gradle sync** to finish (first sync downloads dependencies — needs internet once).
3. Enable **USB debugging** on your phone (Settings → Developer options) and plug it in.
4. Select the device in the toolbar and press **Run ▶**.
5. On first launch, tap **Grant permission** on the rationale screen and allow
   *Location* (and *Nearby devices* on Android 13+). Also make sure system
   **Location services are ON** — Android hides Wi-Fi scan results otherwise.

## 3. Build & install from the command line

```bash
cd mobile-wireless-app

# Point JAVA_HOME at any JDK 17/21. Android Studio's bundled one works:
export JAVA_HOME="$HOME/Documents/appimages/android-studio/jbr"   # adjust to your install

# Build a debug APK
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# Or build + install onto the connected device in one step
./gradlew installDebug
```

`local.properties` must point at your Android SDK (Android Studio writes this
automatically; for pure-CLI setups create it yourself):

```properties
sdk.dir=/home/<you>/Android/Sdk
```

Manual install with adb, if you prefer:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.artifexone.wifimapper/.MainActivity
```

## 4. Using the app (quick tour)

1. **Scanner tab** — live list of visible APs. Use the band chips to filter; the refresh
   icon forces a scan (the OS may still throttle — a banner tells you when).
2. **Channels tab** — 2.4 GHz congestion chart and the recommended channel (1/6/11),
   plus a 5 GHz occupancy list.
3. **Surveys tab** — create a survey: give it a name, pick the target network from the
   dropdown (or type an SSID), optionally choose a floor-plan image.
4. **Survey detail** — walk to a spot, tap that location on the canvas to record the
   current RSSI. After ~3+ points the heatmap appears (green = strong, red = weak).
   Long-press a point to delete it. Use the top-bar actions to export **CSV** or **PNG**
   (saved to Downloads).

## 5. Troubleshooting

| Symptom | Cause / fix |
| --- | --- |
| Empty scan list | Emulator (use a real phone), Wi-Fi off, permission denied, or system Location services off — the app shows a banner for each case |
| "Results may be cached (throttled)" banner | Android limits foreground apps to ~4 scans / 2 min. Wait ~35 s; cached results are still shown |
| Gradle sync fails on JDK version | Use JDK 17+ (Settings → Build Tools → Gradle → Gradle JDK → pick the embedded JBR) |
| `SDK location not found` | Create `local.properties` with `sdk.dir=` as shown above |
| "Sample not recorded" snackbar in a survey | The survey's target SSID/BSSID isn't currently visible — stand where the network is in range |
| Exports not visible | Check the **Downloads** folder (saved via MediaStore); the snackbar shows the exact location |
