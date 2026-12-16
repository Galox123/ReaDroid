package com.readroid.catalogplus

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var preferences: SharedPreferences
    private var screen = "dashboard"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("readroid_lab", Context.MODE_PRIVATE)
        draw()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun draw() {
        val dark = preferences.getBoolean("dark", false)
        val ink = if (dark) Color.WHITE else Color.BLACK
        val background = if (dark) Color.rgb(16, 20, 24) else Color.WHITE
        window.statusBarColor = background
        window.navigationBarColor = background
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            setBackgroundColor(background)
            fitsSystemWindows = true
        }
        setContentView(root)
        fun text(value: String, size: Float) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(ink)
            gravity = Gravity.CENTER
        }
        fun button(value: String, action: () -> Unit) =
            Button(this).apply {
                text = value
                isAllCaps = false
                setOnClickListener { action() }
            }
        fun addView(view: android.view.View) {
            root.addView(view, LinearLayout.LayoutParams(-1, dp(60)))
        }
        if (screen == "dashboard") {
            addView(text("Painel de ensaio", 24f))
            val count = preferences.getInt("count", 0)
            addView(text("Contagem: " + count, 26f))
            addView(button("Incrementar") {
                preferences.edit().putInt("count", count + 1).commit()
                draw()
            })
            addView(button("Preferências") {
                screen = "settings"
                draw()
            })
        } else {
            addView(text("Aparência", 24f))
            val switch = Switch(this).apply {
                text = "Tema escuro"
                contentDescription = "Tema escuro"
                setTextColor(ink)
                isChecked = dark
                setOnCheckedChangeListener { _, checked ->
                    preferences.edit().putBoolean("dark", checked).commit()
                    draw()
                }
            }
            addView(switch)
            addView(button("Voltar ao painel") {
                screen = "dashboard"
                draw()
            })
        }
    }
}
