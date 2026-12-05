package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SchoolConstants {
    const val DEFAULT_SCHOOL_NAME = "शासकीय उच्चतर माध्यमिक शाला पिपलोद खास"
    const val DEFAULT_CALL_TIME = "12:00"
    const val DEFAULT_SCRIPT_TEMPLATE =
        "नमस्ते, मैं {school} से बोल रहा हूँ। आपका {relation} {student} आज स्कूल नहीं {verb}। कृपया बताइए, इसका क्या कारण है?"
    const val CALL_OPENING_LINE = "यह कॉल रिकॉर्ड की जा रही है।"
    const val CALL_CLOSING_LINE = "आपका उत्तर दर्ज कर लिया गया है, धन्यवाद।"
    const val TIME_ZONE_ID = "Asia/Kolkata"
    val SUPPORTED_GRADES = listOf(9, 10, 11, 12)
}

enum class StaffRole(val wire: String) {
    ADMIN("admin"),
    TEACHER("teacher");

    companion object {
        fun fromWire(value: String?): StaffRole =
            entries.firstOrNull { it.wire == value } ?: TEACHER
    }
}

enum class StudentGender(val wire: String, val hindiLabel: String, val relationWord: String, val verbWord: String) {
    BOY("boy", "लड़का", "बेटा", "आया"),
    GIRL("girl", "लड़की", "बेटी", "आई");

    companion object {
        fun fromWire(value: String?): StudentGender = when (value) {
            "girl", "लड़की" -> GIRL
            else -> BOY
        }
    }
}

enum class CallStatus(val wire: String) {
    NONE("none"),
    QUEUED("queued"),
    CALLING("calling"),
    ANSWERED("answered"),
    NO_ANSWER("no_answer"),
    FAILED("failed");

    companion object {
        fun fromWire(value: String?): CallStatus =
            entries.firstOrNull { it.wire == value } ?: NONE
    }
}

enum class CallRunStatus(val wire: String) {
    IDLE("idle"),
    QUEUED("queued"),
    RUNNING("running"),
    DONE("done");

    companion object {
        fun fromWire(value: String?): CallRunStatus =
            entries.firstOrNull { it.wire == value } ?: IDLE
    }
}

@Keep
@IgnoreExtraProperties
data class SchoolSettings(
    val name: String = SchoolConstants.DEFAULT_SCHOOL_NAME,
    val callTime: String = SchoolConstants.DEFAULT_CALL_TIME,
    val callsEnabled: Boolean = true,
    val skipSunday: Boolean = true,
    val holidays: List<String> = emptyList(),
    val retryCount: Long = 2L,
    val retryGapMin: Long = 15L,
    val scriptTemplate: String = SchoolConstants.DEFAULT_SCRIPT_TEMPLATE,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val updatedBy: String = ""
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val email: String = "",
    val role: String = StaffRole.TEACHER.wire,
    val name: String = "",
    val uid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val staffRole: StaffRole get() = StaffRole.fromWire(role)
}

@Keep
@IgnoreExtraProperties
data class SchoolClass(
    @DocumentId val id: String = "",
    val grade: Long = 9L,
    val hasSections: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClassSection(
    @DocumentId val id: String = "",
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val name: String = "",
    val gender: String = StudentGender.BOY.wire,
    val guardianName: String? = null,
    val guardianPhone: String = "",
    val rollNo: String? = null,
    val grade: Long = 9L,
    val sectionId: String? = null,
    val active: Boolean = true,
    val demoData: Boolean? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val studentGender: StudentGender get() = StudentGender.fromWire(gender)
    val isDemo: Boolean get() = demoData == true
}

@Keep
@IgnoreExtraProperties
data class AbsenceRecord(
    @DocumentId val id: String = "",
    val date: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val gender: String = StudentGender.BOY.wire,
    val guardianPhone: String = "",
    val grade: Long = 9L,
    val sectionId: String? = null,
    val markedBy: String = "",
    @ServerTimestamp val markedAt: Timestamp? = null,
    val callStatus: String = CallStatus.NONE.wire,
    val attempts: Long = 0L,
    val reasonText: String? = null,
    val summary: String? = null,
    val recordingUrl: String? = null,
    val callEndedAt: Timestamp? = null,
    val demoData: Boolean? = null
) {
    val statusEnum: CallStatus get() = CallStatus.fromWire(callStatus)
    val studentGender: StudentGender get() = StudentGender.fromWire(gender)
    val isDemo: Boolean get() = demoData == true
}

@Keep
@IgnoreExtraProperties
data class CallRun(
    @DocumentId val id: String = "",
    val status: String = CallRunStatus.IDLE.wire,
    val requestedBy: String = "",
    val totalCalls: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: CallRunStatus get() = CallRunStatus.fromWire(status)
}

object SchoolFormatters {
    private val istTimeZone: TimeZone = TimeZone.getTimeZone(SchoolConstants.TIME_ZONE_ID)

    fun todayIstDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTimeZone }
        return sdf.format(Date())
    }

    fun daysAgoIstDate(daysAgo: Int): String {
        val cal = Calendar.getInstance(istTimeZone).apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTimeZone }
        return sdf.format(cal.time)
    }

    fun startOfCurrentMonthIstDate(): String {
        val cal = Calendar.getInstance(istTimeZone).apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTimeZone }
        return sdf.format(cal.time)
    }

    fun epochMillisToIstDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTimeZone }
        return sdf.format(Date(millis))
    }

    fun formatTimestampTimeIst(timestamp: Timestamp?): String {
        if (timestamp == null) return "—"
        val sdf = SimpleDateFormat("hh:mm a", Locale.forLanguageTag("hi-IN")).apply { timeZone = istTimeZone }
        return sdf.format(timestamp.toDate())
    }

    fun formatDisplayDate(yyyyMmDd: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTimeZone }
            val date = parser.parse(yyyyMmDd) ?: return yyyyMmDd
            val out = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("hi-IN")).apply { timeZone = istTimeZone }
            out.format(date)
        } catch (_: Exception) {
            yyyyMmDd
        }
    }

    /**
     * Checks if today's scheduled daily callTime (HH:mm in Asia/Kolkata) has already passed.
     */
    fun hasDailyCallTimePassed(callTime: String): Boolean {
        val parts = callTime.split(":")
        if (parts.size != 2) return false
        val targetHour = parts[0].toIntOrNull() ?: return false
        val targetMinute = parts[1].toIntOrNull() ?: return false

        val now = Calendar.getInstance(istTimeZone)
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val targetMinutes = targetHour * 60 + targetMinute
        return nowMinutes > targetMinutes
    }

    /**
     * Masks +91XXXXXXXXXX or 10-digit numbers to 98XXXXX210 for list views.
     */
    fun maskPhone(phone: String): String {
        val digits = extract10DigitIndianMobile(phone) ?: return phone
        return "${digits.take(2)}XXXXX${digits.takeLast(3)}"
    }

    /**
     * Extracts 10-digit Indian mobile number from user/contact input, or null if invalid.
     */
    fun extract10DigitIndianMobile(raw: String): String? {
        val digitsOnly = raw.filter { it.isDigit() }
        val tenDigits = when {
            digitsOnly.length == 10 -> digitsOnly
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.drop(1)
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.drop(2)
            digitsOnly.length == 13 && digitsOnly.startsWith("091") -> digitsOnly.drop(3)
            else -> return null
        }
        return if (tenDigits.length == 10 && tenDigits.first() in '6'..'9') tenDigits else null
    }

    fun toE164India(tenDigits: String): String = "+91$tenDigits"

    fun gradeHindiLabel(grade: Int): String = "${grade}वीं"

    fun buildScriptPreview(
        template: String,
        schoolName: String,
        studentName: String,
        gender: StudentGender
    ): String {
        val body = template
            .replace("{school}", schoolName)
            .replace("{relation}", gender.relationWord)
            .replace("{student}", studentName)
            .replace("{verb}", gender.verbWord)
        return "${SchoolConstants.CALL_OPENING_LINE} $body ${SchoolConstants.CALL_CLOSING_LINE}"
    }
}
