package com.unreel.detection

import com.unreel.rules.AppRules
import com.unreel.rules.SignalSet
import com.unreel.screen.Bounds
import com.unreel.screen.NodeSearch
import com.unreel.screen.NodeSnapshot

/**
 * Bir taramanın sonucu.
 *
 * @property viewerMatch Reels/Shorts görüntüleyicisini ele veren sinyal (örn. "id=…"); yoksa null.
 *   Sadece "açık mı" değil "neden açık sandık" bilgisini de tutuyoruz → yanlış tetiklenmeyi loglardan ayıklayabilelim.
 * @property tabs Alt menüdeki Reels/Shorts sekmelerinin ekrandaki konumları (sekme kilidi bunları kullanacak).
 */
data class Detection(val viewerMatch: String?, val tabs: List<Bounds>) {
    val viewerOpen: Boolean get() = viewerMatch != null
}

/**
 * Ekrandaki düğümleri kural dosyasındaki sinyallerle karşılaştırır. Saf Kotlin: Android'e bağımlı değil,
 * bilgisayarda test edilir (arama, [NodeSearch] arayüzünün arkasında).
 *
 * Eşleşme kuralları cihaz dökümlerinden çıktı:
 * - Sadece görünür düğümler sayılır (Instagram'da Reels açıkken ana akış ağaçta gizli olarak kalıyor).
 * - Açıklama/metin TAM eşleşmeli ("Reels tepsi kapsayıcısı" gibi açıklamalar "içeriyor" ile yanlış tetiklerdi).
 * - Büyük/küçük harf ve baştaki/sondaki boşluklar önemsenmez; view ID ise birebir karşılaştırılır.
 * - Görüntüleyici ekranın en az yarısını kaplamalı: küçük pencerede (resim içinde resim) oynayan
 *   Shorts sayılmaz. Sayılsaydı perde ana ekranın üstüne açılırdı (OPPO'da yaşandı).
 */
object ScreenMatcher {

    /** Görüntüleyicinin ekran alanına oranı en az bu kadar olmalı. Gerçek görüntüleyici ~%85 kaplıyor. */
    const val MIN_VIEWER_SCREEN_RATIO = 0.5

    /**
     * Ağacın tamamını gezmek yerine [search] ile aday düğümleri bulur, kurallarımızı sadece onlara uygular.
     * Görüntüleyici için ilk eşleşmede durulur; sekmelerin hepsi toplanır.
     *
     * @param screen ekranın boyutu. Verilirse, ondan çok küçük görüntüleyici adayları elenir.
     */
    fun detect(search: NodeSearch, rules: AppRules, screen: Bounds? = null): Detection {
        val viewerMatch = candidates(search, rules.viewer)
            .filter { screen == null || it.bounds.area >= screen.area * MIN_VIEWER_SCREEN_RATIO }
            .firstNotNullOfOrNull { matchReason(it, rules.viewer) }
        // Aynı sekme hem ID'sinden hem açıklamasından bulunabilir → konumları tekrarsız topla.
        val tabs = candidates(search, rules.tab)
            .filter { matchReason(it, rules.tab) != null }
            .map { it.bounds }
            .distinct()
            .toList()
        return Detection(viewerMatch, tabs)
    }

    /**
     * Sinyallerden aday düğüm akışı. Tembel (sequence): görüntüleyici ilk ID'de bulunursa
     * sonraki aramalar hiç yapılmaz → daha az sistem çağrısı.
     */
    private fun candidates(search: NodeSearch, signals: SignalSet): Sequence<NodeSnapshot> = sequence {
        for (id in signals.viewIds) yieldAll(search.byViewId(id))
        // Sistem araması metin ve açıklamaya birlikte bakar; aynı ifadeyi iki kez aramamak için tekilleştir.
        val phrases = (signals.descriptions + signals.texts).distinctBy { it.lowercase() }
        for (phrase in phrases) yieldAll(search.byText(phrase))
    }

    /** Düğüm sinyallere uyuyorsa hangi sinyalle uyduğunu döndürür, uymuyorsa null. */
    fun matchReason(node: NodeSnapshot, signals: SignalSet): String? {
        if (!node.visible) return null
        if (signals.requireClickable && !node.clickable) return null

        node.viewId?.let { id ->
            if (id in signals.viewIds) return "id=$id"
        }
        node.description?.trim()?.let { desc ->
            if (signals.descriptions.any { it.equals(desc, ignoreCase = true) }) return "desc=\"$desc\""
        }
        node.text?.trim()?.let { text ->
            if (signals.texts.any { it.equals(text, ignoreCase = true) }) return "text=\"$text\""
        }
        return null
    }
}
