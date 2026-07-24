package com.artifexone.wifimapper.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SurveyDao {

    @Query("SELECT * FROM surveys ORDER BY createdAt DESC")
    fun observeSurveys(): Flow<List<Survey>>

    @Query("SELECT * FROM surveys WHERE id = :id")
    fun observeSurvey(id: Long): Flow<Survey?>

    @Insert
    suspend fun insertSurvey(survey: Survey): Long

    @Query("DELETE FROM surveys WHERE id = :id")
    suspend fun deleteSurveyById(id: Long)

    @Query("SELECT * FROM sample_points WHERE surveyId = :surveyId ORDER BY timestampMs")
    fun observePoints(surveyId: Long): Flow<List<SamplePoint>>

    @Insert
    suspend fun insertPoint(point: SamplePoint): Long

    @Query("DELETE FROM sample_points WHERE id = :pointId")
    suspend fun deletePoint(pointId: Long)
}
