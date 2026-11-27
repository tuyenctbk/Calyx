package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.remote.HormonalWellnessInsight
import com.example.data.remote.HormonalWellnessService
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.ClinicalPdfExporter
import com.example.util.CycleCalculator
import com.example.util.CycleSnapshot
import com.example.util.HapticUtil
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicalReportScreen(
    logs: List<CycleLogEntity>,
    periods: List<CyclePeriodEntity>,
    cycleSnapshot: CycleSnapshot = CycleCalculator.calculateSnapshot(periods, logs),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val clipboardManager = LocalClipboardManager.current
    val primaryColor = MaterialTheme.colorScheme.primary

    var copiedReport by remember { mutableStateOf(false) }
    var isDoctorModeWhite by remember { mutableStateOf(false) }
    var selectedRange by remember { mutableStateOf("12-Month Baseline") }

    val daysBack = when (selectedRange) {
        "Current Cycle" -> cycleSnapshot.averageCycleLength.coerceAtLeast(28)
        "Last 3 Cycles" -> 90
        else -> 365
    }
    val filteredLogs = remember(logs, daysBack) {
        CycleCalculator.filterLogsByDays(logs, daysBack)
    }
    val filteredSnapshot = remember(periods, filteredLogs) {
        CycleCalculator.calculateSnapshot(periods, filteredLogs)
    }

    val wellnessService = remember { HormonalWellnessService() }
    var geminiInsight by remember { mutableStateOf<HormonalWellnessInsight?>(null) }
    var generatedPdfFile by remember { mutableStateOf<File?>(null) }
    var showPdfSpecDialog by remember { mutableStateOf(false) }
    var showFullTranscriptSheet by remember { mutableStateOf(false) }

    LaunchedEffect(filteredLogs.size, periods.size, cycleSnapshot.currentPhase) {
        // Local-first deterministic clinical insight on passive tab/range load (0 cloud tokens)
        geminiInsight = wellnessService.getOfflineInsight(
            phase = cycleSnapshot.currentPhase,
            logs = filteredLogs
        )
    }

    val todayDate = remember(filteredLogs.size, selectedRange) {
        SimpleDateFormat("MMMM dd, yyyy", Locale.US).format(Date())
    }

    val reportText = remember(filteredLogs, periods, selectedRange, filteredSnapshot, geminiInsight) {
        val avgCycleLen = if (periods.isNotEmpty()) "${filteredSnapshot.averageCycleLength} days" else "Not recorded"
        val avgPeriodLen = if (periods.isNotEmpty()) "${filteredSnapshot.averagePeriodLength} days" else "Not recorded"

        val validBbts = filteredLogs.map { it.bbt }.filter { it in 35.0f..38.5f }
        val follBbts = filteredLogs.filter {
            it.phase.equals("FOLLICULAR", true) || it.phase.equals("MENSTRUAL", true)
        }.map { it.bbt }.filter { it in 35.0f..38.5f }
        val lutBbts = filteredLogs.filter {
            it.phase.equals("LUTEAL", true) || it.phase.equals("OVULATORY", true)
        }.map { it.bbt }.filter { it in 35.0f..38.5f }

        val meanFollBbt = if (follBbts.isNotEmpty()) String.format(Locale.US, "%.2f°C", follBbts.average()) else "Not logged"
        val meanLutBbt = if (lutBbts.isNotEmpty()) String.format(Locale.US, "%.2f°C", lutBbts.average()) else "Not logged"

        val validHrvs = filteredLogs.map { it.hrv }.filter { it > 0 }
        val meanHrvStr = if (validHrvs.isNotEmpty()) "${validHrvs.average().toInt()} ms" else "Not logged"

        val validSleeps = filteredLogs.map { it.sleepHours }.filter { it > 0f }
        val meanSleepStr = if (validSleeps.isNotEmpty()) String.format(Locale.US, "%.1f hours average", validSleeps.average()) else "Not logged"

        val validSleepQualities = filteredLogs.map { it.sleepQuality }.filter { it in 1..5 }
        val meanSleepQualityStr = if (validSleepQualities.isNotEmpty()) {
            val avgQ = validSleepQualities.average()
            "${String.format(Locale.US, "%.1f", avgQ)}/5 (${CycleCalculator.sleepQualityLabel(avgQ.roundToInt().coerceIn(1, 5))})"
        } else {
            "Not logged"
        }

        val maxPain = filteredLogs.maxOfOrNull { it.painLevel } ?: 0
        val avgEnergy = filteredLogs.map { it.energyLevel }.filter { it in 1..10 }
            .takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "%.1f/10", it.average()) } ?: "Not logged"

        val bbtShiftSummary = when {
            filteredSnapshot.bbtShiftCelsius != null && filteredSnapshot.hasConfirmedBiphasicShift ->
                String.format(Locale.US, "Confirmed (%+.2f°C thermal shift)", filteredSnapshot.bbtShiftCelsius)
            filteredSnapshot.bbtShiftCelsius != null ->
                String.format(Locale.US, "Observed (%+.2f°C delta)", filteredSnapshot.bbtShiftCelsius)
            else -> "Awaiting follicular & luteal BBT entries"
        }

        val regularityText = filteredSnapshot.regularityScorePercent?.let { pct ->
            "$pct% (${periods.size} cycles recorded)"
        } ?: "Awaiting period history"

        """
        ====================================================
        CALYX CLINICAL SUMMARY • OB-GYN HEALTH REPORT
        Generated: $todayDate
        Time Horizon: $selectedRange (${filteredLogs.size} logs in range)
        Protocol: Calyx Zero-Knowledge Haven (Local-First Data)
        ====================================================

        1. CYCLE METRICS & VARIANCE
        • Mean Cycle Length: $avgCycleLen
        • Mean Period Length: $avgPeriodLen
        • Cycle Regularity Index: $regularityText
        • Anomaly Monitor: ${filteredSnapshot.anomalySummary}

        2. OVULATION & BASAL BODY TEMP (BBT) TRENDS
        • Biphasic Shift: $bbtShiftSummary
        • Mean Follicular Phase Temp: $meanFollBbt
        • Mean Luteal Phase Temp: $meanLutBbt
        • Valid BBT Readings: ${validBbts.size} Days

        3. SYMPTOM, ENERGY & SLEEP QUALITY LOGS
        • Peak Pain Rating: ${if (filteredLogs.isNotEmpty()) "$maxPain/10" else "Not logged"}
        • Mean Energy Level: $avgEnergy
        • Mean Sleep Quality: $meanSleepQualityStr
        • Sleep Duration: $meanSleepStr

        4. AUTONOMIC / HRV SENSORS
        • Mean HRV: $meanHrvStr
        • Current Phase: ${cycleSnapshot.currentPhase.displayName} (Day ${cycleSnapshot.currentCycleDay})

        5. PERSONALIZED ENDOCRINE GUIDANCE
        • Phase Overview: ${geminiInsight?.phaseOverview ?: "Log daily symptoms to personalize guidance."}
        • Metabolic Guidance: ${geminiInsight?.nutritionGuidance ?: "Balanced micronutrients tailored to active phase."}
        • Physical Pacing: ${geminiInsight?.fitnessRecommendation ?: "Align intensity with logged energy and recovery."}
        • Sleep Optimization: ${geminiInsight?.sleepOptimization ?: "Consistent bedtime with magnesium support."}

        ====================================================
        End of Calyx Clinical Summary. Confidential & Local.
        """.trimIndent()
    }

    val regularityValue = filteredSnapshot.regularityScorePercent?.let { "$it%" } ?: "--"
    val regularitySub = when {
        filteredSnapshot.cycleStdDevDays != null && periods.size >= 2 ->
            "±${String.format(Locale.US, "%.1f", filteredSnapshot.cycleStdDevDays)}d Variance"
        periods.size == 1 -> "1 Cycle Logged"
        else -> "Log Periods"
    }

    val shiftValue = filteredSnapshot.bbtShiftCelsius?.let {
        String.format(Locale.US, "%+.2f°C", it)
    } ?: "--"
    val shiftSub = when {
        filteredSnapshot.hasConfirmedBiphasicShift -> "Biphasic Confirmed"
        filteredSnapshot.bbtShiftCelsius != null -> "Monitoring Shift"
        else -> "Log BBT Daily"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.clinical_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.clinical_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = primaryColor.copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalHospital,
                            contentDescription = "Clinical",
                            tint = primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.clinical_ob_gyn_ready),
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Functional Time Range Filter Row
            val rangeOptions = listOf(
                "Current Cycle" to stringResource(R.string.range_current_cycle),
                "Last 3 Cycles" to stringResource(R.string.range_3_cycles),
                "12-Month Baseline" to stringResource(R.string.range_12_months)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rangeOptions.forEach { (rangeKey, rangeLabel) ->
                    val isSelected = selectedRange == rangeKey
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) primaryColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedRange = rangeKey
                                generatedPdfFile = null
                                copiedReport = false
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = rangeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                textAlign = TextAlign.Center,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real Data-Backed Clinical Quick Stats Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.regularity_label), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(regularityValue, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CalyxSecondary)
                        Text(regularitySub, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = CalyxSecondary)
                    }
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.biphasic_shift_label), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(shiftValue, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PhaseOvulatoryColor)
                        Text(shiftSub, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = PhaseOvulatoryColor)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // PDF Export Hero Action Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(primaryColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = stringResource(R.string.export_pdf),
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.export_pdf),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.local_vault_status, filteredLogs.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val activeRangeDisplay = rangeOptions.firstOrNull { it.first == selectedRange }?.second ?: selectedRange
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.medical_grade_a4_export)} ($activeRangeDisplay)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                showPdfSpecDialog = true
                            },
                            modifier = Modifier.testTag("pdf_spec_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = stringResource(R.string.info_hint),
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                val pdf = ClinicalPdfExporter.generateClinicalPdf(
                                    context = context,
                                    logs = filteredLogs,
                                    periods = periods,
                                    insight = geminiInsight
                                )
                                generatedPdfFile = pdf
                                if (pdf == null || !ClinicalPdfExporter.sharePdf(context, pdf)) {
                                    Toast.makeText(context, "Unable to share PDF report", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("export_pdf_button")
                        ) {
                            Icon(imageVector = Icons.Default.Share, contentDescription = "Share PDF", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.share_report),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                val pdf = generatedPdfFile ?: ClinicalPdfExporter.generateClinicalPdf(
                                    context = context,
                                    logs = filteredLogs,
                                    periods = periods,
                                    insight = geminiInsight
                                )
                                generatedPdfFile = pdf
                                if (pdf == null || !ClinicalPdfExporter.viewPdf(context, pdf)) {
                                    Toast.makeText(context, "Could not open PDF viewer", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("view_pdf_button")
                        ) {
                            Icon(imageVector = Icons.Default.Visibility, contentDescription = "View PDF", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.open_pdf),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Doctor Mode Toggle
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.Visibility, contentDescription = "Doctor Mode", tint = primaryColor)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.doctor_paper_mode),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.doctor_paper_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Switch(
                        checked = isDoctorModeWhite,
                        onCheckedChange = {
                            HapticUtil.performHeartbeat(context)
                            isDoctorModeWhite = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = primaryColor, checkedTrackColor = primaryColor.copy(alpha = 0.3f))
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Copy and Text Share Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        clipboardManager.setText(AnnotatedString(reportText))
                        copiedReport = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CalyxSecondary),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("copy_report_button")
                ) {
                    Icon(
                        imageVector = if (copiedReport) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy Report",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (copiedReport) stringResource(R.string.checkin_saved) else stringResource(R.string.copy_text),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val shareDoctorTitle = stringResource(R.string.share_with_doctor_title)
                val shareDoctorSubject = stringResource(R.string.share_with_doctor_subject)
                OutlinedButton(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, reportText)
                            putExtra(Intent.EXTRA_TITLE, shareDoctorSubject)
                            type = "text/plain"
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, shareDoctorTitle))
                        }.onFailure {
                            Toast.makeText(context, "No compatible sharing app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("print_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share Text",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.share_text),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Printable Report Document Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDoctorModeWhite) Color(0xFFF9FAF8) else MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Document",
                                tint = if (isDoctorModeWhite) Color(0xFF2B4436) else CalyxSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.clinical_preview),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isDoctorModeWhite) Color(0xFF1B2B20) else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                showFullTranscriptSheet = true
                            },
                            modifier = Modifier.testTag("transcript_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Full Transcript",
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDoctorModeWhite) Color(0xFFFFFFFF) else MaterialTheme.colorScheme.background,
                        border = if (isDoctorModeWhite) BorderStroke(1.dp, Color(0xFFDDE3DF)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                showFullTranscriptSheet = true
                            }
                    ) {
                        Text(
                            text = reportText,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (isDoctorModeWhite) Color(0xFF15221B) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                            lineHeight = 17.sp,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            showFullTranscriptSheet = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDoctorModeWhite) Color(0xFF2B4436) else primaryColor
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("view_full_transcript_button")
                    ) {
                        Icon(imageVector = Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.view_full_transcript),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showPdfSpecDialog) {
        ModalBottomSheet(
            onDismissRequest = { showPdfSpecDialog = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = null, tint = primaryColor, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pdf_spec_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.pdf_export_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                TextButton(
                    onClick = { showPdfSpecDialog = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.close), color = primaryColor, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showFullTranscriptSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFullTranscriptSheet = false },
            containerColor = if (isDoctorModeWhite) Color(0xFFF9FAF8) else MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = primaryColor, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.doctor_summary_transcript),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            clipboardManager.setText(AnnotatedString(reportText))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "Copy", tint = primaryColor, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDoctorModeWhite) Color(0xFFFFFFFF) else MaterialTheme.colorScheme.background,
                    border = if (isDoctorModeWhite) BorderStroke(1.dp, Color(0xFFDDE3DF)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = reportText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (isDoctorModeWhite) Color(0xFF15221B) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.95f),
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                TextButton(
                    onClick = { showFullTranscriptSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.close), color = primaryColor, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
