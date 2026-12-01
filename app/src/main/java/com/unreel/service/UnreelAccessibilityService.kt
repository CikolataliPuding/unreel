package com.unreel.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.unreel.BuildConfig
import com.unreel.block.BlockAction
import com.unreel.block.BlockController
import com.unreel.block.HideReason
import com.unreel.overlay.CurtainOverlay
import com.unreel.overlay.TabCoverOverlay
import com.unreel.debug.TreeFormatter
import com.unreel.detection.Detection
import com.unreel.detection.ScanThrottle
import com.unreel.detection.ScreenMatcher
import com.unreel.rules.Rules
import com.unreel.rules.RulesException
import com.unreel.rules.RulesRepository
import com.unreel.rules.TabCover
import com.unreel.screen.AccessibilityNodeSearch
import com.unreel.screen.Bounds
import com.unreel.screen.NodeSnapshots
import com.unreel.screen.TreeSnapshot

/**
 * Unreel'in kalbi. Sistem bu servise sadece accessibility_service_config.xml'deki
 * paketlerden (Instagram, YouTube) gelen olayları iletir.
 *
 * Akış: olay gelir → [ScanThrottle] ne zaman taranacağına karar verir → sistem aramasıyla aday düğümler
 * alınır → [ScreenMatcher] Reels/Shorts görüntüleyicisini ve sekmeleri bulur → durum değiştiyse loglanır.
 * Görüntüleyici açıksa [BlockController] perde + otomatik geri kararı verir; alt menüdeki sekme
 * [TabCoverOverlay] ile menü rengiyle örtülür.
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

    // Engelleme: karar durum makinesinde, uygulama burada.
    private val blockController = BlockController()
    private lateinit var curtain: CurtainOverlay
    private lateinit var tabCover: TabCoverOverlay
    private val checkRunnable = Runnable { runBlockCheck() }

    /** Taramayı tetikleyen ilk olayın zamanı; "olaydan perdeye kaç ms" ölçümü için. */
    private var triggerEventTime: Long? = null

    /** Sıradaki tarama hedef uygulamadan gelen bir olayla mı tetiklendi? (takip taraması kararı için) */
    private var scanTriggeredByTarget = false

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

        curtain = CurtainOverlay(this)
        tabCover = TabCoverOverlay(this)
        if (BuildConfig.DEBUG) registerDumpReceiver()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val currentRules = rules ?: return
        val packageName = event.packageName?.toString() ?: return
        // Kendi overlay pencerelerimizin olayları: bizi ilgilendirmez.
        if (packageName == this.packageName) return
        val isTarget = packageName in currentRules.apps

        when (event.eventType) {
            // Yeni ekran: beklemeden tara (CLAUDE.md). Planlanmış taramaya gerek kalmaz.
            // Hedef DIŞI bir uygulamadan da gelir (servis artık paket filtresiz): kullanıcı ana ekrana
            // ya da başka uygulamaya geçti mi diye bakmak için. scan() o durumda içerik okumaz,
            // sadece öndeki uygulamanın paket adına bakıp overlay'leri kaldırır.
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handler.removeCallbacks(scanRunnable)
                if (isTarget && triggerEventTime == null) triggerEventTime = event.eventTime
                // Hedef uygulamada ekran değişti: pencere geçişi sürüyor olabilir, takip bütçesini doldur.
                if (isTarget) throttle.onTargetScreenChanged()
                scanTriggeredByTarget = isTarget
                // Debug'da hedef uygulamanın yeni ekranının ağacı da dökülür (ID bulmak için).
                scan(dumpReason = if (BuildConfig.DEBUG && isTarget) "ekran=${event.className}" else null)
            }
            // İçerik değişti: çok sık gelir, throttle seyreltir. Diğer uygulamalarınki hemen atılır.
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (!isTarget) return
                if (triggerEventTime == null) triggerEventTime = event.eventTime
                scanTriggeredByTarget = true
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
        val fromTarget = scanTriggeredByTarget
        scanTriggeredByTarget = false

        val root = rootInActiveWindow
        if (root == null) {
            // Pencere geçişinde aktif pencere kısa bir an olmayabilir. Eskiden burada sessizce
            // çıkılıyordu ve perde ~1,5 sn gecikiyordu; artık olay hedef uygulamadan geldiyse tekrar denenir.
            if (fromTarget) scheduleFollowUp("aktif pencere yok")
            return
        }
        try {
            val packageName = root.packageName?.toString()
            val appRules = packageName?.let { rules?.apps?.get(it) }
            if (appRules != null) {
                throttle.onSawTarget()
            } else if (fromTarget) {
                // Olay hedef uygulamadan geldi ama öndeki pencere başkası (örn. küçük pencere menüsü).
                scheduleFollowUp("öndeki pencere $packageName")
            }
            val search = AccessibilityNodeSearch(root)
            val detection = if (appRules != null) {
                ScreenMatcher.detect(search, appRules, screenBounds())
            } else {
                Detection(viewerMatch = null, tabs = emptyList())
            }
            val elapsed = SystemClock.uptimeMillis() - startedAt

            report(packageName, detection, search.callCount, elapsed)
            // Sekme örtüsü: hedef dışı uygulamada sekme listesi boş → örtüler kalkar.
            tabCover.update(detection.tabs, coverColor(appRules?.tabCover ?: TabCover.DEFAULT))
            // Engelleme kararı dökümden ÖNCE: debug dökümü yavaş, perdeyi geciktirmemeli.
            applyBlockActions(blockController.onDetection(detection.viewerOpen, SystemClock.uptimeMillis()))
            // Sadece hedef uygulamalar dökülür: başka bir uygulamanın ekranı asla okunmaz.
            if (dumpReason != null && appRules != null) dump(packageName, NodeSnapshots.snapshot(root), dumpReason)
        } finally {
            NodeSnapshots.recycleIfNeeded(root)
            triggerEventTime = null
        }
    }

    /**
     * Telefon koyu temadaysa koyu, değilse açık menü rengi. Instagram/YouTube varsayılan olarak
     * sistem temasını izler; uygulama içinden farklı tema seçilmişse renk tutmayabilir (bilinen sınır).
     */
    private fun coverColor(cover: TabCover): Int {
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (nightMode == Configuration.UI_MODE_NIGHT_YES) cover.dark else cover.light
    }

    /**
     * Ekranın boyutu (piksel). Her taramada yeniden okunur: telefon döndürülünce değişir.
     * Küçük pencerede oynayan görüntüleyiciyi elemek için eşleştiriciye verilir.
     */
    private fun screenBounds(): Bounds {
        val metrics = resources.displayMetrics
        return Bounds(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    /**
     * Hedef uygulamayı göremeyen taramadan sonra kısa aralıkla yeniden dene (bütçe [ScanThrottle]'da).
     * Debug'da sebep loglanır: gecikmelerin pencere geçişinden kaynaklandığını görebilmek için.
     */
    private fun scheduleFollowUp(reason: String) {
        val delay = throttle.onMissedTarget()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Tarama hedefi göremedi ($reason), takip: ${delay?.let { "$it ms sonra" } ?: "yok, bütçe bitti"}")
        }
        if (delay != null) {
            scanTriggeredByTarget = true
            handler.removeCallbacks(scanRunnable)
            handler.postDelayed(scanRunnable, delay)
        }
    }

    /** Planlanan kontrol: önce güncel durumu tara, sonra durum makinesine sor. */
    private fun runBlockCheck() {
        handler.removeCallbacks(scanRunnable)
        scan()
        applyBlockActions(blockController.onTimer(SystemClock.uptimeMillis()))
    }

    /** Durum makinesinin kararlarını uygular. */
    private fun applyBlockActions(actions: List<BlockAction>) {
        for (action in actions) {
            when (action) {
                BlockAction.ShowCurtain -> {
                    curtain.show()
                    val since = triggerEventTime?.let { " olaydan ${SystemClock.uptimeMillis() - it} ms sonra" } ?: ""
                    Log.i(TAG, "Perde açıldı$since")
                }
                is BlockAction.PressBack -> {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    Log.i(TAG, "Geri basıldı (${action.attempt})")
                }
                is BlockAction.HideCurtain -> {
                    curtain.hide()
                    val reason = when (action.reason) {
                        HideReason.CLOSED -> "görüntüleyici kapandı"
                        HideReason.TIMEOUT -> "emniyet süresi doldu"
                    }
                    Log.i(TAG, "Perde kaldırıldı ($reason)")
                }
                is BlockAction.ScheduleCheck -> {
                    handler.removeCallbacks(checkRunnable)
                    handler.postDelayed(checkRunnable, action.delayMs)
                }
            }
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
        // Servis kapanırken ekranda perde kalmamalı.
        if (::curtain.isInitialized) curtain.hide()
        if (::tabCover.isInitialized) tabCover.clear()
        dumpReceiver?.let { unregisterReceiver(it) }
        dumpReceiver = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "Unreel"
        const val ACTION_DUMP_TREE = "com.unreel.debug.DUMP_TREE"
    }
}
