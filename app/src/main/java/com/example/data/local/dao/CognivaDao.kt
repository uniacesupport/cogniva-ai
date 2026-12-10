package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.ClarificationEventEntity
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.HintEventEntity
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CognivaDao {

    // Knowledge Base
    @Query("SELECT * FROM knowledge_components ORDER BY discipline ASC, topic ASC, conceptName ASC")
    fun observeKnowledgeComponents(): Flow<List<KnowledgeComponentEntity>>

    @Query("SELECT * FROM knowledge_components")
    suspend fun getAllKnowledgeComponents(): List<KnowledgeComponentEntity>

    @Query("SELECT * FROM knowledge_components WHERE id = :id LIMIT 1")
    suspend fun getKnowledgeComponentById(id: String): KnowledgeComponentEntity?

    @Query("SELECT COUNT(*) FROM knowledge_components")
    suspend fun countKnowledgeComponents(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeComponents(items: List<KnowledgeComponentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeComponent(item: KnowledgeComponentEntity)

    // Tutoring Sessions
    @Query("SELECT * FROM tutoring_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<TutoringSessionEntity>>

    @Query("SELECT * FROM tutoring_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSession(sessionId: String): Flow<TutoringSessionEntity?>

    @Query("SELECT * FROM tutoring_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): TutoringSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TutoringSessionEntity)

    @Update
    suspend fun updateSession(session: TutoringSessionEntity)

    @Query("DELETE FROM tutoring_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM tutoring_sessions")
    suspend fun clearAllSessions()

    @Query("DELETE FROM knowledge_components WHERE id = :id")
    suspend fun deleteKnowledgeComponent(id: String)

    @Query("DELETE FROM knowledge_components")
    suspend fun clearAllKnowledge()

    @Query("DELETE FROM knowledge_components WHERE provenanceType = 'STUDENT_UPLOADED'")
    suspend fun clearCustomKnowledge()

    // Problem Steps
    @Query("SELECT * FROM problem_steps WHERE sessionId = :sessionId ORDER BY stepIndex ASC")
    fun observeStepsForSession(sessionId: String): Flow<List<ProblemStepEntity>>

    @Query("SELECT * FROM problem_steps WHERE sessionId = :sessionId ORDER BY stepIndex ASC")
    suspend fun getStepsForSession(sessionId: String): List<ProblemStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<ProblemStepEntity>)

    @Update
    suspend fun updateStep(step: ProblemStepEntity)

    @Query("DELETE FROM problem_steps WHERE sessionId = :sessionId")
    suspend fun deleteStepsForSession(sessionId: String)

    // Dialogue Turns
    @Query("SELECT * FROM dialogue_turns WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeDialogueForSession(sessionId: String): Flow<List<DialogueTurnEntity>>

    @Query("SELECT * FROM dialogue_turns WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun getDialogueForSession(sessionId: String): List<DialogueTurnEntity>

    @Insert
    suspend fun insertDialogueTurn(turn: DialogueTurnEntity): Long

    @Query("DELETE FROM dialogue_turns WHERE sessionId = :sessionId")
    suspend fun deleteDialogueTurnsForSession(sessionId: String)

    @Query("DELETE FROM dialogue_turns WHERE sessionId = :sessionId AND verificationStatus IN ('FAILED', 'UNAVAILABLE')")
    suspend fun deleteFailedDialogueTurnsForSession(sessionId: String)

    @Query("DELETE FROM dialogue_turns WHERE id = :turnId")
    suspend fun deleteDialogueTurnById(turnId: Long)

    // Hints & Clarifications
    @Query("SELECT * FROM hint_events WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeHintsForSession(sessionId: String): Flow<List<HintEventEntity>>

    @Insert
    suspend fun insertHintEvent(hint: HintEventEntity): Long

    @Query("SELECT * FROM clarification_events WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeClarificationsForSession(sessionId: String): Flow<List<ClarificationEventEntity>>

    @Query("SELECT * FROM clarification_events WHERE sessionId = :sessionId AND resolved = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getOpenClarification(sessionId: String): ClarificationEventEntity?

    @Insert
    suspend fun insertClarificationEvent(event: ClarificationEventEntity): Long

    @Update
    suspend fun updateClarificationEvent(event: ClarificationEventEntity)

    // Learning Attempts & Progress Analytics
    @Query("SELECT * FROM learning_attempts ORDER BY timestamp DESC")
    fun observeLearningAttempts(): Flow<List<LearningAttemptEntity>>

    @Query("SELECT * FROM learning_attempts")
    suspend fun getAllLearningAttempts(): List<LearningAttemptEntity>

    @Insert
    suspend fun insertLearningAttempt(attempt: LearningAttemptEntity): Long

    // Audit Logs (ZeroMock Transparency)
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insertAuditLog(log: AuditLogEntity): Long
}
