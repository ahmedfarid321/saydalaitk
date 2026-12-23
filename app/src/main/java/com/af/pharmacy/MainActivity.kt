package com.af.pharmacy

import android.app.*
import android.os.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.*
import android.widget.*

class MainActivity : Activity() {
    private val teal = Color.parseColor("#087F76")
    private val ink = Color.parseColor("#0A2540")
    private lateinit var body: LinearLayout
    private var tab = 0
    private val soft = Color.parseColor("#E6F6F4")
    private val line = Color.parseColor("#E3E9F1")
    private val page = Color.parseColor("#F3F6FA")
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
        super.onCreate(state)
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
        setTextColor(if (main) Color.WHITE else teal)
        background = box(if (main) teal else soft, 14)
        setOnClickListener { onClick(this) }
    })
    private fun LinearLayout.card(fill: LinearLayout.() -> Unit) = put(column().apply {
        background = outlined(Color.WHITE, 22); setPadding(dp(20), dp(12), dp(20), dp(20)); elevation = dp(2).toFloat(); fill()
    }, 14)
    private fun clock(m: Int) = "%d:%02d %s".format((m / 60 + 11) % 12 + 1, m % 60, if (m < 720) "ص" else "م")

    private fun header() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(22))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(ink, teal)).apply {
            val r = dp(32).toFloat()
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
        addView(ImageView(context).apply { setImageResource(R.drawable.logo) }, LinearLayout.LayoutParams(dp(60), dp(60)))
        addView(column().apply {
            setPadding(dp(14), 0, dp(14), 0)
            text("صيدليتك", 26f, Color.WHITE)
            put(TextView(context).apply { text = "دواك في ميعاده"; setTextColor(soft) }, 0)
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
                when (tab) { 0 -> list(); 1 -> addMed(); else -> health() }
                val bar = LinearLayout(this).apply {
                    background = outlined(Color.WHITE, 24); elevation = dp(8).toFloat()
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                }
                val icons = listOf(R.drawable.ic_meds, R.drawable.ic_add, R.drawable.ic_health)
                listOf("أدويتي", "ضيف دوا", "حالتي").forEachIndexed { i, s ->
                    bar.addView(TextView(this).apply {
                        text = s; textSize = 13f; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
                        val color = if (i == tab) teal else Color.GRAY
                        setTextColor(color)
                        val icon = getDrawable(icons[i])!!.mutate().apply { setTint(color) }
                        setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null)
                        if (i == tab) background = box(soft, 18)
                        setOnClickListener { tab = i; render() }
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
        text("ضيف دوا", 20f)
        val name = AutoCompleteTextView(context).apply {
            hint = "اسم الدوا"; threshold = 2
            setAdapter(ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, drugs.map { it[0] }))
        }
        put(field(name))
        val times = sortedSetOf<Int>()
        val chips = column()
        fun drawTimes() {
            chips.removeAllViews()
            times.forEach { t -> chips.button("⏰ ${clock(t)}   ✕", false) { times.remove(t); drawTimes() } }
        }
        put(chips, 0)
        button("+ إضافة ميعاد", false) {
            TimePickerDialog(context, { _, h, m -> times.add(h * 60 + m); drawTimes() }, 8, 0, false).show()
        }
        text("علاقته بالأكل (اختياري)")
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
        button("حفظ الدوا") {
            val n = name.text.toString().trim()
            if (n.isEmpty() || times.isEmpty()) {
                Toast.makeText(context, "اكتب اسم الدوا وضيف ميعاد", Toast.LENGTH_SHORT).show()
            } else {
                val id = prefs(context).getInt("nextId", 1)
                prefs(context).edit().putInt("nextId", id + 1).apply()
                val m = Med(id, n, times.toList(), rel.selectedItemPosition,
                    (pre.text.toString().toIntOrNull() ?: 0).coerceAtMost(720),
                    (post.text.toString().toIntOrNull() ?: 0).coerceAtMost(720))
                saveMeds(context, loadMeds(context) + m); scheduleMed(context, m)
                Toast.makeText(context, "الدوا اتضاف", Toast.LENGTH_SHORT).show()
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
                button("مسح", false) {
                    AlertDialog.Builder(context).setMessage("تمسح ${m.name}؟")
                        .setPositiveButton("امسح") { _, _ ->
                            cancelMed(context, m); saveMeds(context, loadMeds(context).filter { it.id != m.id }); render()
                        }.setNegativeButton("لا", null).show()
                }
            }
        }
    }
}
