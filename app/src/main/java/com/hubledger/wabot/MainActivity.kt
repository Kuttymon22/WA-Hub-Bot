package com.hubledger.wabot

import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var hour = 20
    private var minute = 30

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { refresh() }
    }

    private fun et(id: Int) = findViewById<EditText>(id)
    private fun btn(id: Int) = findViewById<Button>(id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        hour = Store.get(this, "hour", "20").toIntOrNull() ?: 20
        minute = Store.get(this, "minute", "30").toIntOrNull() ?: 30

        et(R.id.etMessage).setText(Store.get(this, "message", Store.DEF_MSG))
        et(R.id.etTarget).setText(Store.get(this, "target"))
        et(R.id.etReply1).setText(Store.get(this, "reply1", Store.DEF_R1))
        et(R.id.etReply2).setText(Store.get(this, "reply2", Store.DEF_R2))
        et(R.id.etUrl).setText(Store.get(this, "url"))

        btn(R.id.btnTime).setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                hour = h; minute = m; updateTimeLabel()
            }, hour, minute, false).show()
        }

        btn(R.id.btnNotif).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btn(R.id.btnAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btn(R.id.btnAlarm).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                )
            } else {
                Toast.makeText(this, "ഈ ഫോണിൽ ആവശ്യമില്ല", Toast.LENGTH_SHORT).show()
            }
        }

        btn(R.id.btnSave).setOnClickListener {
            save()
            Toast.makeText(this, "സേവ് ചെയ്തു. ദിവസവും ${timeLabel()} ന് അയക്കും", Toast.LENGTH_LONG).show()
        }
        btn(R.id.btnTest).setOnClickListener {
            save()
            AlarmReceiver.sendNow(this)
        }

        updateTimeLabel()
    }

    override fun onResume() {
        super.onResume()
        Store.prefs(this).registerOnSharedPreferenceChangeListener(listener)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun save() {
        Store.put(this, "hour", hour.toString())
        Store.put(this, "minute", minute.toString())
        Store.put(this, "message", et(R.id.etMessage).text.toString())
        Store.put(this, "target", et(R.id.etTarget).text.toString())
        Store.put(this, "reply1", et(R.id.etReply1).text.toString())
        Store.put(this, "reply2", et(R.id.etReply2).text.toString())
        Store.put(this, "url", et(R.id.etUrl).text.toString())
        AlarmReceiver.schedule(this)
    }

    private fun timeLabel(): String {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
        }
        return SimpleDateFormat("hh:mm a", Locale.US).format(c.time)
    }

    private fun updateTimeLabel() {
        btn(R.id.btnTime).text = "⏰  ${timeLabel()}  (മാറ്റാൻ തൊടുക)"
    }

    private fun refresh() {
        val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val accessOk = WaAccessibilityService.instance != null
        val alarmOk = Build.VERSION.SDK_INT < 31 ||
            (getSystemService(AlarmManager::class.java)).canScheduleExactAlarms()

        btn(R.id.btnNotif).text = (if (notifOk) "✅ " else "⚠️ ") + "Notification Access"
        btn(R.id.btnAccess).text = (if (accessOk) "✅ " else "⚠️ ") + "Accessibility Service"
        btn(R.id.btnAlarm).text = (if (alarmOk) "✅ " else "⚠️ ") + "Exact Alarm"

        findViewById<TextView>(R.id.tvStatus).text = "സ്റ്റാറ്റസ്: " + Store.get(this, "status", "-")

        val e = Store.todayEntries(this)
        val ones = e.filter { it.getString("r") == "1" }
        val twos = e.filter { it.getString("r") != "1" }
        val sb = StringBuilder()
        sb.append("✅ '1' അയച്ചവർ (${ones.size})\n")
        ones.forEach { sb.append("  • ${it.getString("s")}  ${it.getString("t")}\n") }
        sb.append("\n❌ '2' / കാരണം (${twos.size})\n")
        twos.forEach { sb.append("  • ${it.getString("s")} — ${it.getString("r")}  ${it.getString("t")}\n") }
        findViewById<TextView>(R.id.tvToday).text = sb.toString()
    }
}
