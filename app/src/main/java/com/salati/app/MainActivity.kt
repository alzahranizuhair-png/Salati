package com.salati.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
import java.util.Locale

/** تحديد الموقع: GPS أو اختيار مدينة */
object LocationHelper {
    val CITIES = listOf(
        Triple("مكة المكرمة", 21.4225, 39.8262),
        Triple("المدينة المنورة", 24.4672, 39.6111),
        Triple("الرياض", 24.7136, 46.6753),
        Triple("جدة", 21.4858, 39.1925),
        Triple("الدمام", 26.4207, 50.0888),
        Triple("الطائف", 21.2703, 40.4158),
        Triple("أبها", 18.2164, 42.5053),
        Triple("تبوك", 28.3838, 36.5550),
        Triple("بريدة", 26.3260, 43.9750),
        Triple("حائل", 27.5114, 41.7208),
        Triple("جازان", 16.8892, 42.5511),
        Triple("نجران", 17.4924, 44.1277),
        Triple("الكويت", 29.3759, 47.9774),
        Triple("الدوحة", 25.2854, 51.5310),
        Triple("المنامة", 26.2285, 50.5860),
        Triple("دبي", 25.2048, 55.2708),
        Triple("أبوظبي", 24.4539, 54.3773),
        Triple("مسقط", 23.5880, 58.3829),
        Triple("عمّان", 31.9454, 35.9284),
        Triple("القاهرة", 30.0444, 31.2357),
    )

    fun hasPermission(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun chooseCity(act: Activity, done: () -> Unit) {
        AlertDialog.Builder(act)
            .setTitle("اختر مدينتك")
            .setItems(CITIES.map { it.first }.toTypedArray()) { _, w ->
                val c = CITIES[w]
                Prefs.setLocation(act, c.second, c.third, c.first)
                AdhanScheduler.schedule(act)
                done()
            }
            .show()
    }

    @SuppressLint("MissingPermission")
    fun fetch(act: Activity, cb: (Location?) -> Unit) {
        if (!hasPermission(act)) { cb(null); return }
        val lm = act.getSystemService(LocationManager::class.java) ?: run { cb(null); return }
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (best == null || l.time > best.time)) best = l
            } catch (_: Exception) {
            }
        }
        val fresh = best != null && System.currentTimeMillis() - best.time < 6 * 3600_000L
        if (fresh) { cb(best); return }
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) { cb(best); return }
        val fallback = best
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, act.mainExecutor) { loc -> cb(loc ?: fallback) }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, LocationListener { loc -> cb(loc) }, Looper.getMainLooper())
            }
        } catch (_: Exception) {
            cb(fallback)
        }
    }

    /** يحدد الموقع ويحفظه مع اسم المدينة */
    fun detectAndSave(act: Activity, done: (Boolean) -> Unit) {
        Toast.makeText(act, "جارٍ تحديد موقعك…", Toast.LENGTH_SHORT).show()
        fetch(act) { loc ->
            if (loc == null) { done(false); return@fetch }
            Prefs.setLocation(act, loc.latitude, loc.longitude, "موقعي الحالي")
            AdhanScheduler.schedule(act)
            done(true)
            Thread {
                val name = try {
                    @Suppress("DEPRECATION")
                    Geocoder(act, Locale("ar")).getFromLocation(loc.latitude, loc.longitude, 1)
                        ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                } catch (_: Exception) { null }
                if (name != null) {
                    Prefs.setCity(act, name)
                    act.runOnUiThread { done(true) }
                }
            }.start()
        }
    }
}

class MainActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var hijriTv: TextView
    private lateinit var gregTv: TextView
    private lateinit var cityTv: TextView
    private lateinit var nextTv: TextView
    private lateinit var countTv: TextView
    private lateinit var muteTv: TextView
    private lateinit var warnCard: View
    private lateinit var hadithTitle: TextView
    private lateinit var hadithBody: TextView
    private val rows = ArrayList<LinearLayout>()
    private val timeTvs = ArrayList<TextView>()
    private var times = LongArray(6)
    private var tomorrowFajr = 0L
    private var lastDay = -1
    private var hadithText = ""

    private val tick = object : Runnable {
        override fun run() {
            updateNext()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = getString(R.string.app_name)
        val root = vbox().apply { setPadding(0, dp(6), 0, dp(20)) }

        // ── البطاقة العلوية
        val head = vbox(18)
        hijriTv = text("", 19f, Color.WHITE, bold = true, center = true)
        gregTv = text("", 14f, C.ON_GREEN, center = true)
        cityTv = text("", 13f, C.ON_GREEN, center = true).apply { setPadding(0, dp(4), 0, 0) }
        nextTv = text("", 18f, C.GOLD, bold = true, center = true).apply { setPadding(0, dp(14), 0, 0) }
        countTv = text("", 38f, Color.WHITE, bold = true, center = true)
        muteTv = text("", 13f, C.ON_GREEN, center = true)
        listOf(hijriTv, gregTv, cityTv, nextTv, countTv, muteTv).forEach { head.addView(it) }
        root.addView(card(head, C.GREEN))
        cityTv.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        // ── تنبيه صلاحية عدم الإزعاج
        val warnBox = vbox(14)
        warnBox.addView(
            text(
                "⚠️ لم تُمنح صلاحية «عدم الإزعاج»، لذلك سيتحول الجوال للاهتزاز فقط بدل الكتم الكامل. اضغط هنا لمنحها.",
                14f, 0xFF7A5D00.toInt()
            )
        )
        warnCard = card(warnBox, 0xFFFFF4D6.toInt()).apply {
            setOnClickListener { openDndSettings(this@MainActivity) }
        }
        root.addView(warnCard)

        // ── جدول الأوقات
        val tbox = vbox(6)
        for (i in 0 until 6) {
            val row = hbox().apply { setPadding(dp(14), dp(12), dp(14), dp(12)) }
            val n = text(PrayerCalc.NAMES[i], 18f, bold = true)
            val t = text("", 18f)
            row.addView(n, lp(0, WRAP, 1f))
            row.addView(t)
            tbox.addView(row)
            rows.add(row); timeTvs.add(t)
        }
        root.addView(card(tbox))

        // ── أزرار الأقسام
        fun nav(label: String, cls: Class<*>) = button(label) { startActivity(Intent(this, cls)) }.apply { textSize = 16f }
        val g1 = hbox()
        val g2 = hbox()
        val blp = { lp(0, dp(64), 1f).apply { setMargins(dp(5), 0, dp(5), 0) } }
        g1.addView(nav("📖 المصحف", QuranActivity::class.java), blp())
        g1.addView(nav("📿 الأذكار", AdhkarActivity::class.java), blp())
        g2.addView(nav("📚 صحيح البخاري", HadithActivity::class.java), blp())
        g2.addView(nav("⚙️ الإعدادات", SettingsActivity::class.java), blp())
        root.addView(g1, lp().apply { setMargins(dp(8), dp(8), dp(8), 0) })
        root.addView(g2, lp().apply { setMargins(dp(8), dp(4), dp(8), 0) })

        // ── حديث اليوم
        val hb = vbox(16)
        hadithTitle = text("", 13f, C.GREEN, bold = true)
        hadithBody = text("", 17f).apply { setLineSpacing(0f, 1.45f); setPadding(0, dp(6), 0, dp(6)) }
        hb.addView(hadithTitle); hb.addView(hadithBody)
        hb.addView(text("اضغط للمشاركة", 12f, C.MUTED))
        root.addView(card(hb).apply {
            setOnClickListener { share(this@MainActivity, hadithText) }
        })

        setContentView(ScrollView(this).apply { addView(root) })

        if (HadithRepo.isDownloaded(this) && HadithRepo.all == null) {
            Downloader.background({ HadithRepo.load(this) }) { refreshHadith() }
        }
        firstRun()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        AdhanScheduler.schedule(this)
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun refresh() {
        val today = Calendar.getInstance()
        lastDay = today.get(Calendar.DAY_OF_YEAR)
        times = Prayer.timesFor(this, today)
        val tm = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
        tomorrowFajr = Prayer.timesFor(this, tm)[PrayerCalc.FAJR]

        hijriTv.text = Hijri.text(System.currentTimeMillis())
        gregTv.text = Fmt.greg(today)
        val m = PrayerCalc.METHODS.getOrElse(Prefs.method(this)) { PrayerCalc.METHODS[0] }
        cityTv.text = "📍 ${Prefs.city(this)}  •  ${m.nameAr}"
        val muteOn = Prefs.muteOn(this)
        for (i in 0 until 6) {
            val bell = if (i != PrayerCalc.SUNRISE && muteOn && Prefs.mutePrayer(this, i)) "🔕  " else ""
            timeTvs[i].text = bell + Fmt.time(times[i])
        }
        warnCard.visibility = if (muteOn && !Muter.hasDndAccess(this)) View.VISIBLE else View.GONE
        refreshHadith()
        updateNext()
    }

    private fun refreshHadith() {
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) + Calendar.getInstance().get(Calendar.YEAR) * 366
        val (num, txt) = HadithRepo.ofTheDay(day)
        hadithTitle.text = "حديث اليوم — صحيح البخاري، رقم ${num.ar()}"
        hadithBody.text = if (txt.length > 700) txt.take(700) + "…" else txt
        hadithText = "$txt\n\n[صحيح البخاري: ${num.ar()}]"
    }

    private fun updateNext() {
        val now = System.currentTimeMillis()
        if (Calendar.getInstance().get(Calendar.DAY_OF_YEAR) != lastDay) { refresh(); return }
        var idx = -1
        var at = 0L
        for (i in 0 until 6) if (times[i] > now) { idx = i; at = times[i]; break }
        val tomorrow = idx == -1
        if (tomorrow) { idx = PrayerCalc.FAJR; at = tomorrowFajr }
        nextTv.text = if (idx == PrayerCalc.SUNRISE) "متبقٍ على الشروق" else "متبقٍ على صلاة ${PrayerCalc.NAMES[idx]}"
        countTv.text = Fmt.duration(at - now)
        for (i in 0 until 6) {
            rows[i].setBackgroundColor(if (i == idx && !tomorrow) C.GREEN_LIGHT else Color.TRANSPARENT)
        }
        muteTv.text = when {
            Muter.isMuted(this) -> "🔕 الجوال مكتوم الآن حتى ${Fmt.time(Muter.restoreAt(this))}"
            Prefs.muteOn(this) -> "الكتم التلقائي وقت الأذان: مفعّل ✓"
            else -> "الكتم التلقائي وقت الأذان: متوقف"
        }
    }

    // ── أول تشغيل: الإشعارات والموقع وصلاحية عدم الإزعاج
    private fun firstRun() {
        val need = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!Prefs.locSet(this) && !LocationHelper.hasPermission(this)) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION)
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
        else afterPermissions()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        afterPermissions()
    }

    private fun afterPermissions() {
        if (!Prefs.locSet(this)) {
            if (LocationHelper.hasPermission(this)) {
                LocationHelper.detectAndSave(this) { ok ->
                    if (ok) { refresh(); askDnd() } else LocationHelper.chooseCity(this) { refresh(); askDnd() }
                }
            } else {
                LocationHelper.chooseCity(this) { refresh(); askDnd() }
            }
        } else askDnd()
    }

    private fun askDnd() {
        val sp = Prefs.sp(this)
        if (sp.getBoolean("asked_dnd", false) || Muter.hasDndAccess(this)) return
        sp.edit().putBoolean("asked_dnd", true).apply()
        AlertDialog.Builder(this)
            .setTitle("كتم الجوال وقت الأذان")
            .setMessage(
                "حتى يقدر التطبيق يكتم الجوال تماماً وقت الأذان ثم يرجّعه تلقائياً، يحتاج صلاحية «الوصول إلى عدم الإزعاج».\n\n" +
                    "في الشاشة التالية فعّل الخيار بجانب «صلاتي»."
            )
            .setPositiveButton("منح الصلاحية") { _, _ -> openDndSettings(this) }
            .setNegativeButton("لاحقاً", null)
            .show()
    }

    companion object {
        fun openDndSettings(c: Context) {
            try {
                c.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            } catch (_: Exception) {
                c.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        fun share(c: Context, txt: String) {
            if (txt.isEmpty()) return
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt)
            c.startActivity(Intent.createChooser(i, "مشاركة"))
        }
    }
}
