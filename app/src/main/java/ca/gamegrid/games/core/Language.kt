package ca.gamegrid.games.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The text in the chosen language, with its {names} filled in. Screens that show it follow when the language changes. */
fun tr(text: String, vararg values: Pair<String, Any?>): String = Language.current.text(text, values.toMap())

/**
 * One file of assets/i18n: the English text is the key, the translation the value.
 * To add a language, copy fr.json to e.g. es.json and translate the values; it appears in the switch by itself.
 */
class Catalog(val code: String, private val file: File) {
    @Serializable
    data class File(val language: About, val texts: Map<String, JsonElement> = emptyMap())

    @Serializable
    data class About(val name: String, val locale: String, val day: String, val time: String, val and: String)

    val name get() = file.language.name
    val keys get() = file.texts.keys
    private val locale = Locale.forLanguageTag(file.language.locale)

    /** A text with a count {n} can have several forms: {"1": "{n} match", "other": "{n} matchs"}. */
    fun text(text: String, values: Map<String, Any?>): String {
        val found = when (val entry = file.texts[text]) {
            is JsonPrimitive -> entry.content
            is JsonObject -> (entry[values["n"].toString()] ?: entry["other"])?.jsonPrimitive?.content ?: text
            // a word with several meanings has the meaning after a bar, "C|position"
            else -> text.substringBefore('|')
        }
        return values.entries.fold(found) { result, (name, value) -> result.replace("{$name}", value.toString()) }
    }

    fun day(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern(file.language.day, locale))
    fun time(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern(file.language.time, locale))

    /** "A and B" */
    fun list(names: List<String>): String = names.joinToString(" ${file.language.and} ")

    companion object {
        fun parse(code: String, json: String) = Catalog(code, Json.decodeFromString(json))
    }
}

/** The languages of the app and the one that is chosen, remembered on this phone. At first the phone's own language, if the app has it. */
object Language {
    var all: List<Catalog> = emptyList()
        private set
    var current by mutableStateOf(Catalog("en", Catalog.File(Catalog.About("English", "en-US", "EEEE, MMMM d", "h:mm a", "and"))))
        private set
    private var remember: (String) -> Unit = {}

    fun load(context: Context) {
        if (all.isNotEmpty()) return
        val saved = context.getSharedPreferences("baseball_language", Context.MODE_PRIVATE)
        val files = context.assets.list("i18n").orEmpty().filter { it.endsWith(".json") }
        val phone = context.resources.configuration.locales
        val wanted = listOfNotNull(saved.getString("code", null)) + (0 until phone.size()).map { phone[it].language }
        load(files.associate { file -> file.removeSuffix(".json") to context.assets.open("i18n/$file").use { it.readBytes().decodeToString() } }, wanted) {
            saved.edit().putString("code", it).apply()
        }
    }

    /** @param wanted codes, the most wanted first */
    fun load(files: Map<String, String>, wanted: List<String>, remember: (String) -> Unit = {}) {
        all = files.map { (code, json) -> Catalog.parse(code, json) }.sortedBy { if (it.code == "en") "" else it.name }
        current = wanted.firstNotNullOfOrNull { code -> all.firstOrNull { it.code == code } } ?: all.first()
        this.remember = remember
    }

    fun choose(code: String) {
        current = all.first { it.code == code }
        remember(code)
    }
}
