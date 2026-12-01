package com.unreel.rules

/**
 * Kural dosyasının (rules/rules.json) bellekteki hali. Hepsi değişmez (val + List/Map):
 * kurallar bir kez yüklenir, sonra sadece okunur.
 */
data class Rules(
    val schemaVersion: Int,
    /** Kural içeriğinin sürümü; uzaktan gelen dosya daha yeniyse onu kullanacağız. */
    val rulesVersion: Int,
    /** Anahtar: paket adı (örn. "com.instagram.android"). */
    val apps: Map<String, AppRules>,
)

/** Tek bir hedef uygulama için sinyaller. */
data class AppRules(
    /** Alt menüdeki Reels / Shorts sekmesi. */
    val tab: SignalSet,
    /** Tam ekran Reels / Shorts görüntüleyicisi. */
    val viewer: SignalSet,
    /** Sekmeyi gizleyen örtünün rengi (uygulamanın alt menü rengi). */
    val tabCover: TabCover = TabCover.DEFAULT,
)

/**
 * Alt menü rengi, açık ve koyu temada ayrı ayrı (ARGB). Uygulamaya özgü bir değer olduğu için
 * koda değil kural dosyasına yazılır: uygulama rengini değiştirirse sadece JSON güncellenir.
 */
data class TabCover(val light: Int, val dark: Int) {
    companion object {
        val DEFAULT = TabCover(light = 0xFFFFFFFF.toInt(), dark = 0xFF000000.toInt())
    }
}

/**
 * Bir şeyi tanımak için kullanılan sinyaller. Tek bir view ID'ye güvenmemek için
 * ID, içerik açıklaması (contentDescription) ve görünen metin birlikte tutulur.
 */
data class SignalSet(
    val viewIds: List<String>,
    val descriptions: List<String>,
    val texts: List<String>,
    /** false ise değerler henüz gerçek cihazda doğrulanmadı. */
    val verified: Boolean,
    /**
     * true ise sadece tıklanabilir düğümler eşleşir. Örnek: YouTube ana sayfasındaki Shorts rafı
     * başlığı da "Shorts" açıklaması taşır ama tıklanamaz; gerçek sekme tıklanabilir bir düğmedir.
     */
    val requireClickable: Boolean = false,
) {
    companion object {
        val EMPTY = SignalSet(emptyList(), emptyList(), emptyList(), verified = false)
    }
}
