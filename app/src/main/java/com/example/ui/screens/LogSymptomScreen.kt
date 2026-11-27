package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.FlowIntensity
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class MucusType(val label: String, val description: String) {
    DRY("Dry / None", "Low fertility window"),
    STICKY("Sticky / Thick", "Post-menstrual baseline"),
    CREAMY("Creamy / Lotion", "Estrogen rising"),
    EGG_WHITE("Egg White / Clear", "Peak ovulatory fertility")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogSymptomScreen(
    targetDate: String? = null,
    existingLog: CycleLogEntity? = null,
    existingMucus: String = "",
    defaultPhase: CyclePhase = CyclePhase.FOLLICULAR,
    customTags: List<String> = emptyList(),
    onAddCustomTag: (String) -> Unit = {},
    onRemoveCustomTag: (String) -> Unit = {},
    onSaveLog: (CycleLogEntity, String, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val primaryColor = MaterialTheme.colorScheme.primary

    val todayStr = remember(targetDate, existingLog) {
        targetDate ?: existingLog?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    var selectedPhase by remember(existingLog, defaultPhase) {
        val parsed = existingLog?.phase?.let { runCatching { CyclePhase.valueOf(it) }.getOrNull() }
        mutableStateOf(parsed ?: defaultPhase)
    }
    var selectedFlow by remember(existingLog) {
        val parsed = existingLog?.flow?.let { runCatching { FlowIntensity.valueOf(it) }.getOrNull() }
        mutableStateOf(parsed ?: FlowIntensity.NONE)
    }
    var selectedMucus by remember(existingMucus, existingLog) {
        val matched = MucusType.entries.firstOrNull {
            it.label.equals(existingMucus, ignoreCase = true) || it.name.equals(existingMucus, ignoreCase = true)
        }
        mutableStateOf(matched ?: MucusType.CREAMY)
    }
    var selectedMood by remember(existingLog) {
        mutableStateOf(existingLog?.mood?.ifBlank { "Calm & Grounded" } ?: "Calm & Grounded")
    }

    var logBbt by remember(existingLog) { mutableStateOf((existingLog?.bbt ?: 0f) > 0f) }
    var bbtTemp by remember(existingLog) {
        mutableFloatStateOf(if ((existingLog?.bbt ?: 0f) > 0f) existingLog!!.bbt else 36.50f)
    }
    var logHrv by remember(existingLog) { mutableStateOf((existingLog?.hrv ?: 0) > 0) }
    var hrvValue by remember(existingLog) {
        mutableFloatStateOf(if ((existingLog?.hrv ?: 0) > 0) existingLog!!.hrv.toFloat() else 62f)
    }
    var sleepHours by remember(existingLog) {
        mutableFloatStateOf(if ((existingLog?.sleepHours ?: 0f) > 0f) existingLog!!.sleepHours else 7.5f)
    }
    var sleepQuality by remember(existingLog) {
        mutableIntStateOf(if (existingLog != null && existingLog.sleepQuality in 1..5) existingLog.sleepQuality else 4)
    }
    var energyLevel by remember(existingLog) {
        mutableFloatStateOf((existingLog?.energyLevel ?: 7).toFloat())
    }
    var painLevel by remember(existingLog) {
        mutableFloatStateOf((existingLog?.painLevel ?: 0).toFloat())
    }
    var seedCyclingChecked by remember(existingLog) {
        mutableStateOf(existingLog?.symptoms?.contains("Seed Cycling", ignoreCase = true) == true)
    }
    var magnesiumTaken by remember(existingLog) {
        mutableStateOf(existingLog?.symptoms?.contains("Magnesium", ignoreCase = true) == true)
    }
    var notesText by remember(existingLog) { mutableStateOf(existingLog?.notes ?: "") }

    val moodOptions = listOf("Radiant", "Calm & Grounded", "Sensitive", "Fatigued", "Anxious")
    val physicalSymptoms = listOf("Cramps", "Headache", "Bloating", "Tender Breasts", "Skin Breakout", "Radiant Skin")
    val cognitiveSymptoms = listOf("Peak Focus", "Brain Fog", "Social Charisma", "Anxious", "Calm & Grounded", "Fatigued")

    val selectedSymptoms = remember(existingLog, todayStr) {
        val parsed = existingLog?.symptoms
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && !it.startsWith("Mucus:") && it != "Seed Cycling" && it != "Magnesium" }
            ?: emptyList()
        mutableStateListOf<String>().apply { addAll(parsed) }
    }
    var newCustomTagInput by remember { mutableStateOf("") }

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
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.log_blueprint_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = todayStr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        val symptomList = selectedSymptoms.toMutableList()
                        if (seedCyclingChecked && !symptomList.contains("Seed Cycling")) symptomList.add("Seed Cycling")
                        if (magnesiumTaken && !symptomList.contains("Magnesium")) symptomList.add("Magnesium")

                        val log = CycleLogEntity(
                            date = todayStr,
                            timestamp = System.currentTimeMillis(),
                            phase = selectedPhase.name,
                            flow = selectedFlow.name,
                            bbt = if (logBbt) String.format(Locale.US, "%.2f", bbtTemp).toFloat() else 0f,
                            hrv = if (logHrv) hrvValue.roundToInt() else 0,
                            sleepHours = String.format(Locale.US, "%.1f", sleepHours).toFloat(),
                            sleepQuality = sleepQuality,
                            mood = selectedMood,
                            energyLevel = energyLevel.roundToInt().coerceIn(1, 10),
                            painLevel = painLevel.roundToInt().coerceIn(0, 10),
                            symptoms = symptomList.joinToString(", "),
                            notes = notesText.trim()
                        )
                        val customTagsSelected = symptomList.filter { tag ->
                            customTags.any { it.equals(tag, ignoreCase = true) }
                        }
                        onSaveLog(log, selectedMucus.label, customTagsSelected.joinToString(", "))
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("save_log_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Save",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.btn_save),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Fill Presets
            Text(
                text = stringResource(R.string.todays_signals).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, CalyxSecondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            selectedPhase = CyclePhase.OVULATORY
                            selectedMood = "Radiant"
                            energyLevel = 9f
                            painLevel = 0f
                            sleepQuality = 5
                            selectedMucus = MucusType.EGG_WHITE
                            selectedSymptoms.clear()
                            selectedSymptoms.addAll(listOf("Peak Focus", "Radiant Skin"))
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = CalyxSecondary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.preset_vitality), style = MaterialTheme.typography.labelSmall, color = CalyxSecondary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, CalyxRose.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            selectedPhase = CyclePhase.MENSTRUAL
                            selectedFlow = FlowIntensity.MEDIUM
                            selectedMood = "Fatigued"
                            energyLevel = 4f
                            painLevel = 4f
                            sleepQuality = 3
                            selectedMucus = MucusType.DRY
                            selectedSymptoms.clear()
                            selectedSymptoms.addAll(listOf("Cramps", "Fatigued"))
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.WaterDrop, contentDescription = null, tint = CalyxRose, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.preset_menses), style = MaterialTheme.typography.labelSmall, color = CalyxRose, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Cycle Phase Selector
            Text(
                text = stringResource(R.string.home_header_subtitle).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CyclePhase.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { phase ->
                            val isSelected = selectedPhase == phase
                            val phaseColor = when (phase) {
                                CyclePhase.MENSTRUAL -> PhaseMenstrualColor
                                CyclePhase.FOLLICULAR -> PhaseFollicularColor
                                CyclePhase.OVULATORY -> PhaseOvulatoryColor
                                CyclePhase.LUTEAL -> PhaseLutealColor
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) phaseColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) phaseColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        HapticUtil.performHeartbeat(context)
                                        selectedPhase = phase
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(phase.nameResId),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) phaseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Mood, Energy & Pain Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.mood_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CalyxSecondary,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        moodOptions.forEach { mood ->
                            val isSelected = selectedMood.equals(mood, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) CalyxSecondary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (isSelected) CalyxSecondary else Color.Transparent),
                                modifier = Modifier.clickable {
                                    HapticUtil.performHeartbeat(context)
                                    selectedMood = mood
                                }
                            ) {
                                Text(
                                    text = mood,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.energy_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${energyLevel.roundToInt()} / 10", style = MaterialTheme.typography.titleSmall, color = primaryColor, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = energyLevel,
                        onValueChange = { energyLevel = it },
                        valueRange = 1f..10f,
                        steps = 8,
                        colors = SliderDefaults.colors(thumbColor = primaryColor, activeTrackColor = primaryColor)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.pain_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${painLevel.roundToInt()} / 10", style = MaterialTheme.typography.titleSmall, color = CalyxRose, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = painLevel,
                        onValueChange = { painLevel = it },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(thumbColor = CalyxRose, activeTrackColor = CalyxRose)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Flow Intensity
            Text(
                text = stringResource(R.string.flow_label).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowIntensity.entries.forEach { flow ->
                    val isSelected = selectedFlow == flow
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) CalyxRose.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) CalyxRose else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedFlow = flow
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(flow.labelResId),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) CalyxRose else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Sleep Quality & Biometrics Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Sleep Quality (1-5)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bedtime, contentDescription = null, tint = CalyxTertiary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.sleep_quality_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(CycleCalculator.sleepQualityLabelResId(sleepQuality))} ($sleepQuality/5)",
                            style = MaterialTheme.typography.labelLarge,
                            color = CalyxTertiary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..5).forEach { rating ->
                            val isSelected = sleepQuality == rating
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) CalyxTertiary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (isSelected) CalyxTertiary else Color.Transparent),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clickable {
                                        HapticUtil.performHeartbeat(context)
                                        sleepQuality = rating
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$rating",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) CalyxTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Sleep Duration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${String.format(Locale.US, "%.1f", sleepHours)}h",
                            style = MaterialTheme.typography.titleMedium,
                            color = CalyxTertiary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Slider(
                        value = sleepHours,
                        onValueChange = { sleepHours = it },
                        valueRange = 3f..12f,
                        colors = SliderDefaults.colors(thumbColor = CalyxTertiary, activeTrackColor = CalyxTertiary)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Optional BBT
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bbt_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = logBbt, onCheckedChange = { logBbt = it })
                    }
                    if (logBbt) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.bbt_temp_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        bbtTemp = (bbtTemp - 0.05f).coerceAtLeast(35.5f)
                                        HapticUtil.performHeartbeat(context)
                                    }
                                ) {
                                    Icon(imageVector = Icons.Default.Remove, contentDescription = "Decrease Temp", tint = CalyxSecondary)
                                }
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", bbtTemp)} °C",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CalyxSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = {
                                        bbtTemp = (bbtTemp + 0.05f).coerceAtMost(37.8f)
                                        HapticUtil.performHeartbeat(context)
                                    }
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = "Increase Temp", tint = CalyxSecondary)
                                }
                            }
                        }
                        Slider(
                            value = bbtTemp,
                            onValueChange = { bbtTemp = it },
                            valueRange = 35.5f..37.8f,
                            colors = SliderDefaults.colors(thumbColor = CalyxSecondary, activeTrackColor = CalyxSecondary)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Optional HRV
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.hrv_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = logHrv, onCheckedChange = { logHrv = it })
                    }
                    if (logHrv) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.mean_hrv_label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${hrvValue.roundToInt()} ms", style = MaterialTheme.typography.titleMedium, color = primaryColor, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = hrvValue,
                            onValueChange = { hrvValue = it },
                            valueRange = 20f..110f,
                            colors = SliderDefaults.colors(thumbColor = primaryColor, activeTrackColor = primaryColor)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Cervical Fluid Consistency
            Text(
                text = stringResource(R.string.cervical_fluid_title),
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MucusType.entries.forEach { mucus ->
                    val isSelected = selectedMucus == mucus
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) CalyxSecondary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedMucus = mucus
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mucus.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mucus.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(imageVector = Icons.Default.Check, contentDescription = "Selected", tint = CalyxSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Symptoms & Vibe Chips
            Text(
                text = stringResource(R.string.symptoms_vibe_title),
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                (physicalSymptoms + cognitiveSymptoms).forEach { symptom ->
                    val isSelected = selectedSymptoms.contains(symptom)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) primaryColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) primaryColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .testTag("symptom_chip_$symptom")
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                if (isSelected) selectedSymptoms.remove(symptom) else selectedSymptoms.add(symptom)
                            }
                    ) {
                        Text(
                            text = symptom,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Personal Triggers & Custom Tags
            Text(
                text = stringResource(R.string.custom_tags_title),
                style = MaterialTheme.typography.labelSmall,
                color = CalyxSecondary,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (customTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    customTags.forEach { tag ->
                        val isSelected = selectedSymptoms.any { it.equals(tag, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) CalyxSecondary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .testTag("custom_tag_chip_$tag")
                                .clickable {
                                    HapticUtil.performHeartbeat(context)
                                    if (isSelected) {
                                        selectedSymptoms.removeAll { it.equals(tag, ignoreCase = true) }
                                    } else {
                                        selectedSymptoms.add(tag)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove $tag",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            selectedSymptoms.removeAll { it.equals(tag, ignoreCase = true) }
                                            onRemoveCustomTag(tag)
                                        }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newCustomTagInput,
                    onValueChange = { newCustomTagInput = it.take(28) },
                    placeholder = { Text(stringResource(R.string.custom_tag_placeholder), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_tag_input")
                )
                Button(
                    onClick = {
                        val cleaned = newCustomTagInput.trim().replace("|", "").replace(",", "").take(28)
                        if (cleaned.isNotEmpty()) {
                            HapticUtil.performHeartbeat(context)
                            onAddCustomTag(cleaned)
                            if (selectedSymptoms.none { it.equals(cleaned, ignoreCase = true) }) {
                                selectedSymptoms.add(cleaned)
                            }
                            newCustomTagInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CalyxSecondary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("add_custom_tag_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add Tag", modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Lifestyle & Nutrition Toggles
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.lifestyle_protocols_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = CalyxTertiary,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                seedCyclingChecked = !seedCyclingChecked
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Eco, contentDescription = stringResource(R.string.seed_cycling_label), tint = CalyxSecondary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${stringResource(R.string.seed_cycling_label)}: ${if (selectedPhase != CyclePhase.LUTEAL) stringResource(R.string.seed_cycling_flax_pumpkin) else stringResource(R.string.seed_cycling_sesame_sunflower)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (seedCyclingChecked) CalyxSecondary else Color.Transparent)
                                .border(1.dp, if (seedCyclingChecked) CalyxSecondary else MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (seedCyclingChecked) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = "Checked", tint = Color.Black, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                magnesiumTaken = !magnesiumTaken
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.WaterDrop, contentDescription = stringResource(R.string.magnesium_supplement_label), tint = primaryColor)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.magnesium_supplement_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (magnesiumTaken) primaryColor else Color.Transparent)
                                .border(1.dp, if (magnesiumTaken) primaryColor else MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (magnesiumTaken) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = "Checked", tint = Color.Black, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Notes Input
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it.take(2000) },
                label = { Text(stringResource(R.string.private_notes_label)) },
                placeholder = { Text(stringResource(R.string.private_notes_placeholder)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primaryColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_input_field")
            )

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
