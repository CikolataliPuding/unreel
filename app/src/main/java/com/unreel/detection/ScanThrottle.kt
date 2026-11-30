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

    companion object {
        const val DEFAULT_INTERVAL_MS = 200L
    }
}
