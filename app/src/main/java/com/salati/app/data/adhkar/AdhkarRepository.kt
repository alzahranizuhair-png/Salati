package com.salati.app.data.adhkar

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Dhikr(
    /** text */ val t: String,
    /** virtue / description */ val d: String = "",
    /** repeat count */ val c: Int = 1,
    /** reference */ val r: String = "",
)

@Serializable
data class AdhkarCategory(
    val id: Int,
    /** name */ val n: String,
    /** group key: day, prayer, places, travel, food, ruqya, other */ val g: String,
    /** items */ val i: List<Dhikr>,
)

/** Situations that can trigger adhkar automatically. */
enum class AdhkarTrigger(val categoryName: String) {
    LEAVE_HOME("الذكر عند الخروج من المنزل"),
    ENTER_HOME("الذكر عند دخول المنزل"),
    GO_TO_MOSQUE("دعاء الذهاب إلى المسجد"),
    ENTER_MOSQUE("دعاء دخول المسجد"),
    LEAVE_MOSQUE("دعاء الخروج من المسجد"),
    RIDE_CAR("دعاء الركوب"),
    TRAVEL("دعاء السفر"),
    ENTER_MARKET("دعاء دخول السوق"),
    MORNING("أذكار الصباح"),
    EVENING("أذكار المساء"),
    AFTER_PRAYER("الأذكار بعد السلام من الصلاة"),
    SLEEP("أذكار النوم"),
}

/**
 * Hisn al-Muslim adhkar (Arabic text, counts, virtues and references) bundled offline.
 * Source: github.com/osamayy/azkar-db (tools/ builds assets/adhkar/adhkar.json).
 */
class AdhkarRepository(private val context: Context) {
    private val mutex = Mutex()
    @Volatile private var cache: List<AdhkarCategory>? = null

    suspend fun categories(): List<AdhkarCategory> = cache ?: mutex.withLock {
        cache ?: withContext(Dispatchers.IO) {
            val raw = context.assets.open("adhkar/adhkar.json").bufferedReader().use { it.readText() }
            Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(AdhkarCategory.serializer()), raw)
        }.also { cache = it }
    }

    suspend fun category(id: Int): AdhkarCategory? = categories().firstOrNull { it.id == id }

    suspend fun forTrigger(trigger: AdhkarTrigger): AdhkarCategory? =
        categories().firstOrNull { it.n == trigger.categoryName }

    companion object {
        val GROUP_ORDER = listOf("day", "prayer", "places", "travel", "food", "ruqya", "other")
    }
}
