package com.unreel.debug

/**
 * Ekrandaki tek bir erişilebilirlik düğümünün değişmez kopyası.
 *
 * Neden AccessibilityNodeInfo'yu doğrudan kullanmıyoruz? O sınıf bilgisayardaki (JVM) birim
 * testlerinde oluşturulamaz. Ağacı önce bu saf Kotlin sınıfına kopyalayınca, biçimlendirme
 * mantığını telefonsuz test edebiliyoruz.
 */
data class NodeSnapshot(
    val className: String?,
    /** Tam kaynak adı, örn. "com.instagram.android:id/tab_bar". Yoksa null. */
    val viewId: String?,
    val text: String?,
    val description: String?,
    /** Ekrandaki konum "[sol,üst,sağ,alt]" biçiminde. */
    val bounds: String,
    val clickable: Boolean,
    val visible: Boolean,
    val children: List<NodeSnapshot> = emptyList(),
)

/** Bir dökümün sonucu: kök düğüm + kaç düğüm kopyalandığı + sınıra takılıp kesildi mi. */
data class TreeSnapshot(
    val root: NodeSnapshot,
    val nodeCount: Int,
    val truncated: Boolean,
)
