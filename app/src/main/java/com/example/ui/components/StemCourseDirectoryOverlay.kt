package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ai.CognivaCourse
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogDepartment
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.CatalogSearchEngine
import com.example.domain.model.CurriculumVersion
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StemCourseDirectoryOverlay(
    faculties: List<CatalogFaculty>,
    departments: List<CatalogDepartment>,
    courses: List<CatalogCourse>,
    enrolledCourses: List<CognivaCourse>,
    isLoading: Boolean,
    catalogError: String?,
    isEnrolling: Boolean,
    onLoadPublishedVersionPreview: suspend (courseId: String, versionId: String) -> Result<CurriculumVersion>,
    onEnrollCourse: (CatalogCourse, onResult: (Result<CognivaCourse>) -> Unit) -> Unit,
    onUpdateEnrolledCourse: (CognivaCourse, CatalogCourse, onResult: (Result<CognivaCourse>) -> Unit) -> Unit,
    onOpenEnrolledCourse: (CognivaCourse) -> Unit,
    onCreateCustomCourseClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { onBack() }

    var searchInput by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var selectedFacultyId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedDepartmentId by rememberSaveable { mutableStateOf<String?>(null) }
    var previewCourse by remember { mutableStateOf<CatalogCourse?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(searchInput) {
        delay(200L)
        debouncedQuery = searchInput
    }

    val activeFaculties = remember(faculties) {
        faculties.filter { !it.isArchived }.sortedBy { it.displayOrder }
    }
    val facultyNamesById = remember(faculties) {
        faculties.associateBy({ it.id }, { it.name })
    }
    val deptNamesById = remember(departments) {
        departments.associateBy({ it.id }, { it.name })
    }
    val visibleDepartments = remember(departments, selectedFacultyId) {
        CatalogSearchEngine.filterDepartments(
            departments = departments,
            selectedFacultyId = selectedFacultyId,
            includeArchived = false
        )
    }
    val allPublishedCourses = remember(courses, departments) {
        CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = courses,
            departments = departments,
            query = "",
            selectedFacultyId = null,
            selectedDepartmentId = null
        )
    }
    val filteredCourses = remember(courses, departments, debouncedQuery, selectedFacultyId, selectedDepartmentId) {
        CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = courses,
            departments = departments,
            query = debouncedQuery,
            selectedFacultyId = selectedFacultyId,
            selectedDepartmentId = selectedDepartmentId
        )
    }
    val publishedCountByDept = remember(allPublishedCourses) {
        allPublishedCourses.groupingBy { it.departmentId }.eachCount()
    }
    val enrolledByCatalogId = remember(enrolledCourses) {
        enrolledCourses
            .filter { !it.catalogCourseId.isNullOrBlank() }
            .associateBy { it.catalogCourseId!! }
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
            // Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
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
                                .testTag("directory_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back from STEM Directory"
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "STEM Course Directory",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Global department-first catalog · live published curricula",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchInput = "" },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        label = { Text("Search courses, topics, or departments") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("directory_search_input")
                    )
                }

                // Dynamic Faculty / Category Filter Chips
                if (activeFaculties.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedFacultyId == null,
                                onClick = {
                                    selectedFacultyId = null
                                    selectedDepartmentId = null
                                },
                                label = { Text("All Categories") },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("directory_faculty_all")
                            )
                            activeFaculties.forEach { faculty ->
                                FilterChip(
                                    selected = selectedFacultyId == faculty.id,
                                    onClick = {
                                        if (selectedFacultyId == faculty.id) {
                                            selectedFacultyId = null
                                            selectedDepartmentId = null
                                        } else {
                                            selectedFacultyId = faculty.id
                                            selectedDepartmentId = null
                                        }
                                    },
                                    label = { Text(faculty.name) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("directory_faculty_${faculty.id}")
                                )
                            }
                        }
                    }
                }

                // Transparent Firestore Error Banner
                item {
                    AnimatedVisibility(
                        visible = !catalogError.isNullOrBlank(),
                        enter = fadeIn(tween(AcademicMotion.ENTER_DURATION_MS)) + expandVertically(),
                        exit = fadeOut(tween(AcademicMotion.EXIT_DURATION_MS)) + shrinkVertically()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Unable to load live catalog: ${catalogError.orEmpty()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Loading Indicator
                if (isLoading && courses.isEmpty() && departments.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Loading published STEM catalog…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (!isLoading && activeFaculties.isEmpty() && allPublishedCourses.isEmpty() && catalogError == null) {
                    // Honest empty catalog state (zero hardcoded/mock seed data)
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "No Published Courses Yet",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "The global STEM directory currently has no published courses from administrators. You can generate your own custom syllabus-backed course right away.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onCreateCustomCourseClick,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("directory_empty_create_course_button")
                                ) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Create Custom Course with AI")
                                }
                            }
                        }
                    }
                } else {
                    // Department-First Discovery Section
                    if (visibleDepartments.isNotEmpty() && debouncedQuery.isBlank()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "BROWSE BY DEPARTMENT",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (selectedDepartmentId != null) {
                                    TextButton(
                                        onClick = { selectedDepartmentId = null },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Show All")
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                visibleDepartments.forEach { dept ->
                                    val selected = selectedDepartmentId == dept.id
                                    val liveCount = publishedCountByDept[dept.id] ?: 0
                                    val deptInteraction = remember { MutableInteractionSource() }
                                    val deptMotion = rememberInteractiveCardMotion(
                                        interactionSource = deptInteraction,
                                        isSelected = selected,
                                        restElevation = 0.dp,
                                        selectedElevation = 3.dp,
                                        pressedElevation = 6.dp,
                                        pressedScale = 0.975f
                                    )
                                    val containerColor by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
                                        label = "dept_card_bg"
                                    )
                                    val borderColor by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
                                        label = "dept_card_border"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = containerColor,
                                        tonalElevation = if (selected) 2.dp else 0.dp,
                                        shadowElevation = deptMotion.elevation,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = borderColor
                                        ),
                                        modifier = Modifier
                                            .subtlePressScale(deptMotion.scale)
                                            .widthIn(min = 160.dp, max = 230.dp)
                                            .defaultMinSize(minHeight = 76.dp)
                                            .clickable(
                                                interactionSource = deptInteraction,
                                                indication = androidx.compose.material3.ripple(),
                                                onClick = {
                                                    selectedDepartmentId = if (selected) null else dept.id
                                                }
                                            )
                                            .testTag("directory_dept_card_${dept.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = dept.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$liveCount published ${if (liveCount == 1) "course" else "courses"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Courses Section Header
                    item {
                        val sectionTitle = selectedDepartmentId?.let { deptId ->
                            "${deptNamesById[deptId] ?: "Department"} Courses (${filteredCourses.size})"
                        } ?: "Published Courses (${filteredCourses.size})"
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    if (filteredCourses.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "No published courses match your current search or filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = onCreateCustomCourseClick,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Create a custom course instead")
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(filteredCourses, key = { _, item -> item.id }) { index, course ->
                            val enrolledCourse = enrolledByCatalogId[course.id]
                            val hasUpdate = CatalogSearchEngine.hasNewerPublishedVersion(
                                catalogCourse = course,
                                enrolledVersionId = enrolledCourse?.enrolledCurriculumVersionId
                            )
                            StaggeredCardEntrance(
                                index = index,
                                modifier = Modifier.animateItem()
                            ) {
                                DirectoryCourseCard(
                                    course = course,
                                    facultyName = facultyNamesById[course.facultyId].orEmpty(),
                                    departmentName = deptNamesById[course.departmentId].orEmpty(),
                                    isEnrolled = enrolledCourse != null,
                                    hasUpdateAvailable = hasUpdate,
                                    onClick = {
                                        previewError = null
                                        previewCourse = course
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Instant Enrollment Preview ModalBottomSheet
    previewCourse?.let { course ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val enrolledCourse = enrolledByCatalogId[course.id]
        val hasUpdate = CatalogSearchEngine.hasNewerPublishedVersion(
            catalogCourse = course,
            enrolledVersionId = enrolledCourse?.enrolledCurriculumVersionId
        )

        var previewVersion by remember(course.id, course.publishedVersionId) {
            mutableStateOf<CurriculumVersion?>(null)
        }
        var isLoadingPreview by remember(course.id, course.publishedVersionId) {
            mutableStateOf(false)
        }
        var modulePreviewError by remember(course.id, course.publishedVersionId) {
            mutableStateOf<String?>(null)
        }

        LaunchedEffect(course.id, course.publishedVersionId) {
            val verId = course.publishedVersionId ?: return@LaunchedEffect
            isLoadingPreview = true
            modulePreviewError = null
            val res = onLoadPublishedVersionPreview(course.id, verId)
            res.onSuccess { previewVersion = it }
                .onFailure { modulePreviewError = it.localizedMessage ?: "Failed to load curriculum preview." }
            isLoadingPreview = false
        }

        ModalBottomSheet(
            onDismissRequest = { if (!isEnrolling) previewCourse = null },
            sheetState = sheetState,
            modifier = Modifier.testTag("directory_preview_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!course.courseCode.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = course.courseCode,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = course.academicLevel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (course.creditUnits > 0) {
                        Text(
                            text = "${course.creditUnits} units",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = course.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                val breadcrumb = listOf(
                    facultyNamesById[course.facultyId].orEmpty(),
                    deptNamesById[course.departmentId].orEmpty()
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (breadcrumb.isNotBlank()) {
                    Text(
                        text = breadcrumb,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (course.description.isNotBlank()) {
                    Text(
                        text = course.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (course.prerequisites.isNotEmpty()) {
                    Text(
                        text = "Prerequisites",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        course.prerequisites.forEach { prereq ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = prereq,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (course.learningObjectives.isNotEmpty()) {
                    Text(
                        text = "Learning Objectives",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        course.learningObjectives.forEach { obj ->
                            Text(
                                text = "• $obj",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = previewVersion?.let { "Curriculum Preview (v${it.versionNumber})" } ?: "Curriculum Preview",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )

                when {
                    isLoadingPreview -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Loading published modules…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    !modulePreviewError.isNullOrBlank() -> {
                        Text(
                            text = modulePreviewError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    previewVersion != null && previewVersion!!.modules.isNotEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            previewVersion!!.modules.forEach { unit ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Unit ${unit.unitNumber}: ${unit.title}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = "${unit.skills.size} ${if (unit.skills.size == 1) "skill" else "skills"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "No curriculum modules are attached to this version yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!previewError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = previewError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                if (enrolledCourse == null) {
                    Button(
                        onClick = {
                            previewError = null
                            onEnrollCourse(course) { result ->
                                result.onSuccess { enrolled ->
                                    previewCourse = null
                                    onOpenEnrolledCourse(enrolled)
                                }.onFailure { err ->
                                    previewError = err.localizedMessage ?: "Enrollment failed."
                                }
                            }
                        },
                        enabled = !isEnrolling,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("directory_enroll_button")
                    ) {
                        if (isEnrolling) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Enrolling…")
                        } else {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Enroll & Start Course")
                        }
                    }
                } else {
                    if (hasUpdate) {
                        Button(
                            onClick = {
                                previewError = null
                                onUpdateEnrolledCourse(enrolledCourse, course) { result ->
                                    result.onSuccess { updated ->
                                        previewCourse = null
                                        onOpenEnrolledCourse(updated)
                                    }.onFailure { err ->
                                        previewError = err.localizedMessage ?: "Update failed."
                                    }
                                }
                            },
                            enabled = !isEnrolling,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("directory_update_course_button")
                        ) {
                            if (isEnrolling) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Updating Curriculum…")
                            } else {
                                Icon(Icons.Outlined.Update, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Update to Latest Curriculum")
                            }
                        }
                    }
                    if (hasUpdate) {
                        OutlinedButton(
                            onClick = {
                                previewCourse = null
                                onOpenEnrolledCourse(enrolledCourse)
                            },
                            enabled = !isEnrolling,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("directory_open_enrolled_button")
                        ) {
                            Text("Open Current Version")
                        }
                    } else {
                        Button(
                            onClick = {
                                previewCourse = null
                                onOpenEnrolledCourse(enrolledCourse)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("directory_open_enrolled_button")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open Enrolled Course")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectoryCourseCard(
    course: CatalogCourse,
    facultyName: String,
    departmentName: String,
    isEnrolled: Boolean,
    hasUpdateAvailable: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val cardMotion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        restElevation = 1.dp,
        hoveredElevation = 4.dp,
        pressedElevation = 6.dp,
        pressedScale = 0.985f
    )
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = cardMotion.elevation),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .subtlePressScale(cardMotion.scale)
            .animateContentSize(animationSpec = tween(AcademicMotion.FAST_DURATION_MS))
            .testTag("directory_course_card_${course.id}")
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (!course.courseCode.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = course.courseCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = departmentName.ifBlank { facultyName },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    hasUpdateAvailable -> {
                        Surface(
                            color = StatusPartialContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Update,
                                    contentDescription = null,
                                    tint = StatusPartialAmber,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Update Available",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = StatusPartialAmber
                                )
                            }
                        }
                    }
                    isEnrolled -> {
                        Surface(
                            color = StatusVerifiedContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusVerifiedGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Enrolled",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = StatusVerifiedGreen
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = course.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (course.description.isNotBlank()) {
                Text(
                    text = course.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = course.academicLevel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (course.creditUnits > 0) {
                    Text(
                        text = "• ${course.creditUnits} units",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (course.coreTopics.isNotEmpty()) {
                    Text(
                        text = "• ${course.coreTopics.size} topics",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
