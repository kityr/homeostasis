package dev.kityr.homeostasis

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.ScrollView
import android.widget.TextView

class PermissionsRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply {
            setPadding(48, 48, 48, 48)
            textSize = 16.0f
            gravity = Gravity.START
            setTextColor(0xFFE6E6E1.toInt())
            setText(R.string.health_rationale)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF121210.toInt())
            addView(text)
        }
        setContentView(scroll)
    }
}
