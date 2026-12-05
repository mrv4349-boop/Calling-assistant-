package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AbsenceRecord
import com.example.data.model.ClassSection
import com.example.data.model.SchoolConstants
import com.example.data.model.SchoolFormatters
import com.example.data.model.StaffRole
import com.example.data.model.Student
import com.example.ui.components.AbsenceDetailSheet
import com.example.ui.components.AppRoutes
import com.example.ui.components.CallStatusChip
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DemoLabelPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SchoolBottomNavigationBar
import com.example.ui.components.SchoolEmblem
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenClass: (Int) -> Unit,
    onNavigateBottom: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOutConfirmed: () -> Unit
) {
    val schoolSettingsState by viewModel.schoolSettingsState.collectAsStateWithLifecycle()
    val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
    val todayAbsencesState by viewModel.todayAbsencesState.collectAsStateWithLifecycle()
    val sectionsByGradeState by viewModel.sectionsByGradeState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()

    var showAccountMenu by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var selectedAbsence by remember { mutableStateOf<AbsenceRecord?>(null) }

    val schoolName = (schoolSettingsState as? UiState.Success)?.data?.name
        ?.takeIf { it.isNotBlank() } ?: SchoolConstants.DEFAULT_SCHOOL_NAME
    val sectionsMap = (sectionsByGradeState as? UiState.Success)?.data ?: emptyMap()
    val studentsList = (studentsState as? UiState.Success)?.data ?: emptyList()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    Box {
                        IconButton(
                            onClick = { showAccountMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("account_avatar_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (viewModel.currentStaff.name.firstOrNull()
                                            ?: viewModel.currentStaff.email.firstOrNull()
                                            ?: 'अ').uppercaseChar().toString(),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = viewModel.currentStaff.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = viewModel.currentStaff.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (viewModel.currentStaff.staffRole == StaffRole.ADMIN) {
                                        stringResource(R.string.role_admin)
                                    } else {
                                        stringResource(R.string.role_teacher)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.btn_switch_account)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null)
                                },
                                onClick = {
                                    showAccountMenu = false
                                    onSwitchAccount()
                                },
                                modifier = Modifier.testTag("menu_switch_account")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.btn_logout),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Logout,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showAccountMenu = false
                                    showLogoutConfirm = true
                                },
                                modifier = Modifier.testTag("menu_logout")
                            )
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SchoolEmblem(size = 34.dp)
                        Text(
                            text = schoolName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        },
        bottomBar = {
            SchoolBottomNavigationBar(
                currentRoute = AppRoutes.HOME,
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

            when (val absState = todayAbsencesState) {
                is UiState.Loading -> LoadingSkeletonList(count = 4)
                is UiState.Error -> ErrorStateCard(message = absState.message)
                is UiState.Success -> {
                    val todayAbsences = absState.data
                    val groupedByGrade = remember(todayAbsences) {
                        todayAbsences.groupBy { it.grade.toInt() }
                    }
                    val studentCountByGrade = remember(studentsList) {
                        studentsList.groupBy { it.grade.toInt() }.mapValues { it.value.size }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 2x2 Grid of Grade Cards (9th, 10th, 11th, 12th)
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    GradeGridCard(
                                        grade = 9,
                                        absentCount = groupedByGrade[9]?.size ?: 0,
                                        studentCount = studentCountByGrade[9] ?: 0,
                                        onClick = { onOpenClass(9) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    GradeGridCard(
                                        grade = 10,
                                        absentCount = groupedByGrade[10]?.size ?: 0,
                                        studentCount = studentCountByGrade[10] ?: 0,
                                        onClick = { onOpenClass(10) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    GradeGridCard(
                                        grade = 11,
                                        absentCount = groupedByGrade[11]?.size ?: 0,
                                        studentCount = studentCountByGrade[11] ?: 0,
                                        onClick = { onOpenClass(11) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    GradeGridCard(
                                        grade = 12,
                                        absentCount = groupedByGrade[12]?.size ?: 0,
                                        studentCount = studentCountByGrade[12] ?: 0,
                                        onClick = { onOpenClass(12) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // "सूची" Heading
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.home_absent_list_heading),
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = stringResource(
                                        R.string.home_today_absent_count,
                                        todayAbsences.size
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (todayAbsences.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Outlined.CheckCircle,
                                    message = stringResource(R.string.home_empty_absences)
                                )
                            }
                        } else {
                            for (grade in SchoolConstants.SUPPORTED_GRADES) {
                                val gradeAbsences = groupedByGrade[grade].orEmpty()
                                if (gradeAbsences.isNotEmpty()) {
                                    item(key = "header_$grade") {
                                        Text(
                                            text = stringResource(
                                                R.string.class_title_format,
                                                SchoolFormatters.gradeHindiLabel(grade)
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                    items(
                                        items = gradeAbsences,
                                        key = { it.id }
                                    ) { absence ->
                                        val secName = resolveSectionName(sectionsMap, absence)
                                        TodayAbsenceRow(
                                            absence = absence,
                                            sectionName = secName,
                                            onClick = { selectedAbsence = absence }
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

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.logout_confirm_title),
            message = stringResource(R.string.logout_confirm_msg),
            confirmText = stringResource(R.string.btn_logout),
            isDestructive = true,
            onConfirm = {
                showLogoutConfirm = false
                onSignOutConfirmed()
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }

    selectedAbsence?.let { absence ->
        AbsenceDetailSheet(
            absence = absence,
            sectionName = resolveSectionName(sectionsMap, absence),
            audioState = audioState,
            onTogglePlay = { id, url -> viewModel.toggleAudio(id, url) },
            onDismiss = {
                viewModel.stopAudio()
                selectedAbsence = null
            }
        )
    }
}

@Composable
private fun GradeGridCard(
    grade: Int,
    absentCount: Int,
    studentCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (absentCount > 0) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (absentCount > 0) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .height(112.dp)
            .testTag("class_card_$grade")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Class,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Badge(
                    containerColor = if (absentCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (absentCount > 0) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                ) {
                    Text(
                        text = absentCount.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = SchoolFormatters.gradeHindiLabel(grade),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.section_students_count, studentCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TodayAbsenceRow(
    absence: AbsenceRecord,
    sectionName: String?,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("absence_row_${absence.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            text = absence.studentName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (absence.isDemo) {
                            DemoLabelPill()
                        }
                    }
                    val subtitle = buildString {
                        append(SchoolFormatters.gradeHindiLabel(absence.grade.toInt()))
                        if (!sectionName.isNullOrBlank()) {
                            append(" • सेक्शन ")
                            append(sectionName)
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                CallStatusChip(status = absence.statusEnum)
            }

            val summaryText = absence.summary?.takeIf { it.isNotBlank() }
                ?: absence.reasonText?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.dash)
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun resolveSectionName(
    sectionsMap: Map<Int, List<ClassSection>>,
    absence: AbsenceRecord
): String? {
    val secId = absence.sectionId ?: return null
    return sectionsMap[absence.grade.toInt()]?.firstOrNull { it.id == secId }?.name
}

internal fun resolveSectionName(
    sectionsMap: Map<Int, List<ClassSection>>,
    student: Student
): String? {
    val secId = student.sectionId ?: return null
    return sectionsMap[student.grade.toInt()]?.firstOrNull { it.id == secId }?.name
}
