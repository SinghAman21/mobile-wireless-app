package com.artifexone.wifimapper.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "surveys")
data class Survey(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val backgroundImageUri: String? = null,
    val targetBssid: String? = null,   // null = strongest AP of target SSID
    val targetSsid: String? = null,
)

@Entity(
    tableName = "sample_points",
    foreignKeys = [ForeignKey(
        entity = Survey::class,
        parentColumns = ["id"],
        childColumns = ["surveyId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("surveyId")]
)
data class SamplePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surveyId: Long,
    val x: Float,          // normalized 0..1 on the canvas
    val y: Float,          // normalized 0..1 on the canvas
    val rssi: Int,         // dBm
    val timestampMs: Long,
)
