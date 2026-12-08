package com.salati.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.icu.util.IslamicCalendar
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import android.icu.util.Calendar as IcuCal

// ───────────────────────── الإعدادات المحفوظة ─────────────────────────
object Prefs {
    fun sp(c: Context): SharedPreferences = c.getSharedPreferences("salati", Context.MODE_PRIVATE)

    fun lat(c: Context) = sp(c).getString("lat", null)?.toDoubleOrNull() ?: 24.7136
    fun lng(c: Context) = sp(c).getString("lng", null)?.toDoubleOrNull() ?: 46.6753
    fun city(c: Context) = sp(c).getString("city", null) ?: "الرياض"
    fun locSet(c: Context) = sp(c).getBoolean("loc_set", false)
    fun setLocation(c: Context, lat: Double, lng: Double, city: String) {
        sp(c).edit().putString("lat", lat.toString()).putString("lng", lng.toString())
            .putString("city", city).putBoolean("loc_set", true).apply()
    }
    fun setCity(c: Context, city: String) = sp(c).edit().putString("city", city).apply()

    fun method(c: Context) = sp(c).getInt("method", 0)
    fun setMethod(c: Context, v: Int) = sp(c).edit().putInt("method", v).apply()
    fun hanafi(c: Context) = sp(c).getBoolean("asr_hanafi", false)
    fun setHanafi(c: Context, v: Boolean) = sp(c).edit().putBoolean("asr_hanafi", v).apply()
    fun adj(c: Context, i: Int) = sp(c).getInt("adj_$i", 0)
    fun setAdj(c: Context, i: Int, v: Int) = sp(c).edit().putInt("adj_$i", v).apply()

    fun muteOn(c: Context) = sp(c).getBoolean("mute_on", true)
    fun setMuteOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("mute_on", v).apply()
    fun mutePrayer(c: Context, i: Int) = sp(c).getBoolean("mute_p_$i", true)
    fun setMutePrayer(c: Context, i: Int, v: Boolean) = sp(c).edit().putBoolean("mute_p_$i", v).apply()
    fun muteMin(c: Context) = sp(c).getInt("mute_min", 20)
    fun setMuteMin(c: Context, v: Int) = sp(c).edit().putInt("mute_min", v).apply()
    fun muteFri(c: Context) = sp(c).getInt("mute_fri", 60)
    fun setMuteFri(c: Context, v: Int) = sp(c).edit().putInt("mute_fri", v).apply()
    fun notifyOn(c: Context) = sp(c).getBoolean("notify_on", true)
    fun setNotifyOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("notify_on", v).apply()
}

// ───────────────────────── تنسيق الأرقام والتواريخ ─────────────────────────
fun String.ar(): String = map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")
fun Int.ar(): String = toString().ar()

object Fmt {
    private val DAYS = arrayOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private val MONTHS = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun time(millis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        val h = c.get(Calendar.HOUR_OF_DAY)
        val h12 = if (h % 12 == 0) 12 else h % 12
        val s = String.format(Locale.US, "%d:%02d", h12, c.get(Calendar.MINUTE)).ar()
        return s + if (h < 12) " ص" else " م"
    }

    fun duration(ms: Long): String {
        val t = (ms.coerceAtLeast(0) / 1000)
        return String.format(Locale.US, "%02d:%02d:%02d", t / 3600, (t / 60) % 60, t % 60).ar()
    }

    fun greg(c: Calendar): String =
        "${DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]} ${c.get(Calendar.DAY_OF_MONTH).ar()} " +
            "${MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR).ar()} م"
}

object Hijri {
    val MONTHS = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    /** [سنة، شهر (0 = محرم)، يوم] حسب تقويم أم القرى */
    fun of(millis: Long): IntArray {
        val c = IslamicCalendar()
        c.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA)
        c.timeInMillis = millis
        return intArrayOf(c.get(IcuCal.YEAR), c.get(IcuCal.MONTH), c.get(IcuCal.DAY_OF_MONTH))
    }

    fun text(millis: Long): String {
        val h = of(millis)
        return "${h[2].ar()} ${MONTHS[h[1]]} ${h[0].ar()} هـ"
    }
}

/** إزالة التشكيل وتوحيد الحروف لتسهيل البحث */
fun normalizeArabic(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) {
        when {
            ch in 'ً'..'ٟ' || ch == 'ٰ' || ch == 'ـ' || ch in 'ۖ'..'ۭ' -> {}
            ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> sb.append('ا')
            ch == 'ى' -> sb.append('ي')
            ch == 'ة' -> sb.append('ه')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

// ───────────────────────── التحميل من الإنترنت ─────────────────────────
object Downloader {
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** progress: نسبة 0..100 أو -1 إذا الحجم غير معروف. after: يُنفَّذ في الخلفية للتحقق من الملف. */
    fun fetch(
        url: String, dest: File,
        progress: (Int) -> Unit,
        after: (File) -> Unit,
        done: (Boolean, String?) -> Unit
    ) {
        exec.execute {
            var err: String? = null
            val tmp = File(dest.path + ".part")
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 20000
                c.readTimeout = 60000
                c.setRequestProperty("User-Agent", "Salati-Android")
                c.setRequestProperty("Accept-Encoding", "identity")
                if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                val total = c.contentLengthLong
                c.inputStream.use { inp ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        var read = 0L
                        var last = -2
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val p = if (total > 0) (read * 100 / total).toInt().coerceIn(0, 100) else -1
                            if (p != last) {
                                last = p
                                main.post { progress(p) }
                            }
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) throw IOException("تعذّر حفظ الملف")
                after(dest)
            } catch (e: Exception) {
                err = e.message ?: e.toString()
                tmp.delete()
                dest.delete()
            }
            val ok = err == null
            val msg = err
            main.post { done(ok, msg) }
        }
    }

    fun background(work: () -> Unit, then: () -> Unit) {
        exec.execute {
            try { work() } catch (_: Exception) {}
            main.post { then() }
        }
    }
}

// ───────────────────────── أدوات الواجهة ─────────────────────────
object C {
    val GREEN = 0xFF1B5E20.toInt()
    val GREEN_LIGHT = 0xFFE3F1E4.toInt()
    val GOLD = 0xFFC9A227.toInt()
    val BG = 0xFFF7F5EF.toInt()
    val TEXT = 0xFF1F1F1F.toInt()
    val MUTED = 0xFF6B6B6B.toInt()
    val ON_GREEN = 0xFFD7EAD8.toInt()
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun lp(w: Int = MATCH, h: Int = WRAP, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.text(
    s: CharSequence, size: Float = 16f, color: Int = C.TEXT,
    bold: Boolean = false, center: Boolean = false
): TextView = TextView(this).apply {
    text = s
    textSize = size
    setTextColor(color)
    if (bold) setTypeface(typeface, Typeface.BOLD)
    gravity = if (center) Gravity.CENTER else Gravity.START
}

fun Context.vbox(padding: Int = 0): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    layoutDirection = View.LAYOUT_DIRECTION_RTL
    val p = dp(padding)
    setPadding(p, p, p, p)
}

fun Context.hbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    layoutDirection = View.LAYOUT_DIRECTION_RTL
}

fun Context.card(content: View, bg: Int = Color.WHITE): MaterialCardView = MaterialCardView(this).apply {
    radius = dp(16).toFloat()
    cardElevation = dp(1).toFloat()
    setCardBackgroundColor(bg)
    strokeWidth = 0
    addView(content)
    layoutParams = lp().apply { setMargins(dp(12), dp(6), dp(12), dp(6)) }
}

fun Context.button(label: String, onClick: () -> Unit): MaterialButton = MaterialButton(this).apply {
    text = label
    isAllCaps = false
    cornerRadius = dp(14)
    setOnClickListener { onClick() }
}

/** بطاقة نصية قابلة لإعادة الاستخدام في القوائم */
class TextCard(ctx: Context) {
    val title = ctx.text("", 13f, C.GREEN, bold = true)
    val body = ctx.text("", 18f).apply { setLineSpacing(0f, 1.45f) }
    val foot = ctx.text("", 12f, C.MUTED)
    val box = ctx.vbox(14).apply { addView(title); addView(body); addView(foot) }
    val card = ctx.card(box)

    init {
        card.tag = this
    }

    fun set(t: CharSequence, b: CharSequence, f: CharSequence) {
        title.text = t; title.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
        body.text = b
        foot.text = f; foot.visibility = if (f.isEmpty()) View.GONE else View.VISIBLE
    }
}

class ViewAdapter(
    private val count: () -> Int,
    private val create: (ViewGroup) -> View,
    private val bind: (View, Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    override fun getItemCount(): Int = count()
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        object : RecyclerView.ViewHolder(create(parent)) {}
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = bind(holder.itemView, position)
}
