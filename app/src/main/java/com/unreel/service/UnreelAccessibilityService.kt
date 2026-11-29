package com.unreel.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.unreel.BuildConfig
import com.unreel.rules.Rules
import com.unreel.rules.RulesException
import com.unreel.rules.RulesRepository

/**
 * Unreel'in kalbi. Sistem bu servise sadece accessibility_service_config.xml'deki
 * paketlerden (Instagram, YouTube) gelen olayları iletir.
 *
 * Bu aşamada sadece kuralları yükler ve debug sürümde olayları loglar.
 * Tespit, perde ve sekme kilidi sonraki oturumlarda eklenecek.
 */
class UnreelAccessibilityService : AccessibilityService() {

    private var rules: Rules? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Kural dosyası okunamazsa servisi çökertmek yerine logluyoruz; kurallar olmadan
        // servis hiçbir şeyi engellemez (yanlış tetiklenmektense hiç tetiklenmemek daha güvenli).
        rules = try {
            RulesRepository(this).load().also {
                Log.i(TAG, "Kurallar yüklendi, rulesVersion=${it.rulesVersion}, uygulama sayısı=${it.apps.size}")
            }
        } catch (e: RulesException) {
            Log.e(TAG, "Kurallar yüklenemedi", e)
            null
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "${AccessibilityEvent.eventTypeToString(event.eventType)} paket=${event.packageName}")
        }
    }

    override fun onInterrupt() {
        // Sesli/dokunsal geri bildirim vermediğimiz için kesintide yapılacak bir şey yok.
    }

    companion object {
        const val TAG = "Unreel"
    }
}
