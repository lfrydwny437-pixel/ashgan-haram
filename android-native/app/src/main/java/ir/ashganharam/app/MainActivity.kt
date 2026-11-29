package ir.ashganharam.app

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/**
 * Minimal native shell. Product UI is intentionally not duplicated here:
 * the Lovable preview remains the design reference until native screens are ported.
 */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = TextView(this).apply {
            text = "عاشقان حرم\nهستهٔ بومی در حال آماده‌سازی است"
            textSize = 20f
            textAlignment = TextView.TEXT_ALIGNMENT_CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(message)
    }
}
