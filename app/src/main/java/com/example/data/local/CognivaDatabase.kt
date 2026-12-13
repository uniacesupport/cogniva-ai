package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CognivaDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.ClarificationEventEntity
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.HintEventEntity
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity

@Database(
    entities = [
        KnowledgeComponentEntity::class,
        TutoringSessionEntity::class,
        ProblemStepEntity::class,
        DialogueTurnEntity::class,
        HintEventEntity::class,
        ClarificationEventEntity::class,
        LearningAttemptEntity::class,
        AuditLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class CognivaDatabase : RoomDatabase() {
    abstract fun cognivaDao(): CognivaDao

    companion object {
        @Volatile
        private var INSTANCE: CognivaDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN assistanceType TEXT NOT NULL DEFAULT 'NONE'"
                )
                db.execSQL(
                    "ALTER TABLE learning_attempts ADD COLUMN assistanceType TEXT NOT NULL DEFAULT 'NONE'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE tutoring_sessions ADD COLUMN tutoringMode TEXT NOT NULL DEFAULT 'GUIDED_SOCRATIC'"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN stepRole TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN objective TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN validityRationale TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN prerequisiteStepIndices TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN requiredOutputSummary TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE problem_steps ADD COLUMN keyFormulaLatex TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): CognivaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CognivaDatabase::class.java,
                    "cogniva_academic.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
        }
    }
}
