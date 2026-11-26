package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.remote.HormonalWellnessInsight
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ClinicalPdfExporter {

    fun generateClinicalPdf(
        context: Context,
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity>,
        insight: HormonalWellnessInsight?
    ): File? {
        val document = PdfDocument()
        return try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4 (595 x 842 points)
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val todayStr = SimpleDateFormat("MMMM dd, yyyy • HH:mm", Locale.US).format(Date())
        val snapshot = CycleCalculator.calculateSnapshot(periods, logs)

        // 1. Header Background Accent Banner
        paint.color = Color.rgb(16, 48, 34) // Deep Botanical Forest
        canvas.drawRect(0f, 0f, 595f, 90f, paint)

        paint.color = Color.WHITE
        paint.textSize = 17f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("CALYX HAVEN • CLINICAL GYNECOLOGICAL SUMMARY", 36f, 40f, paint)

        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = Color.rgb(200, 225, 210)
        canvas.drawText("Zero-Knowledge On-Device Biomarker Log • Generated: $todayStr", 36f, 58f, paint)
        canvas.drawText("Confidential Medical Export for Clinical Healthcare Providers", 36f, 74f, paint)

        var y = 115f

        // 2. Cycle Metrics & Statistics Box (100% computed from real data)
        val latestPeriod = periods.maxByOrNull { it.startDate }
        val stdDevStr = snapshot.cycleStdDevDays?.let { "±${String.format(Locale.US, "%.1f", it)}d" } ?: "Baseline"
        val regularityStr = snapshot.regularityScorePercent?.let { "$it% (${periods.size} cycles)" } ?: "Awaiting history"
        val shiftStr = snapshot.bbtShiftCelsius?.let {
            val sign = if (it >= 0f) "+" else ""
            "$sign${String.format(Locale.US, "%.2f", it)}°C"
        } ?: "Insufficient BBT logs"

        paint.color = Color.rgb(240, 246, 242)
        val statsRect = RectF(36f, y, 559f, y + 76f)
        canvas.drawRoundRect(statsRect, 10f, 10f, paint)

        paint.color = Color.rgb(35, 83, 61)
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("1. CLINICAL CYCLE BASELINE & REGULARITY INDEX", 48f, y + 20f, paint)

        paint.color = Color.rgb(40, 50, 45)
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("• Mean Cycle Length: ${snapshot.averageCycleLength} Days (Variance: $stdDevStr)", 48f, y + 38f, paint)
        canvas.drawText("• Mean Menses Duration: ${snapshot.averagePeriodLength} Days", 315f, y + 38f, paint)
        canvas.drawText("• Regularity Score: $regularityStr", 48f, y + 54f, paint)
        canvas.drawText("• BBT Thermal Shift: $shiftStr", 315f, y + 54f, paint)
        canvas.drawText("• Last Recorded Period: ${latestPeriod?.startDate ?: "Not yet logged"}", 48f, y + 68f, paint)
        canvas.drawText("• Current Cycle Day: Day ${snapshot.currentCycleDay} (${snapshot.currentPhase.displayName})", 315f, y + 68f, paint)

        y += 94f

        // 3. Biomarker History Table
        paint.color = Color.rgb(35, 83, 61)
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("2. BIOMARKER, SLEEP QUALITY & SYMPTOM LOGS", 36f, y, paint)
        y += 14f

        paint.color = Color.rgb(225, 235, 228)
        val tableHeaderRect = RectF(36f, y, 559f, y + 20f)
        canvas.drawRect(tableHeaderRect, paint)

        paint.color = Color.rgb(30, 45, 35)
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("DATE", 42f, y + 13f, paint)
        canvas.drawText("PHASE", 100f, y + 13f, paint)
        canvas.drawText("BBT", 160f, y + 13f, paint)
        canvas.drawText("HRV", 200f, y + 13f, paint)
        canvas.drawText("SLEEP", 238f, y + 13f, paint)
        canvas.drawText("PAIN", 300f, y + 13f, paint)
        canvas.drawText("ENERGY/MOOD", 340f, y + 13f, paint)
        canvas.drawText("SYMPTOMS", 442f, y + 13f, paint)
        y += 24f

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 8f

        val displayLogs = logs.take(12)
        if (displayLogs.isEmpty()) {
            paint.color = Color.rgb(100, 115, 108)
            canvas.drawText("No daily symptom check-ins recorded in this period.", 42f, y, paint)
            y += 20f
        } else {
            displayLogs.forEachIndexed { index, log ->
                if (index % 2 == 1) {
                    paint.color = Color.rgb(248, 251, 249)
                    canvas.drawRect(RectF(36f, y - 10f, 559f, y + 6f), paint)
                }
                paint.color = Color.rgb(40, 50, 45)
                val bbtCell = if (log.bbt > 0f) String.format(Locale.US, "%.2f", log.bbt) else "--"
                val hrvCell = if (log.hrv > 0) "${log.hrv}ms" else "--"
                val sleepCell = buildString {
                    if (log.sleepHours > 0f) append("${String.format(Locale.US, "%.1f", log.sleepHours)}h")
                    if (log.sleepQuality > 0) {
                        if (isNotEmpty()) append(" ")
                        append("Q${log.sleepQuality}/5")
                    }
                }.ifEmpty { "--" }
                canvas.drawText(log.date, 42f, y, paint)
                canvas.drawText(log.phase.take(9), 100f, y, paint)
                canvas.drawText(bbtCell, 160f, y, paint)
                canvas.drawText(hrvCell, 200f, y, paint)
                canvas.drawText(sleepCell, 238f, y, paint)
                canvas.drawText(if (log.painLevel > 0) "${log.painLevel}/10" else "0", 300f, y, paint)
                canvas.drawText("${log.energyLevel}/10 ${log.mood.take(10)}", 340f, y, paint)
                canvas.drawText(log.symptoms.ifEmpty { "None" }.take(22), 442f, y, paint)
                y += 16f
            }
        }

        y += 16f

        // 4. Clinical Bio-Intelligence & Guidance Section
        paint.color = Color.rgb(243, 248, 244)
        val insightRect = RectF(36f, y, 559f, (y + 175f).coerceAtMost(790f))
        canvas.drawRoundRect(insightRect, 10f, 10f, paint)

        paint.color = Color.rgb(35, 83, 61)
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("3. CLINICAL BIO-INTELLIGENCE & METABOLIC PACING", 48f, y + 20f, paint)

        paint.color = Color.rgb(40, 50, 45)
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val overview = (insight?.phaseOverview ?: snapshot.currentPhase.displayName).take(86)
        val status = (insight?.hormonalStatus ?: snapshot.currentPhase.description).take(92)
        val nutrition = (insight?.nutritionGuidance?.replace("\n", " ") ?: "Phase-aligned micronutrients and seed cycling.").take(88)
        val training = (insight?.fitnessRecommendation ?: "Adaptive training intensity aligned with cycle phase.").take(88)
        val sleep = (insight?.sleepOptimization ?: "Consistent sleep schedule supporting hormonal recovery.").take(88)

        canvas.drawText("• Phase Overview: $overview", 48f, y + 40f, paint)
        canvas.drawText("  $status", 48f, y + 54f, paint)
        canvas.drawText("• Metabolic Nutrition: $nutrition", 48f, y + 74f, paint)
        canvas.drawText("• Physical Training: $training", 48f, y + 94f, paint)
        canvas.drawText("• Sleep & Recovery: $sleep", 48f, y + 114f, paint)
        canvas.drawText("• Clinical Monitor: ${snapshot.anomalySummary.take(86)}", 48f, y + 134f, paint)
        canvas.drawText("• Note: Present this summary to your licensed OB-GYN or endocrinologist for medical review.", 48f, y + 154f, paint)

        // 5. Zero-Knowledge Footer
        paint.color = Color.rgb(120, 140, 130)
        paint.textSize = 7.5f
        canvas.drawText("Zero-Knowledge Calyx Haven • Generated locally on-device with no third-party telemetry.", 36f, 814f, paint)
        canvas.drawText("Page 1 of 1 • Calyx Biological Vault", 448f, 814f, paint)

            document.finishPage(page)

            val reportsDir = File(context.cacheDir, "reports")
            if (!reportsDir.exists()) reportsDir.mkdirs()

            val fileDate = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val pdfFile = File(reportsDir, "Calyx_Clinical_Report_$fileDate.pdf")
            FileOutputStream(pdfFile).use { outputStream ->
                document.writeTo(outputStream)
                outputStream.flush()
            }
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            document.close()
        }
    }

    fun sharePdf(context: Context, pdfFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Calyx Clinical Gynecological Summary")
                putExtra(Intent.EXTRA_TEXT, "Attached is my confidential Calyx Clinical Gynecological Health Report.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Clinical PDF Report")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun viewPdf(context: Context, pdfFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "Open Clinical PDF")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
