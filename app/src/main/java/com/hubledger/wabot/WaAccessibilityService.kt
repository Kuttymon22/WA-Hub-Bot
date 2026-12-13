package com.hubledger.wabot

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WaAccessibilityService : AccessibilityService() {

    private val h = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<String>()
    private val okList = ArrayList<String>()
    private val failList = ArrayList<String>()

    private var message = ""
    private var target = ""
    private var step = 0          // 0 = idle, 1 = ചാറ്റ് തിരയുക, 2 = സെർച്ചിൽ ടൈപ്പ്, 3 = Send അമർത്തുക
    private var searched = false
    private var sendClicks = 0
    private var deadline = 0L

    companion object {
        var instance: WaAccessibilityService? = null

        fun begin(c: Context, msg: String, targets: List<String>) {
            val s = instance
            if (s == null) {
                Store.put(c, "status", "Accessibility ഓൺ അല്ല")
                return
            }
            s.start(msg, targets)
        }
    }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun start(msg: String, targets: List<String>) {
        h.removeCallbacksAndMessages(null)
        message = msg
        queue.clear(); queue.addAll(targets)
        okList.clear(); failList.clear()
        next()
    }

    private fun next() {
        if (queue.isEmpty()) {
            step = 0
            val t = SimpleDateFormat("dd MMM hh:mm a", Locale.US).format(Date())
            Store.put(this, "status", "$t | അയച്ചത്: ${okList.joinToString()} | പരാജയം: ${failList.joinToString()}")
            performGlobalAction(GLOBAL_ACTION_HOME)
            return
        }
        target = queue.removeFirst()
        step = 1; searched = false; sendClicks = 0
        deadline = System.currentTimeMillis() + 40_000

        var started = false
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(i)
                started = true
                break
            } catch (e: Exception) { /* അടുത്ത പാക്കേജ് പരീക്ഷിക്കുക */ }
        }
        if (!started) {
            failList.add(target); step = 0
            h.postDelayed({ next() }, 500)
            return
        }
        h.postDelayed(tick, 2500)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (step == 0) return
            if (System.currentTimeMillis() > deadline) {
                failList.add(target); step = 0
                h.postDelayed({ next() }, 500)
                return
            }
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            if (root != null && pkg != null && pkg.startsWith("com.whatsapp")) doStep(root, pkg)
            if (step != 0) h.postDelayed(this, 1000)
        }
    }

    private fun doStep(root: AccessibilityNodeInfo, pkg: String) {
        when (step) {
            1 -> {
                val t = findTarget(root)
                if (t != null && click(t)) {
                    step = 3
                } else if (!searched) {
                    val s = root.findAccessibilityNodeInfosByViewId("$pkg:id/menuitem_search").firstOrNull()
                        ?: root.findAccessibilityNodeInfosByText("Search").firstOrNull()
                    if (s != null && click(s)) step = 2
                }
            }
            2 -> {
                val e = findEditText(root)
                if (e != null) {
                    val b = Bundle()
                    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, target)
                    e.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
                    searched = true
                    step = 1
                }
            }
            3 -> {
                val s = findSend(root, pkg)
                if (s != null && sendClicks < 2) {
                    click(s)
                    sendClicks++
                } else if (sendClicks >= 1) {
                    okList.add(target); step = 0
                    h.postDelayed({ next() }, 2000)
                }
            }
        }
    }

    private fun click(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        while (x != null) {
            if (x.isClickable && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            x = x.parent
        }
        return false
    }

    private fun findTarget(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        root.findAccessibilityNodeInfosByText(target).firstOrNull {
            it.className?.toString() != "android.widget.EditText" &&
                it.text?.toString()?.trim().equals(target, ignoreCase = true)
        }

    private fun findSend(root: AccessibilityNodeInfo, pkg: String): AccessibilityNodeInfo? {
        root.findAccessibilityNodeInfosByViewId("$pkg:id/send").firstOrNull()?.let { return it }
        for (t in listOf("Send", "അയയ്ക്കുക", "അയയ്‌ക്കുക")) {
            root.findAccessibilityNodeInfosByText(t).firstOrNull {
                it.text?.toString() == t || it.contentDescription?.toString() == t
            }?.let { return it }
        }
        return null
    }

    private fun findEditText(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.className?.toString() == "android.widget.EditText") return n
        for (i in 0 until n.childCount) {
            findEditText(n.getChild(i))?.let { return it }
        }
        return null
    }
}
