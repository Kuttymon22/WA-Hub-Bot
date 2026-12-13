package com.hubledger.wabot

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class NotificationService : NotificationListenerService() {

    private val h = Handler(Looper.getMainLooper())
    private val seen = LinkedHashSet<String>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val body = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return

        // "Rahul @ Group" / "Rahul (3 messages)" എന്നിവയിൽ നിന്ന് പേര് മാത്രം എടുക്കുക
        val sender = title.replace(Regex("\\s*\\(\\d+[^)]*\\)$"), "").substringBefore(" @ ").trim()
        if (sender.isEmpty() || sender == "You") return

        val key = "$sender|$body|${n.`when`}"
        if (!seen.add(key)) return
        if (seen.size > 300) seen.remove(seen.first())

        val r1 = Store.get(this, "reply1", Store.DEF_R1)
        val r2 = Store.get(this, "reply2", Store.DEF_R2)
        if (body == r1 || body == r2) return   // നമ്മുടെ സ്വന്തം മറുപടി

        val action = n.actions?.firstOrNull { it.remoteInputs?.isNotEmpty() == true }

        when {
            body == "1" -> {
                record(sender, "1")
                reply(action, r1)
            }
            body == "2" -> {
                record(sender, "2")
                reply(action, r2)
            }
            // '2' അയച്ച ആളുടെ അടുത്ത മെസ്സേജ് (വോയിസ് ഉൾപ്പെടെ) = കാരണം
            Store.lastReply(this, sender) == "2" -> record(sender, "കാരണം: $body")
        }
    }

    private fun record(sender: String, reply: String) {
        Store.addEntry(this, sender, reply)
        sync(sender, reply)
    }

    private fun reply(action: Notification.Action?, text: String) {
        if (action == null) return
        h.postDelayed({
            try {
                val inputs = action.remoteInputs
                val intent = Intent()
                val b = Bundle()
                for (ri in inputs) b.putCharSequence(ri.resultKey, text)
                RemoteInput.addResultsToIntent(inputs, intent, b)
                action.actionIntent.send(this, 0, intent)
            } catch (e: Exception) { /* notification ഇല്ലാതായെങ്കിൽ അയക്കാനാകില്ല */ }
        }, Random.nextLong(2000, 3001))
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun sync(sender: String, reply: String) {
        val base = Store.get(this, "url").trim()
        if (base.isEmpty()) return
        Thread {
            try {
                val sep = if (base.contains("?")) "&" else "?"
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val u = URL("$base${sep}action=apk_reply&sender=${enc(sender)}&reply=${enc(reply)}&time=${enc(time)}")
                val con = u.openConnection() as HttpURLConnection
                con.connectTimeout = 15000
                con.readTimeout = 15000
                con.instanceFollowRedirects = true
                con.inputStream.close()
                con.disconnect()
            } catch (e: Exception) { /* നെറ്റ്‌വർക്ക് പ്രശ്നം — അവഗണിക്കുക */ }
        }.start()
    }
}
