package com.salati.app

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import java.util.Locale

class SettingsActivity : AppCompatActivity() {
    private val updaters = ArrayList<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "الإعدادات"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val root = vbox().apply { setPadding(0, dp(6), 0, dp(24)) }

        // ── الموقع
        root.addView(section("الموقع") { box ->
            val loc = text("", 16f).apply { setPadding(dp(12), dp(8), dp(12), dp(4)) }
            updaters.add {
                loc.text = "📍 ${Prefs.city(this)}\n" + String.format(
                    Locale.US, "%.4f ، %.4f", Prefs.lat(this), Prefs.lng(this)
                ).ar()
            }
            box.addView(loc)
            val row = hbox()
            row.addView(button("تحديد موقعي (GPS)") { gps() }, lp(0, WRAP, 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
            row.addView(button("اختيار مدينة") { LocationHelper.chooseCity(this) { changed() } }, lp(0, WRAP, 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
            box.addView(row)
        })

        // ── طريقة الحساب
        root.addView(section("طريقة الحساب") { box ->
            box.addView(choiceRow("الجهة", PrayerCalc.METHODS.map { it.nameAr }.toTypedArray(),
                { Prefs.method(this) }, { Prefs.setMethod(this, it) }))
            box.addView(choiceRow("وقت العصر", arrayOf("الجمهور (الشافعي والمالكي والحنبلي)", "الحنفي"),
                { if (Prefs.hanafi(this)) 1 else 0 }, { Prefs.setHanafi(this, it == 1) }))
            box.addView(text("تعديل الأوقات يدوياً (بالدقائق) لتطابق مسجدك:", 13f, C.MUTED).apply {
                setPadding(dp(12), dp(10), dp(12), 0)
            })
            for (i in 0 until 6) {
                box.addView(stepRow(PrayerCalc.NAMES[i], { Prefs.adj(this, i) }, { Prefs.setAdj(this, i, it) },
                    1, -30, 30, signed = true))
            }
        })

        // ── الكتم
        root.addView(section("كتم الجوال وقت الأذان") { box ->
            box.addView(switchRow("كتم الجوال تلقائياً وقت الأذان", { Prefs.muteOn(this) }, { Prefs.setMuteOn(this, it) }))
            for (i in intArrayOf(0, 2, 3, 4, 5)) {
                box.addView(switchRow("    صلاة ${PrayerCalc.NAMES[i]}", { Prefs.mutePrayer(this, i) }, { Prefs.setMutePrayer(this, i, it) }))
            }
            box.addView(stepRow("مدة الكتم", { Prefs.muteMin(this) }, { Prefs.setMuteMin(this, it) }, 5, 5, 120))
            box.addView(stepRow("مدة الكتم لصلاة الجمعة", { Prefs.muteFri(this) }, { Prefs.setMuteFri(this, it) }, 5, 10, 150))
            box.addView(switchRow("إشعار عند دخول الوقت", { Prefs.notifyOn(this) }, { Prefs.setNotifyOn(this, it) }))
            box.addView(button("تجربة الكتم لمدة دقيقة") {
                Muter.mute(this, -1, 1)
                Toast.makeText(this, "تم الكتم — سيعود الصوت بعد دقيقة", Toast.LENGTH_LONG).show()
            }, lp().apply { setMargins(dp(12), dp(8), dp(12), 0) })
        })

        // ── الصلاحيات
        root.addView(section("صلاحيات مهمة لعمل الكتم") { box ->
            box.addView(statusRow("الوصول إلى «عدم الإزعاج» (للكتم الكامل)", { Muter.hasDndAccess(this) }) {
                MainActivity.openDndSettings(this)
            })
            box.addView(statusRow("استثناء التطبيق من توفير البطارية", {
                getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: false
            }) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            })
            if (Build.VERSION.SDK_INT >= 31) {
                box.addView(statusRow("المنبهات الدقيقة", { AdhanScheduler.canExact(this) }) {
                    try {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                    } catch (_: Exception) {
                    }
                })
            }
            box.addView(text(
                "ملاحظة: بعض الجوالات (شاومي، هواوي، أوبو…) توقف التطبيقات في الخلفية. فعّل «التشغيل التلقائي» للتطبيق من إعدادات الجوال حتى يشتغل الكتم بدون ما تفتح التطبيق.",
                12f, C.MUTED
            ).apply { setPadding(dp(12), dp(8), dp(12), dp(4)) })
        })

        setContentView(ScrollView(this).apply { addView(root) })
        refreshAll()
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    override fun onPause() {
        super.onPause()
        AdhanScheduler.schedule(this)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }

    private fun refreshAll() = updaters.forEach { it() }

    private fun changed() {
        refreshAll()
        AdhanScheduler.schedule(this)
    }

    private fun gps() {
        if (!LocationHelper.hasPermission(this)) {
            requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 2)
            return
        }
        LocationHelper.detectAndSave(this) { ok ->
            if (ok) changed()
            else Toast.makeText(this, "تعذّر تحديد الموقع — تأكد من تشغيل خدمة الموقع أو اختر مدينة", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2 && LocationHelper.hasPermission(this)) gps()
    }

    // ── أدوات بناء الواجهة
    private fun section(title: String, fill: (LinearLayout) -> Unit): View {
        val box = vbox(6)
        box.addView(text(title, 15f, C.GREEN, bold = true).apply { setPadding(dp(12), dp(10), dp(12), dp(4)) })
        fill(box)
        return card(box)
    }

    private fun choiceRow(title: String, items: Array<String>, get: () -> Int, set: (Int) -> Unit): View {
        val box = vbox(12)
        val v = text("", 16f)
        box.addView(text(title, 13f, C.MUTED))
        box.addView(v)
        updaters.add { v.text = items.getOrElse(get()) { "" } + "  ▾" }
        box.setOnClickListener {
            AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(items, get()) { d, w -> set(w); d.dismiss(); changed() }
                .show()
        }
        return box
    }

    private fun stepRow(
        label: String, get: () -> Int, set: (Int) -> Unit,
        step: Int, min: Int, max: Int, signed: Boolean = false
    ): View {
        val row = hbox().apply { setPadding(dp(12), dp(2), dp(12), dp(2)) }
        val v = text("", 16f, C.GREEN, bold = true, center = true)
        fun small(lbl: String, delta: Int) = MaterialButton(
            this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = lbl
            textSize = 18f
            setOnClickListener { set((get() + delta).coerceIn(min, max)); changed() }
        }
        row.addView(text(label, 16f), lp(0, WRAP, 1f))
        row.addView(small("+", step), lp(dp(56), WRAP))
        row.addView(v, lp(dp(92), WRAP))
        row.addView(small("−", -step), lp(dp(56), WRAP))
        updaters.add {
            val x = get()
            v.text = if (signed) {
                when {
                    x > 0 -> "+${x.ar()} د"
                    x < 0 -> "−${(-x).ar()} د"
                    else -> "٠"
                }
            } else "${x.ar()} دقيقة"
        }
        return row
    }

    private fun switchRow(label: String, get: () -> Boolean, set: (Boolean) -> Unit): View {
        val s = SwitchCompat(this).apply {
            text = label
            textSize = 16f
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        updaters.add { if (s.isChecked != get()) s.isChecked = get() }
        s.setOnCheckedChangeListener { _, c -> if (c != get()) { set(c); changed() } }
        return s
    }

    private fun statusRow(label: String, ok: () -> Boolean, action: () -> Unit): View {
        val box = vbox(12)
        val st = text("", 13f)
        box.addView(text(label, 15f))
        box.addView(st)
        updaters.add {
            if (ok()) { st.text = "✅ ممنوحة"; st.setTextColor(C.GREEN) }
            else { st.text = "❌ غير ممنوحة — اضغط للمنح"; st.setTextColor(0xFFC62828.toInt()) }
        }
        box.setOnClickListener { action() }
        return box
    }
}
