package com.unreel.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.unreel.BuildConfig
import com.unreel.screen.Bounds

/**
 * Alt menüdeki Reels/Shorts düğmesinin üstünü menü rengiyle kapatan küçük pencereler.
 * Düğme yokmuş gibi görünür ve basılamaz (dokunuşu örtü yutar).
 *
 * "Asla hapsetme" ilkesiyle çelişmez: dokunuş sadece sekmenin dikdörtgeninde yutulur,
 * ekranın geri kalanı ve gezinme çubukları serbesttir.
 */
class TabCoverOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val views = mutableListOf<View>()
    private var currentTabs: List<Bounds> = emptyList()
    private var currentColor = 0

    /**
     * Örtüleri verilen sekme konumlarına getirir. Sekme taşındıysa pencere taşınır, kaybolduysa kaldırılır.
     * Hiçbir şey değişmediyse bir şey yapmaz (her taramada çağrılabilir).
     */
    fun update(tabs: List<Bounds>, color: Int) {
        val visibleTabs = tabs.filter { it.area > 0 }
        if (visibleTabs == currentTabs && color == currentColor) return
        currentTabs = visibleTabs
        currentColor = color

        // Fazla pencereleri kaldır.
        while (views.size > visibleTabs.size) removeView(views.removeAt(views.lastIndex))

        visibleTabs.forEachIndexed { index, bounds ->
            val params = layoutParams(bounds)
            try {
                if (index < views.size) {
                    views[index].setBackgroundColor(displayColor(color))
                    windowManager.updateViewLayout(views[index], params)
                } else {
                    val view = View(context).apply { setBackgroundColor(displayColor(color)) }
                    windowManager.addView(view, params)
                    views += view
                }
            } catch (e: RuntimeException) {
                // Pencere eklenemezse/taşınamazsa çökmek yerine logla; bir sonraki taramada yeniden denenir.
                Log.e(TAG, "Sekme örtüsü güncellenemedi", e)
                currentTabs = emptyList()
            }
        }
    }

    /** Tüm örtüleri kaldırır (kullanıcı hedef uygulamadan çıkınca, servis kapanınca). */
    fun clear() {
        views.forEach { removeView(it) }
        views.clear()
        currentTabs = emptyList()
    }

    private fun removeView(view: View) {
        try {
            windowManager.removeView(view)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Sekme örtüsü kaldırılamadı", e)
        }
    }

    /** Hata ayıklama modunda yarı saydam camgöbeği: örtünün nerede olduğu gözle görülsün (CLAUDE.md). */
    private fun displayColor(color: Int) = if (BuildConfig.DEBUG) DEBUG_COLOR else color

    private fun layoutParams(bounds: Bounds) = WindowManager.LayoutParams(
        bounds.right - bounds.left,
        bounds.bottom - bounds.top,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // NOT_FOCUSABLE: odak uygulamada kalsın (tarama ve geri tuşu ona gitsin).
        // LAYOUT_IN_SCREEN + NO_LIMITS: x/y ekranın sol üst köşesine göre mutlak olsun; sekme
        // konumları da ekrana göre mutlak geliyor. Dokunuşu yutar (NOT_TOUCHABLE yok) ama sadece bu dikdörtgende.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = bounds.left
        y = bounds.top
        // Çentikli ekranlarda koordinatlar kaymasın. (Doğrulanmalı: çentikli bir cihazda denenmedi.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private companion object {
        const val TAG = "Unreel"
        const val DEBUG_COLOR = 0x9900BCD4.toInt() // yarı saydam camgöbeği
    }
}
