package com.cyrx.timelock

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The engine:
 *  - counts seconds spent in the selected apps (combined) while the screen is on
 *  - sends you home + shows the lock screen once the daily limit is used up
 *  - asks the daily ON/OFF question on the first unlock of a new day
 *  - on ON days, blocks uninstall / force-stop / clear-data screens for the
 *    selected apps and for TimeLock itself, plus the Date & time settings
 */
class GuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private var lastTick = 0L
    private var lastKick = 0L
    private var lastGuard = 0L
    private var lastPrompt = 0L
    private var promptedDay = ""
    private var eventPkg: String? = null
    private var homePkg: String? = null

    private val actionWords = listOf(
        "uninstall", "force stop", "clear storage", "clear data", "clear cache",
        "disable", "deactivate"
    )
    private val timeWords = listOf(
        "date & time", "date and time", "set time", "set date", "automatic date", "set automatically"
    )

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_USER_PRESENT) maybePrompt(force = true)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            try { onTick() } catch (_: Exception) { }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = Prefs(this)
        Notifier.ensureChannel(this)
        lastTick = SystemClock.elapsedRealtime()
        homePkg = try {
            packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
            )?.activityInfo?.packageName
        } catch (_: Exception) { null }

        val f = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(unlockReceiver, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(unlockReceiver, f)

        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        try { unregisterReceiver(unlockReceiver) } catch (_: Exception) { }
        super.onDestroy()
    }

    override fun onInterrupt() {}

    private fun screenUsable(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return pm.isInteractive && !km.isKeyguardLocked
    }

    private fun currentPkg(): String? =
        try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null } ?: eventPkg

    // ---------------- time counting ----------------

    private fun onTick() {
        val now = SystemClock.elapsedRealtime()
        val dt = (now - lastTick).coerceIn(0L, 2000L)
        lastTick = now
        if (!prefs.setupDone || !screenUsable()) return

        // New day started while the phone was in use -> ask once.
        if (prefs.decision == "" && promptedDay != prefs.today()) maybePrompt(force = true)

        val pkg = currentPkg() ?: return
        if (pkg !in prefs.limited) return
        when (prefs.decision) {
            "OFF" -> return
            "" -> { kick(decide = true); return }
        }
        prefs.addUsed(dt)
        checkAlerts()
        if (prefs.usedMs >= prefs.limitMs) kick(decide = false, reason = BlockActivity.REASON_TIME)
    }

    /** Warns at 5 and 1 minute left, and once when the time is up. Each alert fires once per day. */
    private fun checkAlerts() {
        val left = prefs.limitMs - prefs.usedMs
        val sent = prefs.notified
        when {
            left <= 0L -> if (sent < 3) { prefs.notified = 3; Notifier.timeUp(this) }
            left <= 60_000L -> if (sent < 2) { prefs.notified = 2; Notifier.timeLeft(this, 1) }
            left <= 5 * 60_000L && prefs.limitMs > 5 * 60_000L ->
                if (sent < 1) { prefs.notified = 1; Notifier.timeLeft(this, 5) }
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || !::prefs.isInitialized) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return

        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            eventPkg = pkg
            if (prefs.setupDone && pkg in prefs.limited) {
                when {
                    prefs.decision == "OFF" -> {}
                    prefs.decision == "" -> kick(decide = true)
                    prefs.usedMs >= prefs.limitMs -> kick(decide = false, reason = BlockActivity.REASON_TIME)
                }
            }
        }

        if (prefs.enforcing() && isGuardedPkg(pkg)) {
            val now = SystemClock.elapsedRealtime()
            val stateChange = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            if (stateChange || now - lastGuard > 350) {
                lastGuard = now
                guard(pkg)
            }
        }
    }

    // ---------------- uninstall / tamper protection ----------------

    private fun isGuardedPkg(pkg: String): Boolean =
        pkg.contains("packageinstaller") ||
            pkg.contains("settings") ||
            pkg == "com.android.vending" ||
            pkg.contains("securitycenter") ||
            pkg.contains("permissioncontroller") ||
            pkg == homePkg

    private fun guard(pkg: String) {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        val texts = ArrayList<String>()
        collect(root, texts, intArrayOf(700))
        if (texts.isEmpty()) return

        val me = getString(R.string.app_name).lowercase()
        val protectedNames = prefs.labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet() + me

        val exactProtected = texts.any { it in protectedNames }
        val uninstallSentence = texts.any { t -> "uninstall" in t && protectedNames.any { n -> t.contains(n) } }
        val hasAction = texts.any { t -> actionWords.any { t.contains(it) } }

        val block = when {
            // System uninstall/install dialog showing a protected app
            pkg.contains("packageinstaller") -> exactProtected || uninstallSentence
            // Launcher's own uninstall popup (e.g. MIUI): "Uninstall Instagram?"
            pkg == homePkg && !pkg.contains("settings") -> uninstallSentence
            // Settings / Play Store / security apps
            else -> {
                texts.any { it == me } ||                        // any settings page about TimeLock (app info, accessibility, device admin)
                    (exactProtected && hasAction) ||             // app info / Play page of a limited app
                    uninstallSentence ||
                    (pkg.contains("settings") && texts.any { t -> timeWords.any { t.contains(it) } }) // clock tampering
            }
        }
        if (block) kick(decide = false, reason = BlockActivity.REASON_PROTECT)
    }

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<String>, budget: IntArray) {
        if (node == null || budget[0] <= 0) return
        budget[0]--
        node.text?.toString()?.trim()?.lowercase()?.let { if (it.isNotEmpty()) out.add(it) }
        node.contentDescription?.toString()?.trim()?.lowercase()?.let { if (it.isNotEmpty()) out.add(it) }
        for (i in 0 until node.childCount) {
            val child = try { node.getChild(i) } catch (_: Exception) { null }
            collect(child, out, budget)
        }
    }

    // ---------------- actions ----------------

    private fun maybePrompt(force: Boolean) {
        if (!::prefs.isInitialized || !prefs.setupDone || prefs.decision != "") return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPrompt < 5000) return
        if (now - lastPrompt < 1500) return
        lastPrompt = now
        promptedDay = prefs.today()
        Notifier.askDecision(this)
        startActivity(Intent(this, DecisionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun kick(decide: Boolean, reason: String = BlockActivity.REASON_TIME) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastKick < 700) return
        lastKick = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        val i = if (decide) {
            promptedDay = prefs.today()
            Intent(this, DecisionActivity::class.java)
        } else {
            Intent(this, BlockActivity::class.java).putExtra(BlockActivity.EXTRA_REASON, reason)
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        handler.postDelayed({ try { startActivity(i) } catch (_: Exception) { } }, 150)
    }
}
