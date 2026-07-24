# WiFi Mapper

**An offline Android app that scans nearby Wi-Fi, scores 2.4 GHz channel congestion, and builds interpolated RSSI coverage heatmaps from a manual walk-around survey.**

WiFi Mapper is a fully offline, no-login Android app (Kotlin + Jetpack Compose, Material 3) for understanding the Wi-Fi environment around you: which access points are visible, how crowded the 2.4 GHz band is and which channel to pick, and where signal is strong or weak across a floor plan.

## Features

- **Live AP scanner** — lists every visible access point with SSID, BSSID, RSSI (dBm), frequency, channel, band (2.4 / 5 / 6 GHz), channel width (20/40/80/160/320 MHz), and a derived quality rating (Excellent / Good / Fair / Weak). Filter by band, throttle-aware auto-refresh plus manual refresh, and a "last updated" timestamp.
- **2.4 GHz channel congestion chart** — channels 1–13 with an overlap-aware congestion score that weights each AP by its signal strength (a strong near AP hurts more than a faint far one), and a recommendation of the least-congested of the classic non-overlapping channels **1 / 6 / 11**. A companion **5 GHz occupancy list** groups the APs seen per 5 GHz channel.
- **Manual coverage survey** — tap a floor-plan or grid canvas to drop RSSI sample points for a target SSID/BSSID. The app renders an **IDW (inverse-distance-weighted) heatmap** from green (strong) to red (weak), persists surveys and sample points in Room, and exports results as **CSV** and **PNG**.

## Screenshots

_Placeholder — add screenshots of the Scanner, Channel Analyzer, and Survey/Heatmap screens here._

| Scanner | Channel analysis | Coverage heatmap |
| --- | --- | --- |
| _(screenshot)_ | _(screenshot)_ | _(screenshot)_ |

## Tech stack

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3, Compose Canvas for the chart and heatmap
- **Architecture:** MVVM with `StateFlow`, single-Activity, Navigation Compose
- **Persistence:** Room (KSP)
- **Build:** Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`)
- **SDK:** min SDK 26, target/compile SDK 34, Java/JVM 17
- **Runtime:** fully offline, no network, no login, no analytics

## Android APIs used (and why)

| API | Why it's used |
| --- | --- |
| `WifiManager.startScan()` | Requests a fresh scan. Deprecated but still the only way to trigger a scan; return value is checked to detect OS throttling. |
| `WifiManager.scanResults` | Reads the current cached scan result set. |
| `WifiManager.SCAN_RESULTS_AVAILABLE_ACTION` | Broadcast the app listens for (via a `RECEIVER_NOT_EXPORTED` receiver) so results are read event-driven rather than by polling. |
| `ScanResult` fields — `level`, `frequency`, `BSSID`, `channelWidth` | Source of RSSI, frequency (mapped to channel/band via `ChannelUtils`), identity, and channel width. |
| `ScanResult.wifiSsid` (API 33+) | Preferred SSID accessor on Android 13+; falls back to the deprecated `SSID` string on older devices. |
| Runtime permissions — `ACCESS_FINE_LOCATION`, `NEARBY_WIFI_DEVICES` (API 33+) | Required to receive scan results. `NEARBY_WIFI_DEVICES` is declared **without** `neverForLocation` because the survey derives location-ish coverage data. |
| `MediaStore` | Writes CSV and PNG exports to shared storage without needing broad storage permissions. |
| Room | Local persistence of surveys and sample points. |
| Compose `Canvas` | Draws the congestion chart and the interpolated heatmap. |

## Build & run

> Full environment setup, CLI build commands, app tour, and troubleshooting: **[docs/SETUP.md](docs/SETUP.md)**.

1. Open the project in **Android Studio** (a recent Koala/Ladybug build or newer).
2. Let **Gradle sync** complete (the Gradle 8.7 wrapper is included, so no extra setup is needed).
3. **Run on a physical device.** An emulator has no real Wi-Fi radio, so it returns no scan data — the scanner, channel analyzer, and survey features all need a real device.
4. Grant location / nearby-Wi-Fi permissions when prompted. If denied, the app shows a rationale screen and degrades gracefully.

## How the heatmap interpolation works

Each survey stores a set of sample points, every point holding a normalized position `(x, y)` on the canvas and a measured `rssi` (dBm). To colour a pixel (or grid cell) at position `p` that has no direct measurement, the app uses **Inverse Distance Weighting (IDW)** with power `p = 2`:

```
              Σ  ( wᵢ · rssiᵢ )
value(p)  =  ───────────────────       where   wᵢ = 1 / dᵢ²
                  Σ  wᵢ

dᵢ = Euclidean distance from p to sample point i
```

Nearer samples dominate because their weight grows as `1/d²`; a sample exactly at `p` (d ≈ 0) returns its own value. Power 2 is the common default — it balances local fidelity against smoothness (higher powers make each point's influence drop off more sharply, lower powers over-smooth). The interpolated dBm value is mapped onto a **green → red** gradient (strong → weak).

## Known limitations

- **Scan throttling.** Android limits foreground apps to roughly **4 scans per 2 minutes**. The app paces automatic scans at 35 s, caches the last results, listens for `SCAN_RESULTS_AVAILABLE_ACTION`, and surfaces a "throttled" state instead of failing silently — but fresh data can still be delayed.
- **RSSI variance.** RSSI readings fluctuate by roughly **±5 dBm** even when stationary, and are affected by device orientation, your body, and multipath. Treat coverage maps as indicative, not exact.
- **RSSI only.** The app has no access to packet contents or HTTPS payloads — it measures signal strength only, not throughput or actual application performance.
- **Hidden SSIDs.** Networks that don't broadcast an SSID appear as `<hidden>` (BSSID-identified only).
- **6 GHz depends on hardware.** 6 GHz (Wi-Fi 6E) APs only appear if the device's radio and Android version support scanning them.
- **Heatmap accuracy depends on sample density.** IDW interpolates between samples; sparse or uneven sampling produces misleading gradients, especially far from any measured point.
