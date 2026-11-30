package com.unreel.screen

/**
 * Ekranda aday düğüm arama sözleşmesi. Eşleştirici ağacın tamamını değil, sadece bu aramaların
 * döndürdüğü adayları inceler.
 *
 * Dönen düğümler çocuksuz (sığ) kopyalardır: eşleştirme için düğümün kendi alanları yeterli.
 */
interface NodeSearch {

    /** View ID'si birebir bu olan düğümler. ID tam kaynak adı olmalı ("com.x:id/y"). */
    fun byViewId(viewId: String): List<NodeSnapshot>

    /**
     * Metni VEYA açıklaması bu ifadeyi İÇEREN düğümler (büyük/küçük harf duyarsız).
     * Bu Android'in davranışı; kaba bir ön eleme. Tam eşleşmeyi eşleştirici kendisi kontrol eder.
     */
    fun byText(text: String): List<NodeSnapshot>
}

/**
 * Bir kopya ağaç üzerinde arama. Bilgisayardaki testler için: Android'in arama davranışını
 * (ID'de birebir, metin/açıklamada "içerir") taklit eder.
 */
class TreeNodeSearch(private val root: NodeSnapshot) : NodeSearch {

    override fun byViewId(viewId: String) = collect { it.viewId == viewId }

    override fun byText(text: String) = collect {
        it.text?.contains(text, ignoreCase = true) == true ||
            it.description?.contains(text, ignoreCase = true) == true
    }

    private fun collect(predicate: (NodeSnapshot) -> Boolean): List<NodeSnapshot> {
        val found = mutableListOf<NodeSnapshot>()
        fun visit(node: NodeSnapshot) {
            if (predicate(node)) found += node.copy(children = emptyList())
            node.children.forEach { visit(it) }
        }
        visit(root)
        return found
    }
}
