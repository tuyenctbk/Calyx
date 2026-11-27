package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.util.HapticUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlin.math.sin

private data class HourlyForecast(val time: String, val temp: String, val icon: ImageVector)
private data class DailyForecast(val day: String, val condition: String, val minTemp: String, val maxTemp: String, val icon: ImageVector)
private data class StationWeatherProfile(
    val name: String,
    val currentTemp: String,
    val conditionSummary: String,
    val high: String,
    val low: String,
    val aqi: String,
    val wind: String,
    val humidity: String,
    val heroIcon: ImageVector,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>
)

@Composable
fun DecoyWeatherScreen(
    onExitDecoyMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val primaryColor = MaterialTheme.colorScheme.primary

    // Localized station chips
    val localStationTitle = remember {
        val tzId = TimeZone.getDefault().id
        val parsedCity = tzId.substringAfterLast("/").replace("_", " ").trim()
        if (parsedCity.isNotEmpty() && !parsedCity.equals("UTC", ignoreCase = true) && !parsedCity.equals("GMT", ignoreCase = true)) {
            parsedCity
        } else {
            null
        }
    }
    val defaultLocalStation = stringResource(R.string.station_local)
    val localStationName = localStationTitle ?: defaultLocalStation

    val stationCoastal = stringResource(R.string.station_coastal)
    val stationHighland = stringResource(R.string.station_highland)
    val stationHarbor = stringResource(R.string.station_harbor)
    val stationValley = stringResource(R.string.station_valley)

    val stationNames = remember(localStationName, stationCoastal, stationHighland, stationHarbor, stationValley) {
        listOf(localStationName, stationCoastal, stationHighland, stationHarbor, stationValley)
    }

    // Localized condition strings
    val condClear = stringResource(R.string.weather_clear)
    val condSunny = stringResource(R.string.weather_sunny)
    val condPartlyCloudy = stringResource(R.string.weather_partly_cloudy)
    val condMildBreeze = stringResource(R.string.weather_mild_breeze)
    val condLightShowers = stringResource(R.string.weather_light_showers)
    val condMostlySunny = stringResource(R.string.weather_mostly_sunny)
    val condOvercast = stringResource(R.string.weather_overcast)
    val nowLabel = stringResource(R.string.now_label)

    val stationProfiles = remember(
        stationNames, condClear, condSunny, condPartlyCloudy, condMildBreeze, condLightShowers, condMostlySunny, condOvercast, nowLabel
    ) {
        val nowCal = Calendar.getInstance()
        val currentHour = nowCal.get(Calendar.HOUR_OF_DAY)
        val month = nowCal.get(Calendar.MONTH) // 0..11
        val dayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)

        // Seasonal baseline temperature in Celsius
        val seasonalBase = when (month) {
            11, 0, 1 -> 11 // Winter
            2, 3, 4 -> 17  // Spring
            5, 6, 7 -> 24  // Summer
            else -> 16     // Autumn
        }

        val hourFormat = SimpleDateFormat("h a", Locale.getDefault())
        val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())

        val offsets = mapOf(
            stationNames[0] to 0,
            stationNames[1] to -2,
            stationNames[2] to -4,
            stationNames[3] to -1,
            stationNames[4] to 2
        )

        stationNames.associateWith { stationName ->
            val offset = offsets[stationName] ?: 0
            val stationBase = seasonalBase + offset

            // Diurnal temperature fluctuation: Peak at 14:00 (+5°C), trough at 05:00 (-3°C)
            val diurnalDelta = (sin((currentHour - 8) * Math.PI / 12) * 4.5).roundToInt()
            val currentTempInt = (stationBase + diurnalDelta).coerceIn(-10, 42)
            val highTempInt = stationBase + 5
            val lowTempInt = stationBase - 4

            val heroIcon = when {
                currentHour in 6..18 && diurnalDelta >= 0 -> Icons.Default.WbSunny
                currentHour in 6..18 -> Icons.Default.Cloud
                else -> Icons.Default.WbTwilight
            }

            val summary = when {
                currentHour in 7..17 && diurnalDelta >= 2 -> "$condSunny • Feels like ${currentTempInt + 1}°"
                currentHour in 6..19 -> "$condPartlyCloudy • Feels like $currentTempInt°"
                else -> "$condClear • Feels like ${currentTempInt - 1}°"
            }

            val aqiValue = (20 + (dayOfYear % 15) + (offset * -1)).coerceIn(12, 45)
            val windSpeed = (12 + (dayOfYear % 10) + (offset * 2)).coerceIn(8, 28)
            val humidityValue = (50 + (10 - diurnalDelta * 2) + offset).coerceIn(40, 85)

            // Dynamic Hourly Forecast (next 6 hours)
            val hourlyList = (0..5).map { step ->
                val stepCal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, step) }
                val stepHour = stepCal.get(Calendar.HOUR_OF_DAY)
                val stepDelta = (sin((stepHour - 8) * Math.PI / 12) * 4.5).roundToInt()
                val stepTemp = "${(stationBase + stepDelta).coerceIn(-10, 42)}°"
                val timeLabel = if (step == 0) nowLabel else hourFormat.format(stepCal.time)
                val stepIcon = when {
                    stepHour in 6..17 && stepDelta >= 1 -> Icons.Default.WbSunny
                    stepHour in 6..19 -> Icons.Default.Cloud
                    stepHour in 19..21 -> Icons.Default.WbTwilight
                    else -> Icons.Default.Cloud
                }
                HourlyForecast(timeLabel, stepTemp, stepIcon)
            }

            // Dynamic 5-Day Forecast
            val dailyConditions = listOf(
                Pair(condMostlySunny, Icons.Default.WbSunny),
                Pair(condMildBreeze, Icons.Default.Cloud),
                Pair(condPartlyCloudy, Icons.Default.Cloud),
                Pair(condSunny, Icons.Default.WbSunny),
                Pair(condOvercast, Icons.Default.Cloud)
            )

            val dailyList = (0..4).map { dayStep ->
                val dayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayStep) }
                val dayLabel = dayFormat.format(dayCal.time)
                val condPair = dailyConditions[(dayStep + (dayOfYear % 5)) % dailyConditions.size]
                val dHigh = "${highTempInt + ((dayStep % 3) - 1)}°"
                val dLow = "${lowTempInt + ((dayStep % 2) - 1)}°"
                DailyForecast(dayLabel, condPair.first, dLow, dHigh, condPair.second)
            }

            StationWeatherProfile(
                name = stationName,
                currentTemp = "$currentTempInt°C",
                conditionSummary = summary,
                high = "$highTempInt°",
                low = "$lowTempInt°",
                aqi = "$aqiValue (Good)",
                wind = "$windSpeed km/h",
                humidity = "$humidityValue%",
                heroIcon = heroIcon,
                hourly = hourlyList,
                daily = dailyList
            )
        }
    }

    var selectedStation by remember { mutableStateOf(stationNames.first()) }
    val activeProfile = stationProfiles[selectedStation] ?: stationProfiles.values.first()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Top Header (long-press location or lock icon to discreetly exit decoy mode)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                HapticUtil.performHeartbeat(context)
                                onExitDecoyMode()
                            }
                        )
                    }
                    .testTag("decoy_header_station")
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = stringResource(R.string.decoy_local_conditions),
                    tint = primaryColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.decoy_weather_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeProfile.name} • ${stringResource(R.string.decoy_local_conditions)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    onExitDecoyMode()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("exit_decoy_mode_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = stringResource(R.string.lock_haven),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Station Selector Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(stationNames) { station ->
                val isSelected = selectedStation == station
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) primaryColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isSelected) primaryColor else Color.Transparent),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            selectedStation = station
                        }
                        .testTag("station_chip_$station")
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = station,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Hero Weather Card
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = activeProfile.heroIcon,
                    contentDescription = activeProfile.conditionSummary,
                    tint = CalyxTertiary,
                    modifier = Modifier.size(60.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = activeProfile.currentTemp,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp),
                    fontWeight = FontWeight.Light,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = activeProfile.conditionSummary,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(text = "H: ${activeProfile.high}", style = MaterialTheme.typography.labelMedium, color = CalyxSecondary)
                    Text(text = "L: ${activeProfile.low}", style = MaterialTheme.typography.labelMedium, color = primaryColor)
                    Text(text = "AQI: ${activeProfile.aqi}", style = MaterialTheme.typography.labelMedium, color = CalyxTertiary)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.decoy_hourly_forecast),
            style = MaterialTheme.typography.labelSmall,
            color = primaryColor,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(activeProfile.hourly) { item ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.widthIn(min = 76.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = item.time,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Icon(imageVector = item.icon, contentDescription = item.time, tint = CalyxTertiary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = item.temp,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.decoy_5day_forecast),
            style = MaterialTheme.typography.labelSmall,
            color = primaryColor,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                activeProfile.daily.forEach { daily ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = daily.day,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.widthIn(min = 44.dp)
                        )
                        Icon(
                            imageVector = daily.icon,
                            contentDescription = daily.condition,
                            tint = CalyxTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = daily.condition,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${daily.minTemp} - ${daily.maxTemp}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Air, contentDescription = stringResource(R.string.decoy_wind), tint = primaryColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.decoy_wind).uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(activeProfile.wind, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Opacity, contentDescription = stringResource(R.string.decoy_humidity), tint = CalyxSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.decoy_humidity).uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(activeProfile.humidity, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}
