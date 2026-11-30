package com.example.tiptracker.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.DeleteColumn
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.tiptracker.data.dao.MatchupDao
import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.dao.LogImageDao
import com.example.tiptracker.data.entity.Matchup
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.entity.LogImage

@Database(
    version = 7,
    entities = [
        Log::class,
        LogImage::class,
        Matchup::class
    ],
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = TipTrackerDatabase.DropAddress::class),
        AutoMigration(from = 6, to = 7, spec = TipTrackerDatabase.BackfillCreatedAt::class)
    ]
)
abstract class TipTrackerDatabase : RoomDatabase() {
    @DeleteColumn(tableName = "log", columnName = "address")
    class DropAddress : AutoMigrationSpec

    // Logs from before created_at was recorded get their visit's date (midnight UTC), since a
    // visit can't be logged before it happened. 0 (always there) if the date doesn't parse.
    class BackfillCreatedAt : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "UPDATE log SET created_at = COALESCE(CAST(strftime('%s', date) AS INTEGER) * 1000, 0)"
            )
        }
    }

    abstract fun logDao(): LogDao
    abstract fun logImageDao(): LogImageDao
    abstract fun matchupDao(): MatchupDao
}

object DatabaseProvider {
    @Volatile
    private var INSTANCE: TipTrackerDatabase? = null

    fun getDatabase(context: Context): TipTrackerDatabase {
        return INSTANCE ?: synchronized(this) {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                TipTrackerDatabase::class.java,
                "tip_tracker_db"
            ).build()
            INSTANCE = instance
            instance
        }
    }
}