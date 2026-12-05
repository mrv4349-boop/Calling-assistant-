package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CallRunStatus
import com.example.data.model.SchoolConstants
import com.example.data.model.SchoolFormatters
import com.example.data.model.SchoolSettings
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.StudentGender
import com.example.ui.components.AppRoutes
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SchoolBottomNavigationBar
import com.example.ui.theme.DemoBadgeContainer
import com.example.ui.theme.DemoBadgeContent
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateBottom: (String) -> Unit
) {
    val context = LocalContext.current
    val settingsState by viewModel.schoolSettingsState.collectAsStateWithLifecycle()
    val staffListState by viewModel.staffListState.collectAsStateWithLifecycle()
    val todayAbsencesState by viewModel.todayAbsencesState.collectAsStateWithLifecycle()
    val callRunState by viewModel.todayCallRunState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val isAdmin = viewModel.isAdmin
    val todayAbsencesCount = (todayAbsencesState as? UiState.Success)?.data?.size ?: 0
    val callRun = (callRunState as? UiState.Success)?.data

    var showStartCallsConfirm by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd)
                        )
                    }
                },
                title = { Text(stringResource(R.string.settings_title)) }
            )
        },
        bottomBar = {
            SchoolBottomNavigationBar(
                currentRoute = AppRoutes.SETTINGS,
                onNavigate = onNavigateBottom
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineBanner(isOnline = isOnline)

            when (val sState = settingsState) {
                is UiState.Loading -> LoadingSkeletonList(count = 5)
                is UiState.Error -> ErrorStateCard(message = sState.message)
                is UiState.Success -> {
                    val saved = sState.data

                    var callTime by remember(saved) { mutableStateOf(saved.callTime) }
                    var callsEnabled by remember(saved) { mutableStateOf(saved.callsEnabled) }
                    var skipSunday by remember(saved) { mutableStateOf(saved.skipSunday) }
                    var holidays by remember(saved) { mutableStateOf(saved.holidays) }
                    var retryCount by remember(saved) { mutableLongStateOf(saved.retryCount) }
                    var retryGapText by remember(saved) { mutableStateOf(saved.retryGapMin.toString()) }
                    var scriptTemplate by remember(saved) { mutableStateOf(saved.scriptTemplate) }
                    var previewGender by remember { mutableStateOf(StudentGender.BOY) }

                    var showTimePicker by remember { mutableStateOf(false) }
                    var showHolidayDatePicker by remember { mutableStateOf(false) }
                    var holidayToDelete by remember { mutableStateOf<String?>(null) }
                    var staffToDelete by remember { mutableStateOf<StaffMember?>(null) }

                    var newTeacherEmail by remember { mutableStateOf("") }
                    var newTeacherName by remember { mutableStateOf("") }
                    var emailError by remember { mutableStateOf<String?>(null) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (!isAdmin) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_read_only_note),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        // 1. Trigger Calls Now Card
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val runLabel = when (callRun?.statusEnum) {
                                        CallRunStatus.QUEUED -> stringResource(R.string.call_run_queued)
                                        CallRunStatus.RUNNING -> stringResource(R.string.call_run_running)
                                        CallRunStatus.DONE -> stringResource(R.string.call_run_done)
                                        else -> stringResource(R.string.call_run_idle)
                                    }
                                    Text(
                                        text = stringResource(R.string.call_run_status_label, runLabel),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.home_today_absent_count, todayAbsencesCount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { showStartCallsConfirm = true },
                                        enabled = !isSaving,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("start_calls_now_button")
                                    ) {
                                        Icon(Icons.Outlined.Call, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.start_calls_now))
                                    }
                                }
                            }
                        }

                        // 2. Call Schedule & Retry Settings
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.daily_call_time),
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "$callTime (IST)",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showTimePicker = true },
                                            enabled = isAdmin,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("pick_call_time_button")
                                        ) {
                                            Icon(Icons.Outlined.Schedule, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.edit))
                                        }
                                    }

                                    HorizontalDivider()

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.calls_enabled_label),
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = callsEnabled,
                                            onCheckedChange = { if (isAdmin) callsEnabled = it },
                                            enabled = isAdmin,
                                            modifier = Modifier.testTag("calls_enabled_switch")
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.skip_sunday_label),
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = skipSunday,
                                            onCheckedChange = { if (isAdmin) skipSunday = it },
                                            enabled = isAdmin,
                                            modifier = Modifier.testTag("skip_sunday_switch")
                                        )
                                    }

                                    HorizontalDivider()

                                    Text(
                                        text = stringResource(R.string.retry_count_label),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        (0L..3L).forEach { count ->
                                            FilterChip(
                                                selected = retryCount == count,
                                                onClick = { if (isAdmin) retryCount = count },
                                                enabled = isAdmin,
                                                label = { Text(count.toString()) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = retryGapText,
                                        onValueChange = { input ->
                                            if (isAdmin) {
                                                retryGapText = input.filter { it.isDigit() }.take(3)
                                            }
                                        },
                                        enabled = isAdmin,
                                        label = { Text(stringResource(R.string.retry_gap_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // 3. Holidays List
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.holidays_heading),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (isAdmin) {
                                            OutlinedButton(
                                                onClick = { showHolidayDatePicker = true },
                                                modifier = Modifier
                                                    .height(44.dp)
                                                    .testTag("add_holiday_button")
                                            ) {
                                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.add_holiday))
                                            }
                                        }
                                    }

                                    if (holidays.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.no_holidays),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            holidays.forEach { dateStr ->
                                                AssistChip(
                                                    onClick = {
                                                        if (isAdmin) holidayToDelete = dateStr
                                                    },
                                                    label = { Text(SchoolFormatters.formatDisplayDate(dateStr)) },
                                                    trailingIcon = if (isAdmin) {
                                                        {
                                                            Icon(
                                                                Icons.Outlined.Close,
                                                                contentDescription = stringResource(R.string.delete),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Call Script & Preview
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.script_heading),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = stringResource(R.string.script_fixed_start),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    if (isAdmin) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf("{school}", "{relation}", "{student}", "{verb}").forEach { tag ->
                                                AssistChip(
                                                    onClick = {
                                                        scriptTemplate = "$scriptTemplate $tag".trim()
                                                    },
                                                    label = { Text(tag) }
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = scriptTemplate,
                                        onValueChange = { if (isAdmin) scriptTemplate = it.take(500) },
                                        enabled = isAdmin,
                                        minLines = 3,
                                        maxLines = 6,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("script_template_input")
                                    )

                                    Text(
                                        text = stringResource(R.string.script_fixed_end),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.script_preview_label),
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StudentGender.entries.forEach { g ->
                                            FilterChip(
                                                selected = previewGender == g,
                                                onClick = { previewGender = g },
                                                label = { Text(g.hindiLabel) }
                                            )
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val sampleStudent = if (previewGender == StudentGender.BOY) "राहुल" else "प्रिया"
                                        Text(
                                            text = SchoolFormatters.buildScriptPreview(
                                                template = scriptTemplate,
                                                schoolName = saved.name,
                                                studentName = sampleStudent,
                                                gender = previewGender
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }

                                    if (isAdmin) {
                                        Button(
                                            onClick = {
                                                val gap = (retryGapText.toLongOrNull() ?: 15L).coerceIn(1L, 120L)
                                                viewModel.saveSchoolSettings(
                                                    saved.copy(
                                                        callTime = callTime,
                                                        callsEnabled = callsEnabled,
                                                        skipSunday = skipSunday,
                                                        holidays = holidays,
                                                        retryCount = retryCount,
                                                        retryGapMin = gap,
                                                        scriptTemplate = scriptTemplate.ifBlank {
                                                            SchoolConstants.DEFAULT_SCRIPT_TEMPLATE
                                                        }
                                                    )
                                                )
                                            },
                                            enabled = !isSaving,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("save_settings_button")
                                        ) {
                                            Text(stringResource(R.string.save))
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Admin-only Staff Management
                        if (isAdmin) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.staff_management_heading),
                                            style = MaterialTheme.typography.titleMedium
                                        )

                                        OutlinedTextField(
                                            value = newTeacherName,
                                            onValueChange = { newTeacherName = it.take(80) },
                                            label = { Text(stringResource(R.string.staff_name_label)) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = newTeacherEmail,
                                            onValueChange = {
                                                newTeacherEmail = it
                                                emailError = null
                                            },
                                            label = { Text(stringResource(R.string.staff_email_label)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("add_teacher_email_input")
                                        )
                                        if (emailError != null) {
                                            Text(
                                                text = emailError.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                val cleaned = newTeacherEmail.trim().lowercase()
                                                if (!cleaned.matches(Regex("^[^/\\s]+@[^/\\s]+\\.[^/\\s]+$"))) {
                                                    emailError = context.getString(R.string.err_email_invalid)
                                                } else {
                                                    viewModel.addTeacher(cleaned, newTeacherName)
                                                    newTeacherEmail = ""
                                                    newTeacherName = ""
                                                }
                                            },
                                            enabled = !isSaving,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("add_teacher_button")
                                        ) {
                                            Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.add_teacher))
                                        }

                                        HorizontalDivider()

                                        when (val stState = staffListState) {
                                            is UiState.Loading -> Text(stringResource(R.string.loading))
                                            is UiState.Error -> Text(
                                                text = stState.message,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            is UiState.Success -> {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    stState.data.forEach { member ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = member.name,
                                                                    style = MaterialTheme.typography.titleSmall
                                                                )
                                                                Text(
                                                                    text = "${member.email} • ${
                                                                        if (member.staffRole == StaffRole.ADMIN) {
                                                                            stringResource(R.string.role_admin)
                                                                        } else {
                                                                            stringResource(R.string.role_teacher)
                                                                        }
                                                                    }",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                            if (member.email != viewModel.currentStaff.email) {
                                                                IconButton(
                                                                    onClick = { staffToDelete = member },
                                                                    modifier = Modifier.size(48.dp)
                                                                ) {
                                                                    Icon(
                                                                        Icons.Outlined.Delete,
                                                                        contentDescription = stringResource(R.string.delete),
                                                                        tint = MaterialTheme.colorScheme.error
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 6. Admin-only Demo Data Controls
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = DemoBadgeContainer.copy(alpha = 0.55f)),
                                    border = BorderStroke(1.dp, DemoBadgeContent.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Science,
                                                contentDescription = null,
                                                tint = DemoBadgeContent
                                            )
                                            Text(
                                                text = stringResource(R.string.demo_data_section),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = DemoBadgeContent
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = { viewModel.fillDemoData() },
                                                enabled = !isSaving,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("fill_demo_data_button")
                                            ) {
                                                Text(stringResource(R.string.fill_demo_data))
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.removeDemoData() },
                                                enabled = !isSaving,
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("clear_demo_data_button")
                                            ) {
                                                Text(stringResource(R.string.clear_demo_data))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showTimePicker) {
                        val parts = callTime.split(":")
                        val initHour = parts.getOrNull(0)?.toIntOrNull() ?: 12
                        val initMin = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        val timeState = rememberTimePickerState(
                            initialHour = initHour.coerceIn(0, 23),
                            initialMinute = initMin.coerceIn(0, 59),
                            is24Hour = true
                        )
                        AlertDialog(
                            onDismissRequest = { showTimePicker = false },
                            title = { Text(stringResource(R.string.daily_call_time)) },
                            text = { TimePicker(state = timeState) },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        callTime = "%02d:%02d".format(timeState.hour, timeState.minute)
                                        showTimePicker = false
                                    }
                                ) {
                                    Text(stringResource(R.string.confirm))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showTimePicker = false }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        )
                    }

                    if (showHolidayDatePicker) {
                        val dateState = rememberDatePickerState()
                        DatePickerDialog(
                            onDismissRequest = { showHolidayDatePicker = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        dateState.selectedDateMillis?.let { millis ->
                                            val picked = SchoolFormatters.epochMillisToIstDate(millis)
                                            if (!holidays.contains(picked)) {
                                                holidays = (holidays + picked).sorted()
                                            }
                                        }
                                        showHolidayDatePicker = false
                                    }
                                ) {
                                    Text(stringResource(R.string.add))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showHolidayDatePicker = false }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        ) {
                            DatePicker(state = dateState)
                        }
                    }

                    holidayToDelete?.let { dateStr ->
                        ConfirmDialog(
                            title = stringResource(R.string.delete),
                            message = stringResource(R.string.delete_holiday_msg, dateStr),
                            confirmText = stringResource(R.string.delete),
                            isDestructive = true,
                            onConfirm = {
                                holidays = holidays.filterNot { it == dateStr }
                                holidayToDelete = null
                            },
                            onDismiss = { holidayToDelete = null }
                        )
                    }

                    staffToDelete?.let { member ->
                        ConfirmDialog(
                            title = stringResource(R.string.delete_teacher_title),
                            message = stringResource(R.string.delete_teacher_msg, member.email),
                            confirmText = stringResource(R.string.delete),
                            isDestructive = true,
                            onConfirm = {
                                viewModel.removeTeacher(member.email)
                                staffToDelete = null
                            },
                            onDismiss = { staffToDelete = null }
                        )
                    }
                }
            }
        }
    }

    if (showStartCallsConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.start_calls_now),
            message = stringResource(R.string.start_calls_confirm_msg, todayAbsencesCount),
            confirmText = stringResource(R.string.confirm),
            onConfirm = {
                viewModel.queueTodayCalls(todayAbsencesCount)
                showStartCallsConfirm = false
            },
            onDismiss = { showStartCallsConfirm = false }
        )
    }
}
