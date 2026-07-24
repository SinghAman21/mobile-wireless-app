# Resume bullet

## Primary

- Built **WiFi Mapper**, an offline Android app (Kotlin, Jetpack Compose, MVVM + StateFlow, Room) that scans nearby access points, scores 2.4 GHz channel congestion to recommend the least-crowded of channels 1/6/11, and generates IDW-interpolated RSSI coverage heatmaps — producing exportable (CSV/PNG) signal maps across **N sample points over X m² of floor area**.

## Alternates

- Developed a fully offline Android Wi-Fi analysis tool in Kotlin + Jetpack Compose that turns throttle-aware `WifiManager` scans into a live AP inventory, a signal-weighted channel-congestion recommendation engine, and an inverse-distance-weighted coverage heatmap persisted in Room — validated across **N field samples**.

- Engineered a Compose/Material 3 Android app that visualizes Wi-Fi environments end to end: real-time scanner (SSID/BSSID/RSSI/band/width), overlap-aware 2.4 GHz congestion scoring, and a green-to-red IDW heatmap from manual survey points, mapping coverage over **X m² across N measurement points**.
