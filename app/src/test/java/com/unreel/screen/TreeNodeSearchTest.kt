package com.unreel.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeNodeSearchTest {

    private fun node(
        viewId: String? = null,
        text: String? = null,
        description: String? = null,
        children: List<NodeSnapshot> = emptyList(),
    ) = NodeSnapshot("android.view.View", viewId, text, description, Bounds(0, 0, 1, 1), false, true, children)

    private val tree = node(
        children = listOf(
            node(viewId = "a:id/tab", description = "Reels", children = listOf(node(viewId = "a:id/icon"))),
            node(description = "Reels tepsi kapsayıcısı"),
            node(text = "SHORTS"),
            node(viewId = "a:id/tab"),
        )
    )

    @Test
    fun `ID birebir aranir ve tum eslesmeler doner`() {
        val found = TreeNodeSearch(tree).byViewId("a:id/tab")

        assertEquals(2, found.size)
        assertTrue(TreeNodeSearch(tree).byViewId("a:id/ta").isEmpty())
    }

    @Test
    fun `metin ve aciklamada icerir ve harf duyarsiz aranir`() {
        val reels = TreeNodeSearch(tree).byText("reels")
        val shorts = TreeNodeSearch(tree).byText("Shorts")

        assertEquals(listOf("Reels", "Reels tepsi kapsayıcısı"), reels.map { it.description })
        assertEquals(listOf("SHORTS"), shorts.map { it.text })
    }

    @Test
    fun `donen dugumler cocuksuzdur`() {
        val found = TreeNodeSearch(tree).byViewId("a:id/tab")

        assertTrue(found.all { it.children.isEmpty() })
    }
}
