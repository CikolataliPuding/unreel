package com.unreel.block

import com.unreel.block.BlockAction.HideCurtain
import com.unreel.block.BlockAction.PressBack
import com.unreel.block.BlockAction.ScheduleCheck
import com.unreel.block.BlockAction.ShowCurtain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockControllerTest {

    private fun controller() =
        BlockController(retryMs = 600, maxBacks = 3, holdMs = 1500, limitMs = 3000, cooldownMs = 5000)

    /** Küçük pencerede oynayan Shorts: her taramada "açık" görünür, geri basmak işe yaramaz. */
    private fun keepSeeingOpen(c: BlockController, from: Long, until: Long, step: Long = 100): List<BlockAction> {
        val actions = mutableListOf<BlockAction>()
        var now = from
        while (now <= until) {
            actions += c.onDetection(true, now)
            actions += c.onTimer(now)
            now += step
        }
        return actions
    }

    @Test
    fun `surekli acik gorulse de perde ust sinirda kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)

        val actions = keepSeeingOpen(c, from = 100, until = 3000)

        assertTrue(actions.contains(HideCurtain(HideReason.LIMIT)))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `ust sinirdan sonra bekleme suresince perde acilmaz`() {
        val c = controller()
        c.onDetection(true, now = 0)
        keepSeeingOpen(c, from = 100, until = 3000) // 3000'de kalktı, bekleme 8000'e kadar

        val duringCooldown = keepSeeingOpen(c, from = 3100, until = 7900)

        assertFalse(duringCooldown.contains(ShowCurtain))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `bekleme bitince perde yeniden acilabilir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        keepSeeingOpen(c, from = 100, until = 3000)

        assertEquals(listOf(ShowCurtain, PressBack(1), ScheduleCheck(600)), c.onDetection(true, now = 8000))
    }

    @Test
    fun `kontrol ust sinirin dolacagi ana planlanir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(true, now = 2700)

        // Üst sınıra 200 ms kaldı → kontrol 600 değil 200 ms sonra.
        assertEquals(ScheduleCheck(200), c.onTimer(now = 2800).last())
    }

    @Test
    fun `ilk acilista perde, geri ve kontrol`() {
        val c = controller()

        assertEquals(listOf(ShowCurtain, PressBack(1), ScheduleCheck(600)), c.onDetection(viewerOpen = true, now = 0))
        assertTrue(c.curtainShown)
    }

    @Test
    fun `perde acikken tekrar acik gorulmesi yeni is uretmez`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(emptyList<BlockAction>(), c.onDetection(true, now = 100))
    }

    @Test
    fun `kapaninca perde kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(listOf(HideCurtain(HideReason.CLOSED)), c.onDetection(false, now = 300))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `perde yokken kapali gorulmesi bir sey yapmaz`() {
        assertEquals(emptyList<BlockAction>(), controller().onDetection(false, now = 0))
    }

    @Test
    fun `kontrolde hala aciksa tekrar geri basilir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(true, now = 600) // kontrol öncesi yeniden tarama: hâlâ açık

        assertEquals(listOf(PressBack(2), ScheduleCheck(600)), c.onTimer(now = 600))
    }

    @Test
    fun `en fazla uc kez geri basilir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(true, now = 600); c.onTimer(now = 600) // 2. geri
        c.onDetection(true, now = 1200); c.onTimer(now = 1200) // 3. geri
        c.onDetection(true, now = 1800)

        val actions = c.onTimer(now = 1800)

        assertFalse(actions.any { it is PressBack })
        assertTrue(c.curtainShown) // perde açık kalır, içerik görünmez
    }

    @Test
    fun `acik gorulmeyince emniyet suresi dolunca perde kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onTimer(now = 600) // yeniden taramada pencere bulunamadı, açık görülmedi

        assertEquals(listOf(HideCurtain(HideReason.TIMEOUT)), c.onTimer(now = 1500))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `kontrol emniyet suresinin bitecegi ana planlanir`() {
        val c = controller()
        c.onDetection(true, now = 0)

        // Son açık görülme 0'da; 1200'de kalan süre 300 ms → kontrol 600 değil 300 ms sonra.
        assertEquals(ScheduleCheck(300), c.onTimer(now = 1200).last())
    }

    @Test
    fun `acik goruldukce emniyet suresi yenilenir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(true, now = 1400)

        assertTrue(c.onTimer(now = 1600).none { it is HideCurtain })
    }

    @Test
    fun `kapandiktan sonra yeniden acilirsa sayac bastan baslar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(false, now = 300)

        assertEquals(listOf(ShowCurtain, PressBack(1), ScheduleCheck(600)), c.onDetection(true, now = 5000))
    }
}
