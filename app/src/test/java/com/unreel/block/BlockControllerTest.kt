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

    private fun controller() = BlockController(messageMs = 1500, retryMs = 600, maxBacks = 3, holdMs = 1500)

    /** Servisin yaptığı gibi: kontrol anında önce yeniden tara, sonra zamanlayıcıyı çağır. */
    private fun check(c: BlockController, now: Long, stillOpen: Boolean): List<BlockAction> =
        c.onDetection(stillOpen, now) + c.onTimer(now)

    @Test
    fun `ilk acilista perde ve mesaj suresi kadar bekleme, hemen geri yok`() {
        val c = controller()

        assertEquals(listOf(ShowCurtain, ScheduleCheck(1500)), c.onDetection(viewerOpen = true, now = 0))
        assertTrue(c.curtainShown)
    }

    @Test
    fun `mesaj suresi dolunca hala aciksa geri basilir`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(listOf(PressBack(1), ScheduleCheck(600)), check(c, now = 1500, stillOpen = true))
    }

    @Test
    fun `mesaj sirasinda kullanici kendisi ciktiysa geri basilmaz`() {
        val c = controller()
        c.onDetection(true, now = 0)

        val actions = c.onDetection(false, now = 800) + check(c, now = 1500, stillOpen = false)

        assertEquals(listOf(HideCurtain(HideReason.CLOSED)), actions)
        assertFalse(actions.any { it is PressBack })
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
    fun `geri ise yaramazsa tekrar denenir, en fazla uc kez`() {
        val c = controller()
        c.onDetection(true, now = 0)
        val backs = listOf(1500L, 2100L, 2700L, 3300L).flatMap { check(c, it, stillOpen = true) }
            .filterIsInstance<PressBack>()

        assertEquals(listOf(PressBack(1), PressBack(2), PressBack(3)), backs)
        assertTrue(c.curtainShown) // perde, görüntüleyici açık kaldıkça kalır
    }

    @Test
    fun `acik gorulmeyince emniyet suresi dolunca perde kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        // Yeniden taramada pencere bulunamadı (açık da kapalı da görülmedi): sadece zamanlayıcı.
        assertEquals(listOf(HideCurtain(HideReason.TIMEOUT)), c.onTimer(now = 1500))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `kontrol emniyet suresinin bitecegi ana planlanir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(true, now = 1500)
        c.onTimer(now = 1500) // 1. geri

        // Son açık görülme 1500'de; 2700'de kalan süre 300 ms → kontrol 600 değil 300 ms sonra.
        assertEquals(ScheduleCheck(300), c.onTimer(now = 2700).last())
    }

    @Test
    fun `kapandiktan sonra yeniden acilirsa bastan baslar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        check(c, now = 1500, stillOpen = true)
        c.onDetection(false, now = 1800)

        assertEquals(listOf(ShowCurtain, ScheduleCheck(1500)), c.onDetection(true, now = 5000))
        assertEquals(PressBack(1), check(c, now = 6500, stillOpen = true).first())
    }
}
