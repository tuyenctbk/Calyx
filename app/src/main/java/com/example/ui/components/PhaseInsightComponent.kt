package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CyclePredictionEngine
import com.example.util.CyclePredictionResult
import com.example.util.HapticUtil
import com.example.util.PredictionConfidence
import java.util.Locale

enum class PhaseAdvicePillar(val label: String) {
    HEALTH("Health"),
    FITNESS("Fitness"),
    NUTRITION("Nutrition")
}

data class PhasePillarAdvice(
    val pillar: PhaseAdvicePillar,
    val badge: String,
    val headline: String,
    val summary: String,
    val actionItems: List<String>,
    val footerCallout: String
)

data class PhaseInsightModel(
    val phase: CyclePhase,
    val cycleDay: Int,
    val estimatedCycleLength: Int,
    val nextPhase: CyclePhase,
    val daysUntilNextPhase: Int,
    val nextPhaseDateFormatted: String,
    val confidencePercent: Int,
    val confidenceTier: PredictionConfidence,
    val transitionBanner: String,
    val health: PhasePillarAdvice,
    val fitness: PhasePillarAdvice,
    val nutrition: PhasePillarAdvice,
    val cloudTokensUsed: Int = 0
)

/**
 * Deterministically builds tailored Health, Fitness, and Nutrition guidance from a
 * [CyclePredictionResult] and recent [CycleSymptom] check-ins using zero cloud tokens.
 */
fun buildPhaseInsightModel(
    prediction: CyclePredictionResult,
    cycleSymptoms: List<CycleSymptom> = emptyList()
): PhaseInsightModel {
    val recent = cycleSymptoms
        .sortedBy { it.date }
        .takeLast(3)

    val avgEnergy = recent.takeIf { it.isNotEmpty() }?.map { it.energy.coerceIn(1, 5) }?.average()
    val avgMood = recent.takeIf { it.isNotEmpty() }?.map { it.mood.coerceIn(1, 5) }?.average()
    val avgSleep = recent.takeIf { it.isNotEmpty() }?.map { it.sleepQuality.coerceIn(1, 5) }?.average()

    val isLowEnergy = avgEnergy != null && avgEnergy <= 2.4
    val isLowSleep = avgSleep != null && avgSleep <= 2.5
    val isLowMood = avgMood != null && avgMood <= 2.5
    val isTransitionSoon = prediction.daysUntilNextPhase <= 2

    val energyNote = avgEnergy?.let {
        "Recent energy averaged ${String.format(Locale.US, "%.1f", it)}/5"
    }
    val sleepNote = avgSleep?.let {
        "Recent sleep quality averaged ${String.format(Locale.US, "%.1f", it)}/5"
    }

    val transitionBanner = if (isTransitionSoon) {
        "Transitioning to ${prediction.nextPhase.displayName} in ${prediction.daysUntilNextPhase}d (${prediction.nextPhaseDateFormatted}) — begin phase prep"
    } else {
        "Next: ${prediction.nextPhase.displayName} in ${prediction.daysUntilNextPhase}d (${prediction.nextPhaseDateFormatted}) • Est. ${prediction.estimatedCycleLengthDays}d cycle"
    }

    val phase = prediction.predictedCurrentPhase

    val health = when (phase) {
        CyclePhase.MENSTRUAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.HEALTH,
            badge = "Recovery Priority",
            headline = "Endocrine Reset & Parasympathetic Rest",
            summary = buildString {
                append("Estrogen and progesterone sit at baseline levels, shifting energy inward toward uterine shedding and cellular renewal.")
                if (isLowSleep) append(" $sleepNote — prioritize earlier wind-down tonight.")
            },
            actionItems = listOf(
                "Target 8.0–8.5 hours of sleep; cooler core temperatures naturally deepen slow-wave recovery.",
                "Apply gentle abdominal warmth or 10 minutes of diaphragmatic breathing to calm prostaglandins.",
                if (isTransitionSoon) {
                    "Follicular transition in ${prediction.daysUntilNextPhase}d: schedule morning sunlight to lift dopamine."
                } else {
                    "Reduce non-essential cognitive load and protect evening wind-down boundaries."
                }
            ),
            footerCallout = "Circadian Focus: Slow-wave sleep & low-cortisol pacing"
        )

        CyclePhase.FOLLICULAR -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.HEALTH,
            badge = "Cognitive Surge",
            headline = "Rising Estradiol & Neuroplasticity",
            summary = buildString {
                append("Climbing estradiol boosts serotonin and dopamine receptor sensitivity, sharpening focus, verbal fluency, and stress resilience.")
                if (isLowEnergy) append(" $energyNote — ramp daily demands gradually.")
            },
            actionItems = listOf(
                "Anchor your circadian rhythm with 10 minutes of outdoor morning light within 30 minutes of waking.",
                "Schedule deep analytical work, creative planning, and challenging problem-solving blocks.",
                if (isTransitionSoon) {
                    "Ovulatory peak arrives in ${prediction.daysUntilNextPhase}d — prioritize hydration and sleep consistency."
                } else {
                    "Aim for 7.5–8.0 hours of restorative sleep to support rising follicle maturation."
                }
            ),
            footerCallout = "Circadian Focus: Morning light & high-focus scheduling"
        )

        CyclePhase.OVULATORY -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.HEALTH,
            badge = "Peak Vitality",
            headline = "LH Surge, Confidence & Social Flow",
            summary = buildString {
                append("Peak estrogen and a brief testosterone wave elevate neuromuscular coordination, verbal confidence, and social stamina.")
                if (isLowSleep) append(" $sleepNote — cool bedroom temperature preserves overnight recovery.")
            },
            actionItems = listOf(
                "Leverage high communicative clarity for presentations, collaboration, and important conversations.",
                "Keep bedroom temperature cool (<19°C) as post-ovulatory thermogenic shift approaches.",
                if (isTransitionSoon) {
                    "Luteal shift in ${prediction.daysUntilNextPhase}d: begin tapering evening stimulants to protect REM sleep."
                } else {
                    "Stay ahead of fluid loss with trace mineral hydration across active daytime hours."
                }
            ),
            footerCallout = "Circadian Focus: Thermal regulation & peak engagement"
        )

        CyclePhase.LUTEAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.HEALTH,
            badge = "Grounding & Calm",
            headline = "Progesterone Dominance & GABA Support",
            summary = buildString {
                append("Corpus luteum progesterone elevates resting core temperature (+0.35°C) and metabolic demand while slowing caffeine clearance.")
                if (isLowMood || isLowSleep) append(" Logged mood/sleep dip calls for extra evening decompression.")
            },
            actionItems = listOf(
                "Keep caffeine under 150mg before 11:00 AM to prevent afternoon jitteriness and REM fragmentation.",
                "Use 4-7-8 breathwork and dim warm lighting 45 minutes before bed to support GABAergic calm.",
                if (isTransitionSoon) {
                    "Menstrual onset in ${prediction.daysUntilNextPhase}d: lighten upcoming calendar commitments and prep warm meals."
                } else {
                    "Direct focus toward detail-oriented finishing tasks and steady daily routines."
                }
            ),
            footerCallout = "Circadian Focus: Cool sleep room & early caffeine cutoff"
        )
    }

    val fitness = when (phase) {
        CyclePhase.MENSTRUAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.FITNESS,
            badge = "Low Impact",
            headline = "Mobility, Walking & Active Recovery",
            summary = buildString {
                append("Low hormone tone favors restorative movement that eases pelvic tension without spiking adrenal cortisol.")
                if (isLowEnergy) append(" $energyNote — keep exertion strictly conversational (RPE 3–4).")
            },
            actionItems = listOf(
                "Choose 20–35 minute brisk outdoor walks, yin yoga, or gentle hip-opening mobility flows.",
                "Pause maximal 1RM lifts and long HIIT blocks during days 1–3 of menses.",
                if (isTransitionSoon) {
                    "Energy rebounds in ~${prediction.daysUntilNextPhase}d — plan your first progressive strength session for Follicular."
                } else {
                    "Pair light stretching with nasal breathing to lower perceived cramp discomfort."
                }
            ),
            footerCallout = "Target Zone: Zone 1–2 Mobility • RPE 3–5/10"
        )

        CyclePhase.FOLLICULAR -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.FITNESS,
            badge = if (isLowEnergy) "Measured Build" else "Strength Build",
            headline = if (isLowEnergy) "Controlled Strength & Technique Focus" else "Progressive Overload & Hypertrophy",
            summary = buildString {
                append("Estrogen enhances insulin sensitivity and glycogen storage, driving faster muscular repair and higher pain tolerance.")
                if (isLowEnergy) append(" $energyNote — extend warm-ups to 10 minutes before working sets.")
            },
            actionItems = listOf(
                if (isLowEnergy) {
                    "Focus on crisp form across 2–3 compound lifts at moderate load (RPE 6–7) rather than pushing to failure."
                } else {
                    "Program heavy compound resistance training and progressive overload sets 3–4x this week."
                },
                "Add tempo cardio or skill-based intervals while recovery capacity is elevated.",
                "Support connective tissue warm-up thoroughly before dynamic plyometrics."
            ),
            footerCallout = if (isLowEnergy) {
                "Target Zone: Controlled Resistance • RPE 6–7/10"
            } else {
                "Target Zone: Hypertrophy & Tempo • RPE 7–8/10"
            }
        )

        CyclePhase.OVULATORY -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.FITNESS,
            badge = if (isLowEnergy) "Steady Power" else "Peak Output",
            headline = if (isLowEnergy) "Crisp Power Intervals with Extra Rest" else "Maximal Output, Sprints & PR Window",
            summary = buildString {
                append("Peak estradiol and luteinizing hormone unlock peak fast-twitch recruitment and cardiovascular capacity.")
                if (isLowEnergy) append(" $energyNote — prioritize quality reps over total volume.")
            },
            actionItems = listOf(
                if (isLowEnergy) {
                    "Perform short neuromuscular power bursts with full 2-minute rest intervals between sets."
                } else {
                    "Ideal window for high-intensity intervals, sprints, group sports, or strength benchmarks."
                },
                "Keep knee/ankle alignment crisp during dynamic jumps — peak estrogen slightly relaxes ligaments.",
                "Schedule a thorough cool-down walk and electrolyte rehydration post-session."
            ),
            footerCallout = "Target Zone: Anaerobic / Power • RPE 7–9/10"
        )

        CyclePhase.LUTEAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.FITNESS,
            badge = "Steady Endurance",
            headline = "Zone 2 Cardio, Pilates & Moderate Loads",
            summary = buildString {
                append("Progesterone raises heart rate and perceived exertion while shifting fuel preference toward steady fat oxidation.")
                if (isLowEnergy || isTransitionSoon) append(" Favor restorative conditioning as menses nears.")
            },
            actionItems = listOf(
                "Swap all-out sprint intervals for 30–45 minute Zone 2 cycling, rowing, incline walking, or Pilates.",
                "Reduce working weight by ~10–15% and focus on controlled eccentric tempo resistance.",
                if (isTransitionSoon) {
                    "Menstrual shift in ${prediction.daysUntilNextPhase}d: transition to restorative stretching and gentle walks."
                } else {
                    "End sessions feeling energized rather than depleted to guard against luteal fatigue."
                }
            ),
            footerCallout = "Target Zone: Aerobic Zone 2 & Core • RPE 5–6/10"
        )
    }

    val nutrition = when (phase) {
        CyclePhase.MENSTRUAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.NUTRITION,
            badge = "Replenish",
            headline = "Iron, Zinc & Anti-Inflammatory Warmth",
            summary = "Restore iron and trace minerals lost during menses while calming inflammatory prostaglandins with warm, digestible whole foods.",
            actionItems = listOf(
                "Pair heme or plant iron (lentils, spinach, lean beef) with vitamin C (bell pepper, citrus) for absorption.",
                "Include warming mineral broths, omega-3s (wild salmon, chia), and ginger or turmeric infusions.",
                "Seed cycling: 1 tbsp ground flaxseed + 1 tbsp pumpkin seeds daily for gentle estrogen support."
            ),
            footerCallout = "Seed Cycling: Flax + Pumpkin • Iron & Omega-3 Focus"
        )

        CyclePhase.FOLLICULAR -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.NUTRITION,
            badge = "Cellular Fuel",
            headline = "Fermented Foods, Lean Protein & Estrogen Balance",
            summary = "Support healthy hepatic estrogen metabolism and muscle protein synthesis with crisp, probiotic-rich, micronutrient-dense meals.",
            actionItems = listOf(
                "Add fermented foods (kimchi, kefir, sauerkraut) to bolster estrobolome gut diversity.",
                "Anchor meals with 25–35g lean protein plus sprouted greens and citrus bioflavonoids.",
                "Seed cycling: 1 tbsp ground flaxseed + 1 tbsp pumpkin seeds daily through ovulation."
            ),
            footerCallout = "Seed Cycling: Flax + Pumpkin • Gut & Protein Focus"
        )

        CyclePhase.OVULATORY -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.NUTRITION,
            badge = "Clear & Hydrate",
            headline = "Cruciferous Fiber, Antioxidants & Electrolytes",
            summary = "Assist liver clearance of peak estrogen surge with sulfur-rich cruciferous vegetables, soluble fiber, and antioxidant berries.",
            actionItems = listOf(
                "Build plates around lightly steamed broccoli, kale, cauliflower, and glutathione-rich avocado.",
                "Add antioxidant berries or pomegranate with trace-mineral electrolyte hydration.",
                if (isTransitionSoon) {
                    "Luteal transition in ${prediction.daysUntilNextPhase}d: prepare sesame + sunflower seeds and slow carbs."
                } else {
                    "Seed cycling: 1 tbsp ground flaxseed + 1 tbsp pumpkin seeds daily."
                }
            ),
            footerCallout = "Seed Cycling: Flax + Pumpkin • Cruciferous & Fiber Focus"
        )

        CyclePhase.LUTEAL -> PhasePillarAdvice(
            pillar = PhaseAdvicePillar.NUTRITION,
            badge = "Stabilize",
            headline = "Complex Carbs, Magnesium & Vitamin B6",
            summary = "Progesterone elevates resting energy burn (+150–250 kcal/day) and carb cravings; slow-release carbs keep blood sugar and serotonin steady.",
            actionItems = listOf(
                "Include complex low-glycemic carbs (sweet potato, oats, quinoa, squash) at meals to steady mood.",
                "Boost magnesium and B6 via dark cacao (>75%), leafy greens, chickpeas, and magnesium glycinate.",
                "Seed cycling: 1 tbsp ground sesame + 1 tbsp sunflower seeds daily to nourish luteal balance."
            ),
            footerCallout = "Seed Cycling: Sesame + Sunflower • Magnesium & Complex Carbs"
        )
    }

    return PhaseInsightModel(
        phase = phase,
        cycleDay = prediction.currentCycleDay,
        estimatedCycleLength = prediction.estimatedCycleLengthDays,
        nextPhase = prediction.nextPhase,
        daysUntilNextPhase = prediction.daysUntilNextPhase,
        nextPhaseDateFormatted = prediction.nextPhaseDateFormatted,
        confidencePercent = prediction.confidencePercent,
        confidenceTier = prediction.confidenceTier,
        transitionBanner = transitionBanner,
        health = health,
        fitness = fitness,
        nutrition = nutrition,
        cloudTokensUsed = prediction.cloudTokensUsed
    )
}

/**
 * Deterministic Phase Playbook component driven directly by [CyclePredictionEngine] output
 * and recent [CycleSymptom] entries. Displays tailored Health, Fitness, and Nutrition advice
 * for the user's current cycle phase with zero cloud token expenditure.
 */
@Composable
fun PhaseInsightComponent(
    prediction: CyclePredictionResult,
    cycleSymptoms: List<CycleSymptom> = emptyList(),
    onLogCheckInClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPillar by rememberSaveable { mutableStateOf(PhaseAdvicePillar.HEALTH) }

    val model = remember(prediction, cycleSymptoms) {
        buildPhaseInsightModel(prediction, cycleSymptoms)
    }

    val phaseColor = when (model.phase) {
        CyclePhase.MENSTRUAL -> PhaseMenstrualColor
        CyclePhase.FOLLICULAR -> PhaseFollicularColor
        CyclePhase.OVULATORY -> PhaseOvulatoryColor
        CyclePhase.LUTEAL -> PhaseLutealColor
    }

    val animatedPhaseColor by animateColorAsState(
        targetValue = phaseColor,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "phase_insight_accent"
    )

    val activeAdvice = when (selectedPillar) {
        PhaseAdvicePillar.HEALTH -> model.health
        PhaseAdvicePillar.FITNESS -> model.fitness
        PhaseAdvicePillar.NUTRITION -> model.nutrition
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, animatedPhaseColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("phase_insight_component")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            animatedPhaseColor.copy(alpha = 0.13f),
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            // Header row: Phase emblem + title + cycle day / confidence badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(animatedPhaseColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Spa,
                            contentDescription = model.phase.displayName,
                            tint = animatedPhaseColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.phase_insight_eyebrow),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold,
                            color = animatedPhaseColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = model.phase.displayName,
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
                    shape = CircleShape,
                    color = animatedPhaseColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "D${model.cycleDay}/${model.estimatedCycleLength} • ${model.confidencePercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = animatedPhaseColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Deterministic Transition Context Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = animatedPhaseColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = model.transitionBanner,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3-Pillar Selector (Health / Fitness / Nutrition) with >=48.dp touch height
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhasePillarTabButton(
                    pillar = PhaseAdvicePillar.HEALTH,
                    label = stringResource(R.string.phase_insight_tab_health),
                    icon = Icons.Default.Favorite,
                    isSelected = selectedPillar == PhaseAdvicePillar.HEALTH,
                    accentColor = animatedPhaseColor,
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        selectedPillar = PhaseAdvicePillar.HEALTH
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phase_insight_tab_health")
                )

                PhasePillarTabButton(
                    pillar = PhaseAdvicePillar.FITNESS,
                    label = stringResource(R.string.phase_insight_tab_fitness),
                    icon = Icons.AutoMirrored.Filled.DirectionsRun,
                    isSelected = selectedPillar == PhaseAdvicePillar.FITNESS,
                    accentColor = animatedPhaseColor,
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        selectedPillar = PhaseAdvicePillar.FITNESS
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phase_insight_tab_fitness")
                )

                PhasePillarTabButton(
                    pillar = PhaseAdvicePillar.NUTRITION,
                    label = stringResource(R.string.phase_insight_tab_nutrition),
                    icon = Icons.Default.Restaurant,
                    isSelected = selectedPillar == PhaseAdvicePillar.NUTRITION,
                    accentColor = animatedPhaseColor,
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        selectedPillar = PhaseAdvicePillar.NUTRITION
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phase_insight_tab_nutrition")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Animated Pillar Guidance Body
            AnimatedContent(
                targetState = activeAdvice,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                },
                label = "phase_pillar_transition"
            ) { advice ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(0.5.dp, animatedPhaseColor.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = advice.headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = animatedPhaseColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = advice.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = animatedPhaseColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = advice.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            advice.actionItems.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = animatedPhaseColor,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(animatedPhaseColor.copy(alpha = 0.1f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Eco,
                                contentDescription = null,
                                tint = animatedPhaseColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = advice.footerCallout,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = animatedPhaseColor
                            )
                        }
                    }
                }
            }

            // Friendly Baseline Calibration Prompt when no CycleSymptom history exists yet
            if (cycleSymptoms.isEmpty() && onLogCheckInClick != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = animatedPhaseColor.copy(alpha = 0.1f),
                    border = BorderStroke(0.5.dp, animatedPhaseColor.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            onLogCheckInClick()
                        }
                        .testTag("phase_insight_baseline_cta")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.phase_insight_baseline_tip),
                            tint = animatedPhaseColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.phase_insight_baseline_tip),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Convenience overload that computes a deterministic prediction directly from raw
 * [CycleSymptom] and [CyclePeriodEntity] lists when no pre-computed [CyclePredictionResult] is passed.
 */
@Composable
fun PhaseInsightComponent(
    cycleSymptoms: List<CycleSymptom>,
    periods: List<CyclePeriodEntity> = emptyList(),
    onLogCheckInClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val prediction = remember(cycleSymptoms, periods) {
        CyclePredictionEngine.predict(cycleSymptoms, periods)
    }
    PhaseInsightComponent(
        prediction = prediction,
        cycleSymptoms = cycleSymptoms,
        onLogCheckInClick = onLogCheckInClick,
        modifier = modifier
    )
}

@Composable
private fun PhasePillarTabButton(
    pillar: PhaseAdvicePillar,
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = if (isSelected) BorderStroke(1.dp, accentColor) else null,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
