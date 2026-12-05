package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.SchoolRepository
import com.example.data.firebase.StaffVerificationResult
import com.example.data.firebase.toHindiUserMessage
import com.example.data.model.AbsenceRecord
import com.example.data.model.CallRun
import com.example.data.model.ClassSection
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolFormatters
import com.example.data.model.SchoolSettings
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.Student
import com.example.data.model.StudentGender
import com.example.util.AudioPlaybackState
import com.example.util.AudioPlayerManager
import com.example.util.ConnectivityObserver
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StaffGateState {
    data object Verifying : StaffGateState
    data class Authorized(val staff: StaffMember) : StaffGateState
    data class Unauthorized(val email: String) : StaffGateState
    data class Error(val message: String) : StaffGateState
}

class StaffGateViewModel(
    private val repository: SchoolRepository,
    private val user: FirebaseUser
) : ViewModel() {

    private val _state = MutableStateFlow<StaffGateState>(StaffGateState.Verifying)
    val state: StateFlow<StaffGateState> = _state.asStateFlow()

    init {
        verify()
    }

    fun verify() {
        viewModelScope.launch {
            _state.value = StaffGateState.Verifying
            _state.value = when (val res = repository.verifyOrBootstrapStaff(user)) {
                is StaffVerificationResult.Authorized -> StaffGateState.Authorized(res.staff)
                is StaffVerificationResult.Unauthorized -> StaffGateState.Unauthorized(res.email)
                is StaffVerificationResult.Error -> StaffGateState.Error(res.message)
            }
        }
    }
}

class MainViewModel(
    private val repository: SchoolRepository,
    connectivityObserver: ConnectivityObserver,
    val currentStaff: StaffMember
) : ViewModel() {

    val todayDate: String = SchoolFormatters.todayIstDate()
    val isAdmin: Boolean get() = currentStaff.staffRole == StaffRole.ADMIN

    private val audioPlayerManager = AudioPlayerManager(viewModelScope)
    val audioState: StateFlow<AudioPlaybackState> = audioPlayerManager.state

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityObserver.observeIsOnline()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = true
        )

    val schoolSettingsState: StateFlow<UiState<SchoolSettings>> =
        repository.observeSchoolSettings().toUiState("schoolSettings")

    val classesState: StateFlow<UiState<List<SchoolClass>>> =
        repository.observeClasses().toUiState("classes")

    val sectionsByGradeState: StateFlow<UiState<Map<Int, List<ClassSection>>>> =
        repository.observeAllSections().toUiState("sections")

    val studentsState: StateFlow<UiState<List<Student>>> =
        repository.observeStudents().toUiState("students")

    val todayAbsencesState: StateFlow<UiState<List<AbsenceRecord>>> =
        repository.observeAbsencesForDate(todayDate).toUiState("todayAbsences")

    val allAbsencesState: StateFlow<UiState<List<AbsenceRecord>>> =
        repository.observeAllAbsences().toUiState("allAbsences")

    val staffListState: StateFlow<UiState<List<StaffMember>>> =
        repository.observeStaff().toUiState("staff")

    val todayCallRunState: StateFlow<UiState<CallRun?>> =
        repository.observeCallRun(todayDate).toUiState("callRun")

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.toHindiUserMessage()))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun toggleAudio(recordingId: String, url: String) {
        audioPlayerManager.togglePlayPause(recordingId, url)
    }

    fun stopAudio() {
        audioPlayerManager.stopAndRelease()
    }

    fun addSection(grade: Int, name: String) {
        runMutation(successMsg = "सेव हो गया") {
            repository.addSection("class_$grade", name)
        }
    }

    fun renameSection(grade: Int, sectionId: String, newName: String) {
        runMutation(successMsg = "सेव हो गया") {
            repository.renameSection("class_$grade", sectionId, newName)
        }
    }

    fun deleteSection(grade: Int, sectionId: String, remainingAfterDelete: Int) {
        runMutation(successMsg = "सेक्शन हटा दिया गया") {
            repository.deleteSection("class_$grade", sectionId, remainingAfterDelete)
        }
    }

    fun addStudent(
        name: String,
        gender: StudentGender,
        guardianName: String?,
        guardianPhoneE164: String,
        rollNo: String?,
        grade: Int,
        sectionId: String?
    ) {
        runMutation(successMsg = "सेव हो गया") {
            repository.addStudent(
                name = name,
                gender = gender,
                guardianName = guardianName,
                guardianPhoneE164 = guardianPhoneE164,
                rollNo = rollNo,
                grade = grade,
                sectionId = sectionId
            )
        }
    }

    fun updateStudent(
        studentId: String,
        name: String,
        gender: StudentGender,
        guardianName: String?,
        guardianPhoneE164: String,
        rollNo: String?,
        grade: Int,
        sectionId: String?
    ) {
        runMutation(successMsg = "सेव हो गया") {
            repository.updateStudent(
                studentId = studentId,
                name = name,
                gender = gender,
                guardianName = guardianName,
                guardianPhoneE164 = guardianPhoneE164,
                rollNo = rollNo,
                grade = grade,
                sectionId = sectionId
            )
        }
    }

    fun deleteStudent(studentId: String) {
        runMutation(successMsg = "विद्यार्थी हटा दिया गया") {
            repository.deleteStudent(studentId)
        }
    }

    fun toggleStudentAbsence(student: Student, currentlyAbsent: Boolean) {
        runMutation(successMsg = "सेव हो गया") {
            repository.toggleAbsence(student, todayDate, currentlyAbsent)
        }
    }

    fun resetAbsences(absenceIds: List<String>) {
        runMutation(successMsg = "सभी विद्यार्थी उपस्थित किए गए") {
            repository.resetAllPresent(absenceIds)
        }
    }

    fun saveSchoolSettings(settings: SchoolSettings) {
        runMutation(successMsg = "सेव हो गया") {
            repository.updateSchoolSettings(settings)
        }
    }

    fun queueTodayCalls(totalCalls: Int) {
        runMutation(successMsg = "आज के $totalCalls कॉल कतार में लगा दिए गए हैं।") {
            repository.queueCallRun(todayDate, totalCalls)
        }
    }

    fun addTeacher(email: String, name: String) {
        runMutation(successMsg = "शिक्षक जोड़ दिए गए") {
            repository.addStaffMember(email, name)
        }
    }

    fun removeTeacher(email: String) {
        runMutation(successMsg = "शिक्षक हटा दिए गए") {
            repository.removeStaffMember(email)
        }
    }

    fun fillDemoData() {
        runMutation(successMsg = "डेमो विद्यार्थी और नकली उत्तर जोड़े गए।") {
            repository.seedDemoData()
        }
    }

    fun removeDemoData() {
        runMutation(successMsg = "सभी डेमो डेटा हटा दिए गए।") {
            repository.clearDemoData()
        }
    }

    private fun runMutation(
        successMsg: String,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val res = block()
                res.onSuccess {
                    _events.tryEmit(successMsg)
                }.onFailure { err ->
                    _events.tryEmit(err.toHindiUserMessage())
                }
            } finally {
                _isSaving.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayerManager.stopAndRelease()
    }

    private companion object {
        const val TAG = "MainVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
