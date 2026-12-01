package com.unreel.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.unreel.BuildConfig
import com.unreel.R

/**
 * Uygulama içeriğini kaplayan opak perde. Reels/Shorts görüntüleyicisi açılınca, "geri" basılıp
 * ekran değişene kadar içeriğin görünmemesi için kullanılır.
 *
 * TYPE_ACCESSIBILITY_OVERLAY: erişilebilirlik servisine özel pencere türü; "diğer uygulamaların
 * üzerinde göster" izni gerektirmez. Bu yüzden [context] erişilebilirlik servisinin kendisi olmalı.
 */
class CurtainOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    val isShowing: Boolean get() = view != null

    /** Perdeyi gösterir. Zaten açıksa bir şey yapmaz. */
    fun show() {
        if (view != null) return
        val curtain = createView()
        try {
            windowManager.addView(curtain, layoutParams())
            view = curtain
        } catch (e: RuntimeException) {
            // Pencere eklenemezse (örn. servis o anda bağlantısını kaybettiyse) çökmek yerine logla.
            Log.e(TAG, "Perde gösterilemedi", e)
        }
    }

    /** Perdeyi kaldırır. Zaten kapalıysa bir şey yapmaz. */
    fun hide() {
        val current = view ?: return
        view = null
        try {
            windowManager.removeView(current)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Perde kaldırılamadı", e)
        }
    }

    /** Siyah zemin, ortada beyaz "You UNREELed". Debug ve release'de aynı görünüm. */
    private fun createView(): View = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        addView(
            TextView(context).apply {
                setText(R.string.curtain_message)
                setTextColor(Color.WHITE)
                textSize = 32f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        // Hata ayıklama modu: perde renkli değil ama debug sürümden geldiği köşedeki etiketten belli.
        if (BuildConfig.DEBUG) {
            addView(
                TextView(context).apply {
                    text = DEBUG_LABEL
                    setTextColor(Color.GRAY)
                    textSize = 12f
                    setPadding(24, 24, 24, 24)
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START,
                ),
            )
        }
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        // Perde sadece sistem çubuklarının dışını kaplar; çubuklar her zaman görünür ve kullanılabilir.
        val area = SystemBars.contentArea(context, windowManager)
        return WindowManager.LayoutParams(
            area.right - area.left,
            area.bottom - area.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // NOT_FOCUSABLE: odak Instagram/YouTube'da kalsın → aktif pencere taranmaya devam eder ve
            // "geri" hareketi onlara gider.
            // Dokunuşları yutar (NOT_TOUCHABLE yok): perde açıkken altındaki Reels kaydırılamaz.
            // Kullanıcıyı hapsetmez, çünkü pencere çubuklara taşmıyor: geri / ana ekran / son uygulamalar çalışır.
            // LAYOUT_IN_SCREEN: x/y ekranın sol üst köşesine göre mutlak; alan da öyle hesaplandı.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = area.left
            y = area.top
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private companion object {
        const val TAG = "Unreel"
        const val DEBUG_LABEL = "DEBUG"
    }
}
