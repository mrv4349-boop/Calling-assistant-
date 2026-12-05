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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SchoolConstants
import com.example.data.model.SchoolFormatters
import com.example.ui.components.AppRoutes
import com.example.ui.components.DemoLabelPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SchoolBottomNavigationBar
import com.example.ui.theme.AbsentRowBorder
import com.example.ui.theme.AbsentRowContainer
import com.example.ui.theme.OnAbsentRowContainer
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.CsvExporter
import com.example.util.StudentReportRow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateBottom: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allAbsencesState by viewModel.allAbsencesState.collectAsStateWithLifecycle()
    val sectionsByGradeState by viewModel.sectionsByGradeState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = हफ़्ता, 1 = महीना
    var selectedGrade by remember { mutableStateOf<Int?>(null) }

    val sectionsMap = (sectionsByGradeState as? UiState.Success)?.data ?: emptyMap()
    val weekStartDate = remember { SchoolFormatters.daysAgoIstDate(6) }
    val monthStartDate = remember { SchoolFormatters.startOfCurrentMonthIstDate() }
    val periodStart = if (selectedTab == 0) weekStartDate else monthStartDate
    val periodLabel = if (selectedTab == 0) stringResource(R.string.tab_week) else stringResource(R.string.tab_month)

    val allAbsences = (allAbsencesState as? UiState.Success)?.data.orEmpty()

    // Track weekly count separately so 3+ days in a week highlight stays accurate even when viewing Month tab
    val weeklyCountByStudent = remember(allAbsences, weekStartDate) {
        allAbsences
            .filter { it.date >= weekStartDate }
            .groupBy { it.studentId }
            .mapValues { it.value.size }
    }

    val reportRows = remember(allAbsences, periodStart, selectedGrade, sectionsMap) {
        allAbsences
            .filter { abs ->
                abs.date >= periodStart &&
                    (selectedGrade == null || abs.grade.toInt() == selectedGrade)
            }
            .groupBy { it.studentId }
            .map { (studentId, list) ->
                val sortedList = list.sortedByDescending { it.date }
                val first = sortedList.first()
                StudentReportRow(
                    studentId = studentId,
                    studentName = first.studentName,
                    grade = first.grade.toInt(),
                    sectionName = resolveSectionName(sectionsMap, first),
                    absences = sortedList
                )
            }
            .sortedWith(
                compareByDescending<StudentReportRow> { it.absentCount }
                    .thenBy { it.grade }
                    .thenBy { it.studentName.lowercase() }
            )
    }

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
                title = { Text(stringResource(R.string.reports_title)) },
                actions = {
                    TextButton(
                        onClick = {
                            val shared = CsvExporter.shareReportCsv(
                                context = context,
                                periodLabel = periodLabel,
                                rows = reportRows,
                                sectionsByGrade = sectionsMap
                            )
                            if (!shared) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.csv_no_data))
                                }
                            }
                        },
                        modifier = Modifier.testTag("export_csv_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.export_csv))
                    }
                }
            )
        },
        bottomBar = {
            SchoolBottomNavigationBar(
                currentRoute = AppRoutes.REPORTS,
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

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.tab_week)) },
                    modifier = Modifier.testTag("report_tab_week")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.tab_month)) },
                    modifier = Modifier.testTag("report_tab_month")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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

            when (val absState = allAbsencesState) {
                is UiState.Loading -> LoadingSkeletonList(count = 4)
                is UiState.Error -> ErrorStateCard(message = absState.message)
                is UiState.Success -> {
                    if (reportRows.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Outlined.Assessment,
                            message = stringResource(R.string.empty_reports),
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = reportRows,
                                key = { it.studentId }
                            ) { row ->
                                val weekCount = weeklyCountByStudent[row.studentId] ?: 0
                                val highlight3Plus = weekCount >= 3
                                ReportStudentCard(
                                    row = row,
                                    highlight3PlusWeek = highlight3Plus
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
private fun ReportStudentCard(
    row: StudentReportRow,
    highlight3PlusWeek: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlight3PlusWeek) AbsentRowContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (highlight3PlusWeek) 1.5.dp else 1.dp,
            color = if (highlight3PlusWeek) AbsentRowBorder
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_card_${row.studentId}")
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
                            text = row.studentName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (highlight3PlusWeek) OnAbsentRowContainer
                            else MaterialTheme.colorScheme.onSurface
                        )
                        if (row.absences.any { it.isDemo }) {
                            DemoLabelPill()
                        }
                    }
                    val subtitle = buildString {
                        append(SchoolFormatters.gradeHindiLabel(row.grade))
                        if (!row.sectionName.isNullOrBlank()) {
                            append(" • सेक्शन ")
                            append(row.sectionName)
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = if (highlight3PlusWeek) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = stringResource(R.string.absent_days_count, row.absentCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (highlight3PlusWeek) MaterialTheme.colorScheme.onError
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (highlight3PlusWeek) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.high_absence_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                row.absences.forEach { abs ->
                    val reason = abs.reasonText?.takeIf { it.isNotBlank() }
                        ?: abs.summary?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.dash)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${SchoolFormatters.formatDisplayDate(abs.date)}:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
