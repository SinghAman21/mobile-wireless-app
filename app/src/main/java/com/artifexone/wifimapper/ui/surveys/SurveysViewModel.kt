package com.artifexone.wifimapper.ui.surveys

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.artifexone.wifimapper.data.SurveyRepository
import com.artifexone.wifimapper.data.db.AppDatabase
import com.artifexone.wifimapper.data.db.Survey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Backs the surveys list screen. */
class SurveysViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SurveyRepository(AppDatabase.get(app).surveyDao())

    val observeSurveys: StateFlow<List<Survey>> =
        repo.observeSurveys().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun createSurvey(
        name: String,
        targetSsid: String? = null,
        targetBssid: String? = null,
        backgroundImageUri: String? = null,
    ) {
        viewModelScope.launch {
            repo.createSurvey(
                Survey(
                    name = name.trim(),
                    createdAt = System.currentTimeMillis(),
                    backgroundImageUri = backgroundImageUri,
                    targetBssid = targetBssid?.takeIf { it.isNotBlank() },
                    targetSsid = targetSsid?.takeIf { it.isNotBlank() },
                )
            )
        }
    }

    fun deleteSurvey(id: Long) {
        viewModelScope.launch { repo.deleteSurvey(id) }
    }
}
