package com.cyrx.timelock

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tiny helpers so we don't need XML layouts. */
object Ui {
    const val BG = 0xFF0E1116.toInt()
    const val CARD = 0xFF1A1F27.toInt()
    const val ACCENT = 0xFF4F8CFF.toInt()
    const val DANGER = 0xFFE5484D.toInt()
    const val MUTED = 0xFF9AA4B2.toInt()

    fun Activity.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    fun Activity.column(padding: Int = 20): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(BG)
        setPadding(dp(padding), dp(padding + 12), dp(padding), dp(padding))
    }

    fun Activity.text(t: String, size: Float = 16f, color: Int = Color.WHITE, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(6))
        }

    fun Activity.button(t: String, color: Int = ACCENT, onClick: () -> Unit): Button =
        Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(color); cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setPadding(dp(12), dp(14), dp(12), dp(14))
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
        }

    fun Activity.card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(CARD); cornerRadius = dp(14).toFloat() }
        setPadding(dp(16), dp(12), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) }
    }

    fun Activity.goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
