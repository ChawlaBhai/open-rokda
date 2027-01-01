package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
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
import dev.openrokda.data.LedgerEntry
import dev.openrokda.data.PersonSummary
import dev.openrokda.data.Store
import dev.openrokda.util.Categories
import dev.openrokda.util.catOf
import dev.openrokda.util.money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shortDay = DateTimeFormatter.ofPattern("d MMM")
private fun dayOf(ts: Long) = shortDay.format(Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()))
private val PaleRow = Color(0xFFF1F1EC)

/** Which account the money moved in (or none, when you only want to tidy up the record). */
@Composable
private fun AccountPick(selected: Long, onSelect: (Long) -> Unit, none: String = "No account") {
    val accounts = remember(Store.rev) { Store.accounts() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(none, selected == 0L, { onSelect(0L) }, onSheet = true)
        accounts.forEach { a -> Pill(a.name, selected == a.id, { onSelect(a.id) }, onSheet = true) }
    }
}

/** People you split with: who owes you, who you owe, one net number each. Written-off debts stay on record. */
@Composable
fun LedgerScreen(onClose: () -> Unit) {
    val rev = Store.rev
    val all = remember(rev) { Store.ledger() }
    val summaries = remember(rev) { Store.personSummaries() }
    val owedToMe = summaries.sumOf { it.owedToMe }
    val iOwe = summaries.sumOf { it.iOwe }
    val bad = summaries.sumOf { it.bad }
    var tab by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var addFor by remember { mutableLongStateOf(0L) }
    var openPerson by remember { mutableLongStateOf(0L) }
    val (active, quiet) = summaries.partition { it.owedToMe + it.iOwe > 0 }
    val badPeople = summaries.filter { it.bad > 0 }

    Column(Modifier.fillMaxSize().background(rc.bg).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("Close", { onClose() }, Modifier.offset(x = (-4).dp)) { Text("✕", color = rc.onBg) }
            Text("Udhaar & splits", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, modifier = Modifier.padding(start = 6.dp).weight(1f))
            Pill("＋ Add", true, { addFor = 0L; adding = true })
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Green.copy(alpha = 0.14f)).padding(16.dp)) {
                Text("Owed to you", color = rc.muted, fontSize = 12.sp); Text(money(owedToMe), color = Green, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Red.copy(alpha = 0.14f)).padding(16.dp)) {
                Text("You owe", color = rc.muted, fontSize = 12.sp); Text(money(iOwe), color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
            }
        }
        Text(
            when { owedToMe == iOwe -> if (owedToMe == 0L) "Nothing pending right now." else "Even overall."; owedToMe > iOwe -> "Net: ${money(owedToMe - iOwe)} in your favour"; else -> "Net: you owe ${money(iOwe - owedToMe)}" } +
                (if (bad > 0) " · ${money(bad)} written off as bad debt" else ""),
            color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("People", tab == 0, { tab = 0 }); Pill("Bad debts${if (badPeople.isNotEmpty()) " · ${badPeople.size}" else ""}", tab == 1, { tab = 1 })
        }
        LazyColumn(contentPadding = PaddingValues(20.dp, 14.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tab == 0) {
                if (summaries.isEmpty()) item {
                    Text("No one yet. Tap ⚖ Split when you add a payment to divide a bill, or ＋ Add to note down something you lent or borrowed. People you add are saved, so next time it's one tap.",
                        color = rc.muted, fontSize = 14.sp)
                }
                items(active, key = { it.person.id }) { sm -> PersonCard(sm) { openPerson = sm.person.id } }
                if (quiet.isNotEmpty()) item { Text("Nothing pending", color = rc.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
                items(quiet, key = { "q" + it.person.id }) { sm -> PersonCard(sm) { openPerson = sm.person.id } }
            } else {
                if (badPeople.isEmpty()) item { Text("No bad debts. If someone is never going to pay you back, open their card and tap \"Mark as bad debt\". It stays on record here, but stops counting as money owed to you.", color = rc.muted, fontSize = 14.sp) }
                items(badPeople, key = { "b" + it.person.id }) { sm -> PersonCard(sm) { openPerson = sm.person.id } }
            }
        }
    }
    if (adding) LedgerAddSheet(addFor) { adding = false }
    if (openPerson != 0L) PersonSheet(openPerson, onAdd = { addFor = openPerson; adding = true }) { openPerson = 0L }
}

@Composable
private fun PersonCard(sm: PersonSummary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(rc.chip).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Green, Color(0xFFA79BFF)))), contentAlignment = Alignment.Center) {
            Text(sm.person.name.first().uppercase(), color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(sm.person.name, color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1)
            val sub = buildList {
                if (sm.owedToMe > 0 && sm.iOwe > 0) add("owes you ${money(sm.owedToMe)} · you owe ${money(sm.iOwe)}")
                if (sm.openCount > 0) add("${sm.openCount} open")
                if (sm.bad > 0) add("${money(sm.bad)} bad debt")
                add("last ${dayOf(sm.lastTs)}")
            }
            Text(sub.joinToString(" · "), color = rc.muted, fontSize = 12.sp, maxLines = 2)
        }
        val net = sm.net
        Text(if (net == 0L) (if (sm.bad > 0) "—" else "✓") else if (net > 0) "+${money(net)}" else "−${money(-net)}",
            color = if (net > 0) Green else if (net < 0) Red else rc.muted, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

private class PayPanel(val net: Boolean, val theyOweMe: Boolean, val amount: String, val entryId: Long)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonSheet(personId: Long, onAdd: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val rev = Store.rev
    val person = remember(rev) { Store.person(personId) }
    val es = remember(rev) { Store.ledger().filter { it.personId == personId } }
    if (person == null) { onDismiss(); return }
    val owes = es.filter { it.open && it.theyOweMe }.sumOf { it.remaining }
    val iowe = es.filter { it.open && !it.theyOweMe }.sumOf { it.remaining }
    val bad = es.filter { it.bad && it.theyOweMe && !it.settled }.sumOf { it.remaining }
    val net = owes - iowe
    var panel by remember { mutableStateOf<PayPanel?>(null) }
    var acc by remember { mutableLongStateOf(Store.lastPayAccount) }
    var confirmBad by remember { mutableStateOf(false) }
    var delEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf(person.name) }

    Sheet(onDismiss) {
        Text(person.name, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, modifier = Modifier.clickable { renaming = !renaming; newName = person.name })
        Text(when { net > 0 -> "${person.name} owes you ${money(net, true)}"; net < 0 -> "You owe ${person.name} ${money(-net, true)}"; es.any { it.open } -> "Even: what you owe each other cancels out"; else -> if (bad > 0) "Nothing pending right now" else "All settled ✓" },
            color = if (net > 0) GreenDeep else if (net < 0) Red else rc.sheetMuted, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(top = 2.dp))
        if (owes > 0 && iowe > 0) Text("Owes you ${money(owes, true)} · you owe ${money(iowe, true)} · the difference is what to settle", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        if (bad > 0) Text("${money(bad, true)} written off as bad debt (still on record below)", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        if (renaming) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Field(newName, { newName = it.take(30) }, "Name", onSheet = true) }
            Spacer(Modifier.width(8.dp)); Pill("Rename", newName.isNotBlank(), { Store.renamePerson(personId, newName); renaming = false }, onSheet = true)
        }

        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (net != 0L || es.any { it.open }) Pill(if (net == 0L) "✓ Clear it" else "✓ Settle ${money(kotlin.math.abs(net))}", true, { panel = PayPanel(true, net > 0, "", 0L) }, onSheet = true)
            if (es.any { it.open }) Pill("Part payment", false, { panel = PayPanel(false, owes >= iowe, "", 0L) }, onSheet = true)
            if (net > 0) Pill("Send reminder", false, { remind(ctx, person.name, es.filter { it.open }, net) }, onSheet = true)
            Pill("＋ Entry", false, onAdd, onSheet = true)
            if (es.any { it.theyOweMe && it.open }) Pill("Mark as bad debt", false, { confirmBad = true }, onSheet = true)
            if (bad > 0) Pill("They paid after all", false, { Store.setPersonBad(personId, false) }, onSheet = true)
            Pill("Remove person", false, { confirmRemove = true }, onSheet = true)
        }

        panel?.let { pn ->
            var amt by remember(pn) { mutableStateOf(pn.amount) }
            var dir by remember(pn) { mutableStateOf(pn.theyOweMe) }
            val maxAmt = if (dir) owes else iowe
            Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFEFF7F0)).padding(14.dp)) {
                if (pn.net) {
                    Text(if (net > 0) "${person.name} pays you ${money(net, true)}" else if (net < 0) "You pay ${person.name} ${money(-net, true)}" else "No money moves", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Everything open between you two is cleared${if (owes > 0 && iowe > 0) ", the ${money(minOf(owes, iowe))} that cancels out included" else ""}.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                } else {
                    if (pn.entryId == 0L && owes > 0 && iowe > 0) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("They paid me", dir, { dir = true }, onSheet = true); Pill("I paid them", !dir, { dir = false }, onSheet = true)
                    }
                    Text(if (dir) "${person.name} paid you" else "You paid ${person.name}", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Box(Modifier.padding(vertical = 8.dp)) { Field(amt, { amt = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "Amount in ${CURRENCY.sign} (up to ${money(maxAmt)})", keyboard = KeyboardType.Decimal, onSheet = true) }
                }
                val moves = if (pn.net) net != 0L else true
                if (moves) {
                    Text(if (pn.net && net < 0 || !pn.net && !dir) "Paid from" else "Received in", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                    AccountPick(acc, { acc = it }, "Don't touch my balance")
                }
                val value = if (pn.net) kotlin.math.abs(net) else Math.round((amt.toDoubleOrNull() ?: 0.0) * 100)
                val valid = pn.net || (value > 0 && value <= maxAmt)
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(if (valid) Green else Color(0xFFCFE9D5)).clickable(enabled = valid) {
                    if (pn.net) Store.settleNet(personId, acc) else Store.recordPayment(personId, dir, value, acc, pn.entryId)
                    if (acc > 0) Store.lastPayAccount = acc
                    Toast.makeText(ctx, "Done" + (if (acc > 0 && moves) " · ${Store.account(acc)?.name ?: ""} is now ${money(Store.balance(acc))}" else ""), Toast.LENGTH_SHORT).show(); panel = null
                }, contentAlignment = Alignment.Center) { Text("Confirm", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
                Text("Cancel", color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).clickable { panel = null }.padding(8.dp))
            }
        }

        Text("History", color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        es.sortedWith(compareBy<LedgerEntry>({ !it.open }, { -it.ts })).forEach { e ->
            Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaleRow).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.note.ifBlank { "Udhaar" }, color = if (e.open) rc.onSheet else rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2)
                        Text("${dayOf(e.ts)} · " + (if (e.theyOweMe) "owes you" else "you owe") + when { e.bad -> " · bad debt"; e.settled -> " · settled ✓"; e.paid > 0 -> " · ${money(e.paid, true)} paid"; else -> "" } + (if (e.txnId > 0) " · from a split" else ""),
                            color = rc.sheetMuted, fontSize = 12.sp)
                    }
                    Text(money(if (e.settled) e.amount else e.remaining, true), color = if (!e.open) rc.sheetMuted else if (e.theyOweMe) GreenDeep else Red, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (e.open) Pill("✓ Paid", false, { panel = PayPanel(false, e.theyOweMe, (e.remaining / 100.0).let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else "%.2f".format(java.util.Locale.US, v) }, e.id) }, onSheet = true)
                    if (e.open && e.theyOweMe) Pill("Bad debt", false, { Store.setBad(e.id, true) }, onSheet = true)
                    if (!e.open) Pill(if (e.bad) "They paid" else "Reopen", false, { Store.reopenLedger(e.id) }, onSheet = true)
                    Pill("🗑", false, { delEntry = e }, onSheet = true)
                }
            }
        }
    }
    if (confirmRemove) ConfirmDialog("Remove ${person.name}?", if (es.isEmpty()) "${person.name} will be removed from your saved people." else "${person.name} and their ${es.size} udhaar ${if (es.size == 1) "entry" else "entries"} will be removed. Money already recorded in your accounts is not touched.", "Remove", { Store.deletePerson(personId); confirmRemove = false; onDismiss() }, { confirmRemove = false })
    if (confirmBad) ConfirmDialog("Mark ${person.name}'s debt as bad?", "${money(owes, true)} stays on record under Bad debts, but stops counting as money owed to you. You can bring it back any time if ${person.name} pays.", "Mark as bad debt", { Store.setPersonBad(personId, true); confirmBad = false }, { confirmBad = false })
    delEntry?.let { e -> ConfirmDialog("Delete this entry?", "${e.person} · ${money(e.amount, true)}${if (e.note.isNotBlank()) " · ${e.note}" else ""} will be removed from your udhaar list. Any money already recorded in an account stays there.", "Delete", { Store.deleteLedger(e.id); delEntry = null }, { delEntry = null }) }
}

private fun remind(ctx: android.content.Context, name: String, open: List<LedgerEntry>, net: Long) {
    val mine = open.filter { it.theyOweMe }
    val upi = Store.accounts().firstOrNull { it.upi.isNotBlank() }?.upi
    val lines = mine.joinToString("\n") { "• ${it.note.ifBlank { "Udhaar" }} (${dayOf(it.ts)}) ${money(it.remaining, it.remaining % 100 != 0L)}" }
    val adj = open.filter { !it.theyOweMe }.sumOf { it.remaining }
    val msg = "Hey $name 🙏 quick reminder:\n$lines" +
        (if (adj > 0) "\n(after adjusting the ${money(adj, true)} I owe you)" else "") +
        "\nTotal: ${money(net, true)}" + (if (upi != null) "\nUPI: $upi" else "") + "\nThanks!"
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), "Remind $name"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerAddSheet(preset: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val picked = remember { (if (preset > 0) listOf(preset) else emptyList()).toMutableStateList() }
    var amt by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var theyOwe by remember { mutableStateOf(true) }
    var each by remember { mutableStateOf(true) }
    var acc by remember { mutableLongStateOf(0L) }
    val paise = Math.round((amt.toDoubleOrNull() ?: 0.0) * 100)
    val n = picked.size
    val per = if (n == 0) 0L else if (each) paise else paise / n
    val total = if (each) paise * n else paise
    val ok = n > 0 && per > 0
    Sheet(onDone) {
        Text("New udhaar entry", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) { Pill("I lent · they owe me", theyOwe, { theyOwe = true }, onSheet = true); Pill("I borrowed · I owe", !theyOwe, { theyOwe = false }, onSheet = true) }
        Text("Who?", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        PeoplePicker(picked)
        Spacer(Modifier.height(12.dp))
        Field(amt, { amt = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "Amount in ${CURRENCY.sign}", keyboard = KeyboardType.Decimal, onSheet = true)
        if (n >= 2) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Each person", each, { each = true }, onSheet = true); Pill("Total ÷ ${n} people", !each, { each = false }, onSheet = true) }
        Spacer(Modifier.height(8.dp))
        Field(note, { note = it.take(60) }, "What for? (optional)", onSheet = true)
        Text(if (theyOwe) "Money you gave out (optional)" else "Money you received (optional)", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        AccountPick(acc, { acc = it }, "Just note it down")
        if (acc > 0 && total > 0) Text("${Store.account(acc)?.name}: ${money(Store.balance(acc))} → ${money(Store.balance(acc) + (if (theyOwe) -total else total))}", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        if (ok && n >= 2) Text("${money(per, true)} each · ${money(per * n, true)} in all", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(if (ok) Green else Color(0xFFCFE9D5)).clickable(enabled = ok) {
            picked.forEach { Store.addLedger(it, per, theyOwe, note.trim()) }
            if (acc > 0) {
                val names = picked.mapNotNull { Store.person(it)?.name }.joinToString(", ")
                Store.addTxn(per * n, !theyOwe, "Settle", if (theyOwe) "Lent to $names" else "Borrowed from $names", acc, System.currentTimeMillis(), "udhaar")
                Store.lastPayAccount = acc
            }
            Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show(); onDone()
        }, contentAlignment = Alignment.Center) { Text("Save", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
    }
}

/** Monthly limit per category. Insights shows progress against these. */
@Composable
fun BudgetSheet(onDone: () -> Unit) {
    val cur = remember { Store.budgets() }
    val vals = remember { mutableStateMapOf<String, String>().also { m -> Categories.filter { it.name != "Income" && it.name != "Transfer" && it.name != "Settle" }.forEach { c -> m[c.name] = cur[c.name]?.let { (it / 100).toString() } ?: "" } } }
    Sheet(onDone) {
        Text("Category budgets", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("Monthly limit in ${CURRENCY.sign}. Leave empty for no limit. Progress shows in Insights.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        vals.keys.toList().forEach { name ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${catOf(name).emoji}  $name", color = rc.onSheet, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Box(Modifier.weight(1f)) { Field(vals[name] ?: "", { vals[name] = it.filter { c -> c.isDigit() }.take(8) }, "No limit", keyboard = KeyboardType.Number, onSheet = true) }
            }
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Green).clickable {
            Store.saveBudgets(vals.mapNotNull { (k, v) -> v.toLongOrNull()?.takeIf { it > 0 }?.let { k to it * 100 } }.toMap()); onDone()
        }, contentAlignment = Alignment.Center) { Text("Save budgets", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
    }
}
