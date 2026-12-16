package com.readroid.catalogpilot

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray

class MainActivity : Activity() {
    private lateinit var preferences: SharedPreferences
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun panel(color: Int, radius: Int = 16): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun label(value: String, size: Float, color: Int = Color.rgb(27, 46, 48)): TextView =
        TextView(this).apply { text = value; textSize = size; setTextColor(color) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("readroid_local_records_v1", Context.MODE_PRIVATE)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.rgb(242, 247, 246)
        window.navigationBarColor = Color.rgb(242, 247, 246)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(dp(20), dp(20), dp(20), dp(16))
            setBackgroundColor(Color.rgb(242, 247, 246))
        }
        setContentView(root)
        val heading = label("A minha coleção", 27f)
        heading.setTypeface(null, Typeface.BOLD)
        root.addView(heading)
        root.addView(label("Dados guardados neste dispositivo", 14f))
        val field = EditText(this).apply {
            hint = "Novo título"
            contentDescription = "Novo título"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
            filters = arrayOf<InputFilter>(InputFilter.LengthFilter(240))
            setTextColor(Color.rgb(27, 46, 48))
            setHintTextColor(Color.rgb(82, 103, 104))
            background = panel(Color.WHITE, 12)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        root.addView(field, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(18) })
        val save = Button(this).apply {
            text = "Guardar título"
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(26, 105, 99))
        }
        root.addView(save, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(6) })
        val count = label("Registos guardados", 16f).apply {
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(count, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        val entries = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(entries) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val values = ArrayList<String>()
        val data = try { JSONArray(preferences.getString("records", "[]") ?: "[]") }
                   catch (_: Exception) { JSONArray() }
        for (i in 0 until data.length()) {
            val item = data.optString(i, "")
            if (item.isNotBlank()) values.add(item)
        }
        fun render() {
            entries.removeAllViews()
            count.text = "Registos guardados (" + values.size + ")"
            if (values.isEmpty()) entries.addView(label("Ainda não existem registos", 15f))
            for (item in values.asReversed()) {
                val row = label(item, 17f).apply {
                    background = panel(Color.WHITE, 12)
                    setPadding(dp(16), dp(15), dp(16), dp(15))
                }
                entries.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            }
        }
        save.setOnClickListener {
            val value = field.text.toString().trim()
            if (value.isBlank()) return@setOnClickListener
            if (values.size >= 1000) {
                Toast.makeText(this, "Limite de registos atingido", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val updated = ArrayList(values)
            updated.add(value)
            val payload = JSONArray()
            updated.forEach { payload.put(it) }
            if (preferences.edit().putString("records", payload.toString()).commit()) {
                values.add(value)
                field.setText("")
                field.clearFocus()
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(field.windowToken, 0)
                render()
            } else Toast.makeText(this, "Não foi possível guardar", Toast.LENGTH_SHORT).show()
        }
        root.isFocusableInTouchMode = true
        root.requestFocus()
        render()
    }
}
