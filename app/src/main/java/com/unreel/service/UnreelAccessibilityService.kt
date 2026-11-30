package com.unreel.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.unreel.BuildConfig
import com.unreel.debug.TreeFormatter
import com.unreel.screen.NodeSnapshots
import com.unreel.rules.Rules
import com.unreel.rules.RulesException
import com.unreel.rules.RulesRepository

/**
 * Unreel'in kalbi. Sistem bu servise sadece accessibility_service_config.xml'deki
 * paketlerden (Instagram, YouTube) gelen olayları iletir.
 *
 * Bu aşamada kuralları yükler; debug sürümde olayları loglar ve ekran ağacını döker.
 * Tespit, perde ve sekme kilidi sonraki oturumlarda eklenecek.
 */
class UnreelAccessibilityService : AccessibilityService() {

    private var rules: Rules? = null

    /** Sadece debug sürümde dolu: adb'den gelen "ağacı dök" isteğini dinler. */
    private var dumpReceiver: BroadcastReceiver? = null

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

        if (BuildConfig.DEBUG) registerDumpReceiver()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!BuildConfig.DEBUG) return

        Log.d(TAG, "${AccessibilityEvent.eventTypeToString(event.eventType)} paket=${event.packageName}")
        // Yeni ekran/activity açıldığında otomatik döküm. CONTENT_CHANGED'de dökmüyoruz:
        // kaydırırken saniyede onlarca kez gelir ve logcat'i boğar. Onlar için adb tetikleyicisi var.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            dumpTree(reason = "ekran=${event.className}")
        }
    }

    /** Aktif pencerenin ağacını logcat'e yazar. Sadece debug sürümde çağrılır. */
    private fun dumpTree(reason: String) {
        val root = rootInActiveWindow
        if (root == null) {
            Log.w(TAG, "Döküm yapılamadı: aktif pencere yok ($reason)")
            return
        }
        // Paket adı recycle'dan ÖNCE okunmalı: API < 33'te recycle edilen düğümün alanları silinir.
        val packageName = root.packageName
        val tree = try {
            NodeSnapshots.snapshot(root)
        } finally {
            NodeSnapshots.recycleIfNeeded(root)
        }

        Log.d(TAG, "=== DÖKÜM paket=$packageName $reason ===")
        // Her satır ayrı loglanır: logcat tek mesajı ~4 KB'ta keser.
        TreeFormatter.format(tree.root).forEach { Log.d(TAG, it) }
        val cut = if (tree.truncated) " (SINIRA TAKILDI, KESİLDİ)" else ""
        Log.d(TAG, "=== DÖKÜM SONU düğüm=${tree.nodeCount}$cut ===")
    }

    /**
     * `adb shell am broadcast -a com.unreel.debug.DUMP_TREE` ile istenen anda döküm.
     * adb kabuğu başka bir uygulama sayıldığı için Android 13+'da RECEIVER_EXPORTED gerekir.
     * Release sürümde bu receiver hiç kaydedilmez.
     */
    @SuppressLint("UnspecifiedRegisterReceiverFlag") // API < 33 dalında bayrak parametresi yok
    private fun registerDumpReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                dumpTree(reason = "elle (adb)")
            }
        }
        val filter = IntentFilter(ACTION_DUMP_TREE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        dumpReceiver = receiver
        Log.i(TAG, "Döküm tetikleyicisi hazır: adb shell am broadcast -a $ACTION_DUMP_TREE")
    }

    override fun onInterrupt() {
        // Sesli/dokunsal geri bildirim vermediğimiz için kesintide yapılacak bir şey yok.
    }

    override fun onDestroy() {
        dumpReceiver?.let { unregisterReceiver(it) }
        dumpReceiver = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "Unreel"
        const val ACTION_DUMP_TREE = "com.unreel.debug.DUMP_TREE"
    }
}
