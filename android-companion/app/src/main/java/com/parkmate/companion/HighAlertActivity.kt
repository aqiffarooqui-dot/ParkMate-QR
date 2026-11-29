package com.parkmate.companion

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class HighAlertActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val title = intent.getStringExtra("title") ?: "Urgent vehicle alert"
        val body = intent.getStringExtra("body") ?: "Someone needs your immediate attention."
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 48, 36, 48)
            setBackgroundColor(Color.rgb(12, 22, 36))
        }
        layout.addView(TextView(this).apply {
            text = "PARKMATE · HIGH PRIORITY"
            setTextColor(Color.rgb(112, 225, 209))
            textSize = 13f
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 30f
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 20)
        })
        layout.addView(TextView(this).apply {
            text = body
            setTextColor(Color.LTGRAY)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 36)
        })
        layout.addView(Button(this).apply {
            text = "I'M CHECKING"
            setOnClickListener { finish() }
        })
        setContentView(layout)
    }
}
