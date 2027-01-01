package dev.openrokda.data

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity

/**
 * The optional lock on the app itself: the phone's fingerprint, face or screen lock is asked for when Rokda is opened
 * and each time it comes back from the background. Off until the person switches it on.
 * A phone with no screen lock has nothing to ask for, so there the app simply opens: nobody is ever locked out.
 * It guards the screen, it doesn't encrypt anything. The vault has its own key and its own unlock.
 */
object AppLock {
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    /** A file picker the app opened itself may stay in front this long without the app locking behind it. */
    private const val ERRAND_MS = 120_000L

    /** While true, nothing of the person's is shown. */
    var locked by mutableStateOf(false)
        private set
    /** Goes up each time the app locks, so the question comes up once per time and not in a loop after "Cancel". */
    var round by mutableIntStateOf(0)
        private set
    private var started = 0
    private var leftAt = 0L
    private var asking = false
    private var errand = false

    fun possible(ctx: Context) = BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    private fun lock(ctx: Context) { if (Store.appLock && possible(ctx)) { locked = true; round++ } }

    /** Called once, when the app starts: locked from the first frame, and again whenever no screen of the app is in front. */
    fun watch(app: Application) {
        lock(app)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) {
                if (started++ == 0) { if (errand && SystemClock.elapsedRealtime() - leftAt > ERRAND_MS) lock(a); errand = false }
                if (locked && !(Store.appLock && possible(a))) locked = false   // the screen lock was taken off the phone meanwhile
            }
            override fun onActivityStopped(a: Activity) {
                if (--started > 0 || a.isChangingConfigurations) return
                started = 0; leftAt = SystemClock.elapsedRealtime()
                if (!errand) lock(a)
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun prompt(activity: FragmentActivity, title: String, onResult: (Boolean, String) -> Unit) {
        if (asking) return
        asking = true
        Vault.ask(activity, title, "Your fingerprint, face or screen lock", AUTH) { ok, msg -> asking = false; if (ok) locked = false; onResult(ok, msg) }
    }

    /** Asks, when the app is locked. [onResult] gets "" when it opened, or why it didn't. */
    fun ask(activity: FragmentActivity, onResult: (String) -> Unit = {}) {
        if (!locked) return
        if (!(Store.appLock && possible(activity))) { locked = false; onResult(""); return }
        prompt(activity, "Unlock Rokda") { ok, msg -> onResult(if (ok) "" else msg) }
    }

    /** For the switch itself: only the phone's owner turns the lock on or off. */
    fun confirm(activity: FragmentActivity, title: String, onResult: (Boolean, String) -> Unit) = prompt(activity, title, onResult)

    /** The phone's own lock screen was just passed for this screen: that is the same proof. */
    fun passed() { locked = false }

    /** The app is about to open a file picker (true), or is back from it (false). Leaving for that isn't leaving the app. */
    fun errand(on: Boolean) { errand = on }
}
