package com.cyrx.timelock

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * All state lives here. A "day" runs from midnight to midnight.
 * decision: ""    = not decided yet today (treated as ON, apps stay locked until you decide)
 *           "ON"  = limit active, uninstall blocked
 *           "OFF" = free day, nothing enforced, uninstall allowed
 */
class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("timelock", Context.MODE_PRIVATE)

    var limited: Set<String>
        get() = HashSet(sp.getStringSet("limited", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("limited", HashSet(v)).apply() }

    /** Display names of the limited apps; used to recognise their uninstall screens. */
    var labels: Set<String>
        get() = HashSet(sp.getStringSet("labels", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("labels", HashSet(v)).apply() }

    var limitMin: Int
        get() = sp.getInt("limitMin", 30)
        set(v) { sp.edit().putInt("limitMin", v).apply() }

    var askedNotif: Boolean
        get() = sp.getBoolean("askedNotif", false)
        set(v) { sp.edit().putBoolean("askedNotif", v).apply() }

    var setupDone: Boolean
        get() = sp.getBoolean("setupDone", false)
        set(v) { sp.edit().putBoolean("setupDone", v).apply() }

    val limitMs: Long get() = limitMin * 60_000L

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun isWeekend(): Boolean {
        val d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY
    }

    /** Resets usage and the daily decision when a new day starts. */
    fun ensureDay() {
        val t = today()
        if (sp.getString("day", "") != t) {
            sp.edit().putString("day", t).putString("decision", "").putLong("usedMs", 0L).putInt("notified", 0).commit()
        }
    }

    val decision: String
        get() { ensureDay(); return sp.getString("decision", "") ?: "" }

    fun decide(on: Boolean) {
        ensureDay()
        sp.edit().putString("decision", if (on) "ON" else "OFF").commit()
    }

    val usedMs: Long
        get() { ensureDay(); return sp.getLong("usedMs", 0L) }

    fun addUsed(ms: Long) {
        ensureDay()
        sp.edit().putLong("usedMs", sp.getLong("usedMs", 0L) + ms).apply()
    }

    /** Which time alerts were already sent today: 0 none, 1 = 5-min, 2 = 1-min, 3 = time's up. */
    var notified: Int
        get() { ensureDay(); return sp.getInt("notified", 0) }
        set(v) { sp.edit().putInt("notified", v).apply() }

    /** True when rules are being enforced right now (undecided counts as ON). */
    fun enforcing(): Boolean = setupDone && decision != "OFF"
}
