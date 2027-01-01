package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.data.SplitSpec
import dev.openrokda.data.Store
import dev.openrokda.util.money

/** Chip text for the add screens: "⚖ Split" or "⚖ 3 ways · yours ₹400". */
fun splitLabel(spec: SplitSpec?): String {
    if (spec == null) return "⚖ Split"
    val sh = spec.compute()
    return if (spec.payer != 0L) "⚖ ${Store.person(spec.payer)?.name ?: "Someone"} paid · yours ${money(sh.mine)}"
    else "⚖ ${spec.count} ways · yours ${money(sh.mine)}"
}

/** Saved people as chips (tap to pick), saved groups as one-tap sets, and an inline "new person" field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeoplePicker(selected: SnapshotStateList<Long>, single: Boolean = false, showGroups: Boolean = true) {
    val rev = Store.rev
    val people = remember(rev) { Store.people() }
    val groups = remember(rev) { Store.groups() }
    var adding by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    if (showGroups && !single && groups.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { g ->
                val live = g.members.filter { id -> people.any { it.id == id } }
                val on = live.isNotEmpty() && selected.containsAll(live)
                Pill("👥 ${g.name}", on, { if (on) selected.removeAll(live.toSet()) else live.forEach { if (it !in selected) selected.add(it) } }, onSheet = true)
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        people.forEach { p ->
            Pill(p.name, p.id in selected, {
                if (single) { selected.clear(); selected.add(p.id) } else if (p.id in selected) selected.remove(p.id) else selected.add(p.id)
            }, onSheet = true)
        }
        Pill(if (adding) "✕ Cancel" else "＋ New person", false, { adding = !adding }, onSheet = true)
    }
    if (adding) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Field(newName, { newName = it.take(30) }, "Name (Rahul, Mom, Flat 4B…)", onSheet = true) }
        Spacer(Modifier.width(8.dp))
        Pill("Add", newName.isNotBlank(), {
            val id = Store.addPerson(newName)
            if (id > 0) { if (single) selected.clear(); if (id !in selected) selected.add(id) }
            newName = ""; adding = false
        }, onSheet = true)
    }
}

@Composable
private fun Stepper(value: Int, min: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton("One person fewer", { onChange(value - 1) }, enabled = value > min, visible = 38.dp, color = Color(0xFFE9E9E3)) {
            Text("−", color = if (value > min) Ink else Color(0xFFB5B5BC), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        Text("$value", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundButton("One person more", { onChange(value + 1) }, enabled = value < 20, visible = 38.dp, color = Color(0xFFE9E9E3)) {
            Text("＋", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
    }
}

/**
 * Divide a bill. The quick path is just a number of people (it only tells you your own share).
 * Name them and Rokda also keeps track of who owes what, as udhaar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitSheet(initial: SplitSpec?, total: Long, income: Boolean, locked: Boolean, onApply: (SplitSpec?) -> Unit, onDismiss: () -> Unit) {
    val rev = Store.rev
    val people = remember(rev) { Store.people() }
    var someoneElse by remember { mutableStateOf((initial?.payer ?: 0L) != 0L) }
    val payer = remember { (initial?.payer?.takeIf { it != 0L }?.let { listOf(it) } ?: emptyList()).toMutableStateList() }
    val picked = remember { (initial?.people ?: emptyList()).toMutableStateList() }
    var n by remember { mutableIntStateOf(initial?.n ?: 2) }
    var includeMe by remember { mutableStateOf(initial?.includeMe ?: true) }
    var custom by remember { mutableStateOf(initial?.isCustom == true) }
    val customVals = remember { mutableStateMapOf<Long, String>().also { m -> initial?.custom?.forEach { (k, v) -> m[k] = if (v % 100 == 0L) (v / 100).toString() else "%.2f".format(java.util.Locale.US, v / 100.0) } } }
    var savingGroup by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }

    fun parse(s: String?): Long = Math.round((s?.toDoubleOrNull() ?: 0.0) * 100)
    val spec = SplitSpec(
        total = total,
        payer = if (!income && someoneElse) payer.firstOrNull() ?: 0L else 0L,
        people = if (someoneElse && !income) emptyList() else picked.toList(),
        n = n, includeMe = includeMe,
        custom = if (custom && !someoneElse) picked.associateWith { parse(customVals[it]) } else emptyMap(),
    )
    val sh = spec.compute()
    val minN = if (spec.payer != 0L) 2 else picked.size + (if (includeMe) 1 else 0)
    val shown = spec.count
    val payerMissing = someoneElse && !income && payer.isEmpty()
    val tooFew = !someoneElse && shown < 2 && !custom
    val ok = total > 0 && sh.valid && !payerMissing && !tooFew && !(custom && picked.isEmpty())

    Sheet(onDismiss) {
        Text("Split this", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        Text("${money(total, true)}${if (income) " received" else ""} · name people if you want Rokda to track who owes what",
            color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        if (locked) {
            Text("Some payments are already recorded against this split, so it can't be changed any more. You can still edit the category, note and date. To change the split, delete this entry and add it again.",
                color = Color(0xFF8A5A00), fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF1D0)).padding(12.dp))
            Spacer(Modifier.height(12.dp))
            Pill("Close", true, onDismiss, onSheet = true)
            return@Sheet
        }
        if (!income) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            Pill("I paid", !someoneElse, { someoneElse = false }, onSheet = true)
            Pill("Someone else paid", someoneElse, { someoneElse = true }, onSheet = true)
        }
        if (someoneElse && !income) {
            Text("Who paid?", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
            PeoplePicker(payer, single = true)
            Text("How many people shared it (you included)?", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Stepper(shown, 2) { n = it }
        } else {
            Text(if (income) "Shared with" else "Split with", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
            PeoplePicker(picked)
            if (picked.size >= 2 && Store.groups().none { g -> g.members.toSet() == picked.toSet() }) {
                if (!savingGroup) Text("＋ Save these people as a group", color = GreenDeep, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp).clickable { savingGroup = true }.padding(vertical = 6.dp))
                else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(groupName, { groupName = it.take(24) }, "Group name (Flat, Trip…)", onSheet = true) }
                    Spacer(Modifier.width(8.dp))
                    Pill("Save", groupName.isNotBlank(), { Store.saveGroup(0, groupName, picked.toList()); groupName = ""; savingGroup = false }, onSheet = true)
                }
            }
            if (!custom) {
                Text("People in total", color = rc.sheetMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Stepper(shown, maxOf(minN, 1)) { n = it }
                    Spacer(Modifier.weight(1f))
                    Pill(if (includeMe) "✓ Including me" else "Not me", includeMe, { includeMe = !includeMe }, onSheet = true)
                }
            }
            if (picked.isNotEmpty()) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Equal", !custom, { custom = false }, onSheet = true)
                Pill("Custom amounts", custom, { custom = true; picked.forEach { if (customVals[it].isNullOrBlank() && total > 0) customVals[it] = ((total / (picked.size + 1)) / 100).toString() } }, onSheet = true)
            }
            if (custom) picked.forEach { id ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Store.person(id)?.name ?: "?", color = rc.onSheet, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Box(Modifier.width(140.dp)) { Field(customVals[id] ?: "", { customVals[id] = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "${CURRENCY.sign} 0", keyboard = KeyboardType.Decimal, onSheet = true) }
                }
            }
        }

        // live preview
        Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFEFF7F0)).padding(14.dp)) {
            if (!sh.valid && total > 0) Text(sh.error, color = Red, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            else {
                if (spec.payer != 0L) {
                    Text("Your share: ${money(sh.mine, true)}", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Text("You'll owe ${Store.person(spec.payer)?.name ?: "them"} ${money(sh.mine, true)} until you settle. Nothing leaves your accounts now.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                } else {
                    Text("Your share: ${money(sh.mine, true)}", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    sh.others.forEach { (id, amt) -> Text("${Store.person(id)?.name ?: "?"}  ${money(amt, true)}  ${if (income) "(you owe them)" else "(owes you)"}", color = rc.onSheet, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
                    if (sh.untracked > 0) Text("${money(sh.untracked, true)} for people you didn't name, not tracked", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    if (!income) Text("Your spending stats count only your share. The full ${money(total, true)} leaves the account you paid from.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(if (ok) Green else Color(0xFFCFE9D5))
            .clickable(enabled = ok) { onApply(spec) }, contentAlignment = Alignment.Center) { Text("Apply split", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
        if (initial != null) Text("Remove the split", color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp).clickable { onApply(null) }.padding(10.dp))
        if (payerMissing) Text("Pick who paid to continue.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        else if (tooFew) Text("Pick at least one person, or raise the number of people to 2 or more.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
