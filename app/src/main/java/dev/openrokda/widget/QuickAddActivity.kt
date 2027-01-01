package dev.openrokda.widget

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import dev.openrokda.data.Store
import dev.openrokda.util.catOf
import dev.openrokda.util.money

/**
 * Invisible trampoline behind the Quick-add widget. A tap starts an activity (which Android always allows from a widget),
 * so it works even when Samsung has put the app to sleep and would drop a background broadcast.
 */
class QuickAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        val item = Store.quickItems().getOrNull(intent.getIntExtra("i", -1))
        if (item != null) {
            Store.addTxn(item.amount, false, item.cat, item.note.ifBlank { item.label }, (if (item.account > 0 && Store.account(item.account) != null) item.account else Store.defaultAccountId()), System.currentTimeMillis(), "quick")
            Toast.makeText(this, "${item.emoji} ${money(item.amount)} · ${item.label} · ${Store.account(if (item.account > 0) item.account else Store.defaultAccountId())?.name ?: ""}", Toast.LENGTH_SHORT).show()
            try {
                val v = if (Build.VERSION.SDK_INT >= 31) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                v.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (_: Exception) {}
            Widgets.refresh(this)
        }
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}
