package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.data.Store
import dev.openrokda.data.Txn
import dev.openrokda.util.Categories
import dev.openrokda.util.catOf
import dev.openrokda.util.daysAgoToTs
import dev.openrokda.util.guessCategory
import dev.openrokda.util.money
import dev.openrokda.util.smartParse
import dev.openrokda.widget.Widgets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = rc.sheet, dragHandle = null, shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 16.dp)) { content() }
    }
}

@Composable
fun SmartSheet(ctx: Context, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val drafts = remember(text) { smartParse(text) }
    Sheet(onDone) {
        Text("✨ Type it, I'll sort it", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("Several at once is fine: chai 40, auto 120 yesterday, rent 15,000, salary 95k", color = rc.sheetMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        Field(text, { text = it }, "chai 40, auto 120 …", singleLine = false, onSheet = true)
        Spacer(Modifier.height(10.dp))
        drafts.forEach { d ->
            val c = catOf(d.cat)
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.emoji, fontSize = 20.sp)
                Text("  ${d.note}  ·  ${d.cat}${if (d.daysAgo > 0) "  ·  ${d.daysAgo}d ago" else ""}", color = rc.onSheet, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text((if (d.income) "+" else "−") + money(d.amount), color = if (d.income) GreenDeep else rc.onSheet, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (drafts.isNotEmpty()) Green else Color(0xFFCFE9D5))
            .clickable(enabled = drafts.isNotEmpty()) {
                val a = Store.defaultAccountId()
                drafts.forEach { Store.addTxn(it.amount, it.income, it.cat, it.note, a, daysAgoToTs(it.daysAgo), "smart") }
                Widgets.refresh(ctx); onDone()
            }, contentAlignment = Alignment.Center) {
            Text(if (drafts.isEmpty()) "Nothing understood yet" else "Add ${drafts.size} ${if (drafts.size == 1) "entry" else "entries"}", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountSheet(onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("bank") }
    var last4 by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("") }
    Sheet(onDone) {
        Text("New account", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            listOf("bank" to "🏦 Bank", "card" to "💳 Card", "cash" to "💵 Cash", "wallet" to "👛 Wallet").forEach { (k, l) -> Pill(l, kind == k, { kind = k }, onSheet = true) }
        }
        Field(name, { name = it }, "Name (Savings, Cash…)", onSheet = true)
        Spacer(Modifier.height(8.dp))
        Field(last4, { last4 = it.filter(Char::isDigit).take(4) }, "Last 4 digits (optional)", keyboard = KeyboardType.Number, onSheet = true)
        Spacer(Modifier.height(8.dp))
        Field(opening, { opening = it.filter { c -> c.isDigit() || c == '.' || c == '-' }.take(12) }, "Current balance in ${CURRENCY.sign} (negative for card dues)", keyboard = KeyboardType.Decimal, onSheet = true)
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (name.isNotBlank()) Green else Color(0xFFCFE9D5))
            .clickable(enabled = name.isNotBlank()) {
                Store.addAccount(name.trim(), kind, last4, Math.round((opening.toDoubleOrNull() ?: 0.0) * 100)); onDone()
            }, contentAlignment = Alignment.Center) { Text("Save account", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
    }
}

@Composable
fun TxnDialog(t: Txn, onEdit: () -> Unit, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val c = catOf(t.cat)
    val acc = Store.account(t.account)
    var confirm by remember { mutableStateOf(false) }
    Sheet(onDone) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.emoji, fontSize = 30.sp)
            Column(Modifier.padding(start = 12.dp)) {
                Text(t.note.ifBlank { t.cat }, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("${t.cat} · ${if (t.account == 0L && t.split.isNotBlank()) "paid by someone else" else acc?.name ?: "account removed"}", color = rc.sheetMuted, fontSize = 13.sp)
            }
        }
        Text((if (t.income) "+" else "−") + money(t.amount, true), color = if (t.income) GreenDeep else rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, modifier = Modifier.padding(vertical = 12.dp))
        Text(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a").format(java.time.Instant.ofEpochMilli(t.ts).atZone(java.time.ZoneId.systemDefault())) + " · via ${t.source}", color = rc.sheetMuted, fontSize = 12.sp)
        val links = remember(t.id, Store.rev) { if (t.split.isNotBlank()) Store.splitEntries(t.id) else emptyList() }
        if (links.isNotEmpty()) Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFEFF7F0)).padding(12.dp)) {
            if (t.account != 0L) Text("Your share ${money(t.mine, true)} of ${money(t.amount, true)}", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            links.forEach { e ->
                val st = when { e.bad -> "bad debt"; e.settled -> "settled ✓"; e.paid > 0 -> "${money(e.remaining, true)} left"; else -> "pending" }
                Text("${e.person} ${if (e.theyOweMe) "owes you" else "is owed by you"} ${money(e.amount, true)} · $st", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (t.cat != "Transfer" && t.cat != "Settle") Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(Green).clickable(onClick = onEdit), contentAlignment = Alignment.Center) { Text("Edit", color = Ink, fontWeight = FontWeight.ExtraBold) }
            Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(Color(0xFFF3D9DA)).clickable { confirm = true }, contentAlignment = Alignment.Center) { Text("Delete", color = Red, fontWeight = FontWeight.ExtraBold) }
        }
    }
    if (confirm) ConfirmDialog("Delete this transaction?",
        (if (t.account == 0L) "Nothing was taken from an account, so no balance changes." else if (t.income) "${money(t.amount, true)} will be taken out of ${acc?.name ?: "the account"}." else "${money(t.amount, true)} will be added back to ${acc?.name ?: "the account"}.") + (if (t.split.isNotBlank()) " Its udhaar entries will be removed too." else ""),
        "Delete", { Store.deleteTxn(t.id); Widgets.refresh(ctx); confirm = false; onDone() }, { confirm = false })
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, dismissLabel: String = "Cancel") {
    AlertDialog(onDismissRequest = onDismiss, containerColor = rc.sheet,
        title = { Text(title, color = rc.onSheet, fontWeight = FontWeight.ExtraBold) },
        text = { Text(body, color = rc.sheetMuted) },
        confirmButton = { TextButton(onConfirm) { Text(confirm, color = Red, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text(dismissLabel, color = rc.onSheet) } })
}

/** Quick edit from Home: rename, set the real balance, jump to bank details. */
@Composable
fun AccountEditSheet(id: Long, onDone: () -> Unit, onBank: () -> Unit) {
    val a = remember(id) { Store.account(id) } ?: run { onDone(); return }
    var name by remember { mutableStateOf(a.name) }
    var bal by remember { mutableStateOf("%.2f".format(java.util.Locale.US, Store.balance(id) / 100.0).removeSuffix(".00")) }
    Sheet(onDone) {
        Text("Edit account", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
        Field(name, { name = it }, "Name", onSheet = true); Spacer(Modifier.height(8.dp))
        Field(bal, { bal = it.filter { c -> c.isDigit() || c == '.' || c == '-' }.take(12) }, "Balance in ${CURRENCY.sign}", keyboard = KeyboardType.Decimal, onSheet = true)
        Text("Changing the balance here just corrects it; it doesn't create a transaction.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Green).clickable {
            if (name.isNotBlank()) Store.updateAccount(a.copy(name = name.trim()))
            bal.toDoubleOrNull()?.let { Store.setBalance(id, Math.round(it * 100)) }
            onDone()
        }, contentAlignment = Alignment.Center) { Text("Save", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("🔒 Bank details & share", false, onBank, onSheet = true)
        }
    }
}

/** Edit the repeated payments that appear on Home and in the widget. */
@Composable
fun QuickEditSheet(ctx: Context, onDone: () -> Unit) {
    val items = remember { androidx.compose.runtime.mutableStateListOf<dev.openrokda.data.QuickItem>().also { it.addAll(Store.quickItems()) } }
    val cats = Categories.filter { it.name != "Income" && it.name != "Transfer" && it.name != "Settle" }.map { it.name }
    val accts = remember { Store.accounts() }
    Sheet(onDone) {
        Text("Quick-add buttons", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("Tap to add instantly from Home. The first four also appear in the widget.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        items.forEachIndexed { i, q ->
            Column(Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFECECE6)).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(54.dp)) { Field(q.emoji, { items[i] = q.copy(emoji = it.take(2)) }, "😀", onSheet = true) }
                    Box(Modifier.weight(1f)) { Field(q.label, { items[i] = q.copy(label = it.take(14), note = it.take(14)) }, "Name", onSheet = true) }
                    Box(Modifier.width(92.dp)) { Field(if (q.amount == 0L) "" else (q.amount / 100).toString(), { v -> items[i] = q.copy(amount = (digitsOnlyStr(v).take(7).toLongOrNull() ?: 0L) * 100) }, CURRENCY.sign, keyboard = KeyboardType.Number, onSheet = true) }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(catOf(q.cat).emoji + " " + q.cat + "  ▾", false, { items[i] = q.copy(cat = cats[(cats.indexOf(q.cat) + 1).mod(cats.size)]) }, onSheet = true)
                    Pill("💳 " + (accts.firstOrNull { it.id == q.account }?.name ?: "Default account") + "  ▾", false, {
                        val ids = listOf(0L) + accts.map { it.id }
                        items[i] = q.copy(account = ids[(ids.indexOf(q.account) + 1).mod(ids.size)])
                    }, onSheet = true)
                    Spacer(Modifier.weight(1f))
                    if (i > 0) Text("↑", color = rc.onSheet, fontSize = 18.sp, modifier = Modifier.clickable { val t = items.removeAt(i); items.add(i - 1, t) }.padding(10.dp))
                    Text("🗑", fontSize = 16.sp, modifier = Modifier.clickable { items.removeAt(i) }.padding(10.dp))
                }
            }
        }
        if (items.size < 8) Pill("＋ Add button", false, { items.add(dev.openrokda.data.QuickItem("New", "💸", 10000, "Other", "New")) }, onSheet = true)
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Green).clickable {
            Store.saveQuickItems(items.filter { it.amount > 0 && it.label.isNotBlank() }.toList()); Widgets.refresh(ctx); onDone()
        }, contentAlignment = Alignment.Center) { Text("Save buttons", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
    }
}

private fun digitsOnlyStr(s: String) = s.filter { it.isDigit() }
