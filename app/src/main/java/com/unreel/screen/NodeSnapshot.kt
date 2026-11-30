package com.unreel.screen

/**
 * Ekrandaki tek bir erişilebilirlik düğümünün değişmez kopyası.
 * Hem hata ayıklama dökümü hem Reels/Shorts tespiti bu kopya üzerinde çalışır.
 *
 * Neden AccessibilityNodeInfo'yu doğrudan kullanmıyoruz? O sınıf bilgisayardaki (JVM) birim
 * testlerinde oluşturulamaz. Ağacı önce bu saf Kotlin sınıfına kopyalayınca, döküm ve tespit
 * mantığını telefonsuz test edebiliyoruz.
 */
data class NodeSnapshot(
    val className: String?,
    /** Tam kaynak adı, örn. "com.instagram.android:id/tab_bar". Yoksa null. */
    val viewId: String?,
    val text: String?,
    val description: String?,
    /** Ekrandaki konum (piksel). */
    val bounds: Bounds,
    val clickable: Boolean,
    val visible: Boolean,
    val children: List<NodeSnapshot> = emptyList(),
)

/** Ekran koordinatlarında bir dikdörtgen. Sekme kilidi overlay'i bu sayılarla konumlanacak. */
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** Alan (piksel²). Ters ya da boş dikdörtgende 0. */
    val area: Long get() = maxOf(0, right - left).toLong() * maxOf(0, bottom - top)

    /** Dökümde görünen biçim: "[sol,üst,sağ,alt]". */
    override fun toString() = "[$left,$top,$right,$bottom]"
}

/** Bir dökümün sonucu: kök düğüm + kaç düğüm kopyalandığı + sınıra takılıp kesildi mi. */
data class TreeSnapshot(
    val root: NodeSnapshot,
    val nodeCount: Int,
    val truncated: Boolean,
)
