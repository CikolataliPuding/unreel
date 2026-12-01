package com.unreel.block

/** Servisin uygulayacağı işler. Durum makinesi sadece karar verir, kendisi ekrana dokunmaz. */
sealed interface BlockAction {
    data object ShowCurtain : BlockAction
    /** [attempt]: kaçıncı geri basma (1'den başlar). */
    data class PressBack(val attempt: Int) : BlockAction
    data class HideCurtain(val reason: HideReason) : BlockAction
    /** [delayMs] sonra yeniden tara ve [BlockController.onTimer]'ı çağır. */
    data class ScheduleCheck(val delayMs: Long) : BlockAction
}

enum class HideReason {
    /** Görüntüleyici kapandı ve "You UNREELed" mesajı yeterince gösterildi. */
    CLOSED,
    /** Kullanıcı hedef uygulamadan çıktı (ana ekran, başka uygulama): perde hemen kalkar. */
    LEFT_APP,
    /** Bir süredir "açık" görülmedi (emniyet süresi). */
    TIMEOUT,
}

/**
 * Reels/Shorts görüntüleyicisi açılınca ne yapılacağına karar veren durum makinesi.
 * Saf Kotlin: zamanı parametre olarak alır, bilgisayarda test edilir.
 *
 * Akış:
 * 1. Görüntüleyici açık görüldü → siyah "You UNREELed" perdesi + geri HEMEN.
 *    Geri hemen basılır ki Shorts kapansın: geciktirince kullanıcı ana ekran tuşuyla Shorts'u
 *    küçük pencereye kaçırabiliyordu (OPPO'da görüldü), arkada ses de çalıyordu.
 * 2. Kontrolde hâlâ açık → tekrar geri (en fazla [maxBacks] kez; sonsuz geri döngüsü olmasın).
 * 3. Kapandığı görüldü → perde, açıldığından [messageMs] geçene kadar kalır (mesaj okunsun), sonra kalkar.
 * 4. Kullanıcı hedef uygulamadan çıktı → perde HEMEN kalkar ("asla hapsetme").
 * 5. [holdMs] boyunca "açık" görülmediyse perde kalkar (emniyet süresi).
 */
class BlockController(
    private val messageMs: Long = 1500,
    private val retryMs: Long = 600,
    private val maxBacks: Int = 3,
    private val holdMs: Long = 1500,
) {
    var curtainShown = false
        private set
    private var backs = 0
    private var shownAt = 0L
    private var lastOpenAt = 0L
    private var viewerClosed = false

    /**
     * Her taramadan sonra çağrılır.
     * @param inTargetApp öndeki uygulama Instagram/YouTube mu (değilse kullanıcı çıkmıştır).
     */
    fun onDetection(viewerOpen: Boolean, now: Long, inTargetApp: Boolean = true): List<BlockAction> {
        if (!inTargetApp) {
            if (!curtainShown) return emptyList()
            reset()
            return listOf(BlockAction.HideCurtain(HideReason.LEFT_APP))
        }
        if (viewerOpen) {
            lastOpenAt = now
            viewerClosed = false
            if (curtainShown) return emptyList() // zaten ilgileniyoruz; kararı zamanlayıcı verir
            curtainShown = true
            shownAt = now
            backs = 1
            return listOf(BlockAction.ShowCurtain, BlockAction.PressBack(1), BlockAction.ScheduleCheck(retryMs))
        }
        if (!curtainShown) return emptyList()
        viewerClosed = true
        return hideWhenMessageShown(now)
    }

    /**
     * Planlanan kontrol zamanı geldiğinde çağrılır. Servis önce yeniden tarar ([onDetection]),
     * sonra bunu çağırır; böylece karar en güncel duruma göre verilir.
     */
    fun onTimer(now: Long): List<BlockAction> {
        if (!curtainShown) return emptyList()
        if (viewerClosed) return hideWhenMessageShown(now)

        val sinceOpen = now - lastOpenAt
        if (sinceOpen >= holdMs) {
            reset()
            return listOf(BlockAction.HideCurtain(HideReason.TIMEOUT))
        }

        val actions = mutableListOf<BlockAction>()
        if (backs < maxBacks) {
            backs++
            actions += BlockAction.PressBack(backs)
        }
        // Emniyet süresinin dolacağı anı kaçırmamak için kontrolü ona göre planla.
        actions += BlockAction.ScheduleCheck(minOf(retryMs, holdMs - sinceOpen))
        return actions
    }

    /** Mesaj yeterince gösterildiyse perdeyi kaldır, değilse kalan süre kadar sonra tekrar bak. */
    private fun hideWhenMessageShown(now: Long): List<BlockAction> {
        val remaining = messageMs - (now - shownAt)
        if (remaining > 0) return listOf(BlockAction.ScheduleCheck(remaining))
        reset()
        return listOf(BlockAction.HideCurtain(HideReason.CLOSED))
    }

    private fun reset() {
        curtainShown = false
        viewerClosed = false
        backs = 0
    }
}
