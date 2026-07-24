package com.artifexone.wifimapper.ui.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.artifexone.wifimapper.R
import com.artifexone.wifimapper.domain.Band
import com.artifexone.wifimapper.domain.SignalQuality
import com.artifexone.wifimapper.domain.WifiNetwork
import com.artifexone.wifimapper.ui.common.isLocationEnabled
import com.artifexone.wifimapper.ui.scan.WifiScanViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** UI-only band filter; ALL means "no filtering". */
private enum class BandFilter(val band: Band?) {
    ALL(null), GHZ_2_4(Band.GHZ_2_4), GHZ_5(Band.GHZ_5), GHZ_6(Band.GHZ_6)
}

@Composable
fun ScannerScreen() {
    val context = LocalContext.current
    val viewModel: WifiScanViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Drive the scanner's lifecycle: scan while this screen is resumed, stop otherwise.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onStart()
                Lifecycle.Event.ON_STOP -> viewModel.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var filter by remember { mutableStateOf(BandFilter.ALL) }

    // Networks arrive pre-sorted by RSSI desc; re-sort defensively then apply the band filter.
    val visible = remember(state.networks, filter) {
        state.networks
            .sortedByDescending { it.rssi }
            .filter { filter.band == null || it.band == filter.band }
    }

    // isLocationEnabled reads a system service; recompute on each recomposition (cheap).
    val locationOff = !isLocationEnabled(context)

    Column(modifier = Modifier.fillMaxSize()) {
        HeaderRow(
            lastUpdatedMs = state.lastUpdatedMs,
            onRefresh = { viewModel.refreshNow() },
        )

        if (!state.wifiEnabled) {
            WarningBanner(stringResource(R.string.scanner_wifi_off))
        }
        if (locationOff) {
            WarningBanner(stringResource(R.string.location_services_off))
        }
        if (state.throttled) {
            WarningBanner(stringResource(R.string.scanner_throttled))
        }

        BandFilterRow(selected = filter, onSelected = { filter = it })

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(R.string.scanner_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visible, key = { it.bssid }) { network ->
                    NetworkCard(network)
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(lastUpdatedMs: Long?, onRefresh: () -> Unit) {
    val label = lastUpdatedMs?.let {
        stringResource(R.string.scanner_last_updated, formatTime(it))
    } ?: stringResource(R.string.scanner_last_updated_never)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = stringResource(R.string.scanner_refresh),
            )
        }
    }
}

@Composable
private fun WarningBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun BandFilterRow(selected: BandFilter, onSelected: (BandFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BandFilter.values().forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelected(option) },
                label = { Text(filterLabel(option)) },
            )
        }
    }
}

@Composable
private fun filterLabel(filter: BandFilter): String = when (filter) {
    BandFilter.ALL -> stringResource(R.string.scanner_filter_all)
    BandFilter.GHZ_2_4 -> stringResource(R.string.scanner_filter_2_4)
    BandFilter.GHZ_5 -> stringResource(R.string.scanner_filter_5)
    BandFilter.GHZ_6 -> stringResource(R.string.scanner_filter_6)
}

@Composable
private fun NetworkCard(network: WifiNetwork) {
    val isHidden = network.ssid.isBlank()
    val qualityColor = qualityColor(network.quality)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    network.displaySsid,
                    style = MaterialTheme.typography.titleMedium,
                    // Hidden SSIDs are shown dimmed + italic to distinguish placeholder from a real name.
                    fontStyle = if (isHidden) FontStyle.Italic else FontStyle.Normal,
                    color = if (isHidden) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    network.quality.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = qualityColor,
                )
            }

            Spacer(Modifier.height(4.dp))
            Text(
                network.bssid,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { network.signalFraction },
                modifier = Modifier.fillMaxWidth(),
                color = qualityColor,
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.scanner_rssi, network.rssi),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.width(12.dp))
                val channelText = if (network.channel >= 0) {
                    network.channel.toString()
                } else {
                    stringResource(R.string.scanner_channel_unknown)
                }
                Text(
                    stringResource(R.string.scanner_channel_band, channelText, network.band.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Width is unknown (-1) on some devices/bands; hide it rather than show a bogus value.
                if (network.channelWidthMhz > 0) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.scanner_width, network.channelWidthMhz),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun qualityColor(quality: SignalQuality): Color = when (quality) {
    SignalQuality.EXCELLENT -> Color(0xFF2E7D32) // green
    SignalQuality.GOOD -> Color(0xFF7CB342)      // light green
    SignalQuality.FAIR -> Color(0xFFF57C00)      // orange
    SignalQuality.WEAK -> Color(0xFFC62828)      // red
}

private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

private fun formatTime(millis: Long): String = timeFormatter.format(Date(millis))
