package com.cyrx.timelock

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.cyrx.timelock.Ui.button
import com.cyrx.timelock.Ui.card
import com.cyrx.timelock.Ui.column
import com.cyrx.timelock.Ui.text

/** Setup + settings screen. */
class MainActivity : Activity() {

    private lateinit var p: Prefs
    private val checks = LinkedHashMap<String, CheckBox>()
    private val labelOf = HashMap<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Prefs(this)
        Notifier.ensureChannel(this)
        if (!Notifier.allowed(this) && !p.askedNotif) askNotifications()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun accessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val cn = ComponentName(this, GuardService::class.java)
        return enabled.split(':').any {
            it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true)
        }
    }

    private fun adminComponent() = ComponentName(this, AdminReceiver::class.java)
    private fun dpm() = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private fun adminOn() = dpm().isAdminActive(adminComponent())
    private fun batteryOk() = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    @SuppressLint("BatteryLife")
    private fun render() {
        val col = column()
        val enforcing = p.enforcing()

        col.addView(text("TimeLock", 30f, bold = true))
        col.addView(text("A daily time limit for the apps that eat your day.", 14f, Ui.MUTED))

        // ---- Today ----
        val today = card()
        today.addView(text("Today", 13f, Ui.MUTED))
        val status = when {
            !p.setupDone -> "Not started yet"
            p.decision == "ON" -> "ON 🔒"
            p.decision == "OFF" -> "OFF (free day)"
            else -> "Waiting for today's answer (apps locked until you answer)"
        }
        today.addView(text(status, 20f, bold = true))
        val usedMin = p.usedMs / 60_000
        val usedSec = (p.usedMs / 1000) % 60
        today.addView(text("Used: ${usedMin}m ${usedSec}s of ${p.limitMin}m  •  ${if (p.isWeekend()) "Weekend" else "Weekday"}", 15f, Ui.MUTED))
        if (p.setupDone && p.decision == "") {
            today.addView(button("Answer today's question") {
                startActivity(Intent(this, DecisionActivity::class.java))
            })
        }
        col.addView(today)

        // ---- Permissions ----
        val perms = card()
        perms.addView(text("Setup", 13f, Ui.MUTED))
        val acc = accessibilityOn()
        if (acc) perms.addView(text("✅ 1. Tracking service is on", 15f))
        else {
            perms.addView(text(
                "1. Turn on the TimeLock service in Accessibility.\n" +
                    "If it's greyed out (Android 13+): open Settings › Apps › TimeLock › ⋮ menu › \"Allow restricted settings\", then try again.",
                14f, Ui.MUTED
            ))
            perms.addView(button("Open Accessibility settings") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        }
        if (adminOn()) perms.addView(text("✅ 2. Uninstall protection is on", 15f))
        else perms.addView(button("2. Turn on uninstall protection") {
            startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent())
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_desc)))
        })
        if (batteryOk()) perms.addView(text("✅ 3. Allowed to run in background", 15f))
        else perms.addView(button("3. Allow running in background") {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })
        if (Notifier.allowed(this)) {
            perms.addView(text("✅ 4. Notifications are on", 15f))
            perms.addView(button("Send a test notification", Ui.CARD) { Notifier.test(this) })
        } else perms.addView(button("4. Turn on notifications") { askNotifications() })
        perms.addView(text(
            "Xiaomi / Redmi / Vivo / Oppo / Infinix / Tecno: also turn on \"Autostart\" for TimeLock and set Battery to \"No restrictions\".",
            13f, Ui.MUTED
        ))
        col.addView(perms)

        // ---- Limit ----
        val lim = card()
        lim.addView(text("Daily limit (minutes, all selected apps combined)", 13f, Ui.MUTED))
        val limitInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(p.limitMin.toString())
            setTextColor(Color.WHITE)
            textSize = 20f
        }
        lim.addView(limitInput)
        if (enforcing) lim.addView(text("Today is ON: you can only lower the limit, not raise it.", 13f, Ui.MUTED))
        col.addView(lim)

        // ---- Apps ----
        val appsCard = card()
        appsCard.addView(text("Apps to limit", 13f, Ui.MUTED))
        if (enforcing) appsCard.addView(text("Today is ON: you can add apps, but not remove them.", 13f, Ui.MUTED))
        val search = EditText(this).apply {
            hint = "Search apps"
            setTextColor(Color.WHITE)
            setHintTextColor(Ui.MUTED)
        }
        appsCard.addView(search)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        appsCard.addView(list)
        loadApps(list, enforcing)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                checks.forEach { (pkg, cb) ->
                    cb.visibility = if (q.isEmpty() || labelOf[pkg].orEmpty().lowercase().contains(q)) View.VISIBLE else View.GONE
                }
            }
        })
        col.addView(appsCard)

        // ---- Save ----
        col.addView(button(if (p.setupDone) "Save" else "Save & start TimeLock") {
            save(limitInput.text.toString(), enforcing)
        })

        // ---- Stop / uninstall path ----
        val stop = card()
        if (p.setupDone && p.decision == "OFF") {
            stop.addView(text("Want to remove TimeLock? Today is OFF, so you can.", 14f, Ui.MUTED))
            stop.addView(button("Stop TimeLock completely", Ui.DANGER) {
                AlertDialog.Builder(this)
                    .setTitle("Stop TimeLock?")
                    .setMessage("This turns off all limits and uninstall protection. You can then uninstall TimeLock normally.")
                    .setPositiveButton("Stop") { _, _ ->
                        p.setupDone = false
                        if (adminOn()) dpm().removeActiveAdmin(adminComponent())
                        Toast.makeText(this, "TimeLock stopped", Toast.LENGTH_SHORT).show()
                        render()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            })
        } else if (p.setupDone) {
            stop.addView(text(
                "Uninstalling is blocked while TimeLock is ON. To remove it, choose OFF in a morning prompt, then come back here.",
                14f, Ui.MUTED
            ))
        } else {
            stop.addView(text("Pick your apps and limit, finish the setup steps, then tap Start.", 14f, Ui.MUTED))
        }
        col.addView(stop)

        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col) })
    }

    private fun loadApps(list: LinearLayout, enforcing: Boolean) {
        checks.clear(); labelOf.clear()
        val pm = packageManager
        val current = p.limited
        val firstRun = !p.setupDone && current.isEmpty()
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName }
            .sortedWith(compareBy<Pair<String, String>>({ it.first !in current }, { it.second.lowercase() }))

        for ((pkg, label) in apps) {
            labelOf[pkg] = label
            val cb = CheckBox(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 16f
                isChecked = pkg in current || (firstRun && pkg == "com.instagram.android")
                if (enforcing && pkg in current) { isEnabled = false; alpha = 0.7f }
            }
            checks[pkg] = cb
            list.addView(cb)
        }
    }

    private fun save(limitText: String, enforcing: Boolean) {
        val newLimit = limitText.toIntOrNull()
        if (newLimit == null || newLimit < 1 || newLimit > 600) {
            toast("Enter a limit between 1 and 600 minutes"); return
        }
        val selected = checks.filterValues { it.isChecked }.keys.toMutableSet()

        if (enforcing) {
            if (newLimit > p.limitMin) { toast("Today is ON: you can't raise the limit"); return }
            selected.addAll(p.limited) // can never remove on an ON day
        }
        if (selected.isEmpty()) { toast("Select at least one app"); return }
        if (!p.setupDone && !accessibilityOn()) { toast("Finish step 1 (Accessibility) first"); return }

        p.limited = selected
        val names = selected.mapNotNull { labelOf[it] }.toMutableSet()
        if (enforcing) names.addAll(p.labels)
        p.labels = names
        p.limitMin = newLimit

        if (!p.setupDone) {
            p.setupDone = true
            toast("TimeLock started")
            if (p.decision == "") startActivity(Intent(this, DecisionActivity::class.java))
        } else toast("Saved")
        render()
    }

    private fun askNotifications() {
        Notifier.ensureChannel(this)
        val granted = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !p.askedNotif) {
            p.askedNotif = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
            return
        }
        // Already denied once (or blocked in settings): Android won't ask again, so open the app's notification settings.
        try {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) {
            if (Notifier.allowed(this)) Notifier.test(this)
            render()
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
