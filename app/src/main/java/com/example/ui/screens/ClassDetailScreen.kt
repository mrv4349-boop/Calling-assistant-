package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ClassSection
import com.example.data.model.SchoolFormatters
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassDetailScreen(
    grade: Int,
    viewModel: MainViewModel,
    onOpenSection: (String) -> Unit,
    onBack: () -> Unit
) {
    val classesState by viewModel.classesState.collectAsStateWithLifecycle()
    val sectionsByGradeState by viewModel.sectionsByGradeState.collectAsStateWithLifecycle()
    val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
    val todayAbsencesState by viewModel.todayAbsencesState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val sections = (sectionsByGradeState as? UiState.Success)?.data?.get(grade).orEmpty()
    val schoolClass = (classesState as? UiState.Success)?.data?.firstOrNull { it.grade.toInt() == grade }
    val showSectionsView = sections.isNotEmpty() || (schoolClass?.hasSections == true)

    var showAddSectionDialog by remember { mutableStateOf(false) }
    var showAddStudentDialog by remember { mutableStateOf(false) }
    var renamingSection by remember { mutableStateOf<ClassSection?>(null) }
    var deletingSection by remember { mutableStateOf<Pair<ClassSection, Int>?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(
                            R.string.class_title_format,
                            SchoolFormatters.gradeHindiLabel(grade)
                        )
                    )
                },
                actions = {
                    if (!showSectionsView) {
                        TextButton(
                            onClick = { showAddSectionDialog = true },
                            modifier = Modifier.testTag("add_section_action")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.add_section))
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (showSectionsView) {
                        showAddSectionDialog = true
                    } else {
                        showAddStudentDialog = true
                    }
                },
                modifier = Modifier.testTag(if (showSectionsView) "add_section_fab" else "add_student_fab")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = if (showSectionsView) {
                        stringResource(R.string.add_section)
                    } else {
                        stringResource(R.string.add_student)
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineBanner(isOnline = isOnline)

            if (!showSectionsView) {
                // Class has no sections (e.g., 11th, 12th) -> Show student list directly
                StudentListContent(
                    grade = grade,
                    sectionId = null,
                    viewModel = viewModel,
                    showAddDialog = showAddStudentDialog,
                    onDismissAddDialog = { showAddStudentDialog = false },
                    onShowMessage = { msg -> snackbarHostState.showSnackbar(msg) }
                )
            } else {
                when (val secState = sectionsByGradeState) {
                    is UiState.Loading -> LoadingSkeletonList(count = 3)
                    is UiState.Error -> ErrorStateCard(message = secState.message)
                    is UiState.Success -> {
                        val allStudents = (studentsState as? UiState.Success)?.data.orEmpty()
                        val todayAbsences = (todayAbsencesState as? UiState.Success)?.data.orEmpty()

                        if (sections.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Outlined.FolderOpen,
                                message = stringResource(R.string.empty_sections),
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 14.dp,
                                    bottom = 88.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = sections,
                                    key = { it.id }
                                ) { section ->
                                    val studentCount = allStudents.count {
                                        it.grade.toInt() == grade && it.sectionId == section.id
                                    }
                                    val absentCount = todayAbsences.count {
                                        it.grade.toInt() == grade && it.sectionId == section.id
                                    }
                                    SectionRowCard(
                                        section = section,
                                        studentCount = studentCount,
                                        absentCount = absentCount,
                                        onClick = { onOpenSection(section.id) },
                                        onRename = { renamingSection = section },
                                        onDelete = { deletingSection = section to studentCount }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSectionDialog) {
        SectionNameDialog(
            title = stringResource(R.string.add_section),
            initialName = "",
            onConfirm = { name ->
                viewModel.addSection(grade, name)
                showAddSectionDialog = false
            },
            onDismiss = { showAddSectionDialog = false }
        )
    }

    renamingSection?.let { sec ->
        SectionNameDialog(
            title = stringResource(R.string.rename_section),
            initialName = sec.name,
            onConfirm = { newName ->
                viewModel.renameSection(grade, sec.id, newName)
                renamingSection = null
            },
            onDismiss = { renamingSection = null }
        )
    }

    deletingSection?.let { (sec, studentCount) ->
        ConfirmDialog(
            title = stringResource(R.string.delete_section),
            message = if (studentCount == 0) {
                stringResource(R.string.delete_section_empty_msg, sec.name)
            } else {
                stringResource(R.string.delete_section_non_empty_msg, sec.name, studentCount)
            },
            confirmText = stringResource(R.string.delete),
            isDestructive = true,
            onConfirm = {
                viewModel.deleteSection(
                    grade = grade,
                    sectionId = sec.id,
                    remainingAfterDelete = (sections.size - 1).coerceAtLeast(0)
                )
                deletingSection = null
            },
            onDismiss = { deletingSection = null }
        )
    }
}

@Composable
private fun SectionRowCard(
    section: ClassSection,
    studentCount: Int,
    absentCount: Int,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("section_card_${section.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.section_label_format, section.name),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.section_students_count, studentCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (absentCount > 0) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ) {
                        Text(
                            text = absentCount.toString(),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                IconButton(
                    onClick = onRename,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rename_section_${section.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.rename_section)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_section_${section.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.delete_section),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionNameDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text(stringResource(R.string.section_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("section_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotBlank(),
                modifier = Modifier.testTag("save_section_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
