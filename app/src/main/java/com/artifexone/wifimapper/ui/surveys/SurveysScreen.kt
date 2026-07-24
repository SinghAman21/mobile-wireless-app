package com.artifexone.wifimapper.ui.surveys

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artifexone.wifimapper.R
import com.artifexone.wifimapper.data.db.Survey
import com.artifexone.wifimapper.ui.scan.WifiScanViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveysScreen(onOpenSurvey: (Long) -> Unit) {
    val viewModel: SurveysViewModel = viewModel()
    val scanViewModel: WifiScanViewModel = viewModel()
    val surveys by viewModel.observeSurveys.collectAsStateWithLifecycle()
    val scanState by scanViewModel.state.collectAsStateWithLifecycle()

    // Keep a live list of visible SSIDs for the target picker while this screen is up.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> scanViewModel.onStart()
                Lifecycle.Event.ON_STOP -> scanViewModel.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showCreate by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Survey?>(null) }

    val visibleSsids = remember(scanState.networks) {
        scanState.networks.map { it.ssid }.filter { it.isNotBlank() }.distinct()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.surveys_title)) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.surveys_new_fab))
            }
        },
    ) { padding ->
        if (surveys.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.surveys_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(surveys, key = { it.id }) { survey ->
                    SurveyCard(
                        survey = survey,
                        onClick = { onOpenSurvey(survey.id) },
                        onDelete = { pendingDelete = survey },
                    )
                }
            }
        }
    }

    if (showCreate) {
        NewSurveyDialog(
            visibleSsids = visibleSsids,
            onDismiss = { showCreate = false },
            onCreate = { name, ssid, backgroundUri ->
                viewModel.createSurvey(
                    name = name,
                    targetSsid = ssid,
                    targetBssid = null,
                    backgroundImageUri = backgroundUri,
                )
                showCreate = false
            },
        )
    }

    pendingDelete?.let { survey ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.surveys_delete_title)) },
            text = { Text(stringResource(R.string.surveys_delete_message, survey.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSurvey(survey.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.surveys_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.survey_cancel))
                }
            },
        )
    }
}

@Composable
private fun SurveyCard(survey: Survey, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(survey.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.surveys_created_at, formatDate(survey.createdAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                survey.targetSsid?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        stringResource(R.string.survey_status_target, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.surveys_delete))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSurveyDialog(
    visibleSsids: List<String>,
    onDismiss: () -> Unit,
    onCreate: (name: String, ssid: String?, backgroundUri: String?) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var ssid by remember { mutableStateOf("") }
    var dropdownOpen by remember { mutableStateOf(false) }
    var backgroundUri by remember { mutableStateOf<String?>(null) }

    // OpenDocument returns a persistable Uri; we take a persistable read grant so the
    // detail screen can still load the image after a process restart.
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            backgroundUri = uri.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.survey_dialog_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.survey_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                // Target: free-text field with a dropdown of currently-visible SSIDs.
                Box {
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = { ssid = it },
                        label = { Text(stringResource(R.string.survey_target_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = { dropdownOpen = true }) {
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = stringResource(R.string.survey_target_pick),
                                )
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = dropdownOpen,
                        onDismissRequest = { dropdownOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.survey_target_none)) },
                            onClick = { ssid = ""; dropdownOpen = false },
                        )
                        visibleSsids.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s) },
                                onClick = { ssid = s; dropdownOpen = false },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { pickImage.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.survey_background_pick))
                }
                Text(
                    if (backgroundUri != null) stringResource(R.string.survey_background_chosen)
                    else stringResource(R.string.survey_background_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), ssid.trim().ifBlank { null }, backgroundUri) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.survey_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.survey_cancel)) }
        },
    )
}

private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
private fun formatDate(millis: Long): String = dateFormatter.format(Date(millis))
