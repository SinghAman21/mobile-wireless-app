package com.artifexone.wifimapper.ui.surveys

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.artifexone.wifimapper.data.SurveyRepository
import com.artifexone.wifimapper.data.db.AppDatabase
import com.artifexone.wifimapper.data.db.SamplePoint
import com.artifexone.wifimapper.data.db.Survey
import com.artifexone.wifimapper.util.SurveyExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Backs the survey detail / heatmap screen for a single survey [surveyId]. */
class SurveyDetailViewModel(
    app: Application,
    private val surveyId: Long,
) : AndroidViewModel(app) {

    private val repo = SurveyRepository(AppDatabase.get(app).surveyDao())

    val survey: StateFlow<Survey?> =
        repo.observeSurvey(surveyId).stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000), null
        )

    val points: StateFlow<List<SamplePoint>> =
        repo.observePoints(surveyId).stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
        )

    // One-shot messages for the snackbar (export results, errors, etc.).
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun addSample(x: Float, y: Float, rssi: Int) {
        viewModelScope.launch {
            repo.addPoint(
                SamplePoint(
                    surveyId = surveyId,
                    x = x.coerceIn(0f, 1f),
                    y = y.coerceIn(0f, 1f),
                    rssi = rssi,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        }
    }

    fun deletePoint(pointId: Long) {
        viewModelScope.launch { repo.deletePoint(pointId) }
    }

    fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    /** Export the current points as CSV; work happens on IO. */
    fun exportCsv() {
        viewModelScope.launch {
            val s = survey.value ?: repo.observeSurvey(surveyId).first() ?: return@launch
            val pts = points.value
            val location = withContext(Dispatchers.IO) {
                SurveyExport.writeCsv(getApplication(), s, pts)
            }
            _messages.tryEmit(
                if (location != null) "Saved CSV to $location" else "CSV export failed"
            )
        }
    }

    /**
     * Export a pre-rendered heatmap [bitmap] as PNG. The screen owns bitmap
     * generation (it also needs it for display), so we just persist it here.
     */
    fun exportPng(bitmap: Bitmap?) {
        if (bitmap == null) {
            _messages.tryEmit("Add at least one point before exporting a heatmap")
            return
        }
        viewModelScope.launch {
            val s = survey.value
            val name = "${s?.name ?: "survey"}_${surveyId}_heatmap"
            val location = withContext(Dispatchers.IO) {
                SurveyExport.savePng(getApplication(), bitmap, name)
            }
            _messages.tryEmit(
                if (location != null) "Saved PNG to $location" else "PNG export failed"
            )
        }
    }
}
