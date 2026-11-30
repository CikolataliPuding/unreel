package com.unreel.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanThrottleTest {

    @Test
    fun `ilk olay hemen taranir`() {
        assertEquals(0L, ScanThrottle(200).onContentChanged(now = 1_000))
    }

    @Test
    fun `planli tarama varken gelen olaylar ona biner`() {
        val throttle = ScanThrottle(200)
        throttle.onContentChanged(now = 1_000)

        assertNull(throttle.onContentChanged(now = 1_010))
        assertNull(throttle.onContentChanged(now = 1_050))
    }

    @Test
    fun `taramadan hemen sonra gelen olay araligin sonuna planlanir`() {
        val throttle = ScanThrottle(200)
        throttle.onContentChanged(now = 1_000)
        throttle.onScanned(now = 1_000)

        assertEquals(150L, throttle.onContentChanged(now = 1_050))
    }

    @Test
    fun `aralik gectiyse hemen taranir`() {
        val throttle = ScanThrottle(200)
        throttle.onScanned(now = 1_000)

        assertEquals(0L, throttle.onContentChanged(now = 1_500))
    }

    @Test
    fun `surekli olay akisinda tarama aclikla bitmez`() {
        // Debounce'un sorunu: her 10 ms'de bir olay gelirse "susma" anı hiç olmaz.
        // Throttle'da her 200 ms'de bir tarama yapılmalı.
        val throttle = ScanThrottle(200)
        var nextScanAt: Long? = null
        var scans = 0
        for (now in 0L until 1_000L step 10) {
            if (nextScanAt != null && now >= nextScanAt) {
                throttle.onScanned(now)
                scans++
                nextScanAt = null
            }
            throttle.onContentChanged(now)?.let { nextScanAt = now + it }
        }

        assertEquals(5, scans)
    }

    @Test
    fun `ekran degisiminde yapilan anlik tarama bekleyeni sifirlar`() {
        val throttle = ScanThrottle(200)
        throttle.onContentChanged(now = 1_000)
        // Servis WINDOW_STATE_CHANGED'de bekleyen taramayı iptal edip hemen tarar.
        throttle.onScanned(now = 1_020)

        assertEquals(180L, throttle.onContentChanged(now = 1_040))
    }
}
