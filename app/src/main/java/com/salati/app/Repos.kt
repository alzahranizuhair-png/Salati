package com.salati.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException

// ───────────────────────── صحيح البخاري ─────────────────────────
object HadithRepo {
    const val URL = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/ara-bukhari.min.json"

    class H(val num: Int, val text: String, val book: Int, val norm: String)
    class Book(val num: Int, val first: Int, val last: Int)

    /** أسماء الكتب حسب ترقيم فتح الباري (١–٩٧) */
    val BOOK_NAMES = arrayOf(
        "", "بدء الوحي", "الإيمان", "العلم", "الوضوء", "الغسل", "الحيض", "التيمم", "الصلاة", "مواقيت الصلاة",
        "الأذان", "الجمعة", "صلاة الخوف", "العيدين", "الوتر", "الاستسقاء", "الكسوف", "سجود القرآن",
        "تقصير الصلاة", "التهجد", "فضل الصلاة في مسجد مكة والمدينة", "العمل في الصلاة", "السهو", "الجنائز",
        "الزكاة", "الحج", "العمرة", "المحصر", "جزاء الصيد", "فضائل المدينة", "الصوم", "صلاة التراويح",
        "فضل ليلة القدر", "الاعتكاف", "البيوع", "السلم", "الشفعة", "الإجارة", "الحوالات", "الكفالة",
        "الوكالة", "المزارعة", "المساقاة", "الاستقراض", "الخصومات", "اللقطة", "المظالم", "الشركة", "الرهن",
        "العتق", "المكاتب", "الهبة", "الشهادات", "الصلح", "الشروط", "الوصايا", "الجهاد والسير", "فرض الخمس",
        "الجزية والموادعة", "بدء الخلق", "أحاديث الأنبياء", "المناقب", "فضائل أصحاب النبي ﷺ", "مناقب الأنصار",
        "المغازي", "التفسير", "فضائل القرآن", "النكاح", "الطلاق", "النفقات", "الأطعمة", "العقيقة",
        "الذبائح والصيد", "الأضاحي", "الأشربة", "المرضى", "الطب", "اللباس", "الأدب", "الاستئذان", "الدعوات",
        "الرقاق", "القدر", "الأيمان والنذور", "كفارات الأيمان", "الفرائض", "الحدود", "الديات",
        "استتابة المرتدين", "الإكراه", "الحيل", "التعبير", "الفتن", "الأحكام", "التمني", "أخبار الآحاد",
        "الاعتصام بالكتاب والسنة", "التوحيد"
    )

    fun bookName(n: Int) = "كتاب " + BOOK_NAMES.getOrElse(n) { n.ar() }

    @Volatile var all: List<H>? = null
    @Volatile var books: List<Book> = emptyList()

    fun file(c: Context) = File(c.filesDir, "bukhari.json")
    fun isDownloaded(c: Context) = file(c).length() > 500_000

    fun load(c: Context): List<H> {
        all?.let { return it }
        val root = JSONObject(file(c).readText())
        val arr = root.getJSONArray("hadiths")
        val out = ArrayList<H>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val text = o.optString("text").trim()
            if (text.isEmpty()) continue
            val num = o.optDouble("hadithnumber", 0.0).toInt()
            val book = o.optJSONObject("reference")?.optInt("book", 0) ?: 0
            out.add(H(num, text, book, normalizeArabic(text)))
        }
        if (out.size < 5000) throw IOException("الملف غير مكتمل")
        val det = root.optJSONObject("metadata")?.optJSONObject("section_details")
        val bl = ArrayList<Book>()
        if (det != null) {
            for (k in 1..120) {
                val d = det.optJSONObject(k.toString()) ?: continue
                val f = d.optInt("hadithnumber_first", 0)
                if (f <= 0) continue
                bl.add(Book(k, f, d.optInt("hadithnumber_last", f)))
            }
        }
        books = bl
        all = out
        return out
    }

    fun filter(query: String, book: Int): List<H> {
        val list = all ?: return emptyList()
        val q = normalizeArabic(query.trim())
        val qNum = query.trim().toIntOrNull()
        return list.filter { h ->
            (book == 0 || h.book == book) &&
                (q.isEmpty() || h.norm.contains(q) || (qNum != null && h.num == qNum))
        }
    }

    fun delete(c: Context) {
        file(c).delete(); all = null; books = emptyList()
    }

    /** مختارات مضمّنة في التطبيق (ترقيم فتح الباري) — تظهر قبل التحميل */
    val BUILTIN: List<Pair<Int, String>> = listOf(
        1 to "عن عمر بن الخطاب رضي الله عنه قال: سمعت رسول الله ﷺ يقول: «إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى، فمن كانت هجرته إلى دنيا يصيبها أو إلى امرأة ينكحها فهجرته إلى ما هاجر إليه»",
        8 to "عن ابن عمر رضي الله عنهما قال: قال رسول الله ﷺ: «بني الإسلام على خمس: شهادة أن لا إله إلا الله وأن محمداً رسول الله، وإقام الصلاة، وإيتاء الزكاة، والحج، وصوم رمضان»",
        10 to "عن عبد الله بن عمرو رضي الله عنهما عن النبي ﷺ قال: «المسلم من سلم المسلمون من لسانه ويده، والمهاجر من هجر ما نهى الله عنه»",
        13 to "عن أنس رضي الله عنه عن النبي ﷺ قال: «لا يؤمن أحدكم حتى يحب لأخيه ما يحب لنفسه»",
        39 to "عن أبي هريرة رضي الله عنه عن النبي ﷺ قال: «إن الدين يسر، ولن يشاد الدين أحد إلا غلبه، فسددوا وقاربوا، وأبشروا، واستعينوا بالغدوة والروحة وشيء من الدلجة»",
        71 to "عن معاوية رضي الله عنه قال: سمعت النبي ﷺ يقول: «من يرد الله به خيراً يفقهه في الدين»",
        5027 to "عن عثمان رضي الله عنه عن النبي ﷺ قال: «خيركم من تعلم القرآن وعلمه»",
        6018 to "عن أبي هريرة رضي الله عنه قال: قال رسول الله ﷺ: «من كان يؤمن بالله واليوم الآخر فلا يؤذ جاره، ومن كان يؤمن بالله واليوم الآخر فليكرم ضيفه، ومن كان يؤمن بالله واليوم الآخر فليقل خيراً أو ليصمت»",
        6114 to "عن أبي هريرة رضي الله عنه أن رسول الله ﷺ قال: «ليس الشديد بالصرعة، إنما الشديد الذي يملك نفسه عند الغضب»",
        6306 to "عن شداد بن أوس رضي الله عنه عن النبي ﷺ: «سيد الاستغفار أن تقول: اللهم أنت ربي لا إله إلا أنت، خلقتني وأنا عبدك، وأنا على عهدك ووعدك ما استطعت، أعوذ بك من شر ما صنعت، أبوء لك بنعمتك علي، وأبوء بذنبي فاغفر لي، فإنه لا يغفر الذنوب إلا أنت»",
        7563 to "عن أبي هريرة رضي الله عنه قال: قال النبي ﷺ: «كلمتان حبيبتان إلى الرحمن، خفيفتان على اللسان، ثقيلتان في الميزان: سبحان الله وبحمده، سبحان الله العظيم»",
    )

    /** حديث اليوم: من الصحيح كاملاً إن كان محمّلاً، وإلا من المختارات */
    fun ofTheDay(dayIndex: Int): Pair<Int, String> {
        val list = all
        if (list != null && list.isNotEmpty()) {
            val h = list[((dayIndex.toLong() * 7919L) % list.size).toInt()]
            return h.num to h.text
        }
        return BUILTIN[dayIndex % BUILTIN.size]
    }
}

// ───────────────────────── المصحف ─────────────────────────
object QuranRepo {
    const val URL = "https://api.alquran.cloud/v1/quran/quran-uthmani"
    const val BASMALA = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"

    class Surah(val number: Int, val name: String, val meccan: Boolean, val ayahs: List<String>)

    @Volatile var surahs: List<Surah>? = null

    fun file(c: Context) = File(c.filesDir, "quran.json")
    fun isDownloaded(c: Context) = file(c).length() > 300_000

    fun load(c: Context): List<Surah> {
        surahs?.let { return it }
        val arr = JSONObject(file(c).readText()).getJSONObject("data").getJSONArray("surahs")
        val out = ArrayList<Surah>(114)
        val ws = Regex("\\s+")
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val num = s.getInt("number")
            val ay = s.getJSONArray("ayahs")
            val list = ArrayList<String>(ay.length())
            for (j in 0 until ay.length()) {
                list.add(ay.getJSONObject(j).getString("text").replace("﻿", "").trim())
            }
            // في هذه النسخة البسملة ملتصقة بأول آية — نفصلها لتُعرض كعنوان
            if (num != 1 && num != 9 && list.isNotEmpty()) {
                val w = list[0].split(ws)
                if (w.size > 4 && normalizeArabic(w[0]) == "بسم") list[0] = w.drop(4).joinToString(" ")
            }
            out.add(Surah(num, s.getString("name"), s.optString("revelationType") == "Meccan", list))
        }
        if (out.size != 114) throw IOException("الملف غير مكتمل")
        surahs = out
        return out
    }

    fun delete(c: Context) {
        file(c).delete(); surahs = null
    }
}
