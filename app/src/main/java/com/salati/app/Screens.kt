package com.salati.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.util.Calendar

abstract class BaseActivity : AppCompatActivity() {
    protected fun setup(title: String) {
        supportActionBar?.title = title
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }

    protected fun recycler(): RecyclerView = RecyclerView(this).apply {
        layoutManager = LinearLayoutManager(this@BaseActivity)
        clipToPadding = false
        setPadding(0, dp(4), 0, dp(16))
    }

    /** بطاقة تحميل (للمصحف والبخاري) */
    protected fun downloadCard(
        title: String, desc: String, btnLabel: String,
        start: (progress: (Int) -> Unit, done: (Boolean, String?) -> Unit) -> Unit,
        onSuccess: () -> Unit
    ): View {
        val box = vbox(16)
        box.addView(text(title, 20f, C.GREEN, bold = true))
        box.addView(text(desc, 15f, C.MUTED).apply { setPadding(0, dp(6), 0, dp(10)) })
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = View.GONE
        }
        val status = text("", 13f, C.MUTED)
        lateinit var btn: MaterialButton
        btn = button(btnLabel) {
            btn.isEnabled = false
            bar.visibility = View.VISIBLE
            status.text = "جارٍ التحميل…"
            start({ p ->
                if (p < 0) bar.isIndeterminate = true
                else { bar.isIndeterminate = false; bar.progress = p; status.text = "جارٍ التحميل… ${p.ar()}٪" }
            }) { ok, err ->
                if (ok) onSuccess()
                else {
                    btn.isEnabled = true
                    bar.visibility = View.GONE
                    status.text = "تعذّر التحميل، تأكد من الاتصال بالإنترنت وحاول مرة أخرى.\n(${err ?: ""})"
                }
            }
        }
        box.addView(btn)
        box.addView(bar)
        box.addView(status)
        return card(box)
    }
}

// ═════════════════════════ الأذكار ═════════════════════════
class AdhkarActivity : BaseActivity() {
    private var cat = 0
    private val remaining = HashMap<String, Int>()
    private val tabs = ArrayList<MaterialButton>()
    private lateinit var adapter: ViewAdapter
    private lateinit var rv: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setup("الأذكار")
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        cat = when (h) {
            in 3..11 -> 0
            in 12..20 -> 1
            else -> 3
        }
        val root = vbox()
        val tabRow = hbox().apply { setPadding(dp(8), dp(8), dp(8), dp(4)) }
        Adhkar.CATEGORIES.forEachIndexed { i, name ->
            val b = button(name) { cat = i; updateTabs(); adapter.notifyDataSetChanged(); rv.scrollToPosition(0) }
            b.textSize = 13f
            b.setPadding(0, 0, 0, 0)
            tabs.add(b)
            tabRow.addView(b, lp(0, WRAP, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(tabRow)
        root.addView(text("اضغط على الذكر لعدّ التكرار", 12f, C.MUTED, center = true), lp())
        rv = recycler()
        adapter = ViewAdapter({ Adhkar.list(cat).size }, { TextCard(it.context).card }) { v, pos -> bind(v, pos) }
        rv.adapter = adapter
        root.addView(rv, lp(MATCH, 0, 1f))
        setContentView(root)
        updateTabs()
    }

    private fun updateTabs() {
        tabs.forEachIndexed { i, b ->
            b.setBackgroundColor(if (i == cat) C.GREEN else Color.WHITE)
            b.setTextColor(if (i == cat) Color.WHITE else C.GREEN)
        }
    }

    private fun bind(v: View, pos: Int) {
        val tc = v.tag as TextCard
        val d = Adhkar.list(cat)[pos]
        val key = "$cat-$pos"
        val left = remaining[key] ?: d.count
        val counter = if (d.count > 1) "المتبقي: ${left.ar()} من ${d.count.ar()}" else if (left == 0) "تمّ ✓" else "مرة واحدة"
        tc.set(counter, d.text, d.note)
        tc.body.textSize = 19f
        tc.card.alpha = if (left == 0) 0.45f else 1f
        tc.card.setOnClickListener {
            val l = remaining[key] ?: d.count
            if (l > 0) {
                remaining[key] = l - 1
                if (l - 1 == 0) buzz()
                adapter.notifyItemChanged(pos)
            }
        }
    }

    private fun buzz() {
        try {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "إعادة العدّ").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) { remaining.clear(); adapter.notifyDataSetChanged(); return true }
        return super.onOptionsItemSelected(item)
    }
}

// ═════════════════════════ صحيح البخاري ═════════════════════════
class HadithActivity : BaseActivity() {
    private lateinit var root: LinearLayout
    private var filtered: List<HadithRepo.H> = emptyList()
    private var book = 0
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setup("صحيح البخاري")
        root = vbox()
        setContentView(root)
        build()
    }

    private fun build() {
        root.removeAllViews()
        invalidateOptionsMenu()
        if (!HadithRepo.isDownloaded(this)) { buildIntro(); return }
        if (HadithRepo.all == null) {
            root.addView(text("جارٍ فتح صحيح البخاري…", 16f, C.MUTED, center = true).apply { setPadding(0, dp(40), 0, 0) })
            Downloader.background({ HadithRepo.load(this) }) {
                if (HadithRepo.all == null) { HadithRepo.delete(this) }
                build()
            }
            return
        }
        buildFull()
    }

    private fun buildIntro() {
        root.addView(downloadCard(
            "صحيح الإمام البخاري كاملاً",
            "حمّل صحيح البخاري كاملاً (٧٥٦٣ حديثاً بأسانيدها) ليصبح متاحاً على جهازك بدون إنترنت، مع البحث وتصفّح الكتب.",
            "⬇️ تحميل (حوالي ٢٫٥ ميجابايت)",
            { progress, done -> Downloader.fetch(HadithRepo.URL, HadithRepo.file(this), progress, { HadithRepo.load(this) }, done) }
        ) { build() })
        root.addView(text("مختارات من صحيح البخاري", 16f, C.GREEN, bold = true).apply {
            setPadding(dp(18), dp(10), dp(18), 0)
        })
        val rv = recycler()
        val list = HadithRepo.BUILTIN
        rv.adapter = ViewAdapter({ list.size }, { TextCard(it.context).card }) { v, pos ->
            val tc = v.tag as TextCard
            val (n, t) = list[pos]
            tc.set("صحيح البخاري — رقم ${n.ar()}", t, "اضغط للمشاركة")
            tc.card.setOnClickListener { MainActivity.share(this, "$t\n\n[صحيح البخاري: ${n.ar()}]") }
        }
        root.addView(rv, lp(MATCH, 0, 1f))
    }

    private fun buildFull() {
        val top = vbox(10)
        val search = EditText(this).apply {
            hint = "🔍 ابحث بكلمة أو برقم الحديث…"
            setSingleLine()
            textSize = 16f
            setText(query)
        }
        val row = hbox()
        val bookBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        val countTv = text("", 13f, C.MUTED)
        row.addView(bookBtn, lp(0, WRAP, 1f))
        row.addView(countTv, lp(WRAP, WRAP).apply { setMargins(dp(10), 0, dp(4), 0) })
        top.addView(search)
        top.addView(row)
        root.addView(top)

        val rv = recycler()
        lateinit var adapter: ViewAdapter
        adapter = ViewAdapter({ filtered.size }, { TextCard(it.context).card }) { v, pos ->
            val tc = v.tag as TextCard
            val h = filtered[pos]
            tc.set("رقم ${h.num.ar()}  •  ${HadithRepo.bookName(h.book)}", h.text, "")
            tc.body.textSize = 17f
            tc.card.setOnClickListener {
                MainActivity.share(this, "${h.text}\n\n[صحيح البخاري: ${h.num.ar()} — ${HadithRepo.bookName(h.book)}]")
            }
        }
        rv.adapter = adapter
        root.addView(rv, lp(MATCH, 0, 1f))

        fun refilter() {
            filtered = HadithRepo.filter(query, book)
            bookBtn.text = if (book == 0) "كل الكتب ▾" else HadithRepo.bookName(book) + " ▾"
            countTv.text = "${filtered.size.ar()} حديث"
            adapter.notifyDataSetChanged()
            rv.scrollToPosition(0)
        }
        search.doAfterTextChanged { query = it?.toString() ?: ""; refilter() }
        bookBtn.setOnClickListener {
            val books = HadithRepo.books
            val items = arrayOf("كل الكتب") + books.map {
                "${it.num.ar()}. ${HadithRepo.bookName(it.num)}  (${it.first.ar()}–${it.last.ar()})"
            }.toTypedArray()
            AlertDialog.Builder(this).setTitle("اختر الكتاب")
                .setItems(items) { _, w -> book = if (w == 0) 0 else books[w - 1].num; refilter() }
                .show()
        }
        refilter()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (HadithRepo.isDownloaded(this)) menu.add(0, 1, 0, "حذف من الجهاز")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) {
            AlertDialog.Builder(this).setMessage("حذف صحيح البخاري من الجهاز؟")
                .setPositiveButton("حذف") { _, _ -> HadithRepo.delete(this); build() }
                .setNegativeButton("إلغاء", null).show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}

// ═════════════════════════ المصحف ═════════════════════════
class QuranActivity : BaseActivity() {
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setup("المصحف الشريف")
        root = vbox()
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        root.removeAllViews()
        invalidateOptionsMenu()
        if (!QuranRepo.isDownloaded(this)) {
            root.addView(downloadCard(
                "تحميل المصحف على جهازك",
                "حمّل المصحف الشريف كاملاً (الرسم العثماني) مرة واحدة، وبعدها تقرأ بدون إنترنت.",
                "⬇️ تحميل المصحف (حوالي ١٫٥ ميجابايت)",
                { progress, done -> Downloader.fetch(QuranRepo.URL, QuranRepo.file(this), progress, { QuranRepo.load(this) }, done) }
            ) { build() })
            return
        }
        if (QuranRepo.surahs == null) {
            root.addView(text("جارٍ فتح المصحف…", 16f, C.MUTED, center = true).apply { setPadding(0, dp(40), 0, 0) })
            Downloader.background({ QuranRepo.load(this) }) {
                if (QuranRepo.surahs == null) QuranRepo.delete(this)
                build()
            }
            return
        }
        val surahs = QuranRepo.surahs!!
        val last = Prefs.sp(this).getInt("last_surah", 0)
        if (last in 1..114) {
            root.addView(button("متابعة القراءة: ${surahs[last - 1].name}") { open(last) },
                lp().apply { setMargins(dp(12), dp(10), dp(12), dp(2)) })
        }
        val rv = recycler()
        rv.adapter = ViewAdapter({ surahs.size }, { parent ->
            val row = parent.context.hbox().apply { setPadding(dp(18), dp(14), dp(18), dp(14)) }
            val num = parent.context.text("", 15f, C.GOLD, bold = true, center = true)
            val name = parent.context.text("", 20f, C.TEXT, bold = true)
            val info = parent.context.text("", 13f, C.MUTED)
            row.addView(num, lp(dp(44), WRAP))
            row.addView(name, lp(0, WRAP, 1f).apply { setMargins(dp(8), 0, dp(8), 0) })
            row.addView(info)
            row.tag = arrayOf(num, name, info)
            row.layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
            row
        }) { v, pos ->
            @Suppress("UNCHECKED_CAST")
            val tv = v.tag as Array<TextView>
            val s = surahs[pos]
            tv[0].text = s.number.ar()
            tv[1].text = s.name
            tv[2].text = "${if (s.meccan) "مكية" else "مدنية"} • ${s.ayahs.size.ar()} آية"
            v.setBackgroundColor(if (pos % 2 == 0) Color.WHITE else C.BG)
            v.setOnClickListener { open(s.number) }
        }
        root.addView(rv, lp(MATCH, 0, 1f))
    }

    private fun open(n: Int) {
        startActivity(Intent(this, SurahActivity::class.java).putExtra("n", n))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (QuranRepo.isDownloaded(this)) menu.add(0, 1, 0, "حذف المصحف من الجهاز")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) {
            AlertDialog.Builder(this).setMessage("حذف المصحف من الجهاز؟")
                .setPositiveButton("حذف") { _, _ -> QuranRepo.delete(this); build() }
                .setNegativeButton("إلغاء", null).show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}

class SurahActivity : BaseActivity() {
    private var n = 1
    private lateinit var scroll: ScrollView
    private lateinit var body: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        n = intent.getIntExtra("n", 1).coerceIn(1, 114)
        val surahs = QuranRepo.surahs ?: try { QuranRepo.load(this) } catch (_: Exception) { null }
        if (surahs == null) { finish(); return }
        val s = surahs[n - 1]
        setup(s.name)

        val box = vbox(18)
        box.addView(card(text(s.name, 24f, Color.WHITE, bold = true, center = true).apply {
            setPadding(0, dp(14), 0, dp(14))
        }, C.GREEN).apply { layoutParams = lp().apply { setMargins(0, 0, 0, dp(12)) } })
        if (n != 1 && n != 9) {
            box.addView(text(QuranRepo.BASMALA, 24f, C.GREEN, center = true).apply { setPadding(0, dp(4), 0, dp(12)) })
        }

        val sb = SpannableStringBuilder()
        s.ayahs.forEachIndexed { i, a ->
            sb.append(a).append(" ")
            val start = sb.length
            sb.append("﴿").append((i + 1).ar()).append("﴾")
            sb.setSpan(ForegroundColorSpan(C.GOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(" ")
        }
        body = text(sb, Prefs.sp(this).getFloat("quran_font", 24f), C.TEXT).apply {
            setLineSpacing(0f, 1.7f)
            setTextIsSelectable(true)
            typeface = Typeface.SERIF
            textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        }
        box.addView(body)

        val nav = hbox().apply { setPadding(0, dp(20), 0, 0) }
        if (n < 114) nav.addView(button("السورة التالية ←") { go(n + 1) }, lp(0, WRAP, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        if (n > 1) nav.addView(button("→ السورة السابقة") { go(n - 1) }, lp(0, WRAP, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        box.addView(nav)

        scroll = ScrollView(this).apply { addView(box); setBackgroundColor(0xFFFFFDF5.toInt()) }
        setContentView(scroll)

        val sp = Prefs.sp(this)
        if (sp.getInt("last_surah", 0) == n) {
            val y = sp.getInt("last_scroll", 0)
            scroll.post { scroll.scrollTo(0, y) }
        }
    }

    private fun go(k: Int) {
        startActivity(Intent(this, SurahActivity::class.java).putExtra("n", k))
        finish()
    }

    override fun onPause() {
        super.onPause()
        if (::scroll.isInitialized) {
            Prefs.sp(this).edit().putInt("last_surah", n).putInt("last_scroll", scroll.scrollY).apply()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "أ+").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(0, 2, 0, "أ−").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1 || item.itemId == 2) {
            val sp = Prefs.sp(this)
            val size = (sp.getFloat("quran_font", 24f) + if (item.itemId == 1) 2f else -2f).coerceIn(16f, 44f)
            sp.edit().putFloat("quran_font", size).apply()
            body.textSize = size
            Toast.makeText(this, "حجم الخط: ${size.toInt().ar()}", Toast.LENGTH_SHORT).show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
