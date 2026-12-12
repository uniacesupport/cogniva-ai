package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogDepartment
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.CatalogSearchEngine
import com.example.domain.model.CourseAnalyticsOverview
import com.example.domain.model.CourseEnrollmentRecord
import com.example.domain.model.CurriculumVersion
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Single-source-of-truth repository for the global STEM Course Directory backed directly by Firestore
 * (relying on Firestore's built-in offline persistence). Zero local JSON mirrors and zero hardcoded
 * seed catalogs: every faculty, department, course, versioned curriculum, enrollment, and analytics
 * record reflects live Firestore state or transparently reports unavailability/errors.
 */
class CourseCatalogRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val _faculties = MutableStateFlow<List<CatalogFaculty>>(emptyList())
    val faculties: StateFlow<List<CatalogFaculty>> = _faculties.asStateFlow()

    private val _departments = MutableStateFlow<List<CatalogDepartment>>(emptyList())
    val departments: StateFlow<List<CatalogDepartment>> = _departments.asStateFlow()

    private val _courses = MutableStateFlow<List<CatalogCourse>>(emptyList())
    val courses: StateFlow<List<CatalogCourse>> = _courses.asStateFlow()

    private val _enrollments = MutableStateFlow<Map<String, CourseEnrollmentRecord>>(emptyMap())
    val enrollments: StateFlow<Map<String, CourseEnrollmentRecord>> = _enrollments.asStateFlow()

    private val _analyticsByCourse = MutableStateFlow<Map<String, CourseAnalyticsOverview>>(emptyMap())
    val analyticsByCourse: StateFlow<Map<String, CourseAnalyticsOverview>> = _analyticsByCourse.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _catalogError = MutableStateFlow<String?>(null)
    val catalogError: StateFlow<String?> = _catalogError.asStateFlow()

    private val registrations = mutableListOf<ListenerRegistration>()
    private var activeUserId: String? = null
    private var activeIsAdmin: Boolean = false

    fun startObserving(userId: String, isAdmin: Boolean) {
        if (userId.isBlank()) return
        if (activeUserId == userId && activeIsAdmin == isAdmin && registrations.isNotEmpty()) {
            return
        }
        stopObserving()
        activeUserId = userId
        activeIsAdmin = isAdmin
        _isLoading.value = true
        _catalogError.value = null

        var facultiesReady = false
        var departmentsReady = false
        var coursesReady = false

        fun updateLoadingState() {
            if (facultiesReady && departmentsReady && coursesReady) {
                _isLoading.value = false
            }
        }

        // Faculties listener
        registrations += db.collection("faculties")
            .orderBy("displayOrder", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "faculties")
                    _catalogError.value = error.localizedMessage ?: "Failed to load STEM categories."
                    facultiesReady = true
                    updateLoadingState()
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    _faculties.value = snapshot.documents.mapNotNull(::parseFaculty)
                    facultiesReady = true
                    updateLoadingState()
                }
            }

        // Departments listener
        registrations += db.collection("departments")
            .orderBy("displayOrder", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "departments")
                    _catalogError.value = error.localizedMessage ?: "Failed to load departments."
                    departmentsReady = true
                    updateLoadingState()
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    _departments.value = snapshot.documents.mapNotNull(::parseDepartment)
                    departmentsReady = true
                    updateLoadingState()
                }
            }

        // Courses listener: rules are not filters, so students MUST query only published courses.
        val coursesQuery = if (isAdmin) {
            db.collection("courses")
        } else {
            db.collection("courses").whereEqualTo("isPublished", true)
        }
        registrations += coursesQuery.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, "courses")
                _catalogError.value = error.localizedMessage ?: "Failed to load courses."
                coursesReady = true
                updateLoadingState()
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _courses.value = snapshot.documents
                    .mapNotNull(::parseCourse)
                    .sortedWith(compareBy<CatalogCourse> { it.isArchived }.thenBy { it.title.lowercase() })
                coursesReady = true
                updateLoadingState()
            }
        }

        // Owner-scoped enrollments listener
        val enrollmentsPath = "users/$userId/enrollments"
        registrations += db.collection("users")
            .document(userId)
            .collection("enrollments")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, enrollmentsPath)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val map = snapshot.documents.mapNotNull(::parseEnrollment).associateBy { it.courseId }
                    _enrollments.value = map
                }
            }

        // Server-aggregated analytics (admin read-only)
        if (isAdmin) {
            registrations += db.collection("analytics")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "analytics")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        _analyticsByCourse.value = snapshot.documents
                            .mapNotNull(::parseAnalytics)
                            .associateBy { it.courseId }
                    }
                }
        } else {
            _analyticsByCourse.value = emptyMap()
        }
    }

    fun stopObserving() {
        registrations.forEach { it.remove() }
        registrations.clear()
        activeUserId = null
        activeIsAdmin = false
        _isLoading.value = false
    }

    suspend fun refreshCourseAnalytics(courseId: String): Result<CourseAnalyticsOverview?> {
        val path = "analytics/$courseId"
        return try {
            val snap = db.collection("analytics").document(courseId).get().await()
            val parsed = if (snap.exists()) parseAnalytics(snap) else null
            if (parsed != null) {
                _analyticsByCourse.value = _analyticsByCourse.value + (courseId to parsed)
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun loadCurriculumVersions(
        courseId: String,
        includeDrafts: Boolean
    ): Result<List<CurriculumVersion>> {
        val path = "courses/$courseId/curriculumVersions"
        return try {
            val query = if (includeDrafts) {
                db.collection("courses").document(courseId).collection("curriculumVersions")
            } else {
                db.collection("courses").document(courseId).collection("curriculumVersions")
                    .whereEqualTo("status", "published")
            }
            val snapshot = query.get().await()
            val versions = snapshot.documents
                .mapNotNull { parseCurriculumVersion(courseId, it) }
                .sortedByDescending { it.versionNumber }
            Result.success(versions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun loadCurriculumVersion(
        courseId: String,
        versionId: String
    ): Result<CurriculumVersion> {
        val path = "courses/$courseId/curriculumVersions/$versionId"
        return try {
            val snap = db.collection("courses")
                .document(courseId)
                .collection("curriculumVersions")
                .document(versionId)
                .get()
                .await()
            val parsed = parseCurriculumVersion(courseId, snap)
                ?: return Result.failure(IllegalStateException("Published curriculum version '$versionId' is missing or unreadable."))
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Idempotent enrollment: fetches the exact published CurriculumVersion from Firestore and
     * records `users/{uid}/enrollments/{courseId}`. Zero AI calls, zero fabricated fallback modules.
     */
    suspend fun enrollInCourse(
        userId: String,
        catalogCourse: CatalogCourse,
        courseRepository: CourseRepository
    ): Result<CognivaCourse> {
        val versionId = catalogCourse.publishedVersionId?.takeIf { it.isNotBlank() }
        if (!catalogCourse.isPublished || catalogCourse.isArchived || versionId == null) {
            return Result.failure(
                IllegalStateException("This course does not yet have a published curriculum version available for enrollment.")
            )
        }

        val enrollmentPath = "users/$userId/enrollments/${catalogCourse.id}"
        return try {
            val existingLocal = courseRepository.getAllCourses()
                .firstOrNull { it.catalogCourseId == catalogCourse.id }
            if (existingLocal != null && existingLocal.enrolledCurriculumVersionId == versionId) {
                // Ensure Firestore enrollment document stays in sync idempotently
                db.collection("users")
                    .document(userId)
                    .collection("enrollments")
                    .document(catalogCourse.id)
                    .set(
                        mapOf(
                            "courseId" to catalogCourse.id,
                            "curriculumVersionId" to versionId,
                            "enrolledAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                return Result.success(existingLocal)
            }

            val versionResult = loadCurriculumVersion(catalogCourse.id, versionId)
            val version = versionResult.getOrElse { return Result.failure(it) }
            if (version.status != "published" || version.modules.isEmpty()) {
                return Result.failure(
                    IllegalStateException("The published curriculum for this course is empty. Ask an administrator to republish it.")
                )
            }

            val facultyName = _faculties.value.firstOrNull { it.id == catalogCourse.facultyId }?.name.orEmpty()
            val departmentName = _departments.value.firstOrNull { it.id == catalogCourse.departmentId }?.name.orEmpty()
            val discipline = CatalogSearchEngine.mapFacultyToDiscipline(catalogCourse.facultyId, facultyName)
            val sourceHeader = buildString {
                if (!catalogCourse.courseCode.isNullOrBlank()) {
                    append(catalogCourse.courseCode).append(" — ")
                }
                append(catalogCourse.title)
                if (departmentName.isNotBlank()) append(" ($departmentName)")
                append("\nPublished curriculum v${version.versionNumber}")
            }

            val enrolledCourse = if (existingLocal != null) {
                existingLocal.copy(
                    courseTitle = catalogCourse.title,
                    discipline = discipline,
                    sourceText = sourceHeader,
                    units = version.modules,
                    updatedAt = System.currentTimeMillis(),
                    catalogCourseId = catalogCourse.id,
                    enrolledCurriculumVersionId = version.id
                )
            } else {
                CognivaCourse(
                    id = "course_${UUID.randomUUID().toString().take(12)}",
                    courseTitle = catalogCourse.title,
                    discipline = discipline,
                    sourceText = sourceHeader,
                    units = version.modules,
                    masteredSkillIds = emptySet(),
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    catalogCourseId = catalogCourse.id,
                    enrolledCurriculumVersionId = version.id
                )
            }

            db.collection("users")
                .document(userId)
                .collection("enrollments")
                .document(catalogCourse.id)
                .set(
                    mapOf(
                        "courseId" to catalogCourse.id,
                        "curriculumVersionId" to version.id,
                        "enrolledAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            courseRepository.saveCourse(enrolledCourse)
            Result.success(enrolledCourse)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, enrollmentPath)
            Result.failure(e)
        }
    }

    /**
     * Updates an enrolled local course to the latest published CurriculumVersion while preserving
     * skill mastery for any skill IDs that remain unchanged.
     */
    suspend fun updateEnrolledCourseToLatestVersion(
        userId: String,
        enrolledCourse: CognivaCourse,
        catalogCourse: CatalogCourse,
        courseRepository: CourseRepository
    ): Result<CognivaCourse> {
        val versionId = catalogCourse.publishedVersionId?.takeIf { it.isNotBlank() }
        if (!catalogCourse.isPublished || catalogCourse.isArchived || versionId == null) {
            return Result.failure(IllegalStateException("No newer published curriculum version is available."))
        }

        val enrollmentPath = "users/$userId/enrollments/${catalogCourse.id}"
        return try {
            val version = loadCurriculumVersion(catalogCourse.id, versionId).getOrElse {
                return Result.failure(it)
            }
            if (version.status != "published" || version.modules.isEmpty()) {
                return Result.failure(IllegalStateException("Latest published curriculum is empty."))
            }

            val retainedSkillIds = version.modules.flatMap { it.skills }.map { it.id }.toSet()
            val preservedMastered = enrolledCourse.masteredSkillIds.intersect(retainedSkillIds)
            val facultyName = _faculties.value.firstOrNull { it.id == catalogCourse.facultyId }?.name.orEmpty()
            val departmentName = _departments.value.firstOrNull { it.id == catalogCourse.departmentId }?.name.orEmpty()
            val sourceHeader = buildString {
                if (!catalogCourse.courseCode.isNullOrBlank()) {
                    append(catalogCourse.courseCode).append(" — ")
                }
                append(catalogCourse.title)
                if (departmentName.isNotBlank()) append(" ($departmentName)")
                append("\nPublished curriculum v${version.versionNumber}")
            }

            val updated = enrolledCourse.copy(
                courseTitle = catalogCourse.title,
                discipline = CatalogSearchEngine.mapFacultyToDiscipline(catalogCourse.facultyId, facultyName),
                sourceText = sourceHeader,
                units = version.modules,
                masteredSkillIds = preservedMastered,
                updatedAt = System.currentTimeMillis(),
                catalogCourseId = catalogCourse.id,
                enrolledCurriculumVersionId = version.id
            )

            db.collection("users")
                .document(userId)
                .collection("enrollments")
                .document(catalogCourse.id)
                .set(
                    mapOf(
                        "courseId" to catalogCourse.id,
                        "curriculumVersionId" to version.id,
                        "enrolledAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            courseRepository.saveCourse(updated)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, enrollmentPath)
            Result.failure(e)
        }
    }

    // ---- Admin Mutations (server-enforced via request.auth.token.admin == true) ----

    suspend fun saveFaculty(faculty: CatalogFaculty, isNew: Boolean): Result<Unit> {
        val path = "faculties/${faculty.id}"
        return try {
            val docRef = db.collection("faculties").document(faculty.id)
            if (isNew) {
                docRef.set(
                    mapOf(
                        "name" to faculty.name.trim().take(120),
                        "iconKey" to faculty.iconKey.trim().ifBlank { "engineering" }.take(40),
                        "displayOrder" to faculty.displayOrder.coerceIn(0, 1000),
                        "isArchived" to faculty.isArchived,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to faculty.name.trim().take(120),
                        "iconKey" to faculty.iconKey.trim().ifBlank { "engineering" }.take(40),
                        "displayOrder" to faculty.displayOrder.coerceIn(0, 1000),
                        "isArchived" to faculty.isArchived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveFaculty(facultyId: String, archived: Boolean): Result<Unit> {
        val path = "faculties/$facultyId"
        return try {
            db.collection("faculties").document(facultyId).update(
                mapOf(
                    "isArchived" to archived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDepartment(department: CatalogDepartment, isNew: Boolean): Result<Unit> {
        val path = "departments/${department.id}"
        return try {
            val docRef = db.collection("departments").document(department.id)
            // courseCount is intentionally omitted: maintained exclusively server-side.
            if (isNew) {
                docRef.set(
                    mapOf(
                        "facultyId" to department.facultyId.trim().take(128),
                        "name" to department.name.trim().take(160),
                        "description" to department.description.trim().take(1000),
                        "displayOrder" to department.displayOrder.coerceIn(0, 1000),
                        "isArchived" to department.isArchived,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "facultyId" to department.facultyId.trim().take(128),
                        "name" to department.name.trim().take(160),
                        "description" to department.description.trim().take(1000),
                        "displayOrder" to department.displayOrder.coerceIn(0, 1000),
                        "isArchived" to department.isArchived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveDepartment(departmentId: String, archived: Boolean): Result<Unit> {
        val path = "departments/$departmentId"
        return try {
            db.collection("departments").document(departmentId).update(
                mapOf(
                    "isArchived" to archived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCourse(course: CatalogCourse, isNew: Boolean): Result<Unit> {
        val path = "courses/${course.id}"
        return try {
            if (course.isPublished && course.publishedVersionId.isNullOrBlank()) {
                return Result.failure(
                    IllegalStateException("Publish a curriculum version before marking a course as Published.")
                )
            }
            val cleanCode = course.courseCode?.trim()?.takeIf { it.isNotEmpty() }?.take(32)
            val cleanPublishedVersionId = course.publishedVersionId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
            val docRef = db.collection("courses").document(course.id)
            if (isNew) {
                docRef.set(
                    mapOf(
                        "facultyId" to course.facultyId.trim().take(128),
                        "departmentId" to course.departmentId.trim().take(128),
                        "title" to course.title.trim().take(200),
                        "courseCode" to cleanCode,
                        "academicLevel" to course.academicLevel.trim().ifBlank { "Undergraduate" }.take(60),
                        "description" to course.description.trim().take(4000),
                        "creditUnits" to course.creditUnits.coerceIn(0, 30),
                        "prerequisites" to course.prerequisites.map { it.trim() }.filter { it.isNotEmpty() }.take(30),
                        "learningObjectives" to course.learningObjectives.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
                        "coreTopics" to course.coreTopics.map { it.trim() }.filter { it.isNotEmpty() }.take(50),
                        "publishedVersionId" to cleanPublishedVersionId,
                        "isPublished" to course.isPublished,
                        "isArchived" to course.isArchived,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "facultyId" to course.facultyId.trim().take(128),
                        "departmentId" to course.departmentId.trim().take(128),
                        "title" to course.title.trim().take(200),
                        "courseCode" to cleanCode,
                        "academicLevel" to course.academicLevel.trim().ifBlank { "Undergraduate" }.take(60),
                        "description" to course.description.trim().take(4000),
                        "creditUnits" to course.creditUnits.coerceIn(0, 30),
                        "prerequisites" to course.prerequisites.map { it.trim() }.filter { it.isNotEmpty() }.take(30),
                        "learningObjectives" to course.learningObjectives.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
                        "coreTopics" to course.coreTopics.map { it.trim() }.filter { it.isNotEmpty() }.take(50),
                        "publishedVersionId" to cleanPublishedVersionId,
                        "isPublished" to course.isPublished,
                        "isArchived" to course.isArchived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveCourse(courseId: String, archived: Boolean): Result<Unit> {
        val path = "courses/$courseId"
        return try {
            val updates = mutableMapOf<String, Any>(
                "isArchived" to archived,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (archived) {
                updates["isPublished"] = false
            }
            db.collection("courses").document(courseId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setCoursePublished(course: CatalogCourse, publish: Boolean): Result<Unit> {
        val path = "courses/${course.id}"
        if (publish && course.publishedVersionId.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("Generate and publish a curriculum version in Curriculum Inspector first.")
            )
        }
        return try {
            val updates = mutableMapOf<String, Any>(
                "isPublished" to publish,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (publish) {
                updates["isArchived"] = false
            }
            db.collection("courses").document(course.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDraftCurriculumVersion(
        courseId: String,
        versionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ): Result<CurriculumVersion> {
        val targetId = versionId?.takeIf { it.isNotBlank() } ?: "v${versionNumber}_${UUID.randomUUID().toString().take(8)}"
        val path = "courses/$courseId/curriculumVersions/$targetId"
        return try {
            val serialized = serializeModules(modules)
            val docRef = db.collection("courses")
                .document(courseId)
                .collection("curriculumVersions")
                .document(targetId)
            val exists = if (!versionId.isNullOrBlank()) docRef.get().await().exists() else false
            val safeGeneratedBy = if (generatedBy == "admin") "admin" else "gemini"
            if (exists) {
                docRef.update(
                    mapOf(
                        "versionNumber" to versionNumber.coerceIn(1, 10000),
                        "status" to "draft",
                        "generatedBy" to safeGeneratedBy,
                        "modulesJson" to serialized
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "courseId" to courseId,
                        "versionNumber" to versionNumber.coerceIn(1, 10000),
                        "status" to "draft",
                        "generatedBy" to safeGeneratedBy,
                        "modulesJson" to serialized,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(
                CurriculumVersion(
                    id = targetId,
                    courseId = courseId,
                    versionNumber = versionNumber,
                    status = "draft",
                    modules = modules,
                    generatedBy = safeGeneratedBy,
                    createdAt = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically writes/publishes a numbered CurriculumVersion and updates the parent course's
     * `publishedVersionId` and `isPublished = true`.
     */
    suspend fun publishCurriculumVersion(
        courseId: String,
        existingDraftVersionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ): Result<CurriculumVersion> {
        if (modules.isEmpty()) {
            return Result.failure(IllegalStateException("Add at least one module with skills before publishing."))
        }
        val targetId = existingDraftVersionId?.takeIf { it.isNotBlank() }
            ?: "v${versionNumber}_${UUID.randomUUID().toString().take(8)}"
        val path = "courses/$courseId/curriculumVersions/$targetId"
        return try {
            val serialized = serializeModules(modules)
            val safeGeneratedBy = if (generatedBy == "admin") "admin" else "gemini"
            val versionRef = db.collection("courses")
                .document(courseId)
                .collection("curriculumVersions")
                .document(targetId)
            val courseRef = db.collection("courses").document(courseId)
            val versionExists = if (!existingDraftVersionId.isNullOrBlank()) {
                versionRef.get().await().exists()
            } else {
                false
            }

            val batch = db.batch()
            if (versionExists) {
                batch.update(
                    versionRef,
                    mapOf(
                        "versionNumber" to versionNumber.coerceIn(1, 10000),
                        "status" to "published",
                        "generatedBy" to safeGeneratedBy,
                        "modulesJson" to serialized
                    )
                )
            } else {
                batch.set(
                    versionRef,
                    mapOf(
                        "courseId" to courseId,
                        "versionNumber" to versionNumber.coerceIn(1, 10000),
                        "status" to "published",
                        "generatedBy" to safeGeneratedBy,
                        "modulesJson" to serialized,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                courseRef,
                mapOf(
                    "publishedVersionId" to targetId,
                    "isPublished" to true,
                    "isArchived" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                CurriculumVersion(
                    id = targetId,
                    courseId = courseId,
                    versionNumber = versionNumber,
                    status = "published",
                    modules = modules,
                    generatedBy = safeGeneratedBy,
                    createdAt = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Document Parsers (safe coercion + ServerTimestampBehavior.ESTIMATE) ----

    private fun parseFaculty(doc: DocumentSnapshot): CatalogFaculty? {
        val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: return null
        return CatalogFaculty(
            id = doc.id,
            name = name,
            iconKey = doc.getString("iconKey")?.takeIf { it.isNotBlank() } ?: "engineering",
            displayOrder = (doc.get("displayOrder") as? Number)?.toInt() ?: 0,
            isArchived = doc.getBoolean("isArchived") ?: false
        )
    }

    private fun parseDepartment(doc: DocumentSnapshot): CatalogDepartment? {
        val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: return null
        val facultyId = doc.getString("facultyId")?.takeIf { it.isNotBlank() } ?: return null
        return CatalogDepartment(
            id = doc.id,
            facultyId = facultyId,
            name = name,
            description = doc.getString("description").orEmpty(),
            courseCount = (doc.get("courseCount") as? Number)?.toInt() ?: 0,
            displayOrder = (doc.get("displayOrder") as? Number)?.toInt() ?: 0,
            isArchived = doc.getBoolean("isArchived") ?: false
        )
    }

    private fun parseCourse(doc: DocumentSnapshot): CatalogCourse? {
        val title = doc.getString("title")?.takeIf { it.isNotBlank() } ?: return null
        val facultyId = doc.getString("facultyId")?.takeIf { it.isNotBlank() } ?: return null
        val departmentId = doc.getString("departmentId")?.takeIf { it.isNotBlank() } ?: return null
        return CatalogCourse(
            id = doc.id,
            facultyId = facultyId,
            departmentId = departmentId,
            title = title,
            courseCode = doc.getString("courseCode")?.takeIf { it.isNotBlank() },
            academicLevel = doc.getString("academicLevel")?.takeIf { it.isNotBlank() } ?: "Undergraduate",
            description = doc.getString("description").orEmpty(),
            creditUnits = (doc.get("creditUnits") as? Number)?.toInt() ?: 0,
            prerequisites = readStringList(doc, "prerequisites"),
            learningObjectives = readStringList(doc, "learningObjectives"),
            coreTopics = readStringList(doc, "coreTopics"),
            publishedVersionId = doc.getString("publishedVersionId")?.takeIf { it.isNotBlank() },
            isPublished = doc.getBoolean("isPublished") ?: false,
            isArchived = doc.getBoolean("isArchived") ?: false,
            createdAt = readTimestampMillis(doc, "createdAt"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
    }

    private fun parseCurriculumVersion(courseId: String, doc: DocumentSnapshot): CurriculumVersion? {
        if (!doc.exists()) return null
        val modulesJson = doc.getString("modulesJson") ?: return null
        val modules = parseModules(modulesJson)
        return CurriculumVersion(
            id = doc.id,
            courseId = doc.getString("courseId")?.takeIf { it.isNotBlank() } ?: courseId,
            versionNumber = (doc.get("versionNumber") as? Number)?.toInt() ?: 1,
            status = doc.getString("status")?.takeIf { it.isNotBlank() } ?: "draft",
            modules = modules,
            generatedBy = doc.getString("generatedBy")?.takeIf { it.isNotBlank() } ?: "gemini",
            createdAt = readTimestampMillis(doc, "createdAt")
        )
    }

    private fun parseEnrollment(doc: DocumentSnapshot): CourseEnrollmentRecord? {
        val versionId = doc.getString("curriculumVersionId")?.takeIf { it.isNotBlank() } ?: return null
        return CourseEnrollmentRecord(
            courseId = doc.getString("courseId")?.takeIf { it.isNotBlank() } ?: doc.id,
            curriculumVersionId = versionId,
            enrolledAt = readTimestampMillis(doc, "enrolledAt")
        )
    }

    private fun parseAnalytics(doc: DocumentSnapshot): CourseAnalyticsOverview? {
        if (!doc.exists()) return null
        return CourseAnalyticsOverview(
            courseId = doc.id,
            totalEnrollments = (doc.get("totalEnrollments") as? Number)?.toInt() ?: 0,
            averageMasteryPercentage = (doc.get("averageMasteryPercentage") as? Number)?.toFloat() ?: 0f,
            topMisconceptions = readStringList(doc, "topMisconceptions"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
    }

    private fun readStringList(doc: DocumentSnapshot, field: String): List<String> {
        val raw = doc.get(field) as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun readTimestampMillis(doc: DocumentSnapshot, field: String): Long? {
        val ts = doc.get(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp
        return ts?.toDate()?.time
    }

    companion object {
        fun serializeModules(modules: List<CourseCurriculumUnit>): String {
            val unitsArr = JSONArray()
            for (unit in modules) {
                val uObj = JSONObject()
                uObj.put("id", unit.id)
                uObj.put("unitNumber", unit.unitNumber)
                uObj.put("title", unit.title)
                val skillsArr = JSONArray()
                for (skill in unit.skills) {
                    val sObj = JSONObject()
                    sObj.put("id", skill.id)
                    sObj.put("name", skill.name)
                    sObj.put("description", skill.description)
                    sObj.put("formulaSnippet", skill.formulaSnippet ?: JSONObject.NULL)
                    sObj.put("isSelected", skill.isSelected)
                    skillsArr.put(sObj)
                }
                uObj.put("skills", skillsArr)
                unitsArr.put(uObj)
            }
            return unitsArr.toString()
        }

        fun parseModules(modulesJson: String): List<CourseCurriculumUnit> {
            return try {
                val unitsArr = JSONArray(modulesJson)
                val result = mutableListOf<CourseCurriculumUnit>()
                for (i in 0 until unitsArr.length()) {
                    val uObj = unitsArr.optJSONObject(i) ?: continue
                    val unitNumber = uObj.optInt("unitNumber", i + 1)
                    val skillsArr = uObj.optJSONArray("skills") ?: JSONArray()
                    val skills = mutableListOf<CourseCurriculumSkill>()
                    for (j in 0 until skillsArr.length()) {
                        val sObj = skillsArr.optJSONObject(j) ?: continue
                        val name = sObj.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        skills.add(
                            CourseCurriculumSkill(
                                id = sObj.optString("id", "skill_${unitNumber}_${j + 1}"),
                                name = name,
                                description = sObj.optString("description", "").trim(),
                                formulaSnippet = if (sObj.isNull("formulaSnippet")) {
                                    null
                                } else {
                                    sObj.optString("formulaSnippet", "").trim().takeIf { it.isNotEmpty() }
                                },
                                isSelected = sObj.optBoolean("isSelected", true)
                            )
                        )
                    }
                    result.add(
                        CourseCurriculumUnit(
                            id = uObj.optString("id", "unit_${i + 1}"),
                            unitNumber = unitNumber,
                            title = uObj.optString("title", "Unit $unitNumber").trim(),
                            skills = skills
                        )
                    )
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
