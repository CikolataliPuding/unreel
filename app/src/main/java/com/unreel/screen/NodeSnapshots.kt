package com.unreel.screen

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Canlı erişilebilirlik ağacını [NodeSnapshot] ağacına kopyalar. Android'e bağımlı tek parça bu;
 * geri kalan döküm mantığı (TreeFormatter) saf Kotlin.
 */
object NodeSnapshots {

    /** Çok büyük ağaçlarda takılmamak için üst sınırlar; aşılırsa döküm kesilir ve işaretlenir. */
    const val MAX_NODES = 3000
    const val MAX_DEPTH = 60

    /** Kökü çağıran taraf yönetir (recycle etmek onun işi); çocukları burada temizlenir. */
    fun snapshot(root: AccessibilityNodeInfo): TreeSnapshot {
        var count = 0
        var truncated = false

        // Özyinelemeli kopyalama: önce düğümü say, sonra çocuklarına in.
        fun copy(node: AccessibilityNodeInfo, depth: Int): NodeSnapshot {
            count++
            val children = ArrayList<NodeSnapshot>()
            if (depth >= MAX_DEPTH) {
                if (node.childCount > 0) truncated = true
            } else {
                for (i in 0 until node.childCount) {
                    if (count >= MAX_NODES) {
                        truncated = true
                        break
                    }
                    // getChild null dönebilir: ekran tam o anda değişmiş olabilir.
                    val child = node.getChild(i) ?: continue
                    try {
                        children += copy(child, depth + 1)
                    } finally {
                        recycleIfNeeded(child)
                    }
                }
            }

            return copyNode(node, children)
        }

        val tree = copy(root, depth = 0)
        return TreeSnapshot(tree, count, truncated)
    }

    /**
     * Tek düğümün alanlarını kopyalar; çocuklara inmez. Hem tam ağaç dökümü hem sistem aramasından
     * dönen aday düğümler bunu kullanır.
     */
    fun copyNode(node: AccessibilityNodeInfo, children: List<NodeSnapshot> = emptyList()): NodeSnapshot {
        val rect = Rect().also { node.getBoundsInScreen(it) }
        return NodeSnapshot(
            className = node.className?.toString(),
            viewId = node.viewIdResourceName,
            text = node.text?.toString(),
            description = node.contentDescription?.toString(),
            bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom),
            clickable = node.isClickable,
            visible = node.isVisibleToUser,
            children = children,
        )
    }

    /**
     * Android 13 (API 33) öncesinde düğümler bir havuzdan gelir ve iş bitince geri verilmeleri
     * (recycle) gerekir; yoksa bellek sızar. 33+'da gereksiz ve deprecated.
     */
    @Suppress("DEPRECATION")
    fun recycleIfNeeded(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
