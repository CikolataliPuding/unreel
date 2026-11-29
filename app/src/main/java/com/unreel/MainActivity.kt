package com.unreel

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
import com.unreel.service.UnreelAccessibilityService

/**
 * Tek ekran: servisin açık olup olmadığını gösterir ve erişilebilirlik ayarlarına götürür.
 * AndroidX kullanmamak için düz android.app.Activity'den türetildi (bağımlılık yok).
 */
class MainActivity : Activity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status_text)
        findViewById<Button>(R.id.open_settings_button).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        // Kullanıcı ayarlardan geri döndüğünde durumu tazelemek için onResume'da kontrol ediyoruz.
        statusText.setText(if (isServiceEnabled()) R.string.status_on else R.string.status_off)
    }

    /** Sistemin "etkin erişilebilirlik servisleri" listesinde bizim servisimiz var mı? */
    private fun isServiceEnabled(): Boolean {
        val manager = getSystemService(AccessibilityManager::class.java)
        return manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any {
                val info = it.resolveInfo.serviceInfo
                info.packageName == packageName &&
                    info.name == UnreelAccessibilityService::class.java.name
            }
    }
}
