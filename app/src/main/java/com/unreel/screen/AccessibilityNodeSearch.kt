package com.unreel.screen

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Android'in kendi arama fonksiyonlarıyla aday bulur.
 *
 * Neden hızlı? Ağacı bizim kopyalamamız, her düğüm için hedef uygulamanın işlemine ayrı bir çağrı
 * demekti (Instagram'da 500 düğüm, ~1 sn). Bu fonksiyonlar aramayı hedef uygulamanın içinde
 * yapıp sonucu TEK çağrıda döndürür.
 *
 * Kök düğümü çağıran taraf yönetir; bu sınıf sadece aramadan dönen düğümleri temizler.
 */
class AccessibilityNodeSearch(private val root: AccessibilityNodeInfo) : NodeSearch {

    /** Kaç sistem araması yapıldı (performansı loglamak için). */
    var callCount = 0
        private set

    override fun byViewId(viewId: String): List<NodeSnapshot> {
        callCount++
        return copyAndRecycle(root.findAccessibilityNodeInfosByViewId(viewId))
    }

    override fun byText(text: String): List<NodeSnapshot> {
        callCount++
        return copyAndRecycle(root.findAccessibilityNodeInfosByText(text))
    }

    private fun copyAndRecycle(nodes: List<AccessibilityNodeInfo>?): List<NodeSnapshot> {
        if (nodes.isNullOrEmpty()) return emptyList()
        return nodes.map { node ->
            try {
                NodeSnapshots.copyNode(node)
            } finally {
                NodeSnapshots.recycleIfNeeded(node)
            }
        }
    }
}
