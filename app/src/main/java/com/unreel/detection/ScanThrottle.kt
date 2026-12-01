package com.unreel.detection

/**
 * Ekran taramalarının ne sıklıkla yapılacağına karar verir. Saf Kotlin: saati parametre olarak
 * aldığı için bilgisayarda test edilir; zamanlamayı (Handler) servis yapar.
 *
 * Neden debounce değil throttle?
 * Debounce "olaylar susunca tara" der. Akışta otomatik oynayan bir video sürekli
 * CONTENT_CHANGED ürettiği için olaylar hiç susmaz ve tarama hiç yapılmaz.
 * Throttle ise olaylar ne kadar sık gelirse gelsin en geç [intervalMs] içinde bir tarama garanti eder.
 *
 * Kullanım:
 * - CONTENT_CHANGED → [onContentChanged]; null değilse o kadar ms sonra tarama planla.
 * - WINDOW_STATE_CHANGED → planlanmış taramayı iptal et, hemen tara.
 * - Her taramadan sonra → [onScanned].
 */
class ScanThrottle(private val intervalMs: Long = DEFAULT_INTERVAL_MS) {

    private var lastScanAt: Long? = null
    private var scanPending = false

    /**
     * @return planlanacak taramaya kalan süre (ms); zaten planlanmış bir tarama varsa null
     *   (yeni olay o taramaya "biner", ayrıca tarama gerekmez).
     */
    fun onContentChanged(now: Long): Long? {
        if (scanPending) return null
        scanPending = true
        val last = lastScanAt ?: return 0
        return (last + intervalMs - now).coerceAtLeast(0)
    }

    /** Tarama yapıldı (planlı ya da hemen). */
    fun onScanned(now: Long) {
        lastScanAt = now
        scanPending = false
    }

    // --- Takip taramaları ---------------------------------------------------------------------
    // Pencere geçişlerinde (örn. küçük pencereden tam ekrana dönüş) aktif pencere kısa bir an yok
    // ya da sistemin penceresi oluyor; o anki tarama hedef uygulamayı göremiyor. Shorts oynarken
    // YouTube sürekli olay göndermediği için bir sonraki fırsat ~1,5 sn sonra geliyordu (OPPO'da ölçüldü).
    // Çözüm: hedef uygulamadan olay geldiği hâlde onu göremeyen taramayı kısa aralıkla tekrarla,
    // ama sınırlı sayıda (sonsuz döngü olmasın).

    private var followUpsLeft = 0

    /** Hedef uygulamadan ekran değişimi geldi: takip bütçesini doldur. */
    fun onTargetScreenChanged() {
        followUpsLeft = MAX_FOLLOW_UPS
    }

    /** Tarama hedef uygulamayı gördü: geçiş bitti, bir sonraki geçiş için bütçeyi doldur. */
    fun onSawTarget() {
        followUpsLeft = MAX_FOLLOW_UPS
    }

    /**
     * Olay hedef uygulamadan geldiği hâlde tarama onu göremedi.
     * @return tekrar denemeden önce beklenecek süre (ms); bütçe bittiyse null.
     */
    fun onMissedTarget(): Long? {
        if (followUpsLeft <= 0) return null
        followUpsLeft--
        return FOLLOW_UP_DELAY_MS
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 200L
        const val FOLLOW_UP_DELAY_MS = 100L
        /** 10 × 100 ms: bir pencere geçişi en fazla ~1 sn yoklanır. */
        const val MAX_FOLLOW_UPS = 10
    }
}
