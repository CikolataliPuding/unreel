package com.unreel.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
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

    private fun createView(): View = FrameLayout(context).apply {
        // Hata ayıklama modunda renkli: perdenin ne zaman açıldığı gözle görülsün (CLAUDE.md).
        setBackgroundColor(if (BuildConfig.DEBUG) DEBUG_COLOR else Color.BLACK)
        addView(
            TextView(context).apply {
                setText(R.string.curtain_message)
                setTextColor(Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // NOT_FOCUSABLE: odak Instagram/YouTube'da kalsın → aktif pencere taranmaya devam eder ve
        // "geri" hareketi onlara gider.
        // NOT_TOUCHABLE: perde sadece GÖRÜNTÜYÜ kapatır, dokunuşları asla yutmaz. Kullanıcı her an
        // geri / ana ekran / son uygulamalar yapabilmeli: Unreel kimseyi telefonunda hapsetmez.
        // LAYOUT_IN_SCREEN bilinçli olarak YOK: pencere durum ve gezinme çubuklarının dışında kalsın,
        // çubuklar görünsün. (Android 11+ davranışı; OPPO/Xiaomi'de doğrulanmalı.)
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.OPAQUE,
    )

    private companion object {
        const val TAG = "Unreel"
        const val DEBUG_COLOR = 0xFFC2185B.toInt() // macenta
    }
}
