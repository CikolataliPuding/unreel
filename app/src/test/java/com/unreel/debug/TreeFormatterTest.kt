package com.unreel.debug

import com.unreel.screen.Bounds
import com.unreel.screen.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeFormatterTest {

    private fun node(
        className: String? = "android.widget.FrameLayout",
        viewId: String? = null,
        text: String? = null,
        description: String? = null,
        clickable: Boolean = false,
        visible: Boolean = true,
        children: List<NodeSnapshot> = emptyList(),
    ) = NodeSnapshot(className, viewId, text, description, Bounds(0, 0, 10, 10), clickable, visible, children)

    @Test
    fun `girinti derinligi ve sira korunur`() {
        val tree = node(
            children = listOf(
                node(className = "android.widget.LinearLayout", children = listOf(node(className = "android.widget.TextView"))),
                node(className = "android.view.View"),
            )
        )

        assertEquals(
            listOf(
                "FrameLayout [0,0,10,10]",
                "  LinearLayout [0,0,10,10]",
                "    TextView [0,0,10,10]",
                "  View [0,0,10,10]",
            ),
            TreeFormatter.format(tree),
        )
    }

    @Test
    fun `tum alanlar dolu dugum tek satirda yazilir`() {
        val line = TreeFormatter.describe(
            node(viewId = "com.instagram.android:id/tab", text = "Reels", description = "Reels", clickable = true)
        )

        assertEquals(
            "FrameLayout id=com.instagram.android:id/tab text=\"Reels\" desc=\"Reels\" click [0,0,10,10]",
            line,
        )
    }

    @Test
    fun `bos alanlar yazilmaz`() {
        val line = TreeFormatter.describe(node(viewId = "", text = "  ", description = null))

        assertEquals("FrameLayout [0,0,10,10]", line)
    }

    @Test
    fun `sinif adi yoksa soru isareti yazilir`() {
        assertEquals("? [0,0,10,10]", TreeFormatter.describe(node(className = null)))
    }

    @Test
    fun `gorunmeyen dugum gizli olarak isaretlenir`() {
        assertTrue(TreeFormatter.describe(node(visible = false)).contains(" gizli "))
        assertFalse(TreeFormatter.describe(node(visible = true)).contains("gizli"))
    }

    @Test
    fun `uzun metin kesilir`() {
        val line = TreeFormatter.describe(node(text = "a".repeat(200)))

        assertTrue(line.contains("text=\"" + "a".repeat(TreeFormatter.MAX_TEXT_LENGTH) + "…\""))
    }

    @Test
    fun `satir sonu ve tirnak kacirilir`() {
        val line = TreeFormatter.describe(node(text = "bir\r\niki \"üç\""))

        assertTrue(line.contains("text=\"bir\\niki \\\"üç\\\"\""))
        assertFalse(line.contains("\n"))
    }
}
