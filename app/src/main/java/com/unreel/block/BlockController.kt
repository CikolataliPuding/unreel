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
    /** Kesin üst sınır doldu; perde ne olursa olsun kalkar. */
    LIMIT,
}

/**
 * Reels/Shorts görüntüleyicisi açılınca ne yapılacağına karar veren durum makinesi.
 * Saf Kotlin: zamanı parametre olarak alır, bilgisayarda test edilir.
 *
 * Akış:
 * 1. Görüntüleyici açık görüldü → perde + geri + kısa süre sonra kontrol.
 * 2. Kontrolde hâlâ açık → tekrar geri (en fazla [maxBacks] kez; sonsuz geri döngüsü olmasın).
 * 3. Kapandığı görüldü → perde kalkar.
 * 4. [holdMs] boyunca "açık" görülmediyse perde kalkar (emniyet süresi).
 * 5. Perde açıldıktan [limitMs] sonra NE OLURSA OLSUN kalkar ve [cooldownMs] boyunca yeniden açılmaz.
 *
 * 5. kural neden var? Shorts küçük pencerede oynarken perde ana ekranda takılı kaldı ve telefon
 * kullanılamaz hale geldi. İlke: Unreel kullanıcıyı asla hapsetmez; Reels'i bir an kaçırmak,
 * telefonu kilitlemekten her zaman daha iyidir. Bu sınırı hiçbir olay uzatamaz.
 */
class BlockController(
    private val retryMs: Long = 600,
    private val maxBacks: Int = 3,
    private val holdMs: Long = 1500,
    private val limitMs: Long = 3000,
    private val cooldownMs: Long = 5000,
) {
    var curtainShown = false
        private set
    private var backs = 0
    private var shownAt = 0L
    private var lastOpenAt = 0L
    private var cooldownUntil = Long.MIN_VALUE

    /** Her taramadan sonra çağrılır. */
    fun onDetection(viewerOpen: Boolean, now: Long): List<BlockAction> {
        if (viewerOpen) {
            lastOpenAt = now
            if (curtainShown) return emptyList() // zaten ilgileniyoruz; kararı zamanlayıcı verir
            if (now < cooldownUntil) return emptyList() // üst sınırdan sonra bekleme süresi
            curtainShown = true
            shownAt = now
            backs = 1
            return listOf(BlockAction.ShowCurtain, BlockAction.PressBack(1), BlockAction.ScheduleCheck(retryMs))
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

        val sinceShown = now - shownAt
        if (sinceShown >= limitMs) {
            reset()
            cooldownUntil = now + cooldownMs
            return listOf(BlockAction.HideCurtain(HideReason.LIMIT))
        }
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
        // Bir sonraki kontrol: tekrar deneme, emniyet süresi ve üst sınırdan hangisi önce gelirse.
        actions += BlockAction.ScheduleCheck(minOf(retryMs, holdMs - sinceOpen, limitMs - sinceShown))
        return actions
    }

    private fun reset() {
        curtainShown = false
        backs = 0
    }
}
