package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.data.model.AbsenceRecord
import com.example.data.model.SchoolConstants
import com.example.data.model.SchoolFormatters
import com.example.ui.components.AppRoutes
import com.example.ui.components.AudioPlayerBar
import com.example.ui.components.CallStatusChip
import com.example.ui.components.DemoLabelPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SchoolBottomNavigationBar
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateBottom: (String) -> Unit
) {
    val allAbsencesState by viewModel.allAbsencesState.collectAsStateWithLifecycle()
    val sectionsByGradeState by viewModel.sectionsByGradeState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { viewModel.stopAudio() }
    }

    var selectedDate by remember { mutableStateOf<String?>(null) } // null = all dates
    var selectedGrade by remember { mutableStateOf<Int?>(null) } // null = all grades
    var showDatePicker by remember { mutableStateOf(false) }

    val sectionsMap = (sectionsByGradeState as? UiState.Success)?.data ?: emptyMap()

    Scaffold(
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
                title = { Text(stringResource(R.string.recordings_title)) }
            )
        },
        bottomBar = {
            SchoolBottomNavigationBar(
                currentRoute = AppRoutes.RECORDINGS,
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

            // Date & Class filters
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDate == null,
                            onClick = { selectedDate = null },
                            label = { Text(stringResource(R.string.filter_all_dates)) }
                        )
                        FilterChip(
                            selected = selectedDate == viewModel.todayDate,
                            onClick = { selectedDate = viewModel.todayDate },
                            label = { Text(stringResource(R.string.filter_today)) }
                        )
                        FilterChip(
                            selected = selectedDate != null && selectedDate != viewModel.todayDate,
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                val labelDate = selectedDate?.takeIf { it != viewModel.todayDate }
                                Text(
                                    if (labelDate != null) SchoolFormatters.formatDisplayDate(labelDate)
                                    else stringResource(R.string.filter_pick_date)
                                )
                            },
                            modifier = Modifier.testTag("recordings_pick_date_chip")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedGrade == null,
                            onClick = { selectedGrade = null },
                            label = { Text(stringResource(R.string.filter_all_classes)) }
                        )
                        SchoolConstants.SUPPORTED_GRADES.forEach { g ->
                            FilterChip(
                                selected = selectedGrade == g,
                                onClick = { selectedGrade = g },
                                label = { Text(SchoolFormatters.gradeHindiLabel(g)) }
                            )
                        }
                    }
                }
            }

            when (val absState = allAbsencesState) {
                is UiState.Loading -> LoadingSkeletonList(count = 4)
                is UiState.Error -> ErrorStateCard(message = absState.message)
                is UiState.Success -> {
                    val filtered = remember(absState.data, selectedDate, selectedGrade) {
                        absState.data.filter { item ->
                            (selectedDate == null || item.date == selectedDate) &&
                                (selectedGrade == null || item.grade.toInt() == selectedGrade)
                        }
                    }
                    val groupedByDate = remember(filtered) {
                        filtered.groupBy { it.date }.toSortedMap(compareByDescending { it })
                    }

                    if (groupedByDate.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Outlined.RecordVoiceOver,
                            message = stringResource(R.string.empty_recordings),
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            groupedByDate.forEach { (dateStr, records) ->
                                item(key = "date_hdr_$dateStr") {
                                    Text(
                                        text = SchoolFormatters.formatDisplayDate(dateStr),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                items(
                                    items = records.sortedBy { it.studentName.lowercase() },
                                    key = { it.id }
                                ) { record ->
                                    RecordingStudentCard(
                                        record = record,
                                        sectionName = resolveSectionName(sectionsMap, record),
                                        audioState = audioState,
                                        onTogglePlay = { id, url -> viewModel.toggleAudio(id, url) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            selectedDate = SchoolFormatters.epochMillisToIstDate(millis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun RecordingStudentCard(
    record: AbsenceRecord,
    sectionName: String?,
    audioState: com.example.util.AudioPlaybackState,
    onTogglePlay: (String, String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recording_card_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = record.studentName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (record.isDemo) {
                            DemoLabelPill()
                        }
                    }
                    val classInfo = buildString {
                        append(SchoolFormatters.gradeHindiLabel(record.grade.toInt()))
                        if (!sectionName.isNullOrBlank()) {
                            append(" • सेक्शन ")
                            append(sectionName)
                        }
                        append(" • ")
                        append(SchoolFormatters.formatTimestampTimeIst(record.callEndedAt ?: record.markedAt))
                    }
                    Text(
                        text = classInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CallStatusChip(status = record.statusEnum)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneInTalk,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = SchoolFormatters.maskPhone(record.guardianPhone),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.call_attempts_label, record.attempts.toInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = record.reasonText?.takeIf { it.isNotBlank() }
                        ?: record.summary?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.dash),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(10.dp)
                )
            }

            AudioPlayerBar(
                recordingId = record.id,
                recordingUrl = record.recordingUrl,
                isDemo = record.isDemo,
                audioState = audioState,
                onTogglePlay = onTogglePlay
            )
        }
    }
}
