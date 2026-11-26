package com.example.tiptracker.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.tiptracker.data.model.ComparisonOutcome

/**
 * Where a comparison came from: calibrating a new log, the user comparing a log from its details
 * page, or a quick match (the app picks both logs). Stored by name: constants must never be renamed.
 */
enum class ComparisonSource { CALIBRATION, MANUAL, AUTO }

/**
 * One comparison between two logs, A and B, with each side's Elo before it and how much it
 * changed. Kept when either log is deleted, so the other's history still adds up; a log id with
 * no log is a deleted log. Log ids are never reused (AUTOINCREMENT), so they can't come to
 * point at a different log.
 */
@Entity(
    tableName = "comparison",
    indices = [Index("log_a_id"), Index("log_b_id")]
)
data class Comparison(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "log_a_id") val logAId: Int,
    @ColumnInfo(name = "log_b_id") val logBId: Int,
    @ColumnInfo(name = "outcome") val outcome: ComparisonOutcome,
    @ColumnInfo(name = "elo_a_before") val eloABefore: Double,
    @ColumnInfo(name = "elo_b_before") val eloBBefore: Double,
    @ColumnInfo(name = "change_a") val changeA: Double,
    @ColumnInfo(name = "change_b") val changeB: Double,
    @ColumnInfo(name = "source") val source: ComparisonSource,
    @ColumnInfo(name = "created_at") val createdAt: Long // epoch millis
)
