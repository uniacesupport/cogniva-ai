package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.domain.model.Discipline
import com.example.domain.model.VerificationStatus
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OxfordNavy

@Composable
fun KnowledgeBaseScreen(
    knowledgeComponents: List<KnowledgeComponentEntity>,
    onAddCustomEntry: (
        university: String?,
        faculty: String?,
        course: String,
        discipline: Discipline,
        topic: String,
        conceptName: String,
        definition: String,
        formula: String,
        applicableConditions: String,
        sourceReference: String
    ) -> Unit,
    onPracticeConcept: (KnowledgeComponentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedDiscipline by rememberSaveable { mutableStateOf<String?>(null) }
    var verifiedOnly by rememberSaveable { mutableStateOf(false) }
    var inspectedKc by remember { mutableStateOf<KnowledgeComponentEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(knowledgeComponents, searchQuery, selectedDiscipline, verifiedOnly) {
        knowledgeComponents.filter { kc ->
            val matchesDisc = selectedDiscipline == null || kc.discipline == selectedDiscipline
            val matchesVer = !verifiedOnly || kc.verificationStatus == VerificationStatus.VERIFIED.name
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                kc.conceptName.contains(q, ignoreCase = true) ||
                kc.topic.contains(q, ignoreCase = true) ||
                kc.course.contains(q, ignoreCase = true) ||
                kc.keywords.contains(q, ignoreCase = true) ||
                kc.definition.contains(q, ignoreCase = true)
            matchesDisc && matchesVer && matchesQuery
        }
    }

    if (inspectedKc != null) {
        KnowledgeDetailDialog(
            kc = inspectedKc!!,
            onDismiss = { inspectedKc = null },
            onPractice = {
                val target = inspectedKc!!
                inspectedKc = null
                onPracticeConcept(target)
            }
        )
    }

    if (showAddDialog) {
        AddCustomKnowledgeDialog(
            onDismiss = { showAddDialog = false },
            onSave = { uni, fac, course, disc, topic, name, def, form, cond, src ->
                onAddCustomEntry(uni, fac, course, disc, topic, name, def, form, cond, src)
                showAddDialog = false
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_knowledge_atlas_1796727805185),
                            contentDescription = "Academic Knowledge Base illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(OxfordNavy.copy(alpha = 0.50f), OxfordNavy.copy(alpha = 0.90f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = "ACADEMIC KNOWLEDGE BASE",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFF0B254)
                            )
                            Text(
                                text = "Verified Concepts & Provenance",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                text = "University → Faculty → Course → Topic → Verified Knowledge Component",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    label = { Text("Search concepts, formulas, courses, or topics") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("knowledge_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = verifiedOnly,
                        onClick = { verifiedOnly = !verifiedOnly },
                        label = { Text("Verified Only") },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    val disciplines = knowledgeComponents.map { it.discipline }.distinct()
                    disciplines.forEach { disc ->
                        FilterChip(
                            selected = selectedDiscipline == disc,
                            onClick = {
                                selectedDiscipline = if (selectedDiscipline == disc) null else disc
                            },
                            label = { Text(disc) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { kc ->
                val status = VerificationStatus.entries.firstOrNull { it.name == kc.verificationStatus }
                    ?: VerificationStatus.UNVERIFIED
                Card(
                    onClick = { inspectedKc = kc },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kc_card_${kc.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${kc.discipline} · ${kc.course}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            VerificationBadge(status = status)
                        }

                        Text(
                            text = kc.conceptName,
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "${kc.topic} → ${kc.subtopic}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = kc.formula,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = "Source: ${kc.sourceReference}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_knowledge_fab")
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add course concept")
        }
    }
}

@Composable
private fun KnowledgeDetailDialog(
    kc: KnowledgeComponentEntity,
    onDismiss: () -> Unit,
    onPractice: () -> Unit
) {
    val status = VerificationStatus.entries.firstOrNull { it.name == kc.verificationStatus }
        ?: VerificationStatus.UNVERIFIED
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VerificationBadge(status = status)
                Text(kc.conceptName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = listOfNotNull(
                        kc.university,
                        kc.faculty,
                        kc.course,
                        kc.topic
                    ).joinToString(" → "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailSection("Definition", kc.definition)
                DetailSection("Formula & Notation", "${kc.formula}\n\n${kc.symbolDefinitions}", mono = true)
                DetailSection("Applicable Conditions", kc.applicableConditions)
                DetailSection("Conceptual Explanation", kc.conceptualExplanation)
                DetailSection("Derivation", kc.derivation)
                DetailSection("Step-by-Step Method", kc.problemSolvingTechniques)
                DetailSection("Worked Example", kc.workedExample)
                DetailSection("Common Misconceptions", kc.commonMisconceptions)
                DetailSection("Source Provenance (v${kc.version})", "${kc.sourceReference} [${kc.provenanceType}]")
            }
        },
        confirmButton = {
            Button(
                onClick = onPractice,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Practice Guided Problem")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DetailSection(title: String, body: String, mono: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily
        )
        HorizontalDivider(modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AddCustomKnowledgeDialog(
    onDismiss: () -> Unit,
    onSave: (
        university: String?,
        faculty: String?,
        course: String,
        discipline: Discipline,
        topic: String,
        conceptName: String,
        definition: String,
        formula: String,
        applicableConditions: String,
        sourceReference: String
    ) -> Unit
) {
    var university by remember { mutableStateOf("") }
    var faculty by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var discipline by remember { mutableStateOf(Discipline.MATHEMATICS) }
    var topic by remember { mutableStateOf("") }
    var conceptName by remember { mutableStateOf("") }
    var definition by remember { mutableStateOf("") }
    var formula by remember { mutableStateOf("") }
    var conditions by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Course Concept (Marked UNVERIFIED)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Custom lecturer or student entries are stored separately from independently verified textbooks and tagged UNVERIFIED.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Discipline.entries.forEach { d ->
                        FilterChip(
                            selected = discipline == d,
                            onClick = { discipline = d },
                            label = { Text(d.label) }
                        )
                    }
                }
                OutlinedTextField(value = conceptName, onValueChange = { conceptName = it }, label = { Text("Concept Name*") })
                OutlinedTextField(value = definition, onValueChange = { definition = it }, label = { Text("Definition*") }, minLines = 2)
                OutlinedTextField(value = formula, onValueChange = { formula = it }, label = { Text("Formula / Principle") })
                OutlinedTextField(value = conditions, onValueChange = { conditions = it }, label = { Text("Applicable Conditions") })
                OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Course (e.g., MATH 201)") })
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Topic") })
                OutlinedTextField(value = university, onValueChange = { university = it }, label = { Text("University (optional)") })
                OutlinedTextField(value = faculty, onValueChange = { faculty = it }, label = { Text("Faculty (optional)") })
                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Lecture / Textbook Reference") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(university, faculty, course, discipline, topic, conceptName, definition, formula, conditions, source)
                },
                enabled = conceptName.isNotBlank() && definition.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
