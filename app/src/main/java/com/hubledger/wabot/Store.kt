package com.hubledger.wabot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Store {
    const val DEF_MSG = "നാളെ നിങ്ങൾ ഡെലിവറി റൈഡിന് തയ്യാറാണോ? ഉണ്ടെങ്കിൽ 1 അമർത്തുക, ഇല്ലെങ്കിൽ 2 അമർത്തുക"
    const val DEF_R1 = "നന്ദി! നാളെ രാവിലെ ഡെലിവറിക്ക് നിങ്ങളുടെ പേര് രേഖപ്പെടുത്തിയിരിക്കുന്നു."
    const val DEF_R2 = "ഓക്കേ. നാളെ വരാത്തതിന്റെ കാരണം എന്താണെന്ന് ഇപ്പോൾ തന്നെ ഒരു വോയിസ് മെസ്സേജ് ആയി അയക്കുക."

    fun prefs(c: Context) = c.getSharedPreferences("wabot", Context.MODE_PRIVATE)

    fun get(c: Context, k: String, d: String = ""): String = prefs(c).getString(k, d) ?: d

    fun put(c: Context, k: String, v: String) {
        prefs(c).edit().putString(k, v).apply()
    }

    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    @Synchronized
    fun addEntry(c: Context, sender: String, reply: String) {
        val arr = JSONArray(get(c, "log", "[]"))
        val out = JSONArray()
        val t = today()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("d") == t) out.put(o)
        }
        out.put(
            JSONObject().put("d", t).put("s", sender).put("r", reply)
                .put("t", SimpleDateFormat("hh:mm a", Locale.US).format(Date()))
        )
        put(c, "log", out.toString())
    }

    fun todayEntries(c: Context): List<JSONObject> {
        val arr = JSONArray(get(c, "log", "[]"))
        val t = today()
        val list = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("d") == t) list.add(o)
        }
        return list
    }

    fun lastReply(c: Context, sender: String): String? =
        todayEntries(c).lastOrNull { it.getString("s") == sender }?.getString("r")
}
