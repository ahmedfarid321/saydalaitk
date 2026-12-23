package com.af.pharmacy

import android.app.*
import android.os.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.*
import android.widget.*

class MainActivity : Activity() {
    private var dark = true
    private var teal = 0
    private var ink = 0
    private lateinit var body: LinearLayout
    private var tab = 0
    private var soft = 0
    private var line = 0
    private var page = 0
    private var surface = 0
    private var editing: Med? = null
    private val timer = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            if (tab == 0 && prefs(this@MainActivity).getInt("step", 0) == 2) render()
            timer.postDelayed(this, 60_000)
        }
    }
    override fun onResume() { super.onResume(); timer.post(refresh) }
    override fun onPause() { timer.removeCallbacks(refresh); super.onPause() }

    // name, relation, minutes before, minutes after, conditions needing care
    private val drugs = listOf(
        "Panadol - بانادول|0|0|0|كبد", "Brufen - بروفين|3|0|0|ضغط,قرحة,كلى,قلب,حمل,حامل,ربو",
        "Cataflam - كاتافلام|3|0|0|ضغط,قرحة,كلى,قلب,حمل,حامل,ربو", "Aspocid - أسبوسيد|3|0|0|قرحة,سيولة,ربو,كلى,حمل,حامل",
        "Glucophage - جلوكوفاج|3|0|0|كلى,كبد", "Amaryl - أماريل|2|0|0|كلى,كبد,حمل,حامل", "Concor - كونكور|0|0|0|ربو",
        "Capoten - كابوتين|1|120|60|كلى,حمل,حامل", "Lasix - لازكس|0|0|0|كلى,سكر,نقرس", "Ator - أتور|0|0|0|كبد,حمل,حامل",
        "Eltroxin - التروكسين|1|120|60|قلب", "Nexium - نيكسيوم|1|0|60|", "Controloc - كنترولوك|1|0|30|",
        "Augmentin - أوجمنتين|2|0|0|بنسلين,كبد,كلى", "Flagyl - فلاجيل|3|0|0|كبد,حمل,حامل", "Antinal - أنتينال|0|0|0|"
    ).map { it.split("|") }

    override fun onCreate(state: Bundle?) {
        dark = when (prefs(this).getInt("theme", 0)) {
            1 -> false
            2 -> (resources.configuration.uiMode and 48) == 32
            else -> true
        }
        setTheme(if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        fun pick(night: String, day: String) = Color.parseColor(if (dark) night else day)
        teal = pick("#19F5DC", "#087F76"); ink = pick("#E8FFFB", "#0A2540")
        soft = pick("#10332F", "#E6F6F4"); line = pick("#1C4A44", "#E3E9F1")
        page = pick("#04100F", "#F3F6FA"); surface = pick("#0A1D1B", "#FFFFFF")
        super.onCreate(state)
        window.statusBarColor = page
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        loadMeds(this).forEach { scheduleMed(this, it) }
        render()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun box(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun outlined(color: Int, radius: Int) = box(color, radius).apply { setStroke(dp(1), line) }
    private fun field(v: View) = v.apply { background = outlined(page, 14); setPadding(dp(14), dp(12), dp(14), dp(12)) }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun LinearLayout.put(v: View, top: Int = 10) =
        addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    private fun LinearLayout.text(s: String, size: Float = 16f, color: Int = ink) =
        put(TextView(context).apply { text = s; textSize = size; setTextColor(color) })
    private fun LinearLayout.button(s: String, main: Boolean = true, onClick: (Button) -> Unit) = put(Button(context).apply {
        text = s; isAllCaps = false; textSize = 16f; stateListAnimator = null
        setTextColor(if (!main) teal else if (dark) page else Color.WHITE)
        background = box(if (main) teal else soft, 14)
        setOnClickListener { onClick(this) }
    })
    private fun LinearLayout.card(fill: LinearLayout.() -> Unit) = put(column().apply {
        background = outlined(surface, 22); setPadding(dp(20), dp(12), dp(20), dp(20)); elevation = dp(2).toFloat(); fill()
    }, 14)
    private fun clock(m: Int) = "%d:%02d %s".format((m / 60 + 11) % 12 + 1, m % 60, if (m < 720) "ص" else "م")

    private fun header() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(22))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, if (dark) intArrayOf(surface, soft) else intArrayOf(Color.parseColor("#0A2540"), teal)).apply {
            val r = dp(32).toFloat()
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
        addView(ImageView(context).apply { setImageResource(R.drawable.logo) }, LinearLayout.LayoutParams(dp(60), dp(60)))
        addView(column().apply {
            setPadding(dp(14), 0, dp(14), 0)
            text("صيدليتك", 26f, Color.WHITE)
            (getChildAt(0) as TextView).setShadowLayer(24f, 0f, 0f, Color.parseColor("#19F5DC"))
            put(TextView(context).apply { text = "دواك في ميعاده"; setTextColor(Color.parseColor("#C8FFF6")) }, 0)
        })
    }

    private fun hero(meds: List<Med>) {
        val c = java.util.Calendar.getInstance()
        val now = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        val next = meds.flatMap { m -> m.times.map { m.name to it } }
            .minByOrNull { Math.floorMod(it.second - now, 1440) } ?: return
        val wait = Math.floorMod(next.second - now, 1440)
        body.card {
            text("الجرعة الجاية", 14f, Color.GRAY)
            text(clock(next.second), 36f, teal)
            text(next.first, 18f)
            val hours = if (wait >= 60) "${wait / 60} ساعة و " else ""
            text(if (wait == 0) "دلوقتي" else "بعد $hours${wait % 60} دقيقة", 14f, Color.GRAY)
        }
    }

    private fun render() {
        val step = prefs(this).getInt("step", 0)
        val root = column().apply { setBackgroundColor(page); fitsSystemWindows = true }
        root.addView(header())
        body = column().apply { setPadding(dp(16), 0, dp(16), dp(24)) }
        root.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        when {
            step == 0 -> { body.text("الخطوة ١ من ٢", 14f, teal); health() }
            step == 1 -> { body.text("الخطوة ٢ من ٢", 14f, teal); addMed(); list()
                body.button("خلصت، ادخل التطبيق") { go(2) } }
            else -> {
                when (tab) { 0 -> list(); 1 -> addMed(); 2 -> history(); else -> { health(); themes() } }
                val bar = LinearLayout(this).apply {
                    background = outlined(surface, 24); elevation = dp(8).toFloat()
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                }
                val icons = listOf(R.drawable.ic_meds, R.drawable.ic_add, R.drawable.ic_health, R.drawable.ic_health)
                listOf("أدويتي", "ضيف دوا", "السجل", "حالتي").forEachIndexed { i, s ->
                    bar.addView(TextView(this).apply {
                        text = s; textSize = 13f; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
                        val color = if (i == tab) teal else Color.GRAY
                        setTextColor(color)
                        val icon = getDrawable(icons[i])!!.mutate().apply { setTint(color) }
                        setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null)
                        if (i == tab) background = box(soft, 18)
                        setOnClickListener { tab = i; editing = null; render() }
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                }
                root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(6), dp(12), dp(12)) })
            }
        }
        setContentView(root)
    }

    private fun go(step: Int) { prefs(this).edit().putInt("step", step).apply(); render() }

    private fun health() = body.card {
        text("حالتك الصحية", 20f)
        text("هل بتعاني من أمراض مزمنة؟")
        val no = RadioButton(context).apply { text = "لا"; id = View.generateViewId() }
        val yes = RadioButton(context).apply { text = "نعم"; id = View.generateViewId() }
        val group = RadioGroup(context).apply { addView(no); addView(yes) }
        put(group)
        val what = EditText(context).apply { hint = "إيه هي؟ (ضغط، سكر، حساسية...)"; setText(prefs(context).getString("cond", "")) }
        put(field(what))
        group.setOnCheckedChangeListener { _, id -> what.visibility = if (id == yes.id) View.VISIBLE else View.GONE }
        group.check(if (what.text.isEmpty()) no.id else yes.id)
        what.visibility = if (what.text.isEmpty()) View.GONE else View.VISIBLE
        button("حفظ") {
            prefs(context).edit().putString("cond", if (yes.isChecked) what.text.toString() else "").apply()
            if (prefs(context).getInt("step", 0) == 0) go(1)
            else Toast.makeText(context, "اتحفظت", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addMed() = body.card {
        val old = editing
        text(if (old == null) "ضيف دوا" else "عدّل الدوا", 20f)
        val name = AutoCompleteTextView(context).apply {
            hint = "اسم الدوا"; threshold = 2
            setAdapter(ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, drugs.map { it[0] }))
        }
        put(field(name))
        val times = sortedSetOf<Int>()
        old?.let { times.addAll(it.times) }
        val chips = column()
        fun drawTimes() {
            chips.removeAllViews()
            times.forEach { t -> chips.button("⏰ ${clock(t)}   ✕", false) { times.remove(t); drawTimes() } }
        }
        put(chips, 0)
        button("+ إضافة ميعاد", false) {
            TimePickerDialog(context, { _, h, m -> times.add(h * 60 + m); drawTimes() }, 8, 0, false).show()
        }
        drawTimes()
        text("كرر كل كام ساعة؟ (من أول ميعاد)")
        val hours = listOf(0, 4, 6, 8, 12)
        val every = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item,
                hours.map { if (it == 0) "لا، المواعيد اللي ضفتها بس" else "كل $it ساعات" })
        }
        put(field(every))
        text("علاقته بالأكل (اختياري). لو اخترتها، الميعاد مش إجباري")
        val rel = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item,
                listOf("في ساعة محددة وخلاص", "قبل الأكل", "في نص الأكل", "بعد الأكل"))
        }
        put(field(rel))
        fun number(label: String): EditText {
            text(label)
            return EditText(context).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "0"; put(field(this), 4) }
        }
        val pre = number("متاكلش قبلها بكام دقيقة؟")
        val post = number("متاكلش بعدها بكام دقيقة؟")
        val warn = TextView(context).apply { setTextColor(Color.parseColor("#B8442C")) }
        put(warn)
        name.setOnItemClickListener { _, _, _, _ ->
            val d = drugs.first { it[0] == name.text.toString() }
            rel.setSelection(d[1].toInt()); pre.setText(d[2]); post.setText(d[3])
            val cond = prefs(context).getString("cond", "")!!
            val hit = d[4].split(",").filter { it.isNotEmpty() && it in cond }
            warn.text = if (hit.isEmpty()) "" else "⚠️ محتاج حذر مع: ${hit.joinToString("، ")}. اسأل الدكتور قبل ما تاخده."
        }
        old?.let {
            name.setText(it.name, false); rel.setSelection(it.rel)
            pre.setText(it.pre.toString()); post.setText(it.post.toString())
        }
        button("حفظ الدوا") {
            val n = name.text.toString().trim()
            val h = hours[every.selectedItemPosition]
            if (n.isEmpty() || (times.isEmpty() && (rel.selectedItemPosition == 0 || h > 0))) {
                Toast.makeText(context, "اكتب اسم الدوا وضيف ميعاد", Toast.LENGTH_SHORT).show()
            } else {
                val id = old?.id ?: prefs(context).getInt("nextId", 1)
                if (old == null) prefs(context).edit().putInt("nextId", id + 1).apply()
                val all = if (h == 0) times.toList()
                    else List(24 / h) { (times.first() + it * h * 60) % 1440 }.sorted()
                val m = Med(id, n, all, rel.selectedItemPosition,
                    (pre.text.toString().toIntOrNull() ?: 0).coerceAtMost(720),
                    (post.text.toString().toIntOrNull() ?: 0).coerceAtMost(720))
                old?.let { cancelMed(context, it) }
                saveMeds(context, loadMeds(context).filter { it.id != id } + m); scheduleMed(context, m)
                editing = null; if (old != null) tab = 0
                Toast.makeText(context, "اتحفظ", Toast.LENGTH_SHORT).show()
                render()
            }
        }
    }

    private fun list() {
        val meds = loadMeds(this)
        if (prefs(this).getInt("step", 0) == 2) hero(meds)
        if (meds.isEmpty()) body.text("لسه مضفتش أدوية.", 16f, Color.GRAY)
        meds.forEach { m ->
            body.card {
                text(m.name, 19f)
                m.times.chunked(3).forEach { group ->
                    val row = LinearLayout(context)
                    group.forEach { t ->
                        row.addView(TextView(context).apply {
                            text = clock(t); setTextColor(teal); background = box(soft, 30)
                            setPadding(dp(14), dp(6), dp(14), dp(6))
                        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
                    }
                    put(row, 8)
                }
                text(listOf("في ميعاده", "قبل الأكل", "في نص الأكل", "بعد الأكل")[m.rel], 14f, Color.GRAY)
                if (m.times.isEmpty()) button(listOf("", "عايز آكل", "هاكل دلوقتي", "خلصت أكل")[m.rel]) { eat(m) }
                button("أخدته ✓") {
                    codes(m).forEach { stop(context, it) }; addLog(context, m.name, true)
                    Toast.makeText(context, "اتسجلت", Toast.LENGTH_SHORT).show()
                }
                button("تعديل", false) { editing = m; tab = 1; if (prefs(context).getInt("step", 0) < 2) go(2) else render() }
                button("مسح", false) {
                    AlertDialog.Builder(context).setMessage("تمسح ${m.name}؟")
                        .setPositiveButton("امسح") { _, _ ->
                            cancelMed(context, m); saveMeds(context, loadMeds(context).filter { it.id != m.id }); render()
                        }.setNegativeButton("لا", null).show()
                }
            }
        }
    }

    private fun eat(m: Med) {
        val code = m.id * 1000 + 901
        stop(this, code)
        sendBroadcast(alarm(this, m, code, "خد دوا ${m.name} دلوقتي", true))
        if (m.rel == 1) {
            val wait = if (m.post > 0) m.post else 30
            setAt(this, code - 1, System.currentTimeMillis() + wait * 60_000L,
                alarm(this, m, code - 1, "تقدر تاكل دلوقتي بعد ${m.name}", false))
            Toast.makeText(this, "خد الدوا، وهنبهك تاكل بعد $wait دقيقة", Toast.LENGTH_LONG).show()
        }
    }

    private fun history() = body.card {
        text("سجل الجرعات", 20f)
        val a = org.json.JSONArray(prefs(context).getString("log", "[]"))
        val format = java.text.SimpleDateFormat("d/M  h:mm a", java.util.Locale("ar"))
        val rows = List(a.length()) { a.getJSONObject(it) }.map {
            (if (it.getBoolean("ok")) "✅ " else "❌ فات: ") + it.getString("name") + "  " + format.format(java.util.Date(it.getLong("at")))
        }
        if (rows.isEmpty()) text("لسه مفيش جرعات متسجلة.")
        rows.take(50).forEach { text(it, 15f) }
        if (rows.isNotEmpty()) button("ابعت السجل للدكتور", false) {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, rows.joinToString("\n"))
            startActivity(android.content.Intent.createChooser(send, "السجل"))
        }
    }

    private fun themes() = body.card {
        text("الشكل", 20f)
        listOf("نيون غامق", "فاتح", "حسب الموبايل").forEachIndexed { i, s ->
            button(s, prefs(context).getInt("theme", 0) == i) {
                prefs(context).edit().putInt("theme", i).apply(); recreate()
            }
        }
    }
}
