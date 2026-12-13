package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "knowledge_components")
data class KnowledgeComponentEntity(
    @PrimaryKey val id: String,
    val university: String?,
    val faculty: String?,
    val department: String?,
    val academicLevel: String,
    val course: String,
    val discipline: String,
    val topic: String,
    val subtopic: String,
    val conceptName: String,
    val definition: String,
    val conceptualExplanation: String,
    val prerequisites: String,
    val scientificPrinciples: String,
    val formula: String,
    val symbolDefinitions: String,
    val applicableConditions: String,
    val derivation: String,
    val problemSolvingTechniques: String,
    val workedExample: String,
    val commonMisconceptions: String,
    val typicalErrors: String,
    val socraticQuestions: String,
    val comprehensionCheckQuestion: String,
    val comprehensionCheckKeyConcept: String,
    val relatedComponentIds: String,
    val sourceReference: String,
    val provenanceType: String, // VERIFIED_TEXTBOOK, LECTURER_MATERIAL, STUDENT_UPLOADED
    val verificationStatus: String,
    val version: String,
    val keywords: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tutoring_sessions")
data class TutoringSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val rawInputText: String,
    val confirmedProblemText: String,
    val givenSummary: String,
    val requiredSummary: String,
    val missingInfoNotes: String,
    val attachmentUri: String?,
    val attachmentFileName: String?,
    val attachmentMimeType: String?,
    val attachmentPageCount: Int,
    val discipline: String,
    val university: String?,
    val faculty: String?,
    val course: String?,
    val topic: String,
    val subtopic: String,
    val activeKnowledgeComponentId: String?,
    val sessionState: String,
    val pausedFromState: String?,
    val pausedStepIndex: Int?,
    val currentStepIndex: Int,
    val totalSteps: Int,
    val extractionStatus: String,
    val aiCapabilityStatus: String,
    val independentCompleted: Boolean,
    val hintsUsedCount: Int,
    val clarificationCount: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val tutoringMode: String = "GUIDED_SOCRATIC"
)

@Entity(
    tableName = "problem_steps",
    foreignKeys = [
        ForeignKey(
            entity = TutoringSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ProblemStepEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val stepIndex: Int,
    val title: String,
    val promptQuestion: String,
    val expectedKeywords: String,
    val expectedPrinciple: String,
    val operationSummary: String,
    val hintLevel1: String,
    val hintLevel2: String,
    val hintLevel3: String,
    val hintLevel4: String,
    val fullExplanation: String,
    val knowledgeComponentId: String?,
    val verificationStatus: String,
    val completed: Boolean = false,
    val completedIndependently: Boolean = false,
    val hintsUsedForStep: Int = 0,
    val assistanceType: String = "NONE",
    val stepRole: String = "",
    val objective: String = "",
    val validityRationale: String = "",
    val prerequisiteStepIndices: String = "",
    val requiredOutputSummary: String = "",
    val keyFormulaLatex: String = ""
)

@Entity(
    tableName = "dialogue_turns",
    foreignKeys = [
        ForeignKey(
            entity = TutoringSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class DialogueTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val role: String,
    val messageType: String,
    val content: String,
    val classification: String?,
    val stepIndex: Int?,
    val knowledgeComponentId: String?,
    val verificationStatus: String,
    val isSampleGuidance: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "hint_events",
    foreignKeys = [
        ForeignKey(
            entity = TutoringSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class HintEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val stepIndex: Int,
    val hintLevel: Int,
    val hintText: String,
    val knowledgeComponentId: String?,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "clarification_events",
    foreignKeys = [
        ForeignKey(
            entity = TutoringSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ClarificationEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val pausedStepIndex: Int,
    val studentQuestion: String,
    val knowledgeComponentId: String?,
    val explanationText: String,
    val comprehensionQuestion: String,
    val comprehensionPassed: Boolean = false,
    val resolved: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "learning_attempts",
    foreignKeys = [
        ForeignKey(
            entity = TutoringSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("knowledgeComponentId")]
)
data class LearningAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val knowledgeComponentId: String,
    val conceptName: String,
    val discipline: String,
    val topic: String,
    val isEligibleIndependent: Boolean,
    val isCorrect: Boolean,
    val usedHint: Boolean,
    val maxHintLevel: Int,
    val clarificationRequested: Boolean,
    val misconceptionTag: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val assistanceType: String = "NONE"
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val eventName: String,
    val verificationStatus: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)
