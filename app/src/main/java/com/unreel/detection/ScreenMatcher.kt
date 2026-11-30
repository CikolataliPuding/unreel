package com.unreel.detection

import com.unreel.rules.AppRules
import com.unreel.rules.SignalSet
import com.unreel.screen.Bounds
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
 * Ekran ağacını kural dosyasındaki sinyallerle karşılaştırır. Saf Kotlin: Android'e bağımlı değil,
 * bilgisayarda test edilir.
 *
 * Eşleşme kuralları cihaz dökümlerinden çıktı:
 * - Sadece görünür düğümler sayılır (Instagram'da Reels açıkken ana akış ağaçta gizli olarak kalıyor).
 * - Açıklama/metin TAM eşleşmeli ("Reels tepsi kapsayıcısı" gibi açıklamalar "içeriyor" ile yanlış tetiklerdi).
 * - Büyük/küçük harf ve baştaki/sondaki boşluklar önemsenmez; view ID ise birebir karşılaştırılır.
 */
object ScreenMatcher {

    fun detect(root: NodeSnapshot, rules: AppRules): Detection {
        var viewerMatch: String? = null
        val tabs = mutableListOf<Bounds>()

        // Ağacı tek seferde dolaşıyoruz: görüntüleyici için ilk eşleşme yeter, sekmelerin hepsini topluyoruz.
        fun visit(node: NodeSnapshot) {
            if (viewerMatch == null) viewerMatch = matchReason(node, rules.viewer)
            if (matchReason(node, rules.tab) != null) tabs += node.bounds
            for (child in node.children) visit(child)
        }
        visit(root)

        return Detection(viewerMatch, tabs)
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
