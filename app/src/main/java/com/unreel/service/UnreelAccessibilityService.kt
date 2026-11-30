package com.unreel.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.unreel.BuildConfig
import com.unreel.debug.TreeFormatter
import com.unreel.detection.Detection
import com.unreel.detection.ScanThrottle
import com.unreel.detection.ScreenMatcher
import com.unreel.rules.Rules
import com.unreel.rules.RulesException
import com.unreel.rules.RulesRepository
import com.unreel.screen.AccessibilityNodeSearch
import com.unreel.screen.NodeSnapshots
import com.unreel.screen.TreeSnapshot

/**
 * Unreel'in kalbi. Sistem bu servise sadece accessibility_service_config.xml'deki
 * paketlerden (Instagram, YouTube) gelen olayları iletir.
 *
 * Akış: olay gelir → [ScanThrottle] ne zaman taranacağına karar verir → sistem aramasıyla aday düğümler
 * alınır → [ScreenMatcher] Reels/Shorts görüntüleyicisini ve sekmeleri bulur → durum değiştiyse loglanır.
 * Bu aşamada sadece tespit var; perde/geri ve sekme kilidi sonraki oturumlarda bu sonucu kullanacak.
 */
class UnreelAccessibilityService : AccessibilityService() {

    private var rules: Rules? = null

    // Erişilebilirlik olayları ana iş parçacığında gelir; taramaları da aynı yerde planlıyoruz.
    private val handler = Handler(Looper.getMainLooper())
    private val throttle = ScanThrottle()
    private val scanRunnable = Runnable { scan() }

    /** Son taramanın sonucu: sadece değişiklikleri loglamak için. */
    private var lastPackage: String? = null
    private var lastDetection: Detection? = null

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
        val currentRules = rules ?: return
        val packageName = event.packageName?.toString() ?: return
        if (packageName !in currentRules.apps) return

        when (event.eventType) {
            // Yeni ekran: beklemeden tara (CLAUDE.md). Planlanmış taramaya gerek kalmaz.
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handler.removeCallbacks(scanRunnable)
                // Debug'da yeni ekranın ağacı da dökülür (ID bulmak için).
                scan(dumpReason = if (BuildConfig.DEBUG) "ekran=${event.className}" else null)
            }
            // İçerik değişti: çok sık gelir, throttle seyreltir.
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                throttle.onContentChanged(SystemClock.uptimeMillis())?.let { delay ->
                    handler.postDelayed(scanRunnable, delay)
                }
            }
        }
    }

    /**
     * Aktif pencereyi tarar. Ağacın tamamı kopyalanmaz: sistem aramasıyla sadece aday düğümler alınır.
     * [dumpReason] verilirse (sadece debug) ağaç ayrıca logcat'e dökülür; bu, ölçülen sürenin dışında.
     */
    private fun scan(dumpReason: String? = null) {
        val startedAt = SystemClock.uptimeMillis()
        throttle.onScanned(startedAt)

        val root = rootInActiveWindow ?: return
        try {
            val packageName = root.packageName?.toString()
            val appRules = packageName?.let { rules?.apps?.get(it) }
            val search = AccessibilityNodeSearch(root)
            val detection = if (appRules != null) {
                ScreenMatcher.detect(search, appRules)
            } else {
                Detection(viewerMatch = null, tabs = emptyList())
            }
            val elapsed = SystemClock.uptimeMillis() - startedAt

            report(packageName, detection, search.callCount, elapsed)
            if (dumpReason != null) dump(packageName, NodeSnapshots.snapshot(root), dumpReason)
        } finally {
            NodeSnapshots.recycleIfNeeded(root)
        }
    }

    /** Sadece durum değişince loglar. Bu satırlar ekran içeriği değil, sadece ID/konum taşır. */
    private fun report(packageName: String?, detection: Detection, searchCalls: Int, elapsedMs: Long) {
        val previous = lastDetection
        val wasOpen = previous?.viewerOpen == true && lastPackage == packageName
        var changed = false

        if (detection.viewerOpen && !wasOpen) {
            Log.i(TAG, "Reels/Shorts görüntüleyicisi AÇIK (${detection.viewerMatch}) paket=$packageName")
            changed = true
        } else if (!detection.viewerOpen && previous?.viewerOpen == true) {
            Log.i(TAG, "Reels/Shorts görüntüleyicisi KAPANDI paket=$lastPackage")
            changed = true
        }
        if (detection.tabs != previous?.tabs || packageName != lastPackage) {
            val tabs = detection.tabs.joinToString().ifEmpty { "yok" }
            Log.i(TAG, "Reels/Shorts sekmesi: $tabs paket=$packageName")
            changed = true
        }
        if (changed && BuildConfig.DEBUG) {
            Log.d(TAG, "Tarama ${elapsedMs} ms, arama=$searchCalls")
        }

        lastPackage = packageName
        lastDetection = detection
    }

    /** Aktif pencerenin paket adını ve ağacının kopyasını alır. Pencere yoksa null. */
    private fun takeSnapshot(): Pair<String?, TreeSnapshot>? {
        val root = rootInActiveWindow ?: return null
        // Paket adı recycle'dan ÖNCE okunmalı: API < 33'te recycle edilen düğümün alanları silinir.
        val packageName = root.packageName?.toString()
        val tree = try {
            NodeSnapshots.snapshot(root)
        } finally {
            NodeSnapshots.recycleIfNeeded(root)
        }
        return packageName to tree
    }

    /** Ağacı logcat'e yazar. Sadece debug sürümde çağrılır. */
    private fun dump(packageName: String?, tree: TreeSnapshot, reason: String) {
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
                val snapshot = takeSnapshot()
                if (snapshot == null) {
                    Log.w(TAG, "Döküm yapılamadı: aktif pencere yok (elle (adb))")
                    return
                }
                dump(snapshot.first, snapshot.second, reason = "elle (adb)")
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
        handler.removeCallbacksAndMessages(null)
        dumpReceiver?.let { unregisterReceiver(it) }
        dumpReceiver = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "Unreel"
        const val ACTION_DUMP_TREE = "com.unreel.debug.DUMP_TREE"
    }
}
