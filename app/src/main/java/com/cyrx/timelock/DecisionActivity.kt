package com.cyrx.timelock

import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import com.cyrx.timelock.Ui.button
import com.cyrx.timelock.Ui.card
import com.cyrx.timelock.Ui.column
import com.cyrx.timelock.Ui.goHome
import com.cyrx.timelock.Ui.text

/**
 * The once-a-day question, shown on the first unlock after midnight.
 * Weekend: OFF is one tap. Weekday: OFF needs you to type a sentence (friction on purpose).
 * Until you answer, the selected apps stay locked.
 */
class DecisionActivity : Activity() {

    companion object {
        const val PHRASE = "I am choosing distraction over my goals today"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Prefs(this)
        if (!p.setupDone || p.decision != "") { finish(); return }

        val weekend = p.isWeekend()
        val col = column(24)

        col.addView(text("New day", 14f, Ui.MUTED))
        col.addView(text("Keep TimeLock ON today?", 26f, bold = true))

        val info = card()
        info.addView(text(
            "ON: your selected apps get ${p.limitMin} minutes total today, then they lock until midnight. " +
                "Uninstalling them (or TimeLock) is blocked.",
            15f
        ))
        info.addView(text(
            if (weekend) "It's the weekend. You can unlock everything today if you want."
            else "It's a weekday. Turning it off takes a bit of effort, on purpose.",
            15f, Ui.MUTED
        ))
        col.addView(info)

        col.addView(button("Keep ON") {
            p.decide(true); Notifier.cancelDecision(this)
            Toast.makeText(this, "TimeLock is ON for today", Toast.LENGTH_SHORT).show()
            finish()
        })

        if (weekend) {
            col.addView(button("Unlock everything today", Ui.CARD) {
                p.decide(false); Notifier.cancelDecision(this)
                Toast.makeText(this, "Free day. Enjoy your weekend.", Toast.LENGTH_SHORT).show()
                finish()
            })
        } else {
            val box = card().apply { visibility = View.GONE }
            box.addView(text("To turn it off today, type exactly:", 14f, Ui.MUTED))
            box.addView(text(PHRASE, 16f, bold = true))
            val input = EditText(this).apply {
                hint = "Type the sentence here"
                setTextColor(android.graphics.Color.WHITE)
                setHintTextColor(Ui.MUTED)
            }
            box.addView(input)
            val confirm = button("Turn OFF for today", Ui.DANGER) {
                p.decide(false); Notifier.cancelDecision(this)
                Toast.makeText(this, "TimeLock is OFF for today", Toast.LENGTH_SHORT).show()
                finish()
            }.apply { isEnabled = false; alpha = 0.4f }
            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val ok = s.toString().trim().equals(PHRASE, ignoreCase = true)
                    confirm.isEnabled = ok
                    confirm.alpha = if (ok) 1f else 0.4f
                }
            })
            box.addView(confirm)

            col.addView(button("Turn OFF today", Ui.CARD) {
                box.visibility = View.VISIBLE
            })
            col.addView(box)
        }

        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col) })
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Leaving without deciding keeps the apps locked; the question comes back when you open one.
        goHome()
        finish()
    }
}
