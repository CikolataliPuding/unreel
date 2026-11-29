package com.unreel.rules

import android.content.Context
import java.io.IOException

/**
 * Kuralların nereden geleceğine karar veren tek yer.
 *
 * Şimdilik sadece APK'ya paketlenmiş varsayılanı okur. Sonraki oturumda:
 * "önce GitHub'dan indirilip önbelleğe alınmış sürüm, yoksa paketlenmiş olan" mantığı buraya eklenecek;
 * servis bu değişiklikten etkilenmeyecek.
 */
class RulesRepository(private val context: Context) {

    fun load(): Rules {
        val json = try {
            context.assets.open(BUNDLED_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            throw RulesException("Paketlenmiş kural dosyası okunamadı: $BUNDLED_ASSET", e)
        }
        return RulesParser.parse(json)
    }

    companion object {
        /** rules/ klasörü assets olarak paketlendiği için dosya assets kökünde durur. */
        private const val BUNDLED_ASSET = "rules.json"
    }
}
