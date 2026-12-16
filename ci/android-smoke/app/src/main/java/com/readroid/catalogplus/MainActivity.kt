package com.readroid.catalogplus

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.util.UUID

class MainActivity : Activity() {
    data class Record(val id: String, val value: String)
    private lateinit var preferences: SharedPreferences
    private lateinit var entries: LinearLayout
    private lateinit var editor: EditText
    private lateinit var search: EditText
    private lateinit var status: TextView
    private val values = ArrayList<Record>()
    private var editingId: String? = null
    private val ink = Color.rgb(27,46,48)
    private val accent = Color.rgb(26,105,99)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun panel(color: Int, radius: Int = 12): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun label(value: String, size: Float): TextView =
        TextView(this).apply { text = value; textSize = size; setTextColor(ink) }
    private fun button(value: String, color: Int = accent): Button =
        Button(this).apply { text = value; isAllCaps = false; setTextColor(Color.WHITE); backgroundTintList = ColorStateList.valueOf(color) }
    private fun input(value: String): EditText =
        EditText(this).apply {
            hint = value; contentDescription = value
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true); filters = arrayOf<InputFilter>(InputFilter.LengthFilter(240))
            setTextColor(ink); setHintTextColor(Color.rgb(81,100,101))
            background = panel(Color.WHITE); setPadding(dp(12), dp(8), dp(12), dp(8))
        }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("readroid_records_crud_v1", Context.MODE_PRIVATE)
        val data = try { JSONArray(preferences.getString("records", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val value = item.optString("value")
            if (id.isNotBlank() && value.isNotBlank()) values.add(Record(id,value))
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.rgb(242,247,246)
        window.navigationBarColor = Color.rgb(242,247,246)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true
            setPadding(dp(16),dp(10),dp(16),dp(8)); setBackgroundColor(Color.rgb(242,247,246))
            isFocusableInTouchMode = true
        }
        setContentView(root)
        root.addView(label("A minha coleção", 24f).apply { setTypeface(null, Typeface.BOLD) })
        status = label("Adicionar registo", 13f)
        root.addView(status)
        editor = input("Novo título")
        root.addView(editor,LinearLayout.LayoutParams(-1, dp(46)))
        val save = button("Guardar título")
        root.addView(save,LinearLayout.LayoutParams(-1,dp(48)))
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        search = input("Pesquisar registos")
        searchRow.addView(search,LinearLayout.LayoutParams(0,dp(48),1f))
        val clear = button("Limpar pesquisa",Color.rgb(69,96,98))
        searchRow.addView(clear,LinearLayout.LayoutParams(-2,dp(48)).apply { leftMargin=dp(4) })
        root.addView(searchRow,LinearLayout.LayoutParams(-1,-2))
        entries = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(entries) },LinearLayout.LayoutParams(-1,0,1f))
        search.addTextChangedListener(object: TextWatcher {
            override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int) {}
            override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int) {}
            override fun afterTextChanged(s: Editable?) { render() }
        })
        clear.setOnClickListener {
            search.setText(""); search.clearFocus(); hideKeyboard(search); render()
        }
        save.setOnClickListener {
            val value=editor.text.toString().trim()
            if (value.isBlank()) return@setOnClickListener
            val id=editingId
            val updated=ArrayList(values)
            if (id==null) {
                if (values.size>=1000) { showError("Limite de registos atingido"); return@setOnClickListener }
                updated.add(Record(UUID.randomUUID().toString(),value))
            } else {
                val index=updated.indexOfFirst { it.id==id }
                if (index<0) { editingId=null; showError("Registo já não existe"); return@setOnClickListener }
                updated[index]=Record(id,value)
            }
            if (commit(updated)) {
                editingId=null; editor.setText(""); editor.clearFocus(); hideKeyboard(editor)
                status.text="Adicionar registo"; render()
            }
        }
        root.requestFocus()
        render()
    }
    private fun hideKeyboard(view: View) {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(view.windowToken,0)
    }
    private fun showError(message: String) {
        Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
    }
    private fun commit(updated: List<Record>): Boolean {
        val payload=JSONArray()
        updated.forEach { item ->
            val obj=org.json.JSONObject()
            obj.put("id",item.id); obj.put("value",item.value); payload.put(obj)
        }
        if (!preferences.edit().putString("records",payload.toString()).commit()) {
            showError("Não foi possível guardar");return false
        }
        values.clear(); values.addAll(updated); return true
    }
    private fun render() {
        entries.removeAllViews()
        val query=search.text.toString().trim()
        val visible=values.asReversed().filter { query.isEmpty() || it.value.contains(query,ignoreCase=true) }
        if (visible.isEmpty()) entries.addView(label("Nenhum registo encontrado",15f))
        for (item in visible) {
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL; background=panel(Color.WHITE);setPadding(dp(8),dp(4),dp(8),dp(4))
            }
            row.addView(label(item.value,17f))
            val actions=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
            val edit=button("Editar",Color.rgb(69,96,98)).apply { contentDescription="Editar "+item.value }
            val delete=button("Eliminar",Color.rgb(134,58,58)).apply { contentDescription="Eliminar "+item.value }
            actions.addView(edit,LinearLayout.LayoutParams(0,dp(44),1f))
            actions.addView(delete,LinearLayout.LayoutParams(0,dp(44),1f).apply { leftMargin=dp(4) })
            row.addView(actions)
            entries.addView(row,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4) })
            edit.setOnClickListener {
                editingId=item.id;status.text="A editar: "+item.value
                editor.setText("");editor.requestFocus()
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT)
            }
            delete.setOnClickListener {
                val confirmation = AlertDialog.Builder(this).setTitle("Remover este registo?")
                    .setMessage(item.value).setNegativeButton("Cancelar",null)
                    .setPositiveButton("Confirmar eliminação") { _,_ ->
                        if (commit(values.filterNot { it.id==item.id })) {
                            if (editingId==item.id) { editingId=null;editor.setText("");status.text="Adicionar registo" }
                            render()
                        }
                    }.create()
                confirmation.show()
                confirmation.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                    isAllCaps = false
                    text = "Confirmar eliminação"
                    contentDescription = "Confirmar eliminação"
                }
            }
        }
    }
}
