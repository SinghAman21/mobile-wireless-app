# Viva cheat sheet — WiFi Mapper

Quick Q&A prep for a project examination.

### 1. Why does a Wi-Fi scanning app need location permission?

Since Android 8.1, Wi-Fi scan results are gated behind `ACCESS_FINE_LOCATION`. The list of nearby BSSIDs and their signal strengths can be used to infer physical location (BSSID databases pinpoint APs), so Android treats scan access as location-sensitive. On Android 13+ the app also requests `NEARBY_WIFI_DEVICES`. WiFi Mapper declares it **without** `neverForLocation`, because it genuinely derives location-ish data (the coverage map), so fine location remains required.

### 2. What do RSSI / dBm mean?

RSSI is Received Signal Strength Indicator, reported in **dBm** (decibels relative to 1 milliwatt). It's a **logarithmic** scale: every −3 dBm is roughly half the power, and −10 dBm is one tenth. Values are negative and closer to zero is stronger. Typical ranges: **−30 dBm** excellent (right next to the AP), **−67 dBm** good enough for reliable video/VoIP, **−75 dBm** fair, **−85/−90 dBm** unusable. The app buckets these into Excellent/Good/Fair/Weak.

### 3. How does 2.4 GHz channel overlap work, and why 1 / 6 / 11?

2.4 GHz channels are numbered 1–13, spaced only **5 MHz** apart, but each transmission is about **20–22 MHz wide**. So a signal on channel N bleeds into every channel within roughly ±4. That means adjacent channels interfere. Channels **1, 6, and 11** are spaced 25 MHz apart — far enough that their 22 MHz signals don't overlap — so they're the only trio that can coexist cleanly. The app recommends whichever of 1/6/11 has the lowest congestion.

### 4. How is the congestion score computed?

For each channel the app sums a **signal-strength weight** over every AP whose signal overlaps that channel (not just APs sitting exactly on it). Each AP's weight is `rssi + 100` (clamped ≥ 1), so a strong nearby AP contributes far more interference than a faint distant one. The recommended channel is the non-overlapping channel (1/6/11) with the smallest total.

### 5. What is IDW interpolation, and why p = 2?

Inverse Distance Weighting estimates an unknown value at a point from known samples, weighting each by `1/dᵖ`:

```
value(p) = Σ(wᵢ·rssiᵢ) / Σwᵢ ,   wᵢ = 1/dᵢᵖ ,   p = 2
```

Nearer samples dominate; a sample at distance 0 returns its own value. Power **2** is the standard default: it gives good local fidelity while staying smooth. Higher p makes influence drop off faster (blockier map); lower p over-smooths and washes out local detail.

### 6. What are the limits of RSSI-based coverage mapping?

RSSI is only signal strength, not throughput — it says nothing about actual speed or interference-driven retransmissions. Readings vary ±5 dBm even when stationary and shift with device orientation, your body, and multipath reflections. IDW only interpolates between samples, so accuracy depends heavily on sample density; sparse areas are guesses.

### 7. How does the app handle Android scan throttling?

Android throttles foreground apps to about **4 `startScan()` calls per 2 minutes**. The app (a) paces automatic scans at 35 s so it stays under the limit even with a manual refresh mixed in, (b) always keeps the last cached results, (c) reads results event-driven via the `SCAN_RESULTS_AVAILABLE_ACTION` broadcast rather than polling, and (d) checks `startScan()`'s return value — if the OS rejects it, a `throttled` flag is surfaced in the UI instead of failing silently.

### 8. Why MVVM with StateFlow?

MVVM separates the UI (Compose) from state and logic (ViewModel), which keeps composables stateless and testable. `StateFlow` is a lifecycle-friendly, always-has-a-value observable stream: the ViewModel exposes an immutable state object, Compose collects it and recomposes on change, and it survives configuration changes. Pure logic (channel analysis) lives in Android-free domain classes so it can be unit-tested on the JVM.

### 9. 2.4 vs 5 vs 6 GHz — trade-offs?

- **2.4 GHz:** longest range and best wall penetration, but only three clean channels and heavy congestion (also shared with Bluetooth, microwaves). Slowest.
- **5 GHz:** many more non-overlapping channels, wider channels (up to 160 MHz), much faster, but shorter range and weaker through walls.
- **6 GHz (Wi-Fi 6E):** huge spectrum, very wide channels, minimal congestion today — but shortest range and only works if both the AP and the phone's radio support it.
