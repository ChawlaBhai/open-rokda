package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import dev.openrokda.data.Account
import dev.openrokda.data.Card
import dev.openrokda.data.Store
import dev.openrokda.data.NfcCard
import dev.openrokda.data.Vault
import dev.openrokda.data.copySensitive
import dev.openrokda.data.digitsOnly
import dev.openrokda.data.fmtCard
import dev.openrokda.data.guessNetwork
import dev.openrokda.data.ifscOk
import dev.openrokda.data.luhnOk
import dev.openrokda.data.shareAccountText
import dev.openrokda.data.shareCardText
import dev.openrokda.util.money
import kotlinx.coroutines.delay

private fun share(ctx: Context, text: String) =
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))

/** Full-screen, screenshot-blocked, unlock-gated vault for cards and bank-account details. */
@Composable
fun VaultScreen(startTab: Int, openAccount: Long?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val act = ctx as FragmentActivity
    var unlocked by remember { mutableStateOf(Vault.isUnlocked) }
    var msg by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(startTab) }
    var card by remember { mutableStateOf<Card?>(null) }
    var editCard by remember { mutableStateOf<Card?>(null) }
    var newCard by remember { mutableStateOf(false) }
    var acct by remember { mutableLongStateOf(openAccount ?: -1L) }   // -1 none, 0 new, >0 id
    val rev = Store.rev
    val saved = remember(rev) { Store.cards() }
    // A card restored from a backup, or saved before the screen lock was changed, has no key here. It is counted, not shown as a card.
    val lost = remember(saved, unlocked) { if (unlocked) saved.filter { Vault.canOpen(it.numberEnc) == false } else emptyList() }
    val cards = remember(saved, lost) { saved - lost.toSet() }
    var dropLost by remember { mutableStateOf(false) }
    val accounts = remember(rev) { Store.accounts() }

    DisposableEffect(Unit) {
        act.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // on older Androids the app lock keeps this flag on for the whole app: leave it there
        onDispose { if (android.os.Build.VERSION.SDK_INT >= 33 || !Store.appLock) act.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    fun unlock() = Vault.authenticate(act, "Unlock Rokda vault", "Cards and bank details are encrypted") { ok, m -> unlocked = ok; msg = if (ok) "" else m }
    LaunchedEffect(Unit) { if (!Vault.isUnlocked) unlock() }
    LaunchedEffect(unlocked) { while (unlocked) { delay(4000); if (!Vault.isUnlocked) unlocked = false } }

    Column(Modifier.fillMaxSize().background(rc.bg).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("Close", { onClose() }, Modifier.offset(x = (-4).dp)) { Text("✕", color = rc.onBg) }
            Text("Vault", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.padding(start = 6.dp).weight(1f))
            Text(if (unlocked) "🔓 unlocked" else "🔒 locked", color = if (unlocked) Green else rc.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        if (!unlocked) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("🔒", fontSize = 54.sp)
                Text("Your cards and bank details are encrypted on this phone.", color = rc.onBg, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 14.dp))
                Text(if (msg.isBlank()) "Unlock with your fingerprint, face or screen lock." else msg, color = rc.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                Pill("Unlock", true, { unlock() })
            }
            return@Column
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("💳 Cards (${cards.size})", tab == 0, { tab = 0 }); Pill("🏦 Bank accounts (${accounts.size})", tab == 1, { tab = 1 })
        }
        LazyColumn(contentPadding = PaddingValues(20.dp, 14.dp, 20.dp, 60.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 0) {
                items(cards, key = { it.id }) { c -> VaultCard(c) { card = c } }
                item { Pill("＋ Add card", false, { newCard = true }) }
                if (lost.isNotEmpty()) item {
                    val one = lost.size == 1
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(rc.chip).padding(16.dp)) {
                        Text(if (one) "1 card didn't come along" else "${lost.size} cards didn't come along", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text("${lost.joinToString(", ") { c -> c.label.ifBlank { c.bank }.ifBlank { "Card" } + " ••" + c.last4 }}. ${if (one) "It was" else "They were"} locked with a key from another phone or an old screen lock, so ${if (one) "its number" else "the numbers"} can't be opened here. Add ${if (one) "it" else "them"} again from the plastic.", color = rc.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                        Pill(if (one) "Clear it away" else "Clear them away", false, { dropLost = true })
                    }
                }
                item { Text("Your cards live only on this phone. No copy or backup can open them, so keep the plastic.", color = rc.onBg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                item { Text("Tap-to-pay with a physical-card tap isn't possible from any app: banks only allow it from a bank-tokenised wallet (Google Wallet / Samsung Wallet). Open your card there from its detail screen.", color = rc.muted, fontSize = 12.sp) }
            } else {
                items(accounts, key = { it.id }) { a ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(rc.chip).clickable { acct = a.id }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text(listOf(a.bank, if (a.last4.isNotBlank()) "A/c ••${a.last4}" else "no account no. yet").filter { it.isNotBlank() }.joinToString(" · "), color = rc.muted, fontSize = 12.sp)
                        }
                        Text(money(Store.balance(a.id)), color = rc.onBg, fontWeight = FontWeight.Bold)
                    }
                }
                item { Pill("＋ Add account", false, { acct = 0L }) }
            }
        }
    }
    card?.let { c -> CardDetailSheet(c, onEdit = { editCard = c; card = null }, onDone = { card = null }) }
    if (dropLost) ConfirmDialog("Clear away what can't be opened?", "Removes only the cards that have no key on this phone. The ones you can open stay.", "Clear", { lost.forEach { Store.deleteCard(it.id) }; dropLost = false }, { dropLost = false })
    if (newCard) CardEditSheet(null, accounts) { newCard = false }
    editCard?.let { CardEditSheet(it, accounts) { editCard = null } }
    if (acct >= 0 && unlocked) AccountDetailSheet(acct, cards) { acct = -1L }
}

@Composable
private fun VaultCard(c: Card, onClick: () -> Unit) {
    val dark = c.kind == "credit"
    val g = if (dark) listOf(Color(0xFF26262B), Color(0xFF111114)) else listOf(Color(0xFF71E58A), Color(0xFF3FBF5B))
    val fg = if (dark) Color.White else Ink
    Column(Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(g)).clickable(onClick = onClick).padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.label.ifBlank { c.bank }, color = fg, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("${c.kind.uppercase()} · ${c.network}".trim(' ', '·'), color = fg.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text("••••  ••••  ••••  ${c.last4}", color = fg, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 1.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.holder.uppercase().ifBlank { " " }, color = fg.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(c.expiry, color = fg.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, shown: String = value, onCopy: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(shown.ifBlank { "—" }, color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (onCopy != null && value.isNotBlank()) Text("Copy", color = GreenDeep, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onCopy).padding(10.dp))
    }
}

@Composable
private fun CardDetailSheet(c: Card, onEdit: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val number = remember(c) { Vault.decrypt(c.numberEnc) }
    val cvv = remember(c) { Vault.decrypt(c.cvvEnc) }
    val pin = remember(c) { Vault.decrypt(c.pinEnc) }
    var revealPin by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    var revealCvv by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val copy = { label: String, v: String -> copySensitive(ctx, label, v); Toast.makeText(ctx, "$label copied · clears in 45 s", Toast.LENGTH_SHORT).show() }
    Sheet(onDone) {
        Text(c.label.ifBlank { c.bank }, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("${c.kind.replaceFirstChar { it.uppercase() }} card${if (c.network.isNotBlank()) " · ${c.network}" else ""}${if (c.bank.isNotBlank()) " · ${c.bank}" else ""}", color = rc.sheetMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        if (number == null) { Text("Couldn't decrypt. Close the vault and unlock again.", color = Red); return@Sheet }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { DetailRow("CARD NUMBER", number, if (reveal) fmtCard(number) else "••••  ••••  ••••  ${c.last4}") { copy("Card number", digitsOnly(number)) } }
        }
        Pill(if (reveal) "Hide number" else "Show number", reveal, { reveal = !reveal }, onSheet = true)
        DetailRow("EXPIRY", c.expiry) { copy("Expiry", c.expiry) }
        DetailRow("NAME ON CARD", c.holder) { copy("Name", c.holder) }
        if (!cvv.isNullOrEmpty()) { DetailRow("CVV", cvv, if (revealCvv) cvv else "•••") { copy("CVV", cvv) }; Pill(if (revealCvv) "Hide CVV" else "Show CVV", revealCvv, { revealCvv = !revealCvv }, onSheet = true) }
        if (!pin.isNullOrEmpty()) { DetailRow("CARD PIN", pin, if (revealPin) pin else "••••") { copy("PIN", pin) }; Pill(if (revealPin) "Hide PIN" else "Show PIN", revealPin, { revealPin = !revealPin }, onSheet = true) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Pill("Share details", true, { share(ctx, shareCardText(c, number)) })
            Pill("Copy all", false, { copy("Card details", shareCardText(c, number)) }, onSheet = true)
            Pill("Edit", false, onEdit, onSheet = true); Pill("Delete", false, { confirmDelete = true }, onSheet = true)
        }
        Text("CVV and PIN stay in this vault. Shared or copied-all text never includes them.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFECECE6)).padding(14.dp)) {
            Text("Tap to pay with this card", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Text("No app can tap-to-pay from saved numbers: your bank has to issue a tap token to Google Wallet. So: (1) tap below, the number is copied and Wallet opens, (2) in Wallet press ＋ Add to Wallet → Payment card → New credit or debit card, (3) paste the number and enter the CVV, (4) verify with the bank's OTP. After that you tap the phone at any terminal, no Rokda needed.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Copy number & open Google Wallet", true, { copy("Card number", digitsOnly(number)); openApp(ctx, "com.google.android.apps.walletnfcrel") })
            }
        }
    }
    if (confirmDelete) ConfirmDialog("Delete this card?", "Removes it from the vault on this phone. Your real card is not affected.", "Delete", { Store.deleteCard(c.id); confirmDelete = false; onDone() }, { confirmDelete = false })
}

private fun openApp(ctx: Context, pkg: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
    if (i != null) ctx.startActivity(i) else Toast.makeText(ctx, "App not installed", Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardEditSheet(existing: Card?, accounts: List<Account>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val oldNo = remember(existing) { existing?.let { Vault.decrypt(it.numberEnc) } ?: "" }
    val oldCvv = remember(existing) { existing?.let { Vault.decrypt(it.cvvEnc) } ?: "" }
    val oldPin = remember(existing) { existing?.let { Vault.decrypt(it.pinEnc) } ?: "" }
    var pin by remember { mutableStateOf(oldPin) }
    var reading by remember { mutableStateOf(false) }
    var nfcMsg by remember { mutableStateOf("") }
    val act = ctx as FragmentActivity
    DisposableEffect(Unit) { onDispose { NfcCard.stop(act) } }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var bank by remember { mutableStateOf(existing?.bank ?: "") }
    var number by remember { mutableStateOf(oldNo) }
    var expiry by remember { mutableStateOf(existing?.expiry ?: "") }
    var holder by remember { mutableStateOf(existing?.holder ?: Store.userName) }
    var cvv by remember { mutableStateOf(oldCvv) }
    var kind by remember { mutableStateOf(existing?.kind ?: "debit") }
    var network by remember { mutableStateOf(existing?.network ?: "") }
    var account by remember { mutableLongStateOf(existing?.account ?: 0L) }
    var err by remember { mutableStateOf("") }
    Sheet(onDone) {
        Text(if (existing == null) "Add card" else "Edit card", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) { Pill("Debit", kind == "debit", { kind = "debit" }, onSheet = true); Pill("Credit", kind == "credit", { kind = "credit" }, onSheet = true) }
        Pill(if (reading) "📶 Hold the card on the back of the phone…" else "📶 Tap card to fill in details", reading, {
            if (!NfcCard.available(act)) nfcMsg = "This phone has no NFC."
            else if (!NfcCard.enabled(act)) nfcMsg = "Turn NFC on in Settings → Connections."
            else if (reading) { NfcCard.stop(act); reading = false }
            else { reading = true; nfcMsg = ""
                NfcCard.start(act) { r -> NfcCard.stop(act); reading = false
                    if (r.pan != null) { number = digitsOnly(r.pan); if (network.isBlank()) network = guessNetwork(number); r.expiry?.let { expiry = it }; if (holder.isBlank()) r.holder?.let { holder = it }; nfcMsg = "Read ✓ Check the details, then add CVV and save." }
                    else nfcMsg = r.error ?: "Couldn't read the card." } }
        }, onSheet = true)
        if (nfcMsg.isNotBlank()) Text(nfcMsg, color = if (nfcMsg.startsWith("Read")) GreenDeep else rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        Spacer(Modifier.height(6.dp))
        Field(label, { label = it }, "Card name (Travel card, salary debit…)", onSheet = true); Spacer(Modifier.height(8.dp))
        Field(bank, { bank = it }, "Bank", onSheet = true); Spacer(Modifier.height(8.dp))
        Field(number, { number = digitsOnly(it).take(19); if (network.isBlank()) network = guessNetwork(number) }, "Card number", keyboard = KeyboardType.Number, onSheet = true); Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(expiry, { v -> val d = digitsOnly(v).take(4); expiry = if (d.length > 2) d.take(2) + "/" + d.drop(2) else d }, "MM/YY", keyboard = KeyboardType.Number, onSheet = true) }
            Box(Modifier.weight(1f)) { Field(cvv, { cvv = digitsOnly(it).take(4) }, "CVV (optional)", keyboard = KeyboardType.NumberPassword, onSheet = true) }
        }
        Spacer(Modifier.height(8.dp)); Field(pin, { pin = digitsOnly(it).take(6) }, "Card PIN (optional · only shown to you, never shared)", keyboard = KeyboardType.NumberPassword, onSheet = true)
        Spacer(Modifier.height(8.dp)); Field(holder, { holder = it }, "Name on card", onSheet = true)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Visa", "Mastercard", "RuPay", "Amex").forEach { n -> Pill(n, network == n, { network = n }, onSheet = true) } }
        Text("Linked bank account", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("None", account == 0L, { account = 0L }, onSheet = true); accounts.forEach { a -> Pill(a.name, account == a.id, { account = a.id }, onSheet = true) }
        }
        Text("CVV and PIN are optional and encrypted behind your fingerprint. They never appear in shared text. Never store your UPI PIN.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        if (err.isNotBlank()) Text(err, color = Red, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Green).clickable {
            when {
                number.length < 12 -> err = "Enter the full card number."
                !Regex("^(0[1-9]|1[0-2])/\\d{2}$").matches(expiry) -> err = "Expiry should look like 08/29."
                !luhnOk(number) && err != "That number fails the card checksum. Tap save again if you're sure." -> err = "That number fails the card checksum. Tap save again if you're sure."
                else -> try {
                    Store.saveCard(Card(existing?.id ?: 0L, label.trim(), bank.trim(), network, kind, holder.trim(), number.takeLast(4), Vault.encrypt(number), expiry, Vault.encrypt(cvv), account, "", Vault.encrypt(pin)))
                    onDone()
                } catch (e: Exception) { err = "Vault is locked. Close it and unlock again." }
            }
        }, contentAlignment = Alignment.Center) { Text("Save card", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountDetailSheet(id: Long, cards: List<Card>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val existing = remember(id) { Store.account(id) }
    val oldNo = remember(id) { existing?.let { Vault.decrypt(it.acctNoEnc) } ?: "" }
    val noLost = remember(id) { existing != null && Vault.canOpen(existing.acctNoEnc) == false }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var holder by remember { mutableStateOf(existing?.holder?.ifBlank { Store.userName } ?: Store.userName) }
    var bank by remember { mutableStateOf(existing?.bank ?: "") }
    var no by remember { mutableStateOf(oldNo ?: "") }
    var ifsc by remember { mutableStateOf(existing?.ifsc ?: "") }
    var branch by remember { mutableStateOf(existing?.branch ?: "") }
    var type by remember { mutableStateOf(existing?.acctType ?: "Savings") }
    var upi by remember { mutableStateOf(existing?.upi ?: "") }
    var linked by remember { mutableLongStateOf(existing?.linkedCard ?: 0L) }
    var bal by remember { mutableStateOf(if (existing != null) "%.2f".format(java.util.Locale.US, Store.balance(existing.id) / 100.0).removeSuffix(".00") else "") }
    var showNo by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val kindFor = { existing?.kind ?: "bank" }

    fun build(): Account? {
        if (name.isBlank()) { err = "Give the account a name."; return null }
        if (no.isNotBlank() && no.length !in 6..18) { err = "Account number should be 6–18 digits."; return null }
        if (ifsc.isNotBlank() && !ifscOk(ifsc)) { err = "IFSC looks wrong (like ABCD0123456)."; return null }
        val enc = try { Vault.encrypt(no) } catch (e: Exception) { err = "Vault is locked. Close it and unlock again."; return null }
        return Account(existing?.id ?: 0L, name.trim(), kindFor(), if (noLost && no.isBlank()) existing!!.last4 else no.takeLast(4), existing?.opening ?: 0L, existing?.color ?: 0, holder.trim(), bank.trim(), ifsc.trim().uppercase(), enc, branch.trim(), upi.trim(), type, linked)
    }
    fun save(): Long? {
        val a = build() ?: return null
        val aid = if (existing == null) Store.addAccount(a.name, kindFor(), a.last4, 0L) else existing.id
        Store.updateAccount(a.copy(id = aid))
        bal.toDoubleOrNull()?.let { Store.setBalance(aid, Math.round(it * 100)) }
        return aid
    }
    val canShare = no.isNotBlank() && ifscOk(ifsc)
    Sheet(onDone) {
        Text(if (existing == null) "Add bank account" else existing.name, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
        Field(name, { name = it }, "Nickname (Savings)", onSheet = true); Spacer(Modifier.height(8.dp))
        Field(bal, { bal = it.filter { c -> c.isDigit() || c == '.' || c == '-' }.take(12) }, "Current balance in ${CURRENCY.sign} (edit any time)", keyboard = KeyboardType.Decimal, onSheet = true)
        Text("BANK DETAILS", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        Field(holder, { holder = it }, "Account holder name", onSheet = true); Spacer(Modifier.height(8.dp))
        Field(bank, { bank = it }, "Bank name", onSheet = true); Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Field(if (showNo || no.isBlank()) no else "•".repeat((no.length - 4).coerceAtLeast(0)) + no.takeLast(4), { if (showNo) no = digitsOnly(it).take(18) }, "Account number *", keyboard = KeyboardType.Number, onSheet = true) }
            Text(if (showNo) "Hide" else "Edit", color = GreenDeep, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable { showNo = !showNo }.padding(12.dp))
        }
        if (noLost && no.isBlank()) Text("The saved number was locked on another phone, or with an old screen lock, and can't be opened here. Type it again.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp)); Field(ifsc, { ifsc = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(11) }, "IFSC *", onSheet = true)
        Spacer(Modifier.height(8.dp)); Field(branch, { branch = it }, "Branch (optional)", onSheet = true)
        Spacer(Modifier.height(8.dp)); Field(upi, { upi = it.trim() }, "UPI ID (optional)", onSheet = true)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Savings", "Current", "Other").forEach { t -> Pill(t, type == t, { type = t }, onSheet = true) } }
        Text("Linked debit card (optional)", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("None", linked == 0L, { linked = 0L }, onSheet = true)
            cards.forEach { c -> Pill("${c.label.ifBlank { c.bank }} ••${c.last4}", linked == c.id, { linked = c.id }, onSheet = true) }
        }
        if (err.isNotBlank()) Text(err, color = Red, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Green).clickable { if (save() != null) onDone() }, contentAlignment = Alignment.Center) {
            Text("Save", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
        Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Share details", canShare, {
                build()?.let { a -> share(ctx, shareAccountText(a, no, null, null)) }
            }, onSheet = true)
            val lc = cards.firstOrNull { it.id == linked }
            if (lc != null) Pill("Share + card", false, { build()?.let { a -> share(ctx, shareAccountText(a, no, lc, Vault.decrypt(lc.numberEnc))) } }, onSheet = true)
            if (no.isNotBlank()) Pill("Copy a/c no.", false, { copySensitive(ctx, "Account number", no); Toast.makeText(ctx, "Copied · clears in 45 s", Toast.LENGTH_SHORT).show() }, onSheet = true)
            if (ifsc.isNotBlank()) Pill("Copy IFSC", false, { copySensitive(ctx, "IFSC", ifsc); Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show() }, onSheet = true)
        }
        if (!canShare) Text("Add the account number and a valid IFSC to enable sharing. Branch, UPI ID and card are optional.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
