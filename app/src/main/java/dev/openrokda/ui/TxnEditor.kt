package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import android.app.DatePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.data.SplitSpec
import dev.openrokda.data.Store
import dev.openrokda.data.Txn
import dev.openrokda.util.Categories
import dev.openrokda.util.guessCategory
import dev.openrokda.util.money
import dev.openrokda.util.IncomeCats
import dev.openrokda.util.moneyParts
import dev.openrokda.widget.Widgets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

private fun catOfName(n: String) = dev.openrokda.util.catOf(n)

@Composable
private fun PickChip(label: String, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFECECE6)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1); Text("  ▾", color = rc.sheetMuted, fontSize = 12.sp)
    }
}

/**
 * One full-screen page for adding AND editing: Expense / Income / Transfer, amount on a numpad,
 * category grid, which account, and a date. Replaces the old cramped bottom sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TxnEditor(existing: Txn?, startType: Int, prefill: Prefill?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val accounts = remember { Store.accounts() }
    val isTransferExisting = existing?.cat == "Transfer" || existing?.cat == "Settle"
    val existingSpec = remember { existing?.split?.let { SplitSpec.fromJson(it) } }
    var type by remember { mutableIntStateOf(when { existing == null -> startType; isTransferExisting -> 2; existing.income -> 1; else -> 0 }) }
    var digits by remember {
        mutableStateOf((existingSpec?.total?.takeIf { it > 0 } ?: existing?.amount ?: prefill?.amount)?.let { p -> if (p % 100 == 0L) (p / 100).toString() else "%.2f".format(java.util.Locale.US, p / 100.0) } ?: "")
    }
    var note by remember { mutableStateOf(existing?.note ?: prefill?.note ?: "") }
    var cat by remember { mutableStateOf(existing?.cat?.takeIf { it != "Transfer" } ?: if (startType == 1) "Income" else guessCategory(prefill?.note ?: "")) }
    var catTouched by remember { mutableStateOf(existing != null) }
    var acc by remember { mutableLongStateOf(existing?.account ?: Store.lastPayAccount.takeIf { id -> accounts.any { it.id == id } } ?: accounts.firstOrNull()?.id ?: 0L) }
    var toAcc by remember { mutableLongStateOf(accounts.firstOrNull { it.id != acc }?.id ?: 0L) }
    var dateMs by remember { mutableLongStateOf(existing?.ts ?: System.currentTimeMillis()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var picker by remember { mutableIntStateOf(0) }
    var split by remember { mutableStateOf(existingSpec) }
    val splitLocked = remember { existing != null && existingSpec != null && Store.splitLocked(existing.id) }
    val paise = (digits.toDoubleOrNull() ?: 0.0).let { Math.round(it * 100) }
    val elsePaid = type == 0 && (split?.payer ?: 0L) != 0L
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val day = Instant.ofEpochMilli(dateMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val cats = Categories.filter { it.name != "Transfer" && it.name != "Settle" && (if (type == 1) it.name in IncomeCats else it.name != "Income") }

    fun save() {
        val a = if (acc > 0) acc else Store.defaultAccountId()
        when {
            paise <= 0 -> { Toast.makeText(ctx, "Enter an amount", Toast.LENGTH_SHORT).show(); return }
            type == 2 && (toAcc <= 0 || toAcc == a) -> { Toast.makeText(ctx, "Pick two different accounts", Toast.LENGTH_SHORT).show(); return }
        }
        val sp = if (type == 2) null else split?.copy(total = paise)?.let { if (type == 1) it.copy(payer = 0L) else it }
        if (sp != null && !sp.compute().valid) { Toast.makeText(ctx, sp.compute().error.ifBlank { "Check the split" }, Toast.LENGTH_SHORT).show(); return }
        val finalCat = if (type == 1 && cat !in IncomeCats) "Income" else cat
        if (existing != null && splitLocked) Store.updateTxnMeta(existing.id, finalCat, note.trim().ifBlank { cat }, a, dateMs)
        else if (sp != null) Store.saveSplitTxn(existing?.id ?: 0L, sp, type == 1, finalCat, note.trim().ifBlank { cat }, a, dateMs, existing?.source ?: "manual")
        else if (existing != null && !isTransferExisting) { if (existing.split.isNotBlank()) Store.clearSplitEntries(existing.id); Store.updateTxn(existing.copy(amount = paise, income = type == 1, cat = finalCat, note = note.trim().ifBlank { cat }, account = a, ts = dateMs, share = -1L, split = "")) }
        else if (type == 2) Store.addTransfer(a, toAcc, paise, dateMs, note.trim())
        else Store.addTxn(paise, type == 1, finalCat, note.trim().ifBlank { cat }, a, dateMs, "manual")
        prefill?.scanId?.let { Store.markScanLogged(it) }
        Store.lastPayAccount = a
        Widgets.refresh(ctx)
        val bal = Store.balance(a)
        Toast.makeText(ctx, if (sp != null && sp.payer != 0L) "Saved · you owe ${Store.person(sp.payer)?.name ?: "them"} ${money(sp.compute().mine)}" else "Saved · ${Store.account(a)?.name ?: "account"} is now ${money(bal)}", Toast.LENGTH_SHORT).show()
        onDone()
    }

    Column(Modifier.fillMaxSize().background(rc.bg).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("Close", { onDone() }, Modifier.offset(x = (-4).dp)) { Text("✕", color = rc.onBg) }
            Text(if (existing == null) "Add transaction" else "Edit transaction", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(start = 6.dp).weight(1f))
            if (existing != null) Text("Delete", color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).press { confirmDelete = true }.padding(10.dp))
        }
        if (!isTransferExisting) Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Expense", type == 0, { type = 0; if (!catTouched) cat = guessCategory(note) }); Pill("Income", type == 1, { type = 1; cat = "Income" })
            if (existing == null && accounts.size >= 2) Pill("Transfer", type == 2, { type = 2 })
        }
        Box(Modifier.fillMaxWidth().padding(vertical = if (imeVisible) 4.dp else 14.dp), contentAlignment = Alignment.Center) {
            val (w, d) = moneyParts(paise)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(CURRENCY.sign, color = rc.muted, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, modifier = Modifier.padding(bottom = 6.dp, end = 4.dp))
                Text(if (digits.isEmpty()) "0" else digits.let { x -> val ip = x.substringBefore('.'); val g = moneyParts((ip.toLongOrNull() ?: 0) * 100).first; if (x.contains('.')) g + "." + x.substringAfter('.') else g },
                    color = if (digits.isEmpty()) rc.muted else (if (type == 1) Green else rc.onBg), fontWeight = FontWeight.ExtraBold, fontSize = if (imeVisible) 36.sp else 50.sp)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(rc.sheet).padding(horizontal = 20.dp).padding(top = 16.dp)) {
            val fromName = accounts.firstOrNull { it.id == acc }?.name ?: "Cash"
            val toName = accounts.firstOrNull { it.id == toAcc }?.name ?: "Pick"
            val dayLabel = when (day) { LocalDate.now() -> "Today"; LocalDate.now().minusDays(1) -> "Yesterday"; else -> DateTimeFormatter.ofPattern("d MMM yyyy").format(day) }
            // with large letters this part scrolls, so the numbers and Save always stay on the screen
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (type != 2) PickChip("${catOfName(cat).emoji} $cat") { picker = 1 }
                if (!elsePaid) PickChip((if (type == 2) "From: " else if (type == 1) "To: " else "") + fromName) { picker = 2 }
                if (type == 2) PickChip("To: $toName") { picker = 3 }
                PickChip("📅 $dayLabel") { picker = 4 }
            }
            Spacer(Modifier.height(10.dp))
            Field(note, { note = it; if (!catTouched && type == 0) cat = guessCategory(it) }, if (type == 2) "Note (optional)" else "What was it for? (chai, Swiggy, rent…)", onSheet = true)
            if (type != 2) Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(if (split != null) Green.copy(alpha = 0.22f) else Color(0xFFECECE6)).clickable { picker = 5 }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(splitLabel(split?.copy(total = paise)), color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                if (split == null) Text("  · share it with friends", color = rc.sheetMuted, fontSize = 12.sp, maxLines = 1)
            }
            if (type == 0 && paise > 0 && !elsePaid) Store.account(acc)?.let { a ->
                Text("${a.name}: ${money(Store.balance(a.id))} → ${money(Store.balance(a.id) - paise + (existing?.takeIf { !it.income && it.account == a.id }?.amount ?: 0L))}", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
            }
            if (!imeVisible) Numpad { k ->
                digits = when (k) {
                    "⌫" -> digits.dropLast(1)
                    "." -> if (digits.contains('.')) digits else (if (digits.isEmpty()) "0." else "$digits.")
                    else -> if (digits.length >= 10 || (digits.contains('.') && digits.substringAfter('.').length >= 2)) digits else if (digits == "0") k else digits + k
                }
            }
            Box(Modifier.padding(vertical = 14.dp).navigationBarsPadding().fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (paise > 0) Green else Color(0xFFCFE9D5)).clickable { save() }, contentAlignment = Alignment.Center) {
                Text(if (paise > 0) "${if (existing == null) "Save" else "Update"} · ${money(paise)}" else "Enter an amount", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
    when (picker) {
        1 -> Sheet({ picker = 0 }) {
            Text("Category", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
            FlowRow(maxItemsInEachRow = 4, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c ->
                    val on = cat == c.name
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Green.copy(alpha = 0.18f) else Color(0xFFECECE6)).border(if (on) 2.dp else 0.dp, if (on) Green else Color.Transparent, RoundedCornerShape(16.dp))
                        .clickable { cat = c.name; catTouched = true; picker = 0 }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(c.emoji, fontSize = 24.sp); Text(c.name, color = rc.onSheet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, letterSpacing = (-0.2).sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                }
                repeat((4 - cats.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
            }
        }
        2, 3 -> Sheet({ picker = 0 }) {
            Text(if (picker == 3) "Transfer to" else when (type) { 0 -> "Paid from"; 1 -> "Deposit to"; else -> "Transfer from" }, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
            if (accounts.isEmpty()) Text("No accounts yet. A Cash account will be created when you save.", color = rc.sheetMuted, fontSize = 13.sp)
            accounts.filter { picker == 2 || it.id != acc }.forEach { a ->
                val on = (if (picker == 3) toAcc else acc) == a.id
                Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) Green.copy(alpha = 0.18f) else Color(0xFFECECE6)).border(if (on) 2.dp else 0.dp, if (on) Green else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { if (picker == 3) toAcc = a.id else { acc = a.id; if (toAcc == a.id) toAcc = accounts.firstOrNull { it.id != a.id }?.id ?: 0L }; picker = 0 }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(a.name, color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(money(Store.balance(a.id)), color = rc.sheetMuted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
        4 -> Sheet({ picker = 0 }) {
            Text("Date", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Today", day == LocalDate.now(), { dateMs = System.currentTimeMillis(); picker = 0 }, onSheet = true)
                Pill("Yesterday", day == LocalDate.now().minusDays(1), { dateMs = System.currentTimeMillis() - 86_400_000L; picker = 0 }, onSheet = true)
                Pill("Pick a date…", false, {
                    picker = 0
                    DatePickerDialog(ctx, { _, y, m, d -> dateMs = LocalDate.of(y, m + 1, d).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }, day.year, day.monthValue - 1, day.dayOfMonth).show()
                }, onSheet = true)
            }
        }
    }
    if (picker == 5) SplitSheet(split, paise, type == 1, splitLocked, { s -> split = s; picker = 0 }, { picker = 0 })
    if (confirmDelete && existing != null) {
        val an = Store.account(existing.account)?.name ?: "the account"
        val links = if (existing.split.isNotBlank()) Store.splitEntries(existing.id) else emptyList()
        val extra = if (links.isNotEmpty()) " The ${links.size} udhaar ${if (links.size == 1) "entry" else "entries"} created by this split will be removed too." else ""
        ConfirmDialog("Delete this transaction?",
            (if (existing.account == 0L) "Nothing was taken from an account, so no balance changes." else if (existing.income) "${money(existing.amount, true)} will be taken out of $an." else "${money(existing.amount, true)} will be added back to $an.") + extra,
            "Delete", { Store.deleteTxn(existing.id); Widgets.refresh(ctx); confirmDelete = false; onDone() }, { confirmDelete = false })
    }
}
