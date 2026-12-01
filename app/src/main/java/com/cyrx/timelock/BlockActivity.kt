package com.cyrx.timelock

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import com.cyrx.timelock.Ui.button
import com.cyrx.timelock.Ui.column
import com.cyrx.timelock.Ui.goHome
import com.cyrx.timelock.Ui.text

/** Full-screen "locked" page shown when time is up or a protected screen was opened. */
class BlockActivity : Activity() {

    companion object {
        const val EXTRA_REASON = "reason"
        const val REASON_TIME = "time"
        const val REASON_PROTECT = "protect"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val p = Prefs(this)
        val reason = intent.getStringExtra(EXTRA_REASON) ?: REASON_TIME
        val col = column(28).apply { gravity = Gravity.CENTER }

        col.addView(text("🔒", 64f).apply { gravity = Gravity.CENTER })
        if (reason == REASON_PROTECT) {
            col.addView(text("Locked for today", 26f, bold = true).apply { gravity = Gravity.CENTER })
            col.addView(text(
                "TimeLock is ON today, so uninstalling, force-stopping or changing these settings is blocked until midnight.\n\nWant a free day? Choose OFF in tomorrow's first prompt.",
                16f, Ui.MUTED
            ).apply { gravity = Gravity.CENTER })
        } else {
            col.addView(text("Time's up for today", 26f, bold = true).apply { gravity = Gravity.CENTER })
            col.addView(text(
                "You've used your ${p.limitMin} minutes. These apps unlock again after midnight.\n\nThat time is yours now. Spend it on something that moves you forward.",
                16f, Ui.MUTED
            ).apply { gravity = Gravity.CENTER })
        }
        col.addView(button("OK") { goHome(); finish() })
        setContentView(col)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        goHome()
        finish()
    }
}
