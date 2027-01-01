package dev.openrokda.data

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Card numbers, CVVs and bank account numbers are encrypted with an AES-256-GCM key that lives in the Android Keystore
 * (hardware-backed where the phone has it) and can only be used within [VALID_SECONDS] of a fingerprint / face / screen-lock unlock.
 * Nothing here ever stores a PIN or UPI PIN.
 */
object Vault {
    private const val ALIAS = "rokda_vault_v1"
    const val VALID_SECONDS = 120
    private var unlockedAt = 0L

    val isUnlocked: Boolean get() = unlockedAt > 0 && SystemClock.elapsedRealtime() - unlockedAt < VALID_SECONDS * 1000L
    fun lock() { unlockedAt = 0 }

    private val AUTH = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canAuthenticate(ctx: Context) = BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(false)
        if (Build.VERSION.SDK_INT >= 30) b.setUserAuthenticationParameters(VALID_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") b.setUserAuthenticationValidityDurationSeconds(VALID_SECONDS)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(b.build()) }.generateKey()
    }

    /** False when [blob] can never be opened on this phone: its key stayed on another phone, or went with an old screen lock.
     *  Null when that can't be told now, because the vault is locked. */
    fun canOpen(blob: String): Boolean? {
        if (blob.isEmpty()) return true
        return try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(ALIAS)) return false
            val k = ks.getKey(ALIAS, null) as? SecretKey ?: return null
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, raw.copyOfRange(0, 12))) }.doFinal(raw.copyOfRange(12, raw.size))
            true
        } catch (e: UserNotAuthenticatedException) { null }
        catch (e: AEADBadTagException) { false }
        catch (e: KeyPermanentlyInvalidatedException) { false }
        catch (e: Exception) { null }
    }

    /** For "erase everything": without the key, no copy of the numbers opens again. The next card makes a new key. */
    fun destroy() {
        lock()
        try { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) } catch (_: Exception) {}
    }

    /** Throws if the user hasn't unlocked within the last [VALID_SECONDS]. */
    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    /** Returns "" for empty input, null when locked or undecryptable. */
    fun decrypt(blob: String): String? {
        if (blob.isEmpty()) return ""
        return try {
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12))) }
            String(c.doFinal(raw.copyOfRange(12, raw.size)))
        } catch (e: Exception) { null }
    }

    fun authenticate(activity: FragmentActivity, title: String, subtitle: String, onResult: (Boolean, String) -> Unit) {
        if (!canAuthenticate(activity)) { onResult(false, "Set a screen lock or fingerprint on this phone to use the vault."); return }
        ask(activity, title, subtitle, AUTH) { ok, msg -> if (ok) unlockedAt = SystemClock.elapsedRealtime(); onResult(ok, msg) }
    }

    /** The phone's own prompt, and nothing more: the phone checks, and says yes or no. The app lock uses it too. */
    fun ask(activity: FragmentActivity, title: String, subtitle: String, authenticators: Int, onResult: (Boolean, String) -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onResult(true, "") }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { onResult(false, msg.toString()) }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(authenticators).build())
    }
}

// ---------------- formatting / validation / sharing ----------------

fun digitsOnly(s: String) = s.filter { it.isDigit() }

fun fmtCard(n: String): String = digitsOnly(n).let { d ->
    if (d.length == 15) listOf(d.take(4), d.drop(4).take(6), d.drop(10)).joinToString(" ") else d.chunked(4).joinToString(" ")
}

fun luhnOk(n: String): Boolean {
    val d = digitsOnly(n); if (d.length < 12) return false
    var sum = 0; var alt = false
    for (i in d.length - 1 downTo 0) { var x = d[i] - '0'; if (alt) { x *= 2; if (x > 9) x -= 9 }; sum += x; alt = !alt }
    return sum % 10 == 0
}

fun guessNetwork(n: String): String { val d = digitsOnly(n); return when {
    d.startsWith("4") -> "Visa"; d.startsWith("34") || d.startsWith("37") -> "Amex"; d.startsWith("60") || d.startsWith("65") || d.startsWith("81") || d.startsWith("82") || d.startsWith("508") -> "RuPay"
    d.length >= 2 && d.take(2).toInt() in 51..55 || d.startsWith("2") -> "Mastercard"; else -> "" } }

val IFSC_RE = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
fun ifscOk(s: String) = IFSC_RE.matches(s.trim().uppercase())

fun shareAccountText(a: Account, acctNo: String, card: Card?, cardNo: String?): String = buildString {
    appendLine("🏦 Bank account details")
    if (a.holder.isNotBlank()) appendLine("Account holder : ${a.holder}")
    appendLine("Bank           : ${a.bank.ifBlank { a.name }}")
    if (a.branch.isNotBlank()) appendLine("Branch         : ${a.branch}")
    appendLine("Account no.    : $acctNo")
    appendLine("IFSC           : ${a.ifsc.uppercase()}")
    appendLine("Account type   : ${a.acctType}")
    if (a.upi.isNotBlank()) appendLine("UPI ID         : ${a.upi}")
    if (card != null && cardNo != null) {
        appendLine()
        appendLine("💳 ${card.kind.replaceFirstChar { it.uppercase() }} card")
        appendLine("Name on card   : ${card.holder.ifBlank { a.holder }}")
        appendLine("Card no.       : ${fmtCard(cardNo)}")
        appendLine("Expiry         : ${card.expiry}")
        if (card.network.isNotBlank()) appendLine("Network        : ${card.network}")
    }
}.trimEnd()

fun shareCardText(c: Card, no: String): String = buildString {
    appendLine("💳 ${c.label.ifBlank { c.bank }} · ${c.kind.replaceFirstChar { it.uppercase() }} card")
    if (c.holder.isNotBlank()) appendLine("Name on card : ${c.holder}")
    appendLine("Card no.     : ${fmtCard(no)}")
    appendLine("Expiry       : ${c.expiry}")
    if (c.network.isNotBlank()) appendLine("Network      : ${c.network}")
    if (c.bank.isNotBlank()) appendLine("Bank         : ${c.bank}")
}.trimEnd()

/** Copies text flagged as sensitive (hidden from clipboard previews on Android 13+) and clears it after 45 s if unchanged. */
fun copySensitive(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    cm.setPrimaryClip(clip)
    Handler(Looper.getMainLooper()).postDelayed({
        try { if (cm.primaryClip?.getItemAt(0)?.text?.toString() == text) { if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", "")) } } catch (_: Exception) {}
    }, 45_000)
}
