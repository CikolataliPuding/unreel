package com.unreel.overlay

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowInsets
import android.view.WindowManager
import com.unreel.screen.Bounds

/**
 * Ekranın, sistem çubukları (durum çubuğu, gezinme çubuğu / hareket alanı, çentik) DIŞINDA kalan kısmı.
 *
 * Perde bu alanı kaplar, çubuklara asla taşmaz. Bunu pencerenin varsayılan davranışına bırakmıyoruz,
 * açıkça hesaplıyoruz: perde dokunuş yuttuğu için çubuklar kapanırsa kullanıcı telefonda hapsolur
 * (CLAUDE.md: "asla hapsetme").
 */
object SystemBars {

    fun contentArea(context: Context, windowManager: WindowManager): Bounds =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            contentAreaApi30(windowManager)
        } else {
            contentAreaLegacy(context, windowManager)
        }

    /** Android 11+: sistemin bildirdiği gerçek boşluklar (çubuklar gizli olsa bile ayrılan alan). */
    private fun contentAreaApi30(windowManager: WindowManager): Bounds {
        val metrics = windowManager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        )
        val screen = metrics.bounds
        return Bounds(
            left = screen.left + insets.left,
            top = screen.top + insets.top,
            right = screen.right - insets.right,
            bottom = screen.bottom - insets.bottom,
        )
    }

    /**
     * Android 8–10: sistemin kendi boyut kaynaklarından tahmin. Yatayda gezinme çubuğu sağa geçer.
     * (Doğrulanmalı: elimizde Android 10 ve altı bir cihaz yok.)
     */
    @Suppress("DEPRECATION", "DiscouragedApi", "InternalInsetResource")
    private fun contentAreaLegacy(context: Context, windowManager: WindowManager): Bounds {
        val real = DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
        fun systemDimen(name: String): Int {
            val id = context.resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        }
        val statusBar = systemDimen("status_bar_height")
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return if (landscape) {
            Bounds(0, statusBar, real.widthPixels - systemDimen("navigation_bar_width"), real.heightPixels)
        } else {
            Bounds(0, statusBar, real.widthPixels, real.heightPixels - systemDimen("navigation_bar_height"))
        }
    }
}
