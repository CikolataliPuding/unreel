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
    fun `ilk acilista perde ve geri hemen`() {
        val c = controller()

        assertEquals(listOf(ShowCurtain, PressBack(1), ScheduleCheck(600)), c.onDetection(viewerOpen = true, now = 0))
        assertTrue(c.curtainShown)
    }

    @Test
    fun `kapandiktan sonra perde mesaj suresi dolana kadar kalir`() {
        val c = controller()
        c.onDetection(true, now = 0)

        // Geri işe yaradı, 300'de kapandı: perde 1500'e kadar kalmalı → 1200 ms sonra tekrar bak.
        assertEquals(listOf(ScheduleCheck(1200)), c.onDetection(false, now = 300))
        assertTrue(c.curtainShown)
        assertEquals(listOf(HideCurtain(HideReason.CLOSED)), c.onTimer(now = 1500))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `mesaj suresi gecmisse kapaninca hemen kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(listOf(HideCurtain(HideReason.CLOSED)), c.onDetection(false, now = 1600))
    }

    @Test
    fun `hedef uygulamadan cikinca perde hemen kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(
            listOf(HideCurtain(HideReason.LEFT_APP)),
            c.onDetection(viewerOpen = false, now = 200, inTargetApp = false),
        )
        assertFalse(c.curtainShown)
    }

    @Test
    fun `perde yokken uygulamadan cikmak bir sey yapmaz`() {
        assertEquals(emptyList<BlockAction>(), controller().onDetection(false, now = 0, inTargetApp = false))
    }

    @Test
    fun `perde acikken tekrar acik gorulmesi yeni is uretmez`() {
        val c = controller()
        c.onDetection(true, now = 0)

        assertEquals(emptyList<BlockAction>(), c.onDetection(true, now = 100))
    }

    @Test
    fun `perde yokken kapali gorulmesi bir sey yapmaz`() {
        assertEquals(emptyList<BlockAction>(), controller().onDetection(false, now = 0))
    }

    @Test
    fun `geri ise yaramazsa tekrar denenir, en fazla uc kez`() {
        val c = controller()
        val first = c.onDetection(true, now = 0).filterIsInstance<PressBack>()
        val later = listOf(600L, 1200L, 1800L).flatMap { check(c, it, stillOpen = true) }
            .filterIsInstance<PressBack>()

        assertEquals(listOf(PressBack(1), PressBack(2), PressBack(3)), first + later)
        assertTrue(c.curtainShown) // perde, görüntüleyici açık kaldıkça kalır
    }

    @Test
    fun `mesaj sirasinda yeniden acilirsa tekrar geri basilir`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(false, now = 300) // kapandı, mesaj gösteriliyor
        c.onDetection(true, now = 500) // kullanıcı yeniden açmayı denedi

        assertEquals(PressBack(2), c.onTimer(now = 600).first())
    }

    @Test
    fun `acik gorulmeyince emniyet suresi dolunca perde kalkar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        // Yeniden taramada pencere bulunamadı (açık da kapalı da görülmedi): sadece zamanlayıcı.
        c.onTimer(now = 600)

        assertEquals(listOf(HideCurtain(HideReason.TIMEOUT)), c.onTimer(now = 1500))
        assertFalse(c.curtainShown)
    }

    @Test
    fun `kapandiktan sonra yeniden acilirsa bastan baslar`() {
        val c = controller()
        c.onDetection(true, now = 0)
        c.onDetection(false, now = 1600)

        assertEquals(listOf(ShowCurtain, PressBack(1), ScheduleCheck(600)), c.onDetection(true, now = 5000))
    }
}
