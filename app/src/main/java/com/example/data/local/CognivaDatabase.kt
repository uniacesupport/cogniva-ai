package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 1,
    exportSchema = false
)
abstract class CognivaDatabase : RoomDatabase() {
    abstract fun cognivaDao(): CognivaDao

    companion object {
        @Volatile
        private var INSTANCE: CognivaDatabase? = null

        fun getInstance(context: Context): CognivaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CognivaDatabase::class.java,
                    "cogniva_academic.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
