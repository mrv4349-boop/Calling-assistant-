package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AbsenceRecord
import com.example.data.model.SchoolFormatters
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.data.model.StudentGender
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DemoLabelPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.theme.AbsentRowBorder
import com.example.ui.theme.AbsentRowContainer
import com.example.ui.theme.OnAbsentRowContainer
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionStudentsScreen(
    grade: Int,
    sectionId: String,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val sectionsByGradeState by viewModel.sectionsByGradeState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val sectionName = (sectionsByGradeState as? UiState.Success)?.data
        ?.get(grade)
        ?.firstOrNull { it.id == sectionId }
        ?.name ?: sectionId

    var showAddStudentDialog by remember { mutableStateOf(false) }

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
                        text = "${SchoolFormatters.gradeHindiLabel(grade)} • ${stringResource(R.string.section_label_format, sectionName)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddStudentDialog = true },
                modifier = Modifier.testTag("add_student_fab")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.add_student)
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
            StudentListContent(
                grade = grade,
                sectionId = sectionId,
                viewModel = viewModel,
                showAddDialog = showAddStudentDialog,
                onDismissAddDialog = { showAddStudentDialog = false },
                onShowMessage = { msg -> snackbarHostState.showSnackbar(msg) }
            )
        }
    }
}

@Composable
fun StudentListContent(
    grade: Int,
    sectionId: String?,
    viewModel: MainViewModel,
    showAddDialog: Boolean,
    onDismissAddDialog: () -> Unit,
    onShowMessage: suspend (String) -> Unit
) {
    val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
    val todayAbsencesState by viewModel.todayAbsencesState.collectAsStateWithLifecycle()
    val settingsState by viewModel.schoolSettingsState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var actionTargetStudent by remember { mutableStateOf<Student?>(null) }
    var deleteTargetStudent by remember { mutableStateOf<Student?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var lateCallPendingToggle by remember { mutableStateOf<Pair<Student, Boolean>?>(null) }
    var snackbarMessageToShow by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(snackbarMessageToShow) {
        snackbarMessageToShow?.let { msg ->
            onShowMessage(msg)
            snackbarMessageToShow = null
        }
    }

    val settings = (settingsState as? UiState.Success)?.data ?: SchoolSettings()

    when (val sState = studentsState) {
        is UiState.Loading -> LoadingSkeletonList(count = 5)
        is UiState.Error -> ErrorStateCard(message = sState.message)
        is UiState.Success -> {
            val classStudents = remember(sState.data, grade) {
                sState.data.filter { it.grade.toInt() == grade }
            }
            val scopedStudents = remember(classStudents, sectionId) {
                if (sectionId == null) classStudents
                else classStudents.filter { it.sectionId == sectionId }
            }
            val filteredStudents = remember(scopedStudents, searchQuery) {
                val q = searchQuery.trim().lowercase()
                if (q.isBlank()) scopedStudents
                else scopedStudents.filter {
                    it.name.lowercase().contains(q) ||
                        (it.rollNo?.lowercase()?.contains(q) == true)
                }
            }

            val todayAbsences = (todayAbsencesState as? UiState.Success)?.data ?: emptyList()
            val absenceByStudentId = remember(todayAbsences) {
                todayAbsences.associateBy { it.studentId }
            }
            val scopedAbsenceIds = remember(scopedStudents, absenceByStudentId) {
                scopedStudents.mapNotNull { absenceByStudentId[it.id]?.id }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Header: Today's absent count + Reset button + Search
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (scopedAbsenceIds.isNotEmpty()) AbsentRowContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.home_today_absent_count,
                                        scopedAbsenceIds.size
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (scopedAbsenceIds.isNotEmpty()) OnAbsentRowContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }

                            if (scopedAbsenceIds.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showResetConfirm = true },
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("reset_all_present_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.reset_all_present))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_students_hint)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = null)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("student_search_input")
                        )
                    }
                }

                if (filteredStudents.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Outlined.GroupAdd,
                        message = stringResource(R.string.empty_students),
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 88.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filteredStudents,
                            key = { it.id }
                        ) { student ->
                            val absence = absenceByStudentId[student.id]
                            val isAbsent = absence != null
                            StudentRowCard(
                                student = student,
                                isAbsent = isAbsent,
                                absence = absence,
                                onTap = {
                                    if (SchoolFormatters.hasDailyCallTimePassed(settings.callTime)) {
                                        lateCallPendingToggle = student to isAbsent
                                    } else {
                                        viewModel.toggleStudentAbsence(student, isAbsent)
                                    }
                                },
                                onLongPress = {
                                    actionTargetStudent = student
                                }
                            )
                        }
                    }
                }
            }

            if (showAddDialog) {
                StudentFormDialog(
                    existingStudent = null,
                    sameClassStudents = classStudents,
                    onSave = { name, gender, guardianName, phoneE164, rollNo ->
                        viewModel.addStudent(
                            name = name,
                            gender = gender,
                            guardianName = guardianName,
                            guardianPhoneE164 = phoneE164,
                            rollNo = rollNo,
                            grade = grade,
                            sectionId = sectionId
                        )
                        onDismissAddDialog()
                    },
                    onDismiss = onDismissAddDialog,
                    onContactError = { snackbarMessageToShow = it }
                )
            }

            editingStudent?.let { target ->
                StudentFormDialog(
                    existingStudent = target,
                    sameClassStudents = classStudents,
                    onSave = { name, gender, guardianName, phoneE164, rollNo ->
                        viewModel.updateStudent(
                            studentId = target.id,
                            name = name,
                            gender = gender,
                            guardianName = guardianName,
                            guardianPhoneE164 = phoneE164,
                            rollNo = rollNo,
                            grade = grade,
                            sectionId = sectionId
                        )
                        editingStudent = null
                    },
                    onDismiss = { editingStudent = null },
                    onContactError = { snackbarMessageToShow = it }
                )
            }

            actionTargetStudent?.let { target ->
                AlertDialog(
                    onDismissRequest = { actionTargetStudent = null },
                    title = { Text(target.name) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    editingStudent = target
                                    actionTargetStudent = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.edit_student))
                            }
                            OutlinedButton(
                                onClick = {
                                    deleteTargetStudent = target
                                    actionTargetStudent = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.delete_student_title),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { actionTargetStudent = null }) {
                            Text(stringResource(R.string.close))
                        }
                    }
                )
            }

            deleteTargetStudent?.let { target ->
                ConfirmDialog(
                    title = stringResource(R.string.delete_student_title),
                    message = stringResource(R.string.delete_student_msg, target.name),
                    confirmText = stringResource(R.string.delete),
                    isDestructive = true,
                    onConfirm = {
                        viewModel.deleteStudent(target.id)
                        deleteTargetStudent = null
                    },
                    onDismiss = { deleteTargetStudent = null }
                )
            }

            if (showResetConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.reset_all_present),
                    message = stringResource(R.string.reset_all_present_msg),
                    confirmText = stringResource(R.string.confirm),
                    isDestructive = true,
                    onConfirm = {
                        viewModel.resetAbsences(scopedAbsenceIds)
                        showResetConfirm = false
                    },
                    onDismiss = { showResetConfirm = false }
                )
            }

            lateCallPendingToggle?.let { (student, currentlyAbsent) ->
                ConfirmDialog(
                    title = stringResource(R.string.late_call_warning_title),
                    message = stringResource(R.string.late_call_warning_msg, settings.callTime),
                    confirmText = stringResource(R.string.confirm),
                    onConfirm = {
                        viewModel.toggleStudentAbsence(student, currentlyAbsent)
                        lateCallPendingToggle = null
                    },
                    onDismiss = { lateCallPendingToggle = null }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudentRowCard(
    student: Student,
    isAbsent: Boolean,
    absence: AbsenceRecord?,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isAbsent) AbsentRowContainer else MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 240),
        label = "absentRowBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isAbsent) AbsentRowBorder else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(durationMillis = 240),
        label = "absentRowBorder"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(if (isAbsent) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .testTag("student_row_${student.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isAbsent) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = if (isAbsent) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(9.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = student.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isAbsent) OnAbsentRowContainer
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (student.isDemo) {
                            DemoLabelPill()
                        }
                    }

                    val details = buildString {
                        append(student.studentGender.hindiLabel)
                        if (!student.rollNo.isNullOrBlank()) {
                            append(" • ")
                            append(stringResource(R.string.roll_format, student.rollNo))
                        }
                        append(" • ")
                        append(SchoolFormatters.maskPhone(student.guardianPhone))
                    }
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAbsent) OnAbsentRowContainer.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isAbsent) {
                Spacer(Modifier.width(8.dp))
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ) {
                    Text(
                        text = stringResource(R.string.absent_badge),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
        if (isAbsent && !absence?.summary.isNullOrBlank()) {
            Text(
                text = absence.summary.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = OnAbsentRowContainer,
                modifier = Modifier.padding(start = 68.dp, end = 14.dp, bottom = 10.dp)
            )
        }
    }
}

@Composable
private fun StudentFormDialog(
    existingStudent: Student?,
    sameClassStudents: List<Student>,
    onSave: (
        name: String,
        gender: StudentGender,
        guardianName: String?,
        phoneE164: String,
        rollNo: String?
    ) -> Unit,
    onDismiss: () -> Unit,
    onContactError: (String) -> Unit
) {
    val context = LocalContext.current

    var name by remember(existingStudent) { mutableStateOf(existingStudent?.name ?: "") }
    var gender by remember(existingStudent) {
        mutableStateOf(existingStudent?.studentGender ?: StudentGender.BOY)
    }
    var guardianName by remember(existingStudent) {
        mutableStateOf(existingStudent?.guardianName ?: "")
    }
    // Show full 10-digit phone ONLY in edit form
    var phoneDigits by remember(existingStudent) {
        mutableStateOf(
            existingStudent?.guardianPhone?.let {
                SchoolFormatters.extract10DigitIndianMobile(it)
            } ?: ""
        )
    }
    var rollNo by remember(existingStudent) { mutableStateOf(existingStudent?.rollNo ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri: Uri? ->
        if (uri != null) {
            val picked = readContactNameAndPhone(context, uri)
            if (picked == null || picked.second == null) {
                onContactError(context.getString(R.string.contacts_no_phone))
            } else {
                if (guardianName.isBlank() && !picked.first.isNullOrBlank()) {
                    guardianName = picked.first.orEmpty()
                }
                phoneDigits = picked.second.orEmpty()
                validationError = null
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactPickerLauncher.launch(null)
        } else {
            onContactError(context.getString(R.string.contacts_permission_denied))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingStudent == null) stringResource(R.string.add_student)
                else stringResource(R.string.edit_student)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.student_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_name_input")
                )

                Text(
                    text = stringResource(R.string.gender_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudentGender.entries.forEach { option ->
                        FilterChip(
                            selected = gender == option,
                            onClick = { gender = option },
                            label = { Text(option.hindiLabel) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("gender_${option.wire}")
                        )
                    }
                }

                OutlinedTextField(
                    value = guardianName,
                    onValueChange = { guardianName = it },
                    label = { Text(stringResource(R.string.guardian_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = phoneDigits,
                    onValueChange = { input ->
                        phoneDigits = input.filter { it.isDigit() }.take(10)
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.guardian_phone_label)) },
                    prefix = { Text("+91 ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_phone_input")
                )

                OutlinedButton(
                    onClick = {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            contactPickerLauncher.launch(null)
                        } else {
                            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_from_contacts_button")
                ) {
                    Icon(Icons.Outlined.Contacts, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_from_contacts))
                }

                OutlinedTextField(
                    value = rollNo,
                    onValueChange = { rollNo = it.take(20) },
                    label = { Text(stringResource(R.string.roll_no_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val validDigits = SchoolFormatters.extract10DigitIndianMobile(phoneDigits)
                    when {
                        trimmedName.isBlank() -> {
                            validationError = context.getString(R.string.err_name_required)
                        }
                        validDigits == null -> {
                            validationError = context.getString(R.string.err_phone_invalid)
                        }
                        else -> {
                            val phoneE164 = SchoolFormatters.toE164India(validDigits)
                            val duplicate = sameClassStudents.any { other ->
                                other.id != existingStudent?.id &&
                                    other.name.trim().equals(trimmedName, ignoreCase = true) &&
                                    other.guardianPhone == phoneE164
                            }
                            if (duplicate) {
                                validationError = context.getString(R.string.err_duplicate_student)
                            } else {
                                onSave(
                                    trimmedName,
                                    gender,
                                    guardianName.trim().takeIf { it.isNotBlank() },
                                    phoneE164,
                                    rollNo.trim().takeIf { it.isNotBlank() }
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("save_student_button")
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

private fun readContactNameAndPhone(context: Context, contactUri: Uri): Pair<String?, String?>? {
    return try {
        var displayName: String? = null
        var contactId: String? = null
        context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                if (idIdx >= 0) contactId = cursor.getString(idIdx)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
            }
        }
        val id = contactId ?: return null
        var foundMobile: String? = null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(id),
            null
        )?.use { phoneCursor ->
            while (phoneCursor.moveToNext()) {
                val numIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (numIdx >= 0) {
                    val raw = phoneCursor.getString(numIdx) ?: continue
                    val parsed = SchoolFormatters.extract10DigitIndianMobile(raw)
                    if (parsed != null) {
                        foundMobile = parsed
                        break
                    }
                }
            }
        }
        displayName to foundMobile
    } catch (_: Exception) {
        null
    }
}
