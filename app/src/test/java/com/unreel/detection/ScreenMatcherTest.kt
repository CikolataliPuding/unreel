package com.unreel.detection

import com.unreel.rules.AppRules
import com.unreel.rules.SignalSet
import com.unreel.screen.Bounds
import com.unreel.screen.NodeSearch
import com.unreel.screen.NodeSnapshot
import com.unreel.screen.TreeNodeSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Örnek ağaçlar OPPO (TR) ve Xiaomi (EN) cihaz dökümlerinden sadeleştirildi.
 */
class ScreenMatcherTest {

    private val instagram = AppRules(
        tab = SignalSet(
            viewIds = listOf("com.instagram.android:id/clips_tab"),
            descriptions = listOf("Reels"), texts = emptyList(), verified = true, requireClickable = true,
        ),
        viewer = SignalSet(
            viewIds = listOf("com.instagram.android:id/clips_viewer_container"),
            descriptions = emptyList(), texts = emptyList(), verified = true,
        ),
    )

    private val youtube = AppRules(
        tab = SignalSet(emptyList(), listOf("Shorts"), emptyList(), verified = true, requireClickable = true),
        viewer = SignalSet(listOf("com.google.android.youtube:id/reel_recycler"), emptyList(), emptyList(), verified = true),
    )

    private fun node(
        viewId: String? = null,
        description: String? = null,
        text: String? = null,
        clickable: Boolean = false,
        visible: Boolean = true,
        bounds: Bounds = Bounds(0, 0, 10, 10),
        children: List<NodeSnapshot> = emptyList(),
    ) = NodeSnapshot("android.widget.FrameLayout", viewId, text, description, bounds, clickable, visible, children)

    private val instagramTab = node(
        viewId = "com.instagram.android:id/clips_tab", description = "Reels", clickable = true,
        bounds = Bounds(216, 2064, 432, 2208),
    )

    /** Kopya ağaç üzerinde, Android aramasını taklit eden arayla tespit. */
    private fun detect(root: NodeSnapshot, rules: AppRules) = ScreenMatcher.detect(TreeNodeSearch(root), rules)

    /** Kaç arama yapıldığını sayan sarmalayıcı. */
    private class CountingSearch(private val inner: NodeSearch) : NodeSearch {
        var calls = 0
        override fun byViewId(viewId: String) = inner.byViewId(viewId).also { calls++ }
        override fun byText(text: String) = inner.byText(text).also { calls++ }
    }

    private val screen = Bounds(0, 0, 1080, 2340)

    @Test
    fun `tam boyutlu goruntuleyici ekran boyutu verilince de sayilir`() {
        // OPPO dökümündeki gerçek konum: ekranın ~%84'ü.
        val tree = node(children = listOf(
            node(viewId = "com.instagram.android:id/clips_viewer_container", bounds = Bounds(0, 96, 1080, 2064))
        ))

        assertTrue(ScreenMatcher.detect(TreeNodeSearch(tree), instagram, screen).viewerOpen)
    }

    @Test
    fun `kucuk pencerede oynayan goruntuleyici sayilmaz`() {
        // Resim içinde resim: ekranın köşesinde küçük bir pencere.
        val pip = node(children = listOf(
            node(viewId = "com.google.android.youtube:id/reel_recycler", bounds = Bounds(600, 1500, 1040, 2280))
        ))

        assertFalse(ScreenMatcher.detect(TreeNodeSearch(pip), youtube, screen).viewerOpen)
    }

    @Test
    fun `sekmeler boyuttan etkilenmez`() {
        val tree = node(children = listOf(instagramTab))

        assertEquals(1, ScreenMatcher.detect(TreeNodeSearch(tree), instagram, screen).tabs.size)
    }

    @Test
    fun `ayni sekme ID ve aciklamadan bulunsa da bir kez sayilir`() {
        assertEquals(listOf(Bounds(216, 2064, 432, 2208)), detect(node(children = listOf(instagramTab)), instagram).tabs)
    }

    @Test
    fun `goruntuleyici ilk ID'de bulununca diger aramalar yapilmaz`() {
        val rules = instagram.copy(
            viewer = instagram.viewer.copy(viewIds = listOf("a:id/first", "a:id/second", "a:id/third")),
            tab = SignalSet.EMPTY,
        )
        val search = CountingSearch(TreeNodeSearch(node(children = listOf(node(viewId = "a:id/first")))))

        assertTrue(ScreenMatcher.detect(search, rules).viewerOpen)
        assertEquals(1, search.calls)
    }

    @Test
    fun `ayni ifade aciklama ve metinde varsa bir kez aranir`() {
        val rules = AppRules(
            tab = SignalSet(emptyList(), listOf("Reels"), listOf("reels"), verified = true),
            viewer = SignalSet.EMPTY,
        )
        val search = CountingSearch(TreeNodeSearch(node()))

        ScreenMatcher.detect(search, rules)

        assertEquals(1, search.calls)
    }

    @Test
    fun `gorunur goruntuleyici ID'si acik sayilir`() {
        val tree = node(children = listOf(node(viewId = "com.instagram.android:id/clips_viewer_container"), instagramTab))

        val detection = detect(tree, instagram)

        assertTrue(detection.viewerOpen)
        assertEquals("id=com.instagram.android:id/clips_viewer_container", detection.viewerMatch)
        assertEquals(listOf(Bounds(216, 2064, 432, 2208)), detection.tabs)
    }

    @Test
    fun `gizli goruntuleyici sayilmaz`() {
        val tree = node(children = listOf(node(viewId = "com.instagram.android:id/clips_viewer_container", visible = false)))

        assertFalse(detect(tree, instagram).viewerOpen)
    }

    @Test
    fun `ana akis Reels acmaz, sekme yine bulunur`() {
        // Akışta "Reels" geçen ama tam eşleşmeyen açıklamalar var.
        val feed = node(
            children = listOf(
                node(description = "Reels tepsi kapsayıcısı"),
                node(description = "burcu'dan Reels videosu. Oynatmak veya duraklatmak için dokun."),
                instagramTab,
            )
        )

        val detection = detect(feed, instagram)

        assertFalse(detection.viewerOpen)
        assertEquals(1, detection.tabs.size)
    }

    @Test
    fun `YouTube raf basligi sekme sayilmaz, alt menu dugmesi sayilir`() {
        val home = node(
            children = listOf(
                node(description = "Shorts", text = "Shorts", bounds = Bounds(192, 440, 342, 500)), // raf başlığı, tıklanamaz
                node(description = "Shorts", clickable = true, bounds = Bounds(244, 2520, 488, 2664)), // alt menü
            )
        )

        assertEquals(listOf(Bounds(244, 2520, 488, 2664)), detect(home, youtube).tabs)
    }

    @Test
    fun `aciklama buyuk kucuk harf ve bosluk duyarsiz`() {
        val reason = ScreenMatcher.matchReason(node(description = " shorts ", clickable = true), youtube.tab)

        assertEquals("desc=\"shorts\"", reason)
    }

    @Test
    fun `view ID birebir karsilastirilir`() {
        val reason = ScreenMatcher.matchReason(
            node(viewId = "COM.INSTAGRAM.ANDROID:ID/CLIPS_VIEWER_CONTAINER"), instagram.viewer
        )

        assertNull(reason)
    }

    @Test
    fun `metin sinyali de eslesir`() {
        val signals = SignalSet(emptyList(), emptyList(), listOf("Reels"), verified = false)

        assertEquals("text=\"Reels\"", ScreenMatcher.matchReason(node(text = "Reels"), signals))
    }

    @Test
    fun `bos kural hicbir seyle eslesmez`() {
        val tree = node(viewId = "x:id/y", description = "Reels", text = "Reels", clickable = true)

        val detection = detect(tree, AppRules(SignalSet.EMPTY, SignalSet.EMPTY))

        assertFalse(detection.viewerOpen)
        assertTrue(detection.tabs.isEmpty())
    }
}
