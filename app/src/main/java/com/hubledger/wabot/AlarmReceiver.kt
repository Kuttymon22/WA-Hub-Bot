package com.hubledger.wabot

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import java.util.Calendar

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // അടുത്ത ദിവസത്തേക്ക് വീണ്ടും സെറ്റ് ചെയ്യുക
        schedule(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) return
        sendNow(context)
    }

    companion object {
        fun schedule(c: Context) {
            val h = Store.get(c, "hour", "20").toIntOrNull() ?: 20
            val m = Store.get(c, "minute", "30").toIntOrNull() ?: 30
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                c, 100, Intent(c, AlarmReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        }

        @Suppress("DEPRECATION")
        fun sendNow(c: Context) {
            val msg = Store.get(c, "message", Store.DEF_MSG)
            val targets = Store.get(c, "target").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (targets.isEmpty()) {
                Store.put(c, "status", "ഗ്രൂപ്പ്/കോൺടാക്റ്റ് പേര് നൽകിയിട്ടില്ല")
                return
            }
            // സ്ക്രീൻ ഓഫ് ആണെങ്കിൽ ഉണർത്തുക
            val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "wabot:send"
            ).acquire(90_000L)
            WaAccessibilityService.begin(c, msg, targets)
        }
    }
}
