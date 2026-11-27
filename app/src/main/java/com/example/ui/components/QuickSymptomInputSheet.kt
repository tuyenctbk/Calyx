package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickSymptomInputSheet(
    todayLog: CycleLogEntity?,
    currentPhase: CyclePhase,
    onDismiss: () -> Unit,
    onSaveLog: (CycleLogEntity) -> Unit,
    onOpenFullLog: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primaryColor = MaterialTheme.colorScheme.primary

    val moodOptions = listOf(
        Pair("Radiant", "✨ Radiant"),
        Pair("Calm & Grounded", "🌿 Balanced"),
        Pair("High Drive", "⚡ High Drive"),
        Pair("Sensitive", "🌸 Sensitive"),
        Pair("Fatigued", "😴 Low Battery")
    )
    var selectedMood by remember {
        mutableStateOf(todayLog?.mood?.ifBlank { "Calm & Grounded" } ?: "Calm & Grounded")
    }

    val energyPresets = listOf(
        Pair("Low (2)", 2),
        Pair("Mod (5)", 5),
        Pair("High (8)", 8),
        Pair("Peak (10)", 10)
    )
    var selectedEnergy by remember {
        mutableIntStateOf(todayLog?.energyLevel ?: 7)
    }

    var sleepQuality by remember {
        mutableIntStateOf(if (todayLog != null && todayLog.sleepQuality in 1..5) todayLog.sleepQuality else 4)
    }
    var sleepHours by remember {
        mutableFloatStateOf(if (todayLog != null && todayLog.sleepHours > 0f) todayLog.sleepHours else 7.5f)
    }

    val flowOptions = listOf("NONE", "SPOTTING", "LIGHT", "MEDIUM", "HEAVY")
    var selectedFlow by remember {
        mutableStateOf(todayLog?.flow ?: "NONE")
    }

    val quickSymptoms = listOf(
        "Cramps", "Peak Focus", "Radiant Skin", "Headache", "Bloating",
        "Tender Breasts", "Fatigue", "Brain Fog", "Backache", "Sweet Craving",
        "Calm & Centered", "High Stamina"
    )
    val selectedSymptoms = remember {
        val initial = todayLog?.symptoms?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        mutableStateListOf<String>().apply { addAll(initial) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(primaryColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mood,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.quick_checkin_title).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.todays_signals),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 1. Mood Quick Select
            Text(
                text = "1. ${stringResource(R.string.mood_label).uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = CalyxSecondary,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                moodOptions.forEach { (key, label) ->
                    val isSelected = selectedMood.equals(key, ignoreCase = true) || selectedMood.contains(key, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) CalyxSecondary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) CalyxSecondary else Color.Transparent
                        ),
                        modifier = Modifier
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedMood = key
                            }
                            .testTag("mood_chip_${key.filter { it.isLetter() }}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Energy Level Quick Select
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = primaryColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "2. ${stringResource(R.string.energy_label).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$selectedEnergy / 10",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = primaryColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                energyPresets.forEach { preset ->
                    val isSelected = selectedEnergy == preset.second
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) primaryColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) primaryColor else Color.Transparent
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedEnergy = preset.second
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.first,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Sleep Duration & Sleep Quality (1-5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Bedtime, contentDescription = null, tint = CalyxTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "3. ${stringResource(R.string.sleep_quality_label).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CalyxTertiary,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${String.format(Locale.US, "%.1f", sleepHours)}h • ${stringResource(CycleCalculator.sleepQualityLabelResId(sleepQuality))}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = CalyxTertiary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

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
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$rating/5",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) CalyxTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Slider(
                value = sleepHours,
                onValueChange = { sleepHours = it },
                valueRange = 3f..12f,
                colors = SliderDefaults.colors(thumbColor = CalyxTertiary, activeTrackColor = CalyxTertiary),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 4. Flow Intensity
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WaterDrop, contentDescription = null, tint = CalyxRose, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "4. ${stringResource(R.string.flow_label).uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CalyxRose,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                flowOptions.forEach { flow ->
                    val isSelected = selectedFlow.equals(flow, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) CalyxRose.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) CalyxRose else Color.Transparent
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedFlow = flow
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = flow.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) CalyxRose else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Quick Symptoms & Body Sensations
            Text(
                text = "5. ${stringResource(R.string.symptoms_vibe_title).uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = CalyxTertiary,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                quickSymptoms.forEach { symptom ->
                    val isSelected = selectedSymptoms.contains(symptom)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) primaryColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) primaryColor else Color.Transparent
                        ),
                        modifier = Modifier
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                if (isSelected) selectedSymptoms.remove(symptom) else selectedSymptoms.add(symptom)
                            }
                            .testTag("symptom_chip_${symptom.replace(" ", "_")}")
                    ) {
                        Text(
                            text = symptom,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Save Action Button
            Button(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    val currentDate = todayLog?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val newLog = (todayLog ?: CycleLogEntity(date = currentDate)).copy(
                        timestamp = System.currentTimeMillis(),
                        mood = selectedMood,
                        energyLevel = selectedEnergy,
                        sleepQuality = sleepQuality,
                        sleepHours = String.format(Locale.US, "%.1f", sleepHours).toFloat(),
                        flow = selectedFlow,
                        symptoms = selectedSymptoms.joinToString(", "),
                        phase = currentPhase.name
                    )
                    onSaveLog(newLog)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_quick_biomarker_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.save_checkin),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onOpenFullLog != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        onDismiss()
                        onOpenFullLog()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("open_full_biomarker_log_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.open_full_biomarker_log),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
