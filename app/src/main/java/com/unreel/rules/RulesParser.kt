package com.unreel.rules

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Kural dosyası kullanılamaz durumda olduğunda fırlatılır. */
class RulesException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * JSON metnini [Rules]'a çevirir. Android'in yerleşik org.json'ı kullanılır (ek bağımlılık yok).
 *
 * Tasarım kararı:
 * - Eksik alanlar hoş görülür (boş liste / varsayılan) → dosyaya yeni alan eklemek eski sürümleri bozmaz.
 * - Bozuk JSON veya tanımadığımız schemaVersion ise hata → yanlış yorumlanmış kurallarla
 *   sessizce çalışmaktansa çağıran taraf bu dosyayı reddedip bir öncekine dönebilir.
 */
object RulesParser {

    const val SUPPORTED_SCHEMA_VERSION = 1

    fun parse(json: String): Rules {
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            throw RulesException("Kural dosyası geçerli bir JSON nesnesi değil", e)
        }

        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw RulesException("Desteklenmeyen schemaVersion: $schemaVersion")
        }

        val appsJson = root.optJSONObject("apps") ?: JSONObject()
        val apps = appsJson.keys().asSequence().associateWith { packageName ->
            parseApp(appsJson.optJSONObject(packageName))
        }

        return Rules(
            schemaVersion = schemaVersion,
            rulesVersion = root.optInt("rulesVersion", 0),
            apps = apps,
        )
    }

    private fun parseApp(json: JSONObject?): AppRules = AppRules(
        tab = parseSignalSet(json?.optJSONObject("tab")),
        viewer = parseSignalSet(json?.optJSONObject("viewer")),
        tabCover = parseTabCover(json?.optJSONObject("tabCover")),
    )

    /** İsteğe bağlı alan; yoksa ya da renk okunamazsa varsayılan (beyaz / siyah). */
    private fun parseTabCover(json: JSONObject?): TabCover {
        val default = TabCover.DEFAULT
        if (json == null) return default
        return TabCover(
            light = parseColor(json.optString("light")) ?: default.light,
            dark = parseColor(json.optString("dark")) ?: default.dark,
        )
    }

    /**
     * "#RRGGBB" ya da "#AARRGGBB" → ARGB tamsayı. Geçersizse null.
     * Android'in Color.parseColor'ı bilgisayardaki testlerde çalışmadığı için kendimiz çözüyoruz.
     */
    fun parseColor(value: String?): Int? {
        val hex = value?.trim()?.removePrefix("#") ?: return null
        if (hex.any { it !in "0123456789abcdefABCDEF" }) return null
        return when (hex.length) {
            6 -> (0xFF000000 or hex.toLong(16)).toInt()
            8 -> hex.toLong(16).toInt()
            else -> null
        }
    }

    private fun parseSignalSet(json: JSONObject?): SignalSet {
        if (json == null) return SignalSet.EMPTY
        return SignalSet(
            viewIds = stringList(json.optJSONArray("viewIds")),
            descriptions = stringList(json.optJSONArray("descriptions")),
            texts = stringList(json.optJSONArray("texts")),
            verified = json.optBoolean("verified", false),
            // İsteğe bağlı alan: yoksa false. Eski kural dosyaları bu yüzden bozulmaz.
            requireClickable = json.optBoolean("requireClickable", false),
        )
    }

    /** Dizideki boş olmayan metinleri alır; metin olmayan elemanları atlar. */
    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length())
            .mapNotNull { array.opt(it) as? String }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
