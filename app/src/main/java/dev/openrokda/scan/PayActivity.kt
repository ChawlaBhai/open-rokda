package dev.openrokda.scan

import dev.openrokda.util.CURRENCY
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import dev.openrokda.ui.RoundButton
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.core.content.ContextCompat
import dev.openrokda.data.Pending
import dev.openrokda.data.SplitSpec
import dev.openrokda.data.AppLock
import dev.openrokda.data.Store
import dev.openrokda.ui.Amount
import dev.openrokda.ui.Green
import dev.openrokda.ui.Ink
import dev.openrokda.ui.Numpad
import dev.openrokda.ui.Pill
import dev.openrokda.ui.Red
import dev.openrokda.ui.RokdaTheme
import dev.openrokda.ui.SplitSheet
import dev.openrokda.ui.splitLabel
import dev.openrokda.ui.rc
import dev.openrokda.util.Categories
import dev.openrokda.util.Upi
import dev.openrokda.util.guessCategory
import dev.openrokda.util.money
import dev.openrokda.util.parseUpi
import dev.openrokda.widget.Widgets
import java.util.Locale

/**
 * Shown right after a scan. It stays open when you come back from the payment app, so the scanned QR is never lost:
 * back / failed / cancelled all land here again with the payee and amount intact.
 */
class PayActivity : FragmentActivity() {
    private var upi by mutableStateOf<Upi?>(null)
    private var presetAmount by mutableLongStateOf(0L)
    private var presetAcc by mutableLongStateOf(0L)
    private var presetCat by mutableStateOf("")
    private var pendingId by mutableLongStateOf(0L)
    private var presetSplit by mutableStateOf<SplitSpec?>(null)
    private var sent by mutableStateOf(false)
    private var key by mutableIntStateOf(0)
    /** While the phone is locked this screen shows only what the QR says: no account, balance or person. */
    private var locked by mutableStateOf(true)
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val lockWatch = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) locked = true else checkLock() } }

    /** Once the phone is open, this screen may no longer lie over the lock screen: the names are on it from here on. */
    private fun checkLock() {
        val now = keyguard.isKeyguardLocked
        if (!now && Build.VERSION.SDK_INT >= 27) setShowWhenLocked(false)
        locked = now || AppLock.locked
    }

    private var askedRound = -1
    /** Back from the payment app with the app lock on: ask once, so "Paid? Log it" is one touch away. */
    override fun onResume() {
        super.onResume(); checkLock()
        if (!keyguard.isKeyguardLocked && AppLock.locked && askedRound != AppLock.round) { askedRound = AppLock.round; AppLock.ask(this) { checkLock() } }
    }
    override fun onDestroy() { if (current === this) current = null; unregisterReceiver(lockWatch); super.onDestroy() }

    private fun unlock(then: () -> Unit = {}) {
        if (keyguard.isKeyguardLocked) keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { AppLock.passed(); checkLock(); then() } })
        else if (AppLock.locked) AppLock.ask(this) { checkLock(); if (!AppLock.locked) then() }
        else { checkLock(); then() }
    }

    companion object {
        private var current: PayActivity? = null
        /** A new scan gets a new screen, so one made on the lock screen can show there again. */
        fun closeOpen() { current?.finish(); current = null }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        current = this
        checkLock()
        ContextCompat.registerReceiver(this, lockWatch, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_EXPORTED)
        if (!load(intent)) { finish(); return }
        setContent {
            RokdaTheme(Store.themeMode) {
                val u = upi
                if (u != null) androidx.compose.runtime.key(key) {
                    PayScreen(u, presetAmount, presetAcc, presetCat, presetSplit, sent, locked, { unlock() }, ::handOff, ::finishPaid, ::discard, ::retry, ::openPayApp, { finish() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); load(intent) }

    private fun load(i: Intent): Boolean {
        val u = i.getStringExtra("raw")?.let { parseUpi(it) } ?: return false
        upi = u; presetAmount = i.getLongExtra("amount", 0L); presetAcc = i.getLongExtra("acc", 0L); presetCat = i.getStringExtra("cat") ?: ""
        pendingId = i.getLongExtra("pid", 0L); presetSplit = SplitSpec.fromJson(i.getStringExtra("split") ?: ""); sent = false; key++
        return true
    }

    /** Percent-encode a value but keep "@" literal: UPI IDs look like name@bank and some apps do not decode %40. */
    private fun enc(v: String) = Uri.encode(v, "@")

    private fun buildLink(u: Upi, paise: Long, style: Int): String {
        val src = Uri.parse(u.raw)
        val names = src.queryParameterNames
        val amount = if (u.amountPaise != null) u.amountPaise else paise
        val am = String.format(Locale.US, "%.2f", amount / 100.0)
        val pa = enc(u.vpa)
        val pn = if (u.name.isNotBlank()) "&pn=" + enc(u.name) else ""
        return when (style) {
            3 -> "upi://pay?pa=$pa$pn&cu=INR"   // payee only: you type the amount inside the payment app
            0 -> {                              // the QR's own link, untouched, plus amount/currency only if missing
                var l = u.raw
                if ("am" !in names && amount > 0) l += (if ('?' in l) "&" else "?") + "am=$am"
                if ("cu" !in names) l += (if ('?' in l) "&" else "?") + "cu=INR"
                l
            }
            else -> {
                var l = "upi://pay?pa=$pa$pn"
                if (amount > 0) l += "&am=$am"
                l += "&cu=INR"
                src.getQueryParameter("tn")?.takeIf { it.isNotBlank() }?.let { l += "&tn=" + enc(it) }
                if (style == 2) l += "&mode=04"
                l
            }
        }
    }

    private fun handOff(paise: Long, account: Long, cat: String, chooser: Boolean, style: Int, split: SplitSpec?) {
        val u = upi ?: return
        val acc = if (account > 0) account else Store.defaultAccountId()
        Store.lastPayAccount = acc; if (style != 3) Store.linkStyle = style
        val amount = u.amountPaise ?: paise
        val link = buildLink(u, paise, style)
        fun go() {
            val sj = split?.copy(total = amount)?.toJson() ?: ""
            if (pendingId == 0L && amount > 0) pendingId = Store.addPending(u.name, u.vpa, amount, acc, cat, u.raw, sj) else if (pendingId != 0L) Store.setPendingSplit(pendingId, sj)
            Widgets.refresh(this)
            val pkg = Store.upiPackage
            val picker = chooser || pkg == "ask"
            try {
                if (picker) startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(link)), "Pay with"))
                else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg))
                sent = true
            } catch (e: ActivityNotFoundException) {
                try { startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(link)), "Pay with")); sent = true }
                catch (e2: Exception) { Toast.makeText(this, "No UPI app found", Toast.LENGTH_LONG).show() }
            }
        }
        unlock { go() }
    }

    /** "Yes, it went through": log it against the chosen account, then close. */
    private fun finishPaid(paise: Long, account: Long, cat: String, split: SplitSpec?) {
        val u = upi ?: return
        val amount = u.amountPaise ?: paise
        val acc = if (account > 0) account else Store.defaultAccountId()
        if (amount > 0) {
            val sp = split?.copy(total = amount)
            if (pendingId != 0L) Store.confirmPending(Pending(pendingId, u.name, u.vpa, amount, acc, cat, System.currentTimeMillis(), u.raw, sp?.toJson() ?: ""))
            else if (sp != null && sp.compute().valid) Store.saveSplitTxn(0, sp, false, cat, u.name.ifBlank { u.vpa }, acc, System.currentTimeMillis(), "upi")
            else Store.addTxn(amount, false, cat, u.name.ifBlank { u.vpa }, acc, System.currentTimeMillis(), "upi")
            Toast.makeText(this, "Logged ${money(amount)} · ${Store.account(acc)?.name ?: ""} is now ${money(Store.balance(acc))}", Toast.LENGTH_LONG).show()
        }
        Widgets.refresh(this); finish()
    }

    private fun discard() { if (pendingId != 0L) Store.dismissPending(pendingId); finish() }
    private fun retry() { sent = false; key++ }

    private fun openPayApp() {
        val pkg = Store.upiPackage
        val i = if (pkg == "ask") null else packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) startActivity(i) else Toast.makeText(this, "That UPI app isn't installed", Toast.LENGTH_SHORT).show()
    }
}

private val styleNames = listOf("Original link", "Simple link", "Simple + intent mode")

@Composable
private fun PayScreen(
    upi: Upi, presetAmount: Long, presetAcc: Long, presetCat: String, presetSplit: SplitSpec?, sent: Boolean, locked: Boolean, onUnlock: () -> Unit,
    onPay: (Long, Long, String, Boolean, Int, SplitSpec?) -> Unit, onPaid: (Long, Long, String, SplitSpec?) -> Unit, onDiscard: () -> Unit, onRetry: () -> Unit,
    onOpenPayApp: () -> Unit, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val accounts = remember { Store.accounts() }
    var digits by remember { mutableStateOf(if (presetAmount > 0 && upi.amountPaise == null) (if (presetAmount % 100 == 0L) (presetAmount / 100).toString() else "%.2f".format(Locale.US, presetAmount / 100.0)) else "") }
    var acc by remember { mutableLongStateOf(presetAcc.takeIf { id -> accounts.any { it.id == id } } ?: accounts.firstOrNull { it.id == Store.lastPayAccount }?.id ?: accounts.firstOrNull()?.id ?: 0L) }
    var cat by remember { mutableStateOf(presetCat.ifBlank { guessCategory("${upi.name} ${upi.vpa}") }) }
    var style by remember { mutableIntStateOf(Store.linkStyle.coerceIn(0, 2)) }
    var split by remember { mutableStateOf(presetSplit) }
    var showSplit by remember { mutableStateOf(false) }
    var returned by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, sent) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && sent) returned = true }
        owner.lifecycle.addObserver(ob); onDispose { owner.lifecycle.removeObserver(ob) }
    }
    val fixed = upi.amountPaise
    val paise = fixed ?: ((digits.toDoubleOrNull() ?: 0.0).let { Math.round(it * 100) })
    val ready = paise > 0
    val revNow = Store.rev
    val chosenPkg = remember(revNow) { Store.upiPackage }
    var showUpiSheet by remember { mutableStateOf(false) }
    val appName = remember(chosenPkg) { dev.openrokda.data.UpiApps.label(ctx, chosenPkg) }
    val raw = Uri.parse(upi.raw)
    val dynamic = raw.queryParameterNames.any { it in listOf("tr", "tid", "sign") }
    // static QR with no amount: send only the payee and let the payment app ask for the amount
    var payeeOnly by remember { mutableStateOf(fixed == null && !dynamic) }
    val linkStyle = if (payeeOnly) 3 else style
    Column(Modifier.fillMaxSize().background(rc.bg)) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp).padding(top = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton("Close", { onClose() }, Modifier.offset(x = (-4).dp)) { Text("✕", color = rc.onBg, fontSize = 16.sp) }
                Text("Pay", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp).weight(1f))
                Text(if (dynamic) "Merchant QR" else "Static QR", color = rc.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(rc.chip).padding(horizontal = 10.dp, vertical = 5.dp))
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Green, Color(0xFFA79BFF)))), contentAlignment = Alignment.Center) {
                    Text((upi.name.ifBlank { upi.vpa }).firstOrNull()?.uppercase() ?: CURRENCY.sign, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(upi.name.ifBlank { "Unnamed payee" }, color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
                    Text(upi.vpa, color = rc.muted, fontSize = 13.sp, maxLines = 1)
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
                if (paise > 0 || fixed != null) Amount(paise, 52.sp, rc.onBg)
                else if (payeeOnly && !(sent && returned)) Text("Amount: you type it in $appName", color = rc.muted, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(vertical = 14.dp))
                else Text("${CURRENCY.sign} 0", color = rc.muted, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp)
            }
            if (fixed != null) Text("Amount is set by this QR code", color = rc.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
        }

        if (sent && returned && !locked) {
            // back from the payment app: the QR and amount are still here
            Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(rc.sheet).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text("Back from the payment app", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("Your scan is still here. Paid? Log it below. If the app refused, pay from the app itself, then come back and log it.", color = rc.sheetMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                if (payeeOnly && fixed == null) {
                    Numpad { k ->
                        digits = when (k) {
                            "⌫" -> digits.dropLast(1)
                            "." -> if (digits.contains('.')) digits else (if (digits.isEmpty()) "0." else "$digits.")
                            else -> if (digits.length >= 9 || (digits.contains('.') && digits.substringAfter('.').length >= 2)) digits else if (digits == "0") k else digits + k
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                BigButton(if (ready || !payeeOnly) "✓ It was paid · log ${money(paise)}" else "Type the amount to log it", ready) { onPaid(paise, acc, cat, split) }
                Spacer(Modifier.height(10.dp))
                BigButton(if (payeeOnly) "↻ Open $appName again" else "↻ Send ${money(paise)} to $appName again", true, secondary = true) { onPay(paise, acc, cat, false, linkStyle, split) }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Other UPI app", false, { onPay(paise, acc, cat, true, linkStyle, split) }, onSheet = true)
                    if (!payeeOnly) Pill("Try ${styleNames[(style + 1) % 3].lowercase()}", false, { style = (style + 1) % 3; onPay(paise, acc, cat, false, style, split) }, onSheet = true)
                    Pill("Open $appName", false, { onOpenPayApp() }, onSheet = true)
                }
                Text("If the app showed a security alert about USB, unplug the cable and try again.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                Text("✕ Not paid, discard", color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp).clickable { onDiscard() }.padding(8.dp))
            }
        } else {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(rc.sheet).navigationBarsPadding().padding(20.dp)) {
                Text("Paid from", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (locked) Pill("🔒 Unlock to choose the account", false, onUnlock, onSheet = true)
                    else if (accounts.isEmpty()) Pill("Cash (default)", true, {}, onSheet = true)
                    if (!locked) accounts.forEach { a -> Pill("${a.name} · ${money(Store.balance(a.id))}", acc == a.id, { acc = a.id }, onSheet = true) }
                }
                Text("Category", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!locked) Pill(splitLabel(split?.copy(total = paise)), split != null, { showSplit = true }, onSheet = true)
                    Categories.filter { it.name != "Income" && it.name != "Transfer" && it.name != "Settle" }.forEach { c -> Pill("${c.emoji} ${c.name}", cat == c.name, { cat = c.name }, onSheet = true) }
                }
                if (fixed == null && !payeeOnly) {
                    Spacer(Modifier.height(12.dp))
                    Numpad { k ->
                        digits = when (k) {
                            "⌫" -> digits.dropLast(1)
                            "." -> if (digits.contains('.')) digits else (if (digits.isEmpty()) "0." else "$digits.")
                            else -> if (digits.length >= 9 || (digits.contains('.') && digits.substringAfter('.').length >= 2)) digits else if (digits == "0") k else digits + k
                        }
                    }
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pay with", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                    Pill((if (chosenPkg == "ask") "Ask each time" else appName) + "  ▾", false, { showUpiSheet = true }, onSheet = true)
                }
                Text("Some UPI apps refuse payments started from another app. If yours does, pay from there and add the entry here by hand.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                if (showUpiSheet) dev.openrokda.ui.UpiAppSheet { showUpiSheet = false }
                Spacer(Modifier.height(12.dp))
                if (payeeOnly) BigButton("Open $appName · enter amount there", true) { onPay(paise, acc, cat, false, 3, split) }
                else BigButton(if (ready) "Pay ${money(paise, true)} with $appName" else "Enter an amount", ready) { onPay(paise, acc, cat, false, style, split) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Text("Other UPI app", color = if (ready || payeeOnly) rc.onSheet else rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable(enabled = ready || payeeOnly) { onPay(paise, acc, cat, true, linkStyle, split) }.padding(8.dp))
                    if (fixed == null && !dynamic) Text(if (payeeOnly) "Amount: in $appName ▾" else "Amount: from Rokda ▾", color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { payeeOnly = !payeeOnly }.padding(8.dp))
                    else Text("Link: ${styleNames[style]} ▾", color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { style = (style + 1) % 3 }.padding(8.dp))
                    Text("Copy UPI ID", color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable {
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("UPI ID", upi.vpa)); Toast.makeText(ctx, "UPI ID copied", Toast.LENGTH_SHORT).show()
                    }.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean, secondary: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp))
        .background(if (secondary) Brush.linearGradient(listOf(Color(0xFFE3F1E6), Color(0xFFE3F1E6))) else if (enabled) Brush.linearGradient(listOf(Color(0xFF7CEB93), Green)) else Brush.linearGradient(listOf(Color(0xFFCFE9D5), Color(0xFFCFE9D5))))
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}
