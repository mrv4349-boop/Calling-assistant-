package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.AbsenceRecord
import com.example.data.model.ClassSection
import com.example.data.model.SchoolFormatters
import java.io.File

data class StudentReportRow(
    val studentId: String,
    val studentName: String,
    val grade: Int,
    val sectionName: String?,
    val absences: List<AbsenceRecord>
) {
    val absentCount: Int get() = absences.size
    val isHighAbsenceWeek: Boolean get() = absentCount >= 3
}

object CsvExporter {
    fun shareReportCsv(
        context: Context,
        periodLabel: String,
        rows: List<StudentReportRow>,
        sectionsByGrade: Map<Int, List<ClassSection>>
    ): Boolean {
        if (rows.isEmpty()) return false
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "attendance_report_${SchoolFormatters.todayIstDate()}.csv"
        val csvFile = File(exportsDir, fileName)

        val sb = StringBuilder()
        // UTF-8 BOM for proper Hindi rendering in Excel / Google Sheets
        sb.append('\uFEFF')
        sb.append("अवधि,विद्यार्थी का नाम,कक्षा,सेक्शन,कुल अनुपस्थित दिन,तारीख़ व कारण\n")

        for (row in rows) {
            val sectionLabel = row.sectionName
                ?: sectionsByGrade[row.grade]?.firstOrNull { it.id == row.absences.firstOrNull()?.sectionId }?.name
                ?: "-"
            val datesAndReasons = row.absences.joinToString(" | ") { abs ->
                val reason = abs.reasonText?.takeIf { it.isNotBlank() }
                    ?: abs.summary?.takeIf { it.isNotBlank() }
                    ?: "कारण दर्ज नहीं"
                "${abs.date}: $reason"
            }
            sb.append(
                listOf(
                    escapeCsv(periodLabel),
                    escapeCsv(row.studentName),
                    escapeCsv(SchoolFormatters.gradeHindiLabel(row.grade)),
                    escapeCsv(sectionLabel),
                    row.absentCount.toString(),
                    escapeCsv(datesAndReasons)
                ).joinToString(",")
            ).append("\n")
        }

        csvFile.writeText(sb.toString(), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "विद्यार्थी अनुपस्थिति रिपोर्ट ($periodLabel)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "CSV रिपोर्ट साझा करें")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        return true
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\"", "\"\"").replace("\n", " ")
        return "\"$cleaned\""
    }
}
