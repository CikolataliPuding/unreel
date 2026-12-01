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
    /** Tarama görüntüleyicinin kapandığını gördü. */
    CLOSED,
    /** Bir süredir "açık" görülmedi (örn. kullanıcı başka yere geçti). */
    TIMEOUT,
}

/**
 * Reels/Shorts görüntüleyicisi açılınca ne yapılacağına karar veren durum makinesi.
 * Saf Kotlin: zamanı parametre olarak alır, bilgisayarda test edilir.
 *
 * Akış:
 * 1. Görüntüleyici açık görüldü → perde ("You UNREELed"); mesaj [messageMs] boyunca okunsun diye geri hemen basılmaz.
 * 2. Kontrolde hâlâ açık → geri (en fazla [maxBacks] kez; sonsuz geri döngüsü olmasın).
 *    Mesaj sırasında kullanıcı kendisi çıktıysa geri basılmaz (uygulamadan atılmasın).
 *    Denemeler bitince perde, görüntüleyici açık kaldıkça kalır (içerik görünmez).
 * 3. Kapandığı görüldü → perde kalkar.
 * 4. [holdMs] boyunca "açık" görülmediyse perde kalkar (emniyet süresi).
 *
 * Perde kullanıcıyı hapsetmez: içerik alanındaki dokunuşları yutar ama sistem çubuklarına taşmaz (CurtainOverlay),
 * kullanıcı uygulamadan çıkınca hemen kalkar (servis), küçük pencere "açık" sayılmaz (ScreenMatcher).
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
    private var lastOpenAt = 0L

    /** Her taramadan sonra çağrılır. */
    fun onDetection(viewerOpen: Boolean, now: Long): List<BlockAction> {
        if (viewerOpen) {
            lastOpenAt = now
            if (curtainShown) return emptyList() // zaten ilgileniyoruz; kararı zamanlayıcı verir
            curtainShown = true
            backs = 0
            return listOf(BlockAction.ShowCurtain, BlockAction.ScheduleCheck(messageMs))
        }
        if (!curtainShown) return emptyList()
        reset()
        return listOf(BlockAction.HideCurtain(HideReason.CLOSED))
    }

    /**
     * Planlanan kontrol zamanı geldiğinde çağrılır. Servis önce yeniden tarar ([onDetection]),
     * sonra bunu çağırır; böylece karar en güncel duruma göre verilir.
     */
    fun onTimer(now: Long): List<BlockAction> {
        if (!curtainShown) return emptyList()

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

    private fun reset() {
        curtainShown = false
        backs = 0
    }
}
