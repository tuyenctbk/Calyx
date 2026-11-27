package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import com.example.util.VoiceSymptomParser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Modern Jetpack Compose input screen for recording daily [CycleSymptom] entries
 * featuring 1–5 sliders for mood, energy, and sleep quality, custom trigger tags,
 * date navigation, and a private notes text field.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CycleSymptomInputScreen(
    initialDate: String? = null,
    existingSymptoms: List<CycleSymptom> = emptyList(),
    currentPhase: CyclePhase = CyclePhase.FOLLICULAR,
    customTags: List<String> = emptyList(),
    onAddCustomTag: (String) -> Unit = {},
    onSaveSymptom: (CycleSymptom) -> Unit,
    onOpenFullBiomarkerLog: (String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val displayFormat = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
    val todayIso = remember { isoFormat.format(Date()) }

    var selectedDateIso by remember(initialDate) {
        mutableStateOf(initialDate ?: todayIso)
    }

    val existingForDate = remember(existingSymptoms, selectedDateIso) {
        existingSymptoms.find { it.date == selectedDateIso }
    }

    var moodSlider by remember(selectedDateIso, existingForDate) {
        mutableFloatStateOf((existingForDate?.mood ?: 4).coerceIn(1, 5).toFloat())
    }
    var energySlider by remember(selectedDateIso, existingForDate) {
        mutableFloatStateOf((existingForDate?.energy ?: 3).coerceIn(1, 5).toFloat())
    }
    var sleepQualityRating by remember(selectedDateIso, existingForDate) {
        mutableIntStateOf((existingForDate?.sleepQuality ?: 4).coerceIn(1, 5))
    }
    var notesText by remember(selectedDateIso, existingForDate) {
        mutableStateOf(existingForDate?.notes ?: "")
    }
    val selectedTags = remember(selectedDateIso, existingForDate) {
        val parsed = existingForDate?.customTags
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        mutableStateListOf<String>().apply { addAll(parsed) }
    }
    var newTagInput by remember { mutableStateOf("") }
    var voiceStatusBanner by remember { mutableStateOf<String?>(null) }

    val voiceCheckInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val spoken = activityResult.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                val parsed = VoiceSymptomParser.parseTranscript(spoken, customTags)
                parsed.detectedMood?.let { moodSlider = it.toFloat() }
                parsed.detectedEnergy?.let { energySlider = it.toFloat() }
                parsed.detectedSleepQuality?.let { sleepQualityRating = it }
                parsed.detectedTags.forEach { tag ->
                    if (selectedTags.none { it.equals(tag, ignoreCase = true) }) {
                        selectedTags.add(tag)
                    }
                }
                notesText = if (notesText.isBlank()) {
                    parsed.cleanTranscript.take(500)
                } else {
                    "$notesText\n${parsed.cleanTranscript}".take(500)
                }
                val extractedCount = listOfNotNull(
                    parsed.detectedMood,
                    parsed.detectedEnergy,
                    parsed.detectedSleepQuality
                ).size + parsed.detectedTags.size
                voiceStatusBanner = if (extractedCount > 0) {
                    "Voice parsed locally (0 cloud tokens) • auto-updated $extractedCount signal(s)"
                } else {
                    "Voice note transcribed locally (0 cloud tokens)"
                }
            }
        }
    }

    val moodInt = moodSlider.roundToInt().coerceIn(1, 5)
    val energyInt = energySlider.roundToInt().coerceIn(1, 5)

    val moodAccent by animateColorAsState(
        targetValue = when (moodInt) {
            1 -> CalyxRose
            2 -> PhaseLutealColor
            3 -> CalyxTertiary
            4 -> CalyxSecondary
            else -> primaryColor
        },
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "mood_accent_color"
    )

    val energyAccent by animateColorAsState(
        targetValue = when (energyInt) {
            1 -> CalyxRose
            2 -> PhaseMenstrualColor
            3 -> PhaseLutealColor
            4 -> PhaseFollicularColor
            else -> PhaseOvulatoryColor
        },
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "energy_accent_color"
    )

    val moodProgress by animateFloatAsState(
        targetValue = moodInt / 5f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
        label = "mood_progress"
    )
    val energyProgress by animateFloatAsState(
        targetValue = energyInt / 5f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
        label = "energy_progress"
    )

    val displayDateLabel = remember(selectedDateIso, todayIso) {
        val parsed = runCatching { isoFormat.parse(selectedDateIso) }.getOrNull()
        val formatted = parsed?.let { displayFormat.format(it) } ?: selectedDateIso
        if (selectedDateIso == todayIso) "Today • $formatted" else formatted
    }

    fun shiftDateBy(days: Int) {
        val parsed = runCatching { isoFormat.parse(selectedDateIso) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply {
            time = parsed
            add(Calendar.DAY_OF_YEAR, days)
        }
        val candidate = isoFormat.format(cal.time)
        // Always allow stepping backward; prevent navigating forward past today
        if (days < 0 || candidate <= todayIso) {
            selectedDateIso = candidate
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        moodAccent.copy(alpha = 0.10f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                onClose()
                            },
                            modifier = Modifier.testTag("cycle_symptom_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.btn_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.cycle_symptom_screen_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${stringResource(currentPhase.nameResId)} • ${if (existingForDate != null) stringResource(R.string.update_cycle_symptom) else stringResource(R.string.cycle_symptom_screen_title)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = primaryColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                onOpenFullBiomarkerLog(selectedDateIso)
                            }
                            .testTag("switch_to_full_biomarker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "BBT & HRV",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                val entry = CycleSymptom.validated(
                                    id = existingForDate?.id ?: 0L,
                                    date = selectedDateIso,
                                    mood = moodInt,
                                    energy = energyInt,
                                    sleepQuality = sleepQualityRating,
                                    notes = notesText,
                                    customTags = selectedTags.joinToString(", ")
                                )
                                onSaveSymptom(entry)
                                onClose()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 620.dp)
                                .height(52.dp)
                                .testTag("save_cycle_symptom_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (existingForDate != null) {
                                    stringResource(R.string.update_cycle_symptom)
                                } else {
                                    stringResource(R.string.save_cycle_symptom)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 660.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Date Switcher Card
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    shiftDateBy(-1)
                                },
                                modifier = Modifier.testTag("symptom_prev_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous Day",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = displayDateLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = selectedDateIso,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    shiftDateBy(1)
                                },
                                enabled = selectedDateIso < todayIso,
                                modifier = Modifier.testTag("symptom_next_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next Day",
                                    tint = if (selectedDateIso < todayIso) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    }
                                )
                            }
                        }
                    }

                    // Mood Slider Card (Scale 1-5)
                    RatingSliderCard(
                        title = stringResource(R.string.mood_scale_title),
                        valueLabel = moodScaleLabel(moodInt),
                        ratingValue = moodInt,
                        sliderValue = moodSlider,
                        progressFraction = moodProgress,
                        accentColor = moodAccent,
                        icon = Icons.Default.Mood,
                        minCaption = "Low / Anxious",
                        maxCaption = "Radiant",
                        sliderTestTag = "mood_rating_slider",
                        onValueChange = { moodSlider = it },
                        onValueChangeFinished = { HapticUtil.performHeartbeat(context) }
                    )

                    // Energy Slider Card (Scale 1-5)
                    RatingSliderCard(
                        title = stringResource(R.string.energy_scale_title),
                        valueLabel = energyScaleLabel(energyInt),
                        ratingValue = energyInt,
                        sliderValue = energySlider,
                        progressFraction = energyProgress,
                        accentColor = energyAccent,
                        icon = Icons.Default.Bolt,
                        minCaption = "Depleted",
                        maxCaption = "Peak Vitality",
                        sliderTestTag = "energy_rating_slider",
                        onValueChange = { energySlider = it },
                        onValueChangeFinished = { HapticUtil.performHeartbeat(context) }
                    )

                    // Sleep Quality Selector Card (Scale 1-5)
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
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
                                            .background(CalyxTertiary.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bedtime,
                                            contentDescription = null,
                                            tint = CalyxTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.sleep_quality_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CalyxTertiary,
                                            letterSpacing = 1.2.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(CycleCalculator.sleepQualityLabelResId(sleepQualityRating)),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CalyxTertiary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "$sleepQualityRating / 5",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = CalyxTertiary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                (1..5).forEach { rating ->
                                    val isSelected = sleepQualityRating == rating
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) {
                                            CalyxTertiary.copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 0.5.dp,
                                            color = if (isSelected) CalyxTertiary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("sleep_quality_option_$rating")
                                            .clickable {
                                                HapticUtil.performHeartbeat(context)
                                                sleepQualityRating = rating
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "$rating",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) CalyxTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Personal Trigger & Context Tags Card
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = stringResource(R.string.custom_tags_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = CalyxSecondary,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            val displayTags = (customTags + selectedTags).distinctBy { it.lowercase() }
                            if (displayTags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    displayTags.forEach { tag ->
                                        val isSelected = selectedTags.any { it.equals(tag, ignoreCase = true) }
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) {
                                                CalyxSecondary.copy(alpha = 0.22f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) CalyxSecondary else Color.Transparent
                                            ),
                                            modifier = Modifier.clickable {
                                                HapticUtil.performHeartbeat(context)
                                                if (isSelected) {
                                                    selectedTags.removeAll { it.equals(tag, ignoreCase = true) }
                                                } else {
                                                    selectedTags.add(tag)
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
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
                                    value = newTagInput,
                                    onValueChange = { newTagInput = it.take(28) },
                                    placeholder = { Text(stringResource(R.string.custom_tag_placeholder), fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cycle_symptom_new_tag_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        val cleaned = newTagInput.trim().replace("|", "").replace(",", "").take(28)
                                        if (cleaned.isNotEmpty()) {
                                            HapticUtil.performHeartbeat(context)
                                            onAddCustomTag(cleaned)
                                            if (selectedTags.none { it.equals(cleaned, ignoreCase = true) }) {
                                                selectedTags.add(cleaned)
                                            }
                                            newTagInput = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                    modifier = Modifier.testTag("cycle_symptom_add_tag_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add Tag", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    // Daily Private Notes Text Field Card
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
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
                                        imageVector = Icons.Default.EditNote,
                                        contentDescription = null,
                                        tint = primaryColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.private_notes_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = CalyxSecondary.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .clickable {
                                                HapticUtil.performHeartbeat(context)
                                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                    putExtra(
                                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                                    )
                                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                                    putExtra(
                                                        RecognizerIntent.EXTRA_PROMPT,
                                                        "Speak how you feel (e.g. 'Calm mood, high energy, slept great, had magnesium')"
                                                    )
                                                }
                                                try {
                                                    voiceCheckInLauncher.launch(intent)
                                                } catch (_: ActivityNotFoundException) {
                                                    Toast.makeText(
                                                        context,
                                                        "On-device voice input is not available on this device",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                            .testTag("voice_checkin_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Mic,
                                                contentDescription = "Voice Check-In",
                                                tint = CalyxSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Voice",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CalyxSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${notesText.length}/500",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (!voiceStatusBanner.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = voiceStatusBanner!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CalyxSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = notesText,
                                onValueChange = { notesText = it.take(500) },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.cycle_symptom_notes_placeholder),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                trailingIcon = if (notesText.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { notesText = "" }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear notes",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                } else null,
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = primaryColor,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cycle_symptom_notes_field")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun RatingSliderCard(
    title: String,
    valueLabel: String,
    ratingValue: Int,
    sliderValue: Float,
    progressFraction: Float,
    accentColor: Color,
    icon: ImageVector,
    minCaption: String,
    maxCaption: String,
    sliderTestTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = valueLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "$ratingValue / 5",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Animated visual intensity bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0.08f, 1f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(accentColor.copy(alpha = 0.65f), accentColor)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Slider(
                value = sliderValue,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = 1f..5f,
                steps = 3,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    activeTickColor = MaterialTheme.colorScheme.surface,
                    inactiveTickColor = accentColor.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(sliderTestTag)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "1 • $minCaption",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "5 • $maxCaption",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun moodScaleLabel(score: Int): String = when (score) {
    1 -> "Anxious & Overwhelmed"
    2 -> "Fatigued & Low"
    3 -> "Sensitive & Steady"
    4 -> "Calm & Balanced"
    5 -> "Radiant & Vibrant"
    else -> "Calm & Balanced"
}

private fun energyScaleLabel(score: Int): String = when (score) {
    1 -> "Depleted • Deep Rest"
    2 -> "Low Battery • Gentle Pace"
    3 -> "Steady Baseline"
    4 -> "Strong & Focused"
    5 -> "Peak Vitality & Drive"
    else -> "Steady Baseline"
}
