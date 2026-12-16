package com.readroid.lumenreader

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    data class Story(val id: String, val title: String, val genre: String, val subtitle: String, val pages: List<String>, val color: Int)

    private val stories = listOf(
        Story("nebula", "Nebula de Vidro", "Ficção científica", "Uma cartógrafa descobre um céu por detrás de um espelho.",
            listOf("Uma luz acordou no vidro.", "O mapa revelou outro céu.", "A cartógrafa traçou o caminho de regresso."), Color.rgb(88, 123, 181)),
        Story("farol", "Farol de Sal", "Aventura", "A maré guarda o segredo de um farol abandonado.",
            listOf("O farol ouviu o vento.", "A maré deixou uma pequena chave.", "A porta abriu para um jardim de sal."), Color.rgb(186, 121, 71)),
        Story("nuvens", "Cidade das Nuvens", "Fantasia", "Uma cidade flutuante recebe uma mensagem da Terra.",
            listOf("A manhã chegou sem chão.", "Uma carta pousou na ponte.", "A cidade desceu para ouvir o mar."), Color.rgb(87, 153, 135))
    )
    private lateinit var preferences: SharedPreferences
    private var screen = "library"
    private var selected = "nebula"
    private var origin = "catalog"
    private var query = ""
    private var dark = false
    private var bg = Color.WHITE
    private var ink = Color.BLACK
    private var surface = Color.WHITE
    private var muted = Color.GRAY
    private var accent = Color.rgb(28, 102, 95)
    private var mutedAccent = Color.WHITE
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("lumen_reader", Context.MODE_PRIVATE)
        draw()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun chosen(): Story = stories.first { it.id == selected }
    private fun favorites(): Set<String> = preferences.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
    private fun history(): List<String> = (preferences.getString("history", "") ?: "").split(",").filter { id -> stories.any { it.id == id } }
    private fun page(story: Story): Int = preferences.getInt("page_" + story.id, 0).coerceIn(0, story.pages.lastIndex)

    private fun visit(story: Story, position: Int) {
        val ordered = listOf(story.id) + history().filter { it != story.id }
        preferences.edit().putString("history", ordered.joinToString(","))
            .putInt("page_" + story.id, position.coerceIn(0, story.pages.lastIndex)).apply()
    }

    private fun round(color: Int, radius: Int = 16): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(value: String, size: Float, color: Int = ink, bold: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun action(value: String, primary: Boolean = false, listener: () -> Unit): Button = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 14f
        setTextColor(if (primary) Color.WHITE else ink)
        background = round(if (primary) accent else surface, 14)
        minHeight = dp(44)
        minimumHeight = 0
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { listener() }
    }

    private fun add(view: View, height: Int = -2, margin: Int = 8, parent: LinearLayout = body) {
        parent.addView(view, LinearLayout.LayoutParams(-1, if (height < 0) height else dp(height)).apply {
            bottomMargin = dp(margin)
        })
    }

    private fun navigate(where: String) {
        screen = where
        if (where == "catalog") query = ""
        draw()
    }

    private fun detail(story: Story) {
        selected = story.id
        origin = screen
        screen = "detail"
        draw()
    }

    private fun bookRow(story: Story, parent: LinearLayout, includeProgress: Boolean = false, resume: Boolean = false) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(surface)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val heading = action(story.title, false) {
            if (resume) {
                selected = story.id
                origin = "history"
                visit(story, page(story))
                screen = "reader"
                draw()
            } else detail(story)
        }
        heading.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        heading.setPadding(dp(4), 0, dp(4), 0)
        heading.textSize = 17f
        heading.setTypeface(heading.typeface, Typeface.BOLD)
        add(heading, 42, 0, card)
        val info = if (includeProgress) "Página " + (page(story) + 1) + " de " + story.pages.size else story.genre + " · " + story.pages.size + " páginas"
        add(label(info, 13f, muted), 26, 0, card)
        add(card, -2, 8, parent)
    }

    private fun draw() {
        dark = preferences.getBoolean("dark", false)
        bg = if (dark) Color.rgb(18, 24, 34) else Color.rgb(248, 249, 246)
        ink = if (dark) Color.rgb(235, 239, 244) else Color.rgb(26, 37, 45)
        surface = if (dark) Color.rgb(36, 44, 58) else Color.rgb(233, 239, 234)
        muted = if (dark) Color.rgb(169, 181, 193) else Color.rgb(79, 97, 101)
        accent = if (dark) Color.rgb(41, 118, 112) else Color.rgb(22, 107, 96)
        mutedAccent = if (dark) Color.rgb(125, 220, 198) else accent
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 30) {
            window.decorView.windowInsetsController?.setSystemBarsAppearance(
                if (dark) 0 else android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            fitsSystemWindows = true
        }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 35) {
            root.fitsSystemWindows = false
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                view.setPadding(dp(18) + bars.left, dp(12) + bars.top, dp(18) + bars.right, dp(12) + maxOf(bars.bottom, ime.bottom))
                insets
            }
            root.requestApplyInsets()
        }
        val brand = label("LUMEN", 15f, mutedAccent, true).apply { letterSpacing = 0.18f }
        root.addView(brand, LinearLayout.LayoutParams(-1, dp(30)))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body, android.widget.FrameLayout.LayoutParams(-1, -2))
        when (screen) {
            "library" -> renderLibrary()
            "catalog" -> renderCatalog()
            "history" -> renderHistory()
            "settings" -> renderSettings()
            "detail" -> renderDetail()
            "reader" -> renderReader()
        }
        if (screen != "reader") {
            val nav = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            }
            val items = listOf("library" to "Biblioteca", "catalog" to "Catálogo", "history" to "Histórico", "settings" to "Definições")
            for ((key, title) in items) {
                val view = action(title, screen == key) { navigate(key) }
                view.textSize = 11f
                view.setPadding(dp(2), dp(4), dp(2), dp(4))
                nav.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(3) })
            }
            root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun heading(title: String, subtitle: String) {
        add(label(title, 27f, ink, true), 44, 0)
        add(label(subtitle, 14f, muted), -2, 16)
    }

    private fun renderLibrary() {
        heading("A tua coleção", "As histórias que escolheste guardar.")
        val books = stories.filter { favorites().contains(it.id) }
        if (books.isEmpty()) {
            add(label("Sem favoritos", 20f, ink, true), 60)
            add(action("Descobrir catálogo", true) { navigate("catalog") }, 52)
        } else books.forEach { bookRow(it, body, true) }
    }

    private fun renderCatalog() {
        heading("Descobre histórias", "Três histórias originais, disponíveis offline.")
        val field = EditText(this).apply {
            setSingleLine()
            hint = "Pesquisar por título ou género"
            contentDescription = "Pesquisar títulos"
            setTextColor(ink)
            setHintTextColor(muted)
            setText(query)
            background = round(surface)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        add(field, 52)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        add(action("Pesquisar", true) {
            query = field.text.toString().trim()
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(field.windowToken, 0)
            field.clearFocus()
            catalogResults(list)
        }, 44)
        add(list, -2)
        catalogResults(list)
    }

    private fun catalogResults(list: LinearLayout) {
        list.removeAllViews()
        val found = stories.filter { it.title.contains(query, true) || it.genre.contains(query, true) }
        if (found.isEmpty()) add(label("Nenhum resultado", 18f, muted), 64, 0, list)
        else found.forEach { bookRow(it, list) }
    }

    private fun renderHistory() {
        heading("Continua de onde paraste", "A tua última página fica guardada.")
        val ids = history()
        if (ids.isEmpty()) add(label("Ainda não existem leituras", 18f, muted), 64)
        else ids.mapNotNull { id -> stories.find { it.id == id } }.forEach { bookRow(it, body, true, true) }
    }

    private fun renderSettings() {
        heading("Aparência e leitura", "Personaliza o teu espaço.")
        val toggle = Switch(this).apply {
            text = "Tema escuro"
            contentDescription = "Tema escuro"
            setTextColor(ink)
            isChecked = dark
            setPadding(dp(12), 0, dp(12), 0)
            background = round(surface)
            setOnCheckedChangeListener { _, checked ->
                preferences.edit().putBoolean("dark", checked).apply()
                draw()
            }
        }
        add(toggle, 60)
        add(label("As preferências e o progresso são guardados neste dispositivo.", 14f, muted), -2)
    }

    private fun renderDetail() {
        val s = chosen()
        heading(s.title, s.genre + " · " + s.pages.size + " páginas")
        add(Panel(s.color, 0), 180)
        add(label(s.subtitle, 16f, muted), -2, 15)
        val stored = favorites().contains(s.id)
        add(action(if (stored) "Remover da biblioteca" else "Guardar na biblioteca") {
            val next = favorites().toMutableSet()
            if (stored) next.remove(s.id) else next.add(s.id)
            preferences.edit().putStringSet("favorites", next).apply()
            draw()
        }, 52)
        add(action("Ler história", true) {
            visit(s, page(s))
            screen = "reader"
            draw()
        }, 52)
    }

    private fun renderReader() {
        val s = chosen()
        val pos = page(s)
        val progress = "Página " + (pos + 1) + " de " + s.pages.size
        heading(s.title, progress)
        val panel = Panel(s.color, pos).apply { contentDescription = "Ilustração da página " + (pos + 1) }
        add(panel, 180, 10)
        add(label(s.pages[pos], 19f, ink, true), 54, 8)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((delta, name) in listOf(-1 to "Anterior", 1 to "Seguinte")) {
            val b = action(name, delta == 1) {
                visit(s, pos + delta)
                draw()
            }
            b.isEnabled = pos + delta in s.pages.indices
            if (!b.isEnabled) b.alpha = 0.5f
            controls.addView(b, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(4) })
        }
        add(controls, -2)
        add(action("Fechar leitor") {
            screen = if (origin == "history") "history" else "detail"
            draw()
        }, 46)
    }

    override fun onBackPressed() {
        when (screen) {
            "reader" -> { screen = if (origin == "history") "history" else "detail"; draw() }
            "detail" -> { screen = origin; draw() }
            "library" -> super.onBackPressed()
            else -> navigate("library")
        }
    }

    // Original lightweight illustrations generated from geometric shapes, not third-party assets.
    private inner class Panel(private val hue: Int, private val page: Int) : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w == 0f || h == 0f) return
            paint.color = Color.rgb(20, 33, 54)
            canvas.drawRoundRect(0f, 0f, w, h, dp(16).toFloat(), dp(16).toFloat(), paint)
            paint.color = hue
            canvas.drawCircle(w * (0.25f + 0.23f * page), h * 0.32f, h * 0.19f, paint)
            for (i in 0 until 8) {
                paint.color = if (i % 2 == 0) Color.rgb(224, 235, 244) else hue
                canvas.drawCircle(w * (0.08f + ((i * 13 + page * 7) % 80) / 100f), h * (0.08f + (i % 4) * 0.085f), dp(2).toFloat(), paint)
            }
            val ridge = Path().apply {
                moveTo(0f, h * 0.74f)
                lineTo(w * 0.20f, h * (0.50f + 0.06f * page))
                lineTo(w * 0.45f, h * 0.78f)
                lineTo(w * 0.68f, h * (0.53f - 0.05f * page))
                lineTo(w, h * 0.70f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            paint.color = Color.rgb(40, 61, 78)
            canvas.drawPath(ridge, paint)
            paint.color = hue
            paint.strokeWidth = dp(4).toFloat()
            canvas.drawLine(w * 0.12f, h * 0.91f, w * (0.44f + page * 0.08f), h * 0.64f, paint)
            paint.color = Color.WHITE
            paint.textSize = dp(15).toFloat()
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText("0" + (page + 1), w * 0.86f, h * 0.9f, paint)
        }
    }
}
