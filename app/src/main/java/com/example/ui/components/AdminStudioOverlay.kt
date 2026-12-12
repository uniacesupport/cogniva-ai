package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseOutlinePlan
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogDepartment
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.CatalogSearchEngine
import com.example.domain.model.CourseAnalyticsOverview
import com.example.domain.model.CurriculumVersion
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.OxfordNavy
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val ADMIN_TABS = listOf("Courses", "Categories", "Curriculum", "Analytics")
private val ACADEMIC_LEVELS = listOf("Undergraduate", "Postgraduate", "Foundational", "Professional")
private val FACULTY_ICON_KEYS = listOf("engineering", "mathematics", "physics", "chemistry", "computing", "science")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminStudioOverlay(
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    courses: List<CatalogCourse>,
    analyticsByCourse: Map<String, CourseAnalyticsOverview>,
    isAiAvailable: Boolean,
    onBack: () -> Unit,
    onSaveFaculty: suspend (CatalogFaculty, isNew: Boolean) -> Result<Unit>,
    onArchiveFaculty: suspend (facultyId: String, archived: Boolean) -> Result<Unit>,
    onSaveDepartment: suspend (CatalogDepartment, isNew: Boolean) -> Result<Unit>,
    onArchiveDepartment: suspend (departmentId: String, archived: Boolean) -> Result<Unit>,
    onSaveCourse: suspend (CatalogCourse, isNew: Boolean) -> Result<Unit>,
    onArchiveCourse: suspend (courseId: String, archived: Boolean) -> Result<Unit>,
    onSetCoursePublished: suspend (CatalogCourse, publish: Boolean) -> Result<Unit>,
    onLoadCurriculumVersions: suspend (courseId: String) -> Result<List<CurriculumVersion>>,
    onGenerateDraftCurriculum: suspend (CatalogCourse) -> CourseOutlinePlan,
    onSaveDraftCurriculum: suspend (
        courseId: String,
        versionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ) -> Result<CurriculumVersion>,
    onPublishCurriculum: suspend (
        courseId: String,
        existingDraftVersionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ) -> Result<CurriculumVersion>,
    onRefreshCourseAnalytics: suspend (courseId: String) -> Result<CourseAnalyticsOverview?>,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { onBack() }

    val scope = rememberCoroutineScope()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var inspectCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var bannerIsError by remember { mutableStateOf(false) }

    fun showFeedback(message: String, isError: Boolean) {
        bannerMessage = message
        bannerIsError = isError
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Admin Studio Header
            Surface(
                color = OxfordNavy,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("admin_studio_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back from Admin Studio",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = StatusPartialContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Admin Studio",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Text(
                                text = "Server-verified admin claim · soft-delete catalog governance",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    PrimaryScrollableTabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = OxfordNavy,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        edgePadding = 12.dp
                    ) {
                        ADMIN_TABS.forEachIndexed { index, title ->
                            Tab(
                                selected = selectedTabIndex == index,
                                onClick = { selectedTabIndex = index },
                                text = {
                                    Text(
                                        text = title,
                                        maxLines = 1,
                                        fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_tab_${title.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Inline feedback banner
            AnimatedVisibility(
                visible = !bannerMessage.isNullOrBlank(),
                enter = fadeIn(tween(AcademicMotion.ENTER_DURATION_MS)) + expandVertically(),
                exit = fadeOut(tween(AcademicMotion.EXIT_DURATION_MS)) + shrinkVertically()
            ) {
                Surface(
                    color = if (bannerIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        StatusVerifiedContainer
                    },
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (bannerIsError) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
                            contentDescription = null,
                            tint = if (bannerIsError) MaterialTheme.colorScheme.onErrorContainer else StatusVerifiedGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = bannerMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bannerIsError) MaterialTheme.colorScheme.onErrorContainer else StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { bannerMessage = null },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss message",
                                tint = if (bannerIsError) MaterialTheme.colorScheme.onErrorContainer else StatusVerifiedGreen
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTabIndex,
                transitionSpec = {
                    AcademicMotion.adminTabContentTransform(forward = targetState >= initialState)
                },
                label = "admin_tab_transition",
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
            ) { tabIdx ->
                when (tabIdx) {
                    0 -> AdminCoursesTab(
                        faculties = faculties,
                        departments = departments,
                        courses = courses,
                        onSaveCourse = { course, isNew, onDone ->
                            scope.launch {
                                onSaveCourse(course, isNew)
                                    .onSuccess {
                                        showFeedback(if (isNew) "Course created as draft." else "Course updated.", false)
                                        onDone(true)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to save course.", true)
                                        onDone(false)
                                    }
                            }
                        },
                        onArchiveCourse = { id, archive ->
                            scope.launch {
                                onArchiveCourse(id, archive)
                                    .onSuccess {
                                        showFeedback(if (archive) "Course archived (soft-deleted)." else "Course restored to draft.", false)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to update archive state.", true)
                                    }
                            }
                        },
                        onSetPublished = { course, publish ->
                            scope.launch {
                                onSetCoursePublished(course, publish)
                                    .onSuccess {
                                        showFeedback(if (publish) "Course published to student directory." else "Course unpublished.", false)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to change publish status.", true)
                                    }
                            }
                        },
                        onInspectCurriculum = { courseId ->
                            inspectCourseId = courseId
                            selectedTabIndex = 2
                        }
                    )

                    1 -> AdminCategoriesTab(
                        faculties = faculties,
                        departments = departments,
                        courses = courses,
                        onSaveFaculty = { faculty, isNew, onDone ->
                            scope.launch {
                                onSaveFaculty(faculty, isNew)
                                    .onSuccess {
                                        showFeedback(if (isNew) "STEM category added." else "STEM category updated.", false)
                                        onDone(true)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to save category.", true)
                                        onDone(false)
                                    }
                            }
                        },
                        onArchiveFaculty = { id, archive ->
                            scope.launch {
                                onArchiveFaculty(id, archive)
                                    .onSuccess {
                                        showFeedback(if (archive) "Category archived." else "Category restored.", false)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to update category.", true)
                                    }
                            }
                        },
                        onSaveDepartment = { dept, isNew, onDone ->
                            scope.launch {
                                onSaveDepartment(dept, isNew)
                                    .onSuccess {
                                        showFeedback(if (isNew) "Department added." else "Department updated.", false)
                                        onDone(true)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to save department.", true)
                                        onDone(false)
                                    }
                            }
                        },
                        onArchiveDepartment = { id, archive ->
                            scope.launch {
                                onArchiveDepartment(id, archive)
                                    .onSuccess {
                                        showFeedback(if (archive) "Department archived." else "Department restored.", false)
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to update department.", true)
                                    }
                            }
                        }
                    )

                    2 -> AdminCurriculumInspectorTab(
                        courses = courses,
                        initialCourseId = inspectCourseId,
                        isAiAvailable = isAiAvailable,
                        onLoadVersions = onLoadCurriculumVersions,
                        onGenerateDraft = onGenerateDraftCurriculum,
                        onSaveDraft = onSaveDraftCurriculum,
                        onPublish = onPublishCurriculum,
                        onFeedback = ::showFeedback
                    )

                    3 -> AdminAnalyticsTab(
                        faculties = faculties,
                        departments = departments,
                        courses = courses,
                        analyticsByCourse = analyticsByCourse,
                        onRefreshAnalytics = { courseId ->
                            scope.launch {
                                onRefreshCourseAnalytics(courseId)
                                    .onSuccess { doc ->
                                        if (doc == null) {
                                            showFeedback("No server analytics document exists yet for this course.", false)
                                        } else {
                                            showFeedback("Refreshed server analytics.", false)
                                        }
                                    }
                                    .onFailure {
                                        showFeedback(it.localizedMessage ?: "Failed to fetch analytics.", true)
                                    }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminCoursesTab(
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    courses: List<CatalogCourse>,
    onSaveCourse: (CatalogCourse, isNew: Boolean, onDone: (Boolean) -> Unit) -> Unit,
    onArchiveCourse: (String, Boolean) -> Unit,
    onSetPublished: (CatalogCourse, Boolean) -> Unit,
    onInspectCurriculum: (String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("All") }
    var editingCourse by remember { mutableStateOf<CatalogCourse?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val facultyMap = remember(faculties) { faculties.associateBy({ it.id }, { it.name }) }
    val deptMap = remember(departments) { departments.associateBy({ it.id }, { it.name }) }

    val filtered = remember(courses, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        courses.filter { c ->
            val statusMatches = when (statusFilter) {
                "Published" -> c.isPublished && !c.isArchived
                "Draft" -> !c.isPublished && !c.isArchived
                "Archived" -> c.isArchived
                else -> true
            }
            val queryMatches = q.isEmpty() ||
                c.title.lowercase().contains(q) ||
                (c.courseCode?.lowercase()?.contains(q) == true) ||
                (deptMap[c.departmentId]?.lowercase()?.contains(q) == true)
            statusMatches && queryMatches
        }
    }

    if (showAddDialog || editingCourse != null) {
        AdminCourseFormDialog(
            existing = editingCourse,
            faculties = faculties.filter { !it.isArchived || it.id == editingCourse?.facultyId },
            departments = departments.filter { !it.isArchived || it.id == editingCourse?.departmentId },
            onDismiss = {
                showAddDialog = false
                editingCourse = null
            },
            onSave = { course, isNew ->
                onSaveCourse(course, isNew) { ok ->
                    if (ok) {
                        showAddDialog = false
                        editingCourse = null
                    }
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Catalog Courses (${filtered.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Button(
                    onClick = { showAddDialog = true },
                    enabled = faculties.any { !it.isArchived } && departments.any { !it.isArchived },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("admin_add_course_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Course")
                }
            }
        }

        if (faculties.none { !it.isArchived } || departments.none { !it.isArchived }) {
            item {
                Surface(
                    color = StatusPartialContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Add at least one STEM category and department in the Categories tab before creating a course.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusPartialAmber,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                label = { Text("Filter courses by title, code, or department") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Published", "Draft", "Archived").forEach { status ->
                    FilterChip(
                        selected = statusFilter == status,
                        onClick = { statusFilter = status },
                        label = { Text(status) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text(
                    text = "No courses match the current filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            }
        } else {
            items(filtered, key = { it.id }) { course ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .animateContentSize(animationSpec = tween(AcademicMotion.FAST_DURATION_MS))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val (label, bg, fg) = when {
                                course.isArchived -> Triple(
                                    "Archived",
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer
                                )
                                course.isPublished -> Triple(
                                    "Published",
                                    StatusVerifiedContainer,
                                    StatusVerifiedGreen
                                )
                                else -> Triple(
                                    "Draft",
                                    StatusPartialContainer,
                                    StatusPartialAmber
                                )
                            }
                            Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (!course.courseCode.isNullOrBlank()) {
                                Text(
                                    text = course.courseCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = course.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${facultyMap[course.facultyId] ?: course.facultyId} · ${deptMap[course.departmentId] ?: course.departmentId} · ${course.academicLevel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onInspectCurriculum(course.id) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Curriculum")
                            }
                            OutlinedButton(
                                onClick = { editingCourse = course },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            if (!course.isArchived) {
                                TextButton(
                                    onClick = { onSetPublished(course, !course.isPublished) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(if (course.isPublished) "Unpublish" else "Publish")
                                }
                            }
                            TextButton(
                                onClick = { onArchiveCourse(course.id, !course.isArchived) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (course.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (course.isArchived) "Restore" else "Archive")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminCourseFormDialog(
    existing: CatalogCourse?,
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    onDismiss: () -> Unit,
    onSave: (CatalogCourse, isNew: Boolean) -> Unit
) {
    val isNew = existing == null
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var courseCode by remember(existing) { mutableStateOf(existing?.courseCode.orEmpty()) }
    var selectedFacultyId by remember(existing, faculties) {
        mutableStateOf(existing?.facultyId ?: faculties.firstOrNull()?.id.orEmpty())
    }
    val filteredDepts = remember(departments, selectedFacultyId) {
        departments.filter { it.facultyId == selectedFacultyId }
    }
    var selectedDepartmentId by remember(existing, filteredDepts) {
        val existingMatches = existing?.departmentId?.takeIf { id -> filteredDepts.any { it.id == id } }
        mutableStateOf(existingMatches ?: filteredDepts.firstOrNull()?.id.orEmpty())
    }
    var academicLevel by remember(existing) { mutableStateOf(existing?.academicLevel ?: "Undergraduate") }
    var creditUnitsText by remember(existing) { mutableStateOf((existing?.creditUnits ?: 3).toString()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var prerequisitesText by remember(existing) { mutableStateOf(existing?.prerequisites?.joinToString(", ").orEmpty()) }
    var objectivesText by remember(existing) { mutableStateOf(existing?.learningObjectives?.joinToString("\n").orEmpty()) }
    var coreTopicsText by remember(existing) { mutableStateOf(existing?.coreTopics?.joinToString(", ").orEmpty()) }

    var facultyExpanded by remember { mutableStateOf(false) }
    var deptExpanded by remember { mutableStateOf(false) }
    var levelExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(selectedFacultyId, filteredDepts) {
        if (filteredDepts.none { it.id == selectedDepartmentId }) {
            selectedDepartmentId = filteredDepts.firstOrNull()?.id.orEmpty()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Catalog Course" else "Edit Catalog Course") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Course Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = courseCode,
                    onValueChange = { courseCode = it },
                    label = { Text("Optional Display Code (e.g. MECH 201)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Dynamic Faculty Dropdown
                ExposedDropdownMenuBox(
                    expanded = facultyExpanded,
                    onExpandedChange = { facultyExpanded = !facultyExpanded }
                ) {
                    val facName = faculties.firstOrNull { it.id == selectedFacultyId }?.name ?: "Select category"
                    OutlinedTextField(
                        value = facName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("STEM Category *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = facultyExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = facultyExpanded,
                        onDismissRequest = { facultyExpanded = false }
                    ) {
                        faculties.forEach { fac ->
                            DropdownMenuItem(
                                text = { Text(fac.name) },
                                onClick = {
                                    selectedFacultyId = fac.id
                                    facultyExpanded = false
                                }
                            )
                        }
                    }
                }

                // Dynamic Department Dropdown filtered by selected Faculty
                ExposedDropdownMenuBox(
                    expanded = deptExpanded,
                    onExpandedChange = { if (filteredDepts.isNotEmpty()) deptExpanded = !deptExpanded }
                ) {
                    val deptName = filteredDepts.firstOrNull { it.id == selectedDepartmentId }?.name
                        ?: "No departments in this category"
                    OutlinedTextField(
                        value = deptName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Department *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deptExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = deptExpanded,
                        onDismissRequest = { deptExpanded = false }
                    ) {
                        filteredDepts.forEach { dept ->
                            DropdownMenuItem(
                                text = { Text(dept.name) },
                                onClick = {
                                    selectedDepartmentId = dept.id
                                    deptExpanded = false
                                }
                            )
                        }
                    }
                }

                // Academic Level Dropdown
                ExposedDropdownMenuBox(
                    expanded = levelExpanded,
                    onExpandedChange = { levelExpanded = !levelExpanded }
                ) {
                    OutlinedTextField(
                        value = academicLevel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Academic Level") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = levelExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = levelExpanded,
                        onDismissRequest = { levelExpanded = false }
                    ) {
                        ACADEMIC_LEVELS.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(level) },
                                onClick = {
                                    academicLevel = level
                                    levelExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = creditUnitsText,
                    onValueChange = { creditUnitsText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Credit Units (0–30)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prerequisitesText,
                    onValueChange = { prerequisitesText = it },
                    label = { Text("Prerequisites (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = objectivesText,
                    onValueChange = { objectivesText = it },
                    label = { Text("Learning Objectives (one per line)") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = coreTopicsText,
                    onValueChange = { coreTopicsText = it },
                    label = { Text("Core Topics (comma-separated)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val units = creditUnitsText.toIntOrNull()?.coerceIn(0, 30) ?: 0
                    val id = existing?.id ?: CatalogSearchEngine.slugifyId(cleanTitle, "crs")
                    onSave(
                        CatalogCourse(
                            id = id,
                            facultyId = selectedFacultyId,
                            departmentId = selectedDepartmentId,
                            title = cleanTitle,
                            courseCode = courseCode.trim().takeIf { it.isNotEmpty() },
                            academicLevel = academicLevel,
                            description = description.trim(),
                            creditUnits = units,
                            prerequisites = prerequisitesText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            learningObjectives = objectivesText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                            coreTopics = coreTopicsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            publishedVersionId = existing?.publishedVersionId,
                            isPublished = existing?.isPublished ?: false,
                            isArchived = existing?.isArchived ?: false
                        ),
                        isNew
                    )
                },
                enabled = title.isNotBlank() && selectedFacultyId.isNotBlank() && selectedDepartmentId.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isNew) "Create Draft" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AdminCategoriesTab(
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    courses: List<CatalogCourse>,
    onSaveFaculty: (CatalogFaculty, isNew: Boolean, onDone: (Boolean) -> Unit) -> Unit,
    onArchiveFaculty: (String, Boolean) -> Unit,
    onSaveDepartment: (CatalogDepartment, isNew: Boolean, onDone: (Boolean) -> Unit) -> Unit,
    onArchiveDepartment: (String, Boolean) -> Unit
) {
    var editingFaculty by remember { mutableStateOf<CatalogFaculty?>(null) }
    var showAddFaculty by remember { mutableStateOf(false) }
    var editingDepartment by remember { mutableStateOf<CatalogDepartment?>(null) }
    var showAddDepartment by remember { mutableStateOf(false) }

    val facultyMap = remember(faculties) { faculties.associateBy({ it.id }, { it.name }) }
    val livePublishedCountByDept = remember(courses) {
        courses.filter { it.isPublished && !it.isArchived }.groupingBy { it.departmentId }.eachCount()
    }

    if (showAddFaculty || editingFaculty != null) {
        AdminFacultyDialog(
            existing = editingFaculty,
            nextOrder = faculties.size,
            onDismiss = {
                showAddFaculty = false
                editingFaculty = null
            },
            onSave = { faculty, isNew ->
                onSaveFaculty(faculty, isNew) { ok ->
                    if (ok) {
                        showAddFaculty = false
                        editingFaculty = null
                    }
                }
            }
        )
    }

    if (showAddDepartment || editingDepartment != null) {
        AdminDepartmentDialog(
            existing = editingDepartment,
            faculties = faculties.filter { !it.isArchived || it.id == editingDepartment?.facultyId },
            nextOrder = departments.size,
            onDismiss = {
                showAddDepartment = false
                editingDepartment = null
            },
            onSave = { dept, isNew ->
                onSaveDepartment(dept, isNew) { ok ->
                    if (ok) {
                        showAddDepartment = false
                        editingDepartment = null
                    }
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STEM Categories (${faculties.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Button(
                    onClick = { showAddFaculty = true },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("admin_add_faculty_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Category")
                }
            }
        }

        items(faculties, key = { "fac_${it.id}" }) { faculty ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = faculty.name + if (faculty.isArchived) " (Archived)" else "",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "ID: ${faculty.id} · order ${faculty.displayOrder} · ${faculty.iconKey}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { editingFaculty = faculty },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit category")
                    }
                    IconButton(
                        onClick = { onArchiveFaculty(faculty.id, !faculty.isArchived) },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (faculty.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            contentDescription = if (faculty.isArchived) "Restore category" else "Archive category"
                        )
                    }
                }
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Departments (${departments.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Button(
                    onClick = { showAddDepartment = true },
                    enabled = faculties.any { !it.isArchived },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("admin_add_department_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Dept")
                }
            }
        }

        items(departments, key = { "dept_${it.id}" }) { dept ->
            val livePublished = livePublishedCountByDept[dept.id] ?: 0
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dept.name + if (dept.isArchived) " (Archived)" else "",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "${facultyMap[dept.facultyId] ?: dept.facultyId} · $livePublished published · order ${dept.displayOrder}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (dept.description.isNotBlank()) {
                            Text(
                                text = dept.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { editingDepartment = dept },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit department")
                    }
                    IconButton(
                        onClick = { onArchiveDepartment(dept.id, !dept.isArchived) },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (dept.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            contentDescription = if (dept.isArchived) "Restore department" else "Archive department"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminFacultyDialog(
    existing: CatalogFaculty?,
    nextOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CatalogFaculty, isNew: Boolean) -> Unit
) {
    val isNew = existing == null
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var iconKey by remember(existing) { mutableStateOf(existing?.iconKey ?: "engineering") }
    var orderText by remember(existing) { mutableStateOf((existing?.displayOrder ?: nextOrder).toString()) }
    var iconExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add STEM Category" else "Edit STEM Category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name (e.g. Engineering) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isNew && name.isNotBlank()) {
                    Text(
                        text = "ID: ${CatalogSearchEngine.slugifyId(name, "fac")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExposedDropdownMenuBox(
                    expanded = iconExpanded,
                    onExpandedChange = { iconExpanded = !iconExpanded }
                ) {
                    OutlinedTextField(
                        value = iconKey,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Icon Key") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = iconExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = iconExpanded,
                        onDismissRequest = { iconExpanded = false }
                    ) {
                        FACULTY_ICON_KEYS.forEach { key ->
                            DropdownMenuItem(
                                text = { Text(key) },
                                onClick = {
                                    iconKey = key
                                    iconExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { orderText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Display Order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    onSave(
                        CatalogFaculty(
                            id = existing?.id ?: CatalogSearchEngine.slugifyId(cleanName, "fac"),
                            name = cleanName,
                            iconKey = iconKey,
                            displayOrder = orderText.toIntOrNull()?.coerceIn(0, 1000) ?: 0,
                            isArchived = existing?.isArchived ?: false
                        ),
                        isNew
                    )
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminDepartmentDialog(
    existing: CatalogDepartment?,
    faculties: List<CatalogFaculty>,
    nextOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CatalogDepartment, isNew: Boolean) -> Unit
) {
    val isNew = existing == null
    var selectedFacultyId by remember(existing, faculties) {
        mutableStateOf(existing?.facultyId ?: faculties.firstOrNull()?.id.orEmpty())
    }
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var orderText by remember(existing) { mutableStateOf((existing?.displayOrder ?: nextOrder).toString()) }
    var facExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Department" else "Edit Department") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(
                    expanded = facExpanded,
                    onExpandedChange = { facExpanded = !facExpanded }
                ) {
                    val facName = faculties.firstOrNull { it.id == selectedFacultyId }?.name ?: "Select category"
                    OutlinedTextField(
                        value = facName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("STEM Category *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = facExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = facExpanded,
                        onDismissRequest = { facExpanded = false }
                    ) {
                        faculties.forEach { fac ->
                            DropdownMenuItem(
                                text = { Text(fac.name) },
                                onClick = {
                                    selectedFacultyId = fac.id
                                    facExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Department Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { orderText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Display Order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    onSave(
                        CatalogDepartment(
                            id = existing?.id ?: CatalogSearchEngine.slugifyId(cleanName, "dept"),
                            facultyId = selectedFacultyId,
                            name = cleanName,
                            description = description.trim(),
                            displayOrder = orderText.toIntOrNull()?.coerceIn(0, 1000) ?: 0,
                            isArchived = existing?.isArchived ?: false
                        ),
                        isNew
                    )
                },
                enabled = name.isNotBlank() && selectedFacultyId.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminCurriculumInspectorTab(
    courses: List<CatalogCourse>,
    initialCourseId: String?,
    isAiAvailable: Boolean,
    onLoadVersions: suspend (courseId: String) -> Result<List<CurriculumVersion>>,
    onGenerateDraft: suspend (CatalogCourse) -> CourseOutlinePlan,
    onSaveDraft: suspend (
        courseId: String,
        versionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ) -> Result<CurriculumVersion>,
    onPublish: suspend (
        courseId: String,
        existingDraftVersionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ) -> Result<CurriculumVersion>,
    onFeedback: (String, isError: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedCourseId by remember(courses, initialCourseId) {
        mutableStateOf(
            initialCourseId?.takeIf { id -> courses.any { it.id == id } }
                ?: courses.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedCourse = courses.firstOrNull { it.id == selectedCourseId }
    var courseDropdownExpanded by remember { mutableStateOf(false) }

    var versions by remember(selectedCourseId) { mutableStateOf<List<CurriculumVersion>>(emptyList()) }
    var activeVersionId by remember(selectedCourseId) { mutableStateOf<String?>(null) }
    var activeVersionNumber by remember(selectedCourseId) { mutableIntStateOf(1) }
    var activeGeneratedBy by remember(selectedCourseId) { mutableStateOf("admin") }
    var editableModules by remember(selectedCourseId) { mutableStateOf<List<CourseCurriculumUnit>>(emptyList()) }
    var isLoadingVersions by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCourseId) {
        if (selectedCourseId.isBlank()) return@LaunchedEffect
        isLoadingVersions = true
        onLoadVersions(selectedCourseId)
            .onSuccess { list ->
                versions = list
                val latest = list.firstOrNull()
                if (latest != null) {
                    activeVersionId = if (latest.status == "draft") latest.id else null
                    activeVersionNumber = if (latest.status == "draft") latest.versionNumber else latest.versionNumber + 1
                    activeGeneratedBy = latest.generatedBy
                    editableModules = latest.modules
                } else {
                    activeVersionId = null
                    activeVersionNumber = 1
                    activeGeneratedBy = "admin"
                    editableModules = emptyList()
                }
            }
            .onFailure { err ->
                onFeedback(err.localizedMessage ?: "Failed to load curriculum versions.", true)
            }
        isLoadingVersions = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (courses.isEmpty()) {
            item {
                Text(
                    text = "Create a course in the Courses tab first to inspect or generate its curriculum.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@LazyColumn
        }

        item {
            ExposedDropdownMenuBox(
                expanded = courseDropdownExpanded,
                onExpandedChange = { courseDropdownExpanded = !courseDropdownExpanded }
            ) {
                OutlinedTextField(
                    value = selectedCourse?.let { c ->
                        if (!c.courseCode.isNullOrBlank()) "${c.courseCode} — ${c.title}" else c.title
                    } ?: "Select course",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Inspecting Course") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = courseDropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = courseDropdownExpanded,
                    onDismissRequest = { courseDropdownExpanded = false }
                ) {
                    courses.forEach { course ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (!course.courseCode.isNullOrBlank()) "${course.courseCode} — ${course.title}" else course.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                selectedCourseId = course.id
                                courseDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (versions.isNotEmpty()) {
            item {
                Text(
                    text = "Version History",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    versions.forEach { v ->
                        FilterChip(
                            selected = activeVersionId == v.id || (activeVersionId == null && editableModules == v.modules && v.versionNumber + 1 == activeVersionNumber),
                            onClick = {
                                activeVersionId = if (v.status == "draft") v.id else null
                                activeVersionNumber = if (v.status == "draft") v.versionNumber else (versions.maxOfOrNull { it.versionNumber } ?: 1) + 1
                                activeGeneratedBy = v.generatedBy
                                editableModules = v.modules
                            },
                            label = { Text("v${v.versionNumber} · ${v.status}") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val course = selectedCourse ?: return@Button
                        scope.launch {
                            isBusy = true
                            val plan = onGenerateDraft(course)
                            if (plan.aiStatus == VerificationStatus.VERIFIED && plan.units.isNotEmpty()) {
                                val nextVer = (versions.maxOfOrNull { it.versionNumber } ?: 0) + 1
                                activeVersionId = null
                                activeVersionNumber = nextVer
                                activeGeneratedBy = "gemini"
                                editableModules = plan.units
                                onFeedback("Generated Gemini draft v$nextVer. Review modules below before saving or publishing.", false)
                            } else {
                                onFeedback(plan.errorMessage ?: "Gemini could not generate a curriculum draft.", true)
                            }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy && isAiAvailable && selectedCourse != null,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("admin_generate_curriculum_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate Draft with Gemini")
                }

                OutlinedButton(
                    onClick = {
                        val nextNum = editableModules.size + 1
                        editableModules = editableModules + CourseCurriculumUnit(
                            id = "unit_${UUID.randomUUID().toString().take(8)}",
                            unitNumber = nextNum,
                            title = "Module $nextNum",
                            skills = listOf(
                                CourseCurriculumSkill(
                                    id = "skill_${UUID.randomUUID().toString().take(8)}",
                                    name = "Core Concept",
                                    description = ""
                                )
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Module")
                }
            }
        }

        if (!isAiAvailable) {
            item {
                Text(
                    text = "Live Gemini AI is currently unavailable; you can still author and publish modules manually.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusPartialAmber
                )
            }
        }

        if (isLoadingVersions || isBusy) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = if (isLoadingVersions) "Loading curriculum history…" else "Processing curriculum…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(editableModules.indices.toList(), key = { editableModules[it].id }) { unitIdx ->
            val unit = editableModules[unitIdx]
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = unit.title,
                            onValueChange = { newTitle ->
                                editableModules = editableModules.mapIndexed { i, u ->
                                    if (i == unitIdx) u.copy(title = newTitle) else u
                                }
                            },
                            label = { Text("Unit ${unitIdx + 1} Title") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                editableModules = editableModules
                                    .filterIndexed { i, _ -> i != unitIdx }
                                    .mapIndexed { i, u -> u.copy(unitNumber = i + 1) }
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove module")
                        }
                    }

                    unit.skills.forEachIndexed { skillIdx, skill ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = skill.name,
                                onValueChange = { newName ->
                                    editableModules = editableModules.mapIndexed { i, u ->
                                        if (i == unitIdx) {
                                            u.copy(
                                                skills = u.skills.mapIndexed { j, s ->
                                                    if (j == skillIdx) s.copy(name = newName) else s
                                                }
                                            )
                                        } else u
                                    }
                                },
                                label = { Text("Skill ${skillIdx + 1}") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    editableModules = editableModules.mapIndexed { i, u ->
                                        if (i == unitIdx) {
                                            u.copy(skills = u.skills.filterIndexed { j, _ -> j != skillIdx })
                                        } else u
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove skill")
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            editableModules = editableModules.mapIndexed { i, u ->
                                if (i == unitIdx) {
                                    u.copy(
                                        skills = u.skills + CourseCurriculumSkill(
                                            id = "skill_${UUID.randomUUID().toString().take(8)}",
                                            name = "",
                                            description = ""
                                        )
                                    )
                                } else u
                            }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Skill")
                    }
                }
            }
        }

        if (editableModules.isNotEmpty() && selectedCourse != null) {
            item {
                val cleanedModules = editableModules.mapIndexed { idx, u ->
                    u.copy(
                        unitNumber = idx + 1,
                        title = u.title.trim().ifBlank { "Unit ${idx + 1}" },
                        skills = u.skills.filter { it.name.isNotBlank() }.map { it.copy(name = it.name.trim()) }
                    )
                }.filter { it.skills.isNotEmpty() }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                onSaveDraft(selectedCourse.id, activeVersionId, activeVersionNumber, cleanedModules, activeGeneratedBy)
                                    .onSuccess { saved ->
                                        activeVersionId = saved.id
                                        versions = (listOf(saved) + versions.filterNot { it.id == saved.id })
                                            .sortedByDescending { it.versionNumber }
                                        onFeedback("Saved draft v${saved.versionNumber}.", false)
                                    }
                                    .onFailure {
                                        onFeedback(it.localizedMessage ?: "Failed to save draft.", true)
                                    }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && cleanedModules.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_save_draft_button")
                    ) {
                        Text("Save Draft")
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                val publishVer = if (activeVersionId != null) {
                                    activeVersionNumber
                                } else {
                                    (versions.maxOfOrNull { it.versionNumber } ?: 0) + 1
                                }
                                onPublish(selectedCourse.id, activeVersionId, publishVer, cleanedModules, activeGeneratedBy)
                                    .onSuccess { published ->
                                        activeVersionId = null
                                        activeVersionNumber = published.versionNumber + 1
                                        versions = (listOf(published) + versions.filterNot { it.id == published.id })
                                            .sortedByDescending { it.versionNumber }
                                        onFeedback("Published curriculum v${published.versionNumber} live to students.", false)
                                    }
                                    .onFailure {
                                        onFeedback(it.localizedMessage ?: "Failed to publish curriculum.", true)
                                    }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && cleanedModules.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_publish_curriculum_button")
                    ) {
                        Icon(Icons.Outlined.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Publish")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnalyticsTab(
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    courses: List<CatalogCourse>,
    analyticsByCourse: Map<String, CourseAnalyticsOverview>,
    onRefreshAnalytics: (String) -> Unit
) {
    val activeFaculties = faculties.count { !it.isArchived }
    val activeDepts = departments.count { !it.isArchived }
    val publishedCount = courses.count { it.isPublished && !it.isArchived }
    val draftCount = courses.count { !it.isPublished && !it.isArchived }
    val archivedCount = courses.count { it.isArchived }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Live Catalog Inventory",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(label = "Categories", value = "$activeFaculties", modifier = Modifier.weight(1f))
                MetricTile(label = "Departments", value = "$activeDepts", modifier = Modifier.weight(1f))
                MetricTile(label = "Published", value = "$publishedCount", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(label = "Drafts", value = "$draftCount", modifier = Modifier.weight(1f))
                MetricTile(label = "Archived", value = "$archivedCount", modifier = Modifier.weight(1f))
                MetricTile(label = "Server Reports", value = "${analyticsByCourse.size}", modifier = Modifier.weight(1f))
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "Course Performance Analytics (Server-Only)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Computed exclusively by trusted backend Cloud Functions / Admin SDK. No client-estimated numbers are displayed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (courses.isEmpty()) {
            item {
                Text(
                    text = "No catalog courses exist yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(courses, key = { "ana_${it.id}" }) { course ->
                val report = analyticsByCourse[course.id]
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = course.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onRefreshAnalytics(course.id) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh analytics")
                            }
                        }
                        if (report == null) {
                            Text(
                                text = "Server aggregation pending — no analytics document has been generated yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Enrollments: ${report.totalEnrollments}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = String.format(Locale.US, "Avg Mastery: %.1f%%", report.averageMasteryPercentage),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            if (report.topMisconceptions.isNotEmpty()) {
                                Text(
                                    text = "Top misconceptions: ${report.topMisconceptions.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            report.updatedAt?.let { ts ->
                                val formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(ts))
                                Text(
                                    text = "Updated: $formatted",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.animateContentSize(animationSpec = tween(AcademicMotion.FAST_DURATION_MS))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
