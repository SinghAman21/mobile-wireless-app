package com.artifexone.wifimapper.data

import com.artifexone.wifimapper.data.db.SamplePoint
import com.artifexone.wifimapper.data.db.Survey
import com.artifexone.wifimapper.data.db.SurveyDao
import kotlinx.coroutines.flow.Flow

class SurveyRepository(private val dao: SurveyDao) {

    fun observeSurveys(): Flow<List<Survey>> = dao.observeSurveys()
    fun observeSurvey(id: Long): Flow<Survey?> = dao.observeSurvey(id)
    fun observePoints(surveyId: Long): Flow<List<SamplePoint>> = dao.observePoints(surveyId)

    suspend fun createSurvey(survey: Survey): Long = dao.insertSurvey(survey)
    suspend fun deleteSurvey(id: Long) = dao.deleteSurveyById(id)

    suspend fun addPoint(point: SamplePoint): Long = dao.insertPoint(point)
    suspend fun deletePoint(pointId: Long) = dao.deletePoint(pointId)
}
