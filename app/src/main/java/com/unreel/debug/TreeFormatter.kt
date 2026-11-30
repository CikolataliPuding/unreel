package com.unreel.debug

import com.unreel.screen.NodeSnapshot

/**
 * Ağacı insanın okuyabileceği satırlara çevirir. Her düğüm bir satır, girinti derinliği gösterir:
 *
 *     FrameLayout [0,0,1080,2400]
 *       FrameLayout id=com.instagram.android:id/tab desc="Reels" click [216,2250,432,2400]
 *
 * Kendisi loglamaz, satır listesi döndürür → bilgisayarda test edilebilir.
 */
object TreeFormatter {

    const val MAX_TEXT_LENGTH = 80
    private const val INDENT = "  "

    fun format(root: NodeSnapshot): List<String> {
        val lines = mutableListOf<String>()
        append(root, depth = 0, out = lines)
        return lines
    }

    private fun append(node: NodeSnapshot, depth: Int, out: MutableList<String>) {
        out += INDENT.repeat(depth) + describe(node)
        node.children.forEach { append(it, depth + 1, out) }
    }

    /** Tek düğümün satırı. Boş alanlar yazılmaz ki satırlar kısa ve taranabilir kalsın. */
    fun describe(node: NodeSnapshot): String {
        val parts = mutableListOf(shortClassName(node.className))
        // View ID tam haliyle: doğrudan rules.json'a kopyalanabilsin.
        node.viewId?.takeIf { it.isNotEmpty() }?.let { parts += "id=$it" }
        quote(node.text)?.let { parts += "text=$it" }
        quote(node.description)?.let { parts += "desc=$it" }
        if (node.clickable) parts += "click"
        // Görünmeyen düğümleri atlamıyoruz; ID ararken onlar da işe yarayabilir.
        if (!node.visible) parts += "gizli"
        parts += node.bounds.toString()
        return parts.joinToString(" ")
    }

    /** "android.widget.FrameLayout" → "FrameLayout". */
    private fun shortClassName(className: String?): String =
        className?.substringAfterLast('.')?.takeIf { it.isNotEmpty() } ?: "?"

    /**
     * Metni tırnak içine alır. Uzunsa keser, satır sonlarını "\n" olarak yazar
     * (yoksa tek düğüm logcat'te birden fazla satıra bölünür ve girinti bozulur).
     */
    private fun quote(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val cut = if (value.length > MAX_TEXT_LENGTH) value.take(MAX_TEXT_LENGTH) + "…" else value
        val escaped = cut
            .replace("\r", "")
            .replace("\n", "\\n")
            .replace("\"", "\\\"")
        return "\"$escaped\""
    }
}
