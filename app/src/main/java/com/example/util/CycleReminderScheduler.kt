package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.entities.CyclePhase
import java.util.Calendar

/**
 * Schedules Play-Policy compliant inexact local reminders via [AlarmManager]
 * (no SCHEDULE_EXACT_ALARM permission required):
 * 1. Daily evening check-in & hormonal focus reminder.
 * 2. Pre-period alert 2 days before the predicted next period date.
 */
object CycleReminderScheduler {

    const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
    const val EXTRA_PHASE_NAME = "extra_phase_name"
    const val EXTRA_CYCLE_DAY = "extra_cycle_day"
    const val EXTRA_NEXT_PERIOD_DATE = "extra_next_period_date"

    const val TYPE_DAILY_CHECKIN = "daily_checkin"
    const val TYPE_PRE_PERIOD = "pre_period"

    private const val REQ_DAILY_CHECKIN = 4101
    private const val REQ_PRE_PERIOD = 4102

    fun scheduleReminders(
        context: Context,
        enabled: Boolean,
        snapshot: CycleSnapshot,
        dailyHour24: Int = 20
    ) {
        if (!enabled) {
            cancelAllReminders(context)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Daily repeating check-in reminder at dailyHour24:00
        val dailyCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, dailyHour24.coerceIn(7, 22))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val dailyIntent = Intent(context, CycleReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_TYPE, TYPE_DAILY_CHECKIN)
            putExtra(EXTRA_PHASE_NAME, snapshot.currentPhase.name)
            putExtra(EXTRA_CYCLE_DAY, snapshot.currentCycleDay)
        }
        val dailyPending = PendingIntent.getBroadcast(
            context,
            REQ_DAILY_CHECKIN,
            dailyIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            dailyCal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            dailyPending
        )

        // 2. Pre-period reminder 2 days before predicted onset (when period history exists)
        if (snapshot.hasRecordedPeriods && snapshot.daysUntilNextPeriod >= 2) {
            val daysOffset = (snapshot.daysUntilNextPeriod - 2).coerceAtLeast(0)
            val prePeriodCal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, daysOffset)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (prePeriodCal.timeInMillis <= System.currentTimeMillis()) {
                prePeriodCal.add(Calendar.DAY_OF_YEAR, 1)
            }
            val preIntent = Intent(context, CycleReminderReceiver::class.java).apply {
                putExtra(EXTRA_REMINDER_TYPE, TYPE_PRE_PERIOD)
                putExtra(EXTRA_NEXT_PERIOD_DATE, snapshot.nextPeriodDateFormatted)
            }
            val prePending = PendingIntent.getBroadcast(
                context,
                REQ_PRE_PERIOD,
                preIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                prePeriodCal.timeInMillis,
                prePending
            )
        } else {
            cancelReminderByCode(context, alarmManager, REQ_PRE_PERIOD)
        }
    }

    private fun cancelReminderByCode(context: Context, alarmManager: AlarmManager, reqCode: Int) {
        val intent = Intent(context, CycleReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    fun cancelAllReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(REQ_DAILY_CHECKIN, REQ_PRE_PERIOD).forEach { reqCode ->
            cancelReminderByCode(context, alarmManager, reqCode)
        }
    }
}

class CycleReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("calyx_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("pref_notifications", true)) return

        val type = intent.getStringExtra(CycleReminderScheduler.EXTRA_REMINDER_TYPE)
            ?: CycleReminderScheduler.TYPE_DAILY_CHECKIN

        if (type == CycleReminderScheduler.TYPE_PRE_PERIOD) {
            val nextDate = intent.getStringExtra(CycleReminderScheduler.EXTRA_NEXT_PERIOD_DATE) ?: "soon"
            CycleNotificationHelper.sendPrePeriodForecastNotification(context, nextDate)
        } else {
            val phaseName = intent.getStringExtra(CycleReminderScheduler.EXTRA_PHASE_NAME)
                ?: CyclePhase.FOLLICULAR.name
            val phase = runCatching { CyclePhase.valueOf(phaseName) }.getOrDefault(CyclePhase.FOLLICULAR)
            val day = intent.getIntExtra(CycleReminderScheduler.EXTRA_CYCLE_DAY, 1)
            CycleNotificationHelper.sendDailyHormonalFocusNotification(context, phase, day)
        }
    }
}
