package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AbsenceRecord
import com.example.data.model.CallRun
import com.example.data.model.CallRunStatus
import com.example.data.model.CallStatus
import com.example.data.model.ClassSection
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolConstants
import com.example.data.model.SchoolFormatters
import com.example.data.model.SchoolSettings
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.Student
import com.example.data.model.StudentGender
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface StaffVerificationResult {
    data class Authorized(val staff: StaffMember) : StaffVerificationResult
    data class Unauthorized(val email: String) : StaffVerificationResult
    data class Error(val message: String) : StaffVerificationResult
}

class SchoolRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    private fun requireUserEmail(): String {
        val email = auth.currentUser?.email?.trim()?.lowercase()
        if (email.isNullOrBlank()) {
            throw IllegalStateException("उपयोगकर्ता लॉगिन नहीं है।")
        }
        return email
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("उपयोगकर्ता लॉगिन नहीं है।")
    }

    /**
     * Checks if the signed-in user is in staff/{email}.
     * If school/main does not exist yet, atomically bootstraps the first user as admin
     * along with default school settings and grades 9..12.
     */
    suspend fun verifyOrBootstrapStaff(user: FirebaseUser): StaffVerificationResult {
        val email = user.email?.trim()?.lowercase()
        if (email.isNullOrBlank()) {
            return StaffVerificationResult.Unauthorized("")
        }
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@")
        val staffDocRef = db.collection("staff").document(email)
        val schoolDocRef = db.collection("school").document("main")

        return try {
            val staffSnap = try {
                staffDocRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, staffDocRef.path)
                return StaffVerificationResult.Error(e.toHindiUserMessage())
            }

            if (staffSnap.exists()) {
                val staff = staffSnap.toObject(
                    StaffMember::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return StaffVerificationResult.Unauthorized(email)
                // Sync uid/name if missing
                if (staff.uid.isNullOrBlank()) {
                    try {
                        staffDocRef.update(
                            mapOf(
                                "uid" to user.uid,
                                "name" to displayName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } catch (_: Exception) {
                        // Non-fatal metadata update
                    }
                }
                return StaffVerificationResult.Authorized(staff.copy(email = email))
            }

            // Not in staff yet: check if school/main exists (bootstrap check)
            val schoolExists = try {
                schoolDocRef.get().await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // school/main exists and non-staff cannot read it
                    return StaffVerificationResult.Unauthorized(email)
                }
                handleFirestoreError(e, OperationType.GET, schoolDocRef.path)
                return StaffVerificationResult.Error(e.toHindiUserMessage())
            }

            if (schoolExists) {
                return StaffVerificationResult.Unauthorized(email)
            }

            // First user to sign in -> atomic bootstrap batch as admin
            val batch = db.batch()
            val adminData = mapOf(
                "email" to email,
                "role" to StaffRole.ADMIN.wire,
                "name" to displayName,
                "uid" to user.uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(staffDocRef, adminData)

            val schoolData = mapOf(
                "name" to SchoolConstants.DEFAULT_SCHOOL_NAME,
                "callTime" to SchoolConstants.DEFAULT_CALL_TIME,
                "callsEnabled" to true,
                "skipSunday" to true,
                "holidays" to emptyList<String>(),
                "retryCount" to 2L,
                "retryGapMin" to 15L,
                "scriptTemplate" to SchoolConstants.DEFAULT_SCRIPT_TEMPLATE,
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to email
            )
            batch.set(schoolDocRef, schoolData)

            for (grade in SchoolConstants.SUPPORTED_GRADES) {
                val hasSections = grade == 9 || grade == 10
                val classDoc = db.collection("classes").document("class_$grade")
                batch.set(
                    classDoc,
                    mapOf(
                        "grade" to grade.toLong(),
                        "hasSections" to hasSections,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (hasSections) {
                    batch.set(
                        classDoc.collection("sections").document("sec_a"),
                        mapOf(
                            "name" to "A",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        classDoc.collection("sections").document("sec_b"),
                        mapOf(
                            "name" to "B",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            StaffVerificationResult.Authorized(
                StaffMember(
                    id = email,
                    email = email,
                    role = StaffRole.ADMIN.wire,
                    name = displayName,
                    uid = user.uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "bootstrap/$email")
            StaffVerificationResult.Error(e.toHindiUserMessage())
        }
    }

    // --- REALTIME OBSERVATION STREAMS ---

    fun observeSchoolSettings(): Flow<SchoolSettings> = flow {
        val uid = requireUserId()
        val path = "school/main"
        emitAll(
            db.collection("school").document("main")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        SchoolSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: SchoolSettings()
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeStaff(): Flow<List<StaffMember>> = flow {
        val uid = requireUserId()
        val path = "staff"
        emitAll(
            db.collection("staff")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StaffMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<StaffMember> { it.staffRole != StaffRole.ADMIN }
                            .thenBy { it.name.lowercase() }
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeClasses(): Flow<List<SchoolClass>> = flow {
        val uid = requireUserId()
        val path = "classes"
        emitAll(
            db.collection("classes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SchoolClass::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.grade }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeSections(classId: String): Flow<List<ClassSection>> = flow {
        val uid = requireUserId()
        val path = "classes/$classId/sections"
        emitAll(
            db.collection("classes").document(classId).collection("sections")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClassSection::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllSections(): Flow<Map<Int, List<ClassSection>>> = flow {
        val uid = requireUserId()
        // Observe sections for supported grades 9..12 cleanly via individual listeners merged or collectionGroup?
        // Using class_9..class_12 keeps collection paths strictly under /classes/{classId}/sections/{sectionId}
        val flows = SchoolConstants.SUPPORTED_GRADES.map { grade ->
            observeSections("class_$grade").map { sections -> grade to sections }
        }
        emitAll(
            kotlinx.coroutines.flow.combine(flows) { pairs ->
                pairs.toMap()
            }.catch { error ->
                handleStreamError(error, OperationType.LIST, "classes/*/sections", uid)
                throw error
            }
        )
    }

    fun observeStudents(): Flow<List<Student>> = flow {
        val uid = requireUserId()
        val path = "students"
        emitAll(
            db.collection("students")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Student::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.active }
                        .sortedWith(
                            compareBy<Student> { it.grade }
                                .thenBy { it.rollNo?.padStart(6, '0') ?: "999999" }
                                .thenBy { it.name.lowercase() }
                        )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAbsencesForDate(date: String): Flow<List<AbsenceRecord>> = flow {
        val uid = requireUserId()
        val path = "absences"
        emitAll(
            db.collection("absences")
                .whereEqualTo("date", date)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AbsenceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<AbsenceRecord> { it.grade }
                            .thenBy { it.studentName.lowercase() }
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllAbsences(): Flow<List<AbsenceRecord>> = flow {
        val uid = requireUserId()
        val path = "absences"
        emitAll(
            db.collection("absences")
                .orderBy("date", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AbsenceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCallRun(date: String): Flow<CallRun?> = flow {
        val uid = requireUserId()
        val path = "callRuns/$date"
        emitAll(
            db.collection("callRuns").document(date)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CallRun::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    private fun handleStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    // --- MUTATIONS ---

    suspend fun addSection(classId: String, name: String): Result<Unit> {
        val trimmed = name.trim()
        val docRef = db.collection("classes").document(classId).collection("sections").document()
        return try {
            requireUserId()
            require(trimmed.isNotBlank() && trimmed.length <= 30) { "सेक्शन का नाम सही नहीं है।" }
            val batch = db.batch()
            batch.update(
                db.collection("classes").document(classId),
                mapOf(
                    "hasSections" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                docRef,
                mapOf(
                    "name" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun renameSection(classId: String, sectionId: String, newName: String): Result<Unit> {
        val trimmed = newName.trim()
        val docRef = db.collection("classes").document(classId).collection("sections").document(sectionId)
        return try {
            requireUserId()
            require(trimmed.isNotBlank() && trimmed.length <= 30) { "सेक्शन का नाम सही नहीं है।" }
            docRef.update(
                mapOf(
                    "name" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSection(classId: String, sectionId: String, remainingSectionCount: Int): Result<Unit> {
        val sectionRef = db.collection("classes").document(classId).collection("sections").document(sectionId)
        val classRef = db.collection("classes").document(classId)
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(sectionRef)
            if (remainingSectionCount <= 0) {
                batch.update(
                    classRef,
                    mapOf(
                        "hasSections" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, sectionRef.path)
            Result.failure(e)
        }
    }

    suspend fun addStudent(
        name: String,
        gender: StudentGender,
        guardianName: String?,
        guardianPhoneE164: String,
        rollNo: String?,
        grade: Int,
        sectionId: String?
    ): Result<Unit> {
        val docRef = db.collection("students").document()
        return try {
            requireUserId()
            val trimmedName = name.trim()
            require(trimmedName.isNotBlank() && trimmedName.length <= 100) { "नाम सही नहीं है।" }
            require(guardianPhoneE164.matches(Regex("^\\+91[0-9]{10}$"))) { "मोबाइल नंबर सही नहीं है।" }
            val payload = mapOf(
                "name" to trimmedName,
                "gender" to gender.wire,
                "guardianName" to guardianName?.trim()?.takeIf { it.isNotBlank() }?.take(100),
                "guardianPhone" to guardianPhoneE164,
                "rollNo" to rollNo?.trim()?.takeIf { it.isNotBlank() }?.take(30),
                "grade" to grade.toLong(),
                "sectionId" to sectionId?.takeIf { it.isNotBlank() },
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateStudent(
        studentId: String,
        name: String,
        gender: StudentGender,
        guardianName: String?,
        guardianPhoneE164: String,
        rollNo: String?,
        grade: Int,
        sectionId: String?
    ): Result<Unit> {
        val docRef = db.collection("students").document(studentId)
        return try {
            requireUserId()
            val trimmedName = name.trim()
            require(trimmedName.isNotBlank() && trimmedName.length <= 100) { "नाम सही नहीं है।" }
            require(guardianPhoneE164.matches(Regex("^\\+91[0-9]{10}$"))) { "मोबाइल नंबर सही नहीं है।" }
            val payload = mapOf<String, Any>(
                "name" to trimmedName,
                "gender" to gender.wire,
                "guardianName" to (guardianName?.trim()?.takeIf { it.isNotBlank() }?.take(100) ?: FieldValue.delete()),
                "guardianPhone" to guardianPhoneE164,
                "rollNo" to (rollNo?.trim()?.takeIf { it.isNotBlank() }?.take(30) ?: FieldValue.delete()),
                "grade" to grade.toLong(),
                "sectionId" to (sectionId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                "active" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(studentId: String): Result<Unit> {
        val docRef = db.collection("students").document(studentId)
        return try {
            requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleAbsence(
        student: Student,
        date: String,
        currentlyAbsent: Boolean
    ): Result<Unit> {
        val docId = "${date}_${student.id}"
        val docRef = db.collection("absences").document(docId)
        return try {
            val email = requireUserEmail()
            if (currentlyAbsent) {
                docRef.delete().await()
            } else {
                val payload = mapOf(
                    "date" to date,
                    "studentId" to student.id,
                    "studentName" to student.name.take(100),
                    "gender" to student.studentGender.wire,
                    "guardianPhone" to student.guardianPhone,
                    "grade" to student.grade,
                    "sectionId" to student.sectionId?.takeIf { it.isNotBlank() },
                    "markedBy" to email,
                    "markedAt" to FieldValue.serverTimestamp(),
                    "callStatus" to CallStatus.NONE.wire,
                    "attempts" to 0L
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlyAbsent) OperationType.DELETE else OperationType.CREATE,
                docRef.path
            )
            Result.failure(e)
        }
    }

    suspend fun resetAllPresent(absenceIds: List<String>): Result<Unit> {
        if (absenceIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            val batches = absenceIds.chunked(400)
            for (chunk in batches) {
                val batch = db.batch()
                for (id in chunk) {
                    batch.delete(db.collection("absences").document(id))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "absences/batch")
            Result.failure(e)
        }
    }

    suspend fun updateSchoolSettings(settings: SchoolSettings): Result<Unit> {
        val docRef = db.collection("school").document("main")
        return try {
            val email = requireUserEmail()
            val payload = mapOf(
                "name" to settings.name.trim().take(120),
                "callTime" to settings.callTime,
                "callsEnabled" to settings.callsEnabled,
                "skipSunday" to settings.skipSunday,
                "holidays" to settings.holidays.distinct().sorted().take(100),
                "retryCount" to settings.retryCount.coerceIn(0L, 3L),
                "retryGapMin" to settings.retryGapMin.coerceIn(1L, 120L),
                "scriptTemplate" to settings.scriptTemplate.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to email
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun queueCallRun(date: String, totalCalls: Int): Result<Unit> {
        val docRef = db.collection("callRuns").document(date)
        return try {
            val email = requireUserEmail()
            val payload = mapOf(
                "status" to CallRunStatus.QUEUED.wire,
                "requestedBy" to email,
                "totalCalls" to totalCalls.coerceIn(0, 5000).toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addStaffMember(email: String, name: String): Result<Unit> {
        val normalizedEmail = email.trim().lowercase()
        val docRef = db.collection("staff").document(normalizedEmail)
        return try {
            requireUserId()
            require(normalizedEmail.matches(Regex("^[^/\\s]+@[^/\\s]+\\.[^/\\s]+$"))) {
                "ईमेल पता सही नहीं है।"
            }
            val cleanName = name.trim().ifBlank { normalizedEmail.substringBefore("@") }.take(100)
            val payload = mapOf(
                "email" to normalizedEmail,
                "role" to StaffRole.TEACHER.wire,
                "name" to cleanName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeStaffMember(email: String): Result<Unit> {
        val normalizedEmail = email.trim().lowercase()
        val docRef = db.collection("staff").document(normalizedEmail)
        return try {
            val currentEmail = requireUserEmail()
            require(normalizedEmail != currentEmail) { "आप स्वयं को नहीं हटा सकते।" }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Admin-only demo data generator: all records are tagged with demoData = true
     * and only created when explicitly triggered by the admin.
     */
    suspend fun seedDemoData(): Result<Unit> {
        return try {
            val email = requireUserEmail()
            val today = SchoolFormatters.todayIstDate()
            val yesterday = SchoolFormatters.daysAgoIstDate(1)
            val twoDaysAgo = SchoolFormatters.daysAgoIstDate(2)
            val threeDaysAgo = SchoolFormatters.daysAgoIstDate(3)

            data class DemoStudentSpec(
                val id: String,
                val name: String,
                val gender: StudentGender,
                val guardianName: String,
                val phone: String,
                val rollNo: String,
                val grade: Int,
                val sectionId: String?
            )

            val demoStudents = listOf(
                DemoStudentSpec("demo_stu_9_1", "आदित्य पटेल (डेमो)", StudentGender.BOY, "महेश पटेल", "+919826011101", "101", 9, "sec_a"),
                DemoStudentSpec("demo_stu_9_2", "प्रिया मालवीय (डेमो)", StudentGender.GIRL, "सुरेश मालवीय", "+919826011102", "102", 9, "sec_a"),
                DemoStudentSpec("demo_stu_9_3", "रोहित चौधरी (डेमो)", StudentGender.BOY, "राकेश चौधरी", "+919826011103", "201", 9, "sec_b"),
                DemoStudentSpec("demo_stu_10_1", "काजल विश्वकर्मा (डेमो)", StudentGender.GIRL, "दिनेश विश्वकर्मा", "+919826011104", "105", 10, "sec_a"),
                DemoStudentSpec("demo_stu_10_2", "विकास राजपूत (डेमो)", StudentGender.BOY, "रमेश राजपूत", "+919826011105", "106", 10, "sec_b"),
                DemoStudentSpec("demo_stu_11_1", "नेहा पाटीदार (डेमो)", StudentGender.GIRL, "कमलेश पाटीदार", "+919826011106", "11", 11, null),
                DemoStudentSpec("demo_stu_12_1", "अमित सोलंकी (डेमो)", StudentGender.BOY, "शंकर सोलंकी", "+919826011107", "21", 12, null)
            )

            // Batch 1: Demo students (commit first so absences exist() rule check passes)
            val studentBatch = db.batch()
            for (s in demoStudents) {
                val payload = mapOf(
                    "name" to s.name,
                    "gender" to s.gender.wire,
                    "guardianName" to s.guardianName,
                    "guardianPhone" to s.phone,
                    "rollNo" to s.rollNo,
                    "grade" to s.grade.toLong(),
                    "sectionId" to s.sectionId,
                    "active" to true,
                    "demoData" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                studentBatch.set(db.collection("students").document(s.id), payload)
            }
            studentBatch.commit().await()

            // Batch 2: Demo absences with realistic sample parent replies (including 3+ days in week highlight)
            data class DemoAbsenceSpec(
                val date: String,
                val student: DemoStudentSpec,
                val status: CallStatus,
                val attempts: Long,
                val reason: String?,
                val summary: String?
            )

            val demoAbsences = listOf(
                DemoAbsenceSpec(
                    today,
                    demoStudents[0],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: बच्चे को रात से हल्का बुखार है, डॉक्टर को दिखाकर कल भेजेंगे।",
                    "बुखार है, कल आएँगे"
                ),
                DemoAbsenceSpec(
                    today,
                    demoStudents[1],
                    CallStatus.NO_ANSWER,
                    2L,
                    null,
                    null
                ),
                DemoAbsenceSpec(
                    today,
                    demoStudents[3],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: घर में पारिवारिक कार्यक्रम होने से आज स्कूल नहीं आ सकी।",
                    "पारिवारिक कार्यक्रम"
                ),
                DemoAbsenceSpec(
                    today,
                    demoStudents[5],
                    CallStatus.QUEUED,
                    0L,
                    null,
                    null
                ),
                DemoAbsenceSpec(
                    today,
                    demoStudents[6],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: खेती के काम में मदद के लिए आज गांव गए हैं, कल से नियमित आएगा।",
                    "गांव गए हैं, कल आएगा"
                ),
                // Multi-day absences in same week for Aditya (3 days -> highlighted in Reports!)
                DemoAbsenceSpec(
                    yesterday,
                    demoStudents[0],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: तबीयत ठीक न होने के कारण छुट्टी पर है।",
                    "तबीयत खराब"
                ),
                DemoAbsenceSpec(
                    twoDaysAgo,
                    demoStudents[0],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: सर्दी-जुकाम के कारण आराम कर रहा है।",
                    "सर्दी-जुकाम"
                ),
                DemoAbsenceSpec(
                    threeDaysAgo,
                    demoStudents[3],
                    CallStatus.ANSWERED,
                    1L,
                    "डेमो उत्तर: मामा के घर शादी में गई थी।",
                    "शादी में गई थी"
                )
            )

            val absenceBatch = db.batch()
            for (a in demoAbsences) {
                val docId = "${a.date}_${a.student.id}"
                val payload = mapOf(
                    "date" to a.date,
                    "studentId" to a.student.id,
                    "studentName" to a.student.name,
                    "gender" to a.student.gender.wire,
                    "guardianPhone" to a.student.phone,
                    "grade" to a.student.grade.toLong(),
                    "sectionId" to a.student.sectionId,
                    "markedBy" to email,
                    "markedAt" to FieldValue.serverTimestamp(),
                    "callStatus" to a.status.wire,
                    "attempts" to a.attempts,
                    "reasonText" to a.reason,
                    "summary" to a.summary,
                    "callEndedAt" to if (a.status == CallStatus.ANSWERED || a.status == CallStatus.NO_ANSWER) FieldValue.serverTimestamp() else null,
                    "demoData" to true
                ).filterValues { it != null }
                absenceBatch.set(db.collection("absences").document(docId), payload)
            }
            absenceBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "demo_data")
            Result.failure(e)
        }
    }

    suspend fun clearDemoData(): Result<Unit> {
        return try {
            requireUserId()
            val demoStudents = db.collection("students").whereEqualTo("demoData", true).get().await()
            val demoAbsences = db.collection("absences").whereEqualTo("demoData", true).get().await()
            val docs = demoStudents.documents + demoAbsences.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "demo_data")
            Result.failure(e)
        }
    }

    companion object {
        @Volatile
        private var configuredDb: FirebaseFirestore? = null

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            configuredDb?.let { return it }
            synchronized(this) {
                configuredDb?.let { return it }
                val databaseId = context.getString(R.string.firestore_database_id)
                val instance = FirebaseFirestore.getInstance(databaseId)
                try {
                    instance.firestoreSettings = firestoreSettings {
                        setLocalCacheSettings(persistentCacheSettings {})
                    }
                } catch (_: Exception) {
                    // Already configured
                }
                configuredDb = instance
                return instance
            }
        }
    }
}
