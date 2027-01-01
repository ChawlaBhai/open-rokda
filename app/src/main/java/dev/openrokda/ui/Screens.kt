package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.BuildConfig
import dev.openrokda.R
import androidx.compose.runtime.LaunchedEffect
import dev.openrokda.data.Account
import dev.openrokda.data.AppLock
import dev.openrokda.data.Pending
import dev.openrokda.data.QuickItem
import dev.openrokda.data.Recurring
import dev.openrokda.data.Stats
import dev.openrokda.data.Store
import dev.openrokda.data.Txn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.openrokda.util.catOf
import dev.openrokda.util.money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

class Prefill(val amount: Long? = null, val note: String = "", val income: Boolean = false, val scanId: Long? = null)

class Nav(
    val scan: () -> Unit, val add: (Boolean) -> Unit, val smart: () -> Unit, val tab: (Int) -> Unit,
    val prefill: (Prefill) -> Unit, val addAccount: () -> Unit, val openTxn: (Txn) -> Unit,
    val pinWidget: (Int) -> Unit, val addTile: () -> Unit, val exportCsv: () -> Unit, val backup: () -> Unit, val restore: () -> Unit,
    val editAccount: (Long) -> Unit, val vault: (Int) -> Unit, val quick: (QuickItem) -> Unit, val editQuick: () -> Unit,
    val retryPay: (Pending) -> Unit, val ledger: () -> Unit, val budgets: () -> Unit, val about: () -> Unit,
)

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
          singleLine: Boolean = true, onSheet: Boolean = false) {
    val fg = if (onSheet) rc.onSheet else rc.onBg
    BasicTextField(value, onChange, singleLine = singleLine, textStyle = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(Green), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (onSheet) Color(0xFFECECE6) else rc.chip).padding(horizontal = 16.dp, vertical = 14.dp),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = if (onSheet) Color(0xFF9A9AA2) else rc.muted, fontSize = 15.sp); inner() } })
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when { h < 5 -> "Good night"; h < 12 -> "Good morning"; h < 17 -> "Good afternoon"; else -> "Good evening" }
}

// ============================ HOME ============================

class HomeSnap(val accounts: List<Account>, val bals: Map<Long, Long>, val recent: List<Txn>, val safe: Triple<Long, Int, Long>?, val pending: Pending?, val hasDemo: Boolean, val empty: Boolean)

@Composable
fun HomeScreen(nav: Nav) {
    val rev = Store.rev
    var snap by remember { mutableStateOf<HomeSnap?>(null) }
    LaunchedEffect(rev) {
        snap = withContext(Dispatchers.IO) {
            val acc = Store.accounts()
            HomeSnap(acc, acc.associate { it.id to Store.balance(it.id) }, Store.txns(40), Store.safeToSpend(), Store.lastPending(), Store.hasDemo(), Store.isEmpty())
        }
    }
    val s = snap ?: run { Box(Modifier.fillMaxSize()); return }
    val accounts = s.accounts; val bals = s.bals; val recent = s.recent; val safe = s.safe; val pending = s.pending; val hasDemo = s.hasDemo
    var showErase by remember { mutableStateOf(false) }
    if (showErase) RemoveSample { showErase = false }
    val quick = remember(rev) { Store.quickItems() }
    val total = bals.values.sum()
    val hidden = Store.hideBalance
    val animTotal by animateFloatAsState(total.toFloat(), tween(900), label = "total")

    LazyColumn(Modifier.fillMaxSize()) {
        item {
        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Green, Lavender))), contentAlignment = Alignment.Center) {
                    Text((Store.userName.firstOrNull() ?: CURRENCY.sign.first()).uppercase(), color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(greeting() + ",", color = rc.muted, fontSize = 12.sp)
                    Text(Store.userName.ifBlank { "there" }, color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
                // 48 dp to touch, drawn 40 dp: the two sit as far apart, and as far from the edge, as they always did
                RoundButton(if (hidden) "Show balances" else "Hide balances", { Store.hideBalance = !hidden }, Modifier.offset(x = 4.dp)) { Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = rc.onBg, modifier = Modifier.size(20.dp)) }
                RoundButton("Settings", { nav.tab(3) }, Modifier.offset(x = 4.dp)) { Icon(Icons.Rounded.Settings, null, tint = rc.onBg, modifier = Modifier.size(20.dp)) }
            }
            Text("Total balance", color = rc.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
            Amount(animTotal.toLong(), 44.sp, rc.onBg, hidden)
            if (safe != null && !hidden) {
                Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Green.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Green))
                    Text("  ${money(safe.first)} safe to spend today · ${safe.second} days left", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(2.1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF7CEB93), Green))).clickable { nav.add(false) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Rounded.Add, null, tint = Ink, modifier = Modifier.size(22.dp))
                    Text("  Add entry", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = (14 * minOf(1f, 1.15f / androidx.compose.ui.platform.LocalDensity.current.fontScale)).sp, maxLines = 1, softWrap = false)
                }
                ActionChip(Icons.Rounded.AutoAwesome, "Type", Modifier.weight(1f)) { nav.smart() }
                ActionChip(Icons.Rounded.QrCodeScanner, "Scan", Modifier.weight(1f)) { nav.scan() }
                ActionChip(Icons.Rounded.Lock, "Vault", Modifier.weight(1f)) { nav.vault(0) }
            }
            if (pending != null) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(Lavender.copy(alpha = 0.16f)).padding(start = 14.dp, top = 1.dp, bottom = 1.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("🧾", fontSize = 18.sp)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text("Paid ${money(pending.amount)} to ${pending.payee.ifBlank { pending.vpa }}?", color = rc.onBg, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("Went through? ↻ = scan kept, try again", color = rc.muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Text("✓ Yes", color = Green, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.press("Yes, it was paid") { Store.confirmPending(pending) }.padding(8.dp))
                    if (pending.raw.isNotBlank()) Text("↻", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.press("Try the payment again") { nav.retryPay(pending) }.padding(8.dp))
                    Text("✕ No", color = rc.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.press("No, it wasn't paid") { Store.dismissPending(pending.id) }.padding(8.dp))
                }
            }
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.forEach { q -> Pill("${q.emoji} ${q.label} ${money(q.amount)}", false, { nav.quick(q) }, label = "Add ${q.label}, ${money(q.amount)}") }
                Pill("✎ Edit", false, { nav.editQuick() }, label = "Edit the quick-add buttons")
            }
        }
        }
        item {
        if (accounts.isEmpty()) {
            Welcome(nav, s.empty)
        } else {
            if (hasDemo) Row(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Amber.copy(alpha = 0.16f)).padding(start = 14.dp, top = 2.dp, bottom = 2.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🧪 Sample data. Not your real money.", color = rc.onBg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Remove", color = Amber, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.press("Remove the sample data") { showErase = true }.padding(10.dp))
            }
            Spacer(Modifier.height(18.dp))
            SectionTitle("My accounts", "+ Add", { nav.addAccount() })
            LazyRow(Modifier.padding(top = 10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(accounts, key = { it.id }) { a -> AccountCardView(a, bals[a.id] ?: 0, hidden, Modifier.width(272.dp).height(158.dp).clickable { nav.editAccount(a.id) }) }
            }
        }
        }

        item {
            Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(rc.sheet)) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(width = 44.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(Color(0x22000000)))
                Spacer(Modifier.height(10.dp))
                SectionTitle("Latest transactions", "See all", { nav.tab(1) }, onSheet = true)
                if (recent.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing yet", color = rc.onSheet, fontWeight = FontWeight.Bold)
                        Text("Add one, or type it like you'd text it.", color = rc.sheetMuted, fontSize = 13.sp)
                    }
                }
            }
        }
        items(recent, key = { it.id }) { t -> Box(Modifier.fillMaxWidth().background(rc.sheet)) { TxnRow(t) { nav.openTxn(t) } } }
        item { Box(Modifier.fillMaxWidth().height(140.dp).background(rc.sheet)) }
    }
}

@Composable
private fun RemoveSample(onDone: () -> Unit) = ConfirmDialog("Remove the sample data?", "The made-up entries and accounts go, with any changes you made to them. Everything you added yourself stays. A sample account you changed or put your own entries in stays too.", "Remove", { Store.clearDemo(); onDone() }, onDone)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome(nav: Nav, empty: Boolean) {
    Column(Modifier.padding(20.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(rc.chip).padding(20.dp)) {
        Icon(painterResource(R.drawable.logo_wordmark), null, tint = Color.Unspecified, modifier = Modifier.height(30.dp))
        Text("Your money, one tap away.", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(top = 14.dp))
        Text("Log a rupee, split it with friends, see where the month went. No sign-up. It all stays on this phone.", color = rc.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        var name by remember { mutableStateOf(Store.userName) }
        Field(name, { name = it.take(30); Store.userName = name.trim() }, "What should I call you? (optional)", Modifier.padding(top = 14.dp))
        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Add what you have", true, { nav.addAccount() })
            if (empty) Pill("Try sample data", false, { Store.loadDemo() })
            if (empty) Pill("Restore a backup", false, { nav.restore() })
        }
    }
}

@Composable
private fun ActionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(rc.chip).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = rc.onBg, modifier = Modifier.size(18.dp))
        Text(label, color = rc.onBg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ============================ ACTIVITY ============================

private val groupFmt = DateTimeFormatter.ofPattern("EEE, d MMM")

@Composable
fun ActivityScreen(nav: Nav) {
    val rev = Store.rev
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<Txn>>(emptyList()) }
    LaunchedEffect(rev, q, f) { list = withContext(Dispatchers.IO) { Store.txns(400, q, f) } }
    val groups = remember(list) { list.groupBy { Instant.ofEpochMilli(it.ts).atZone(ZoneId.systemDefault()).toLocalDate() }.toList() }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text("Activity", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
            Field(q, { q = it }, "Search note, category, person or amount", Modifier.padding(top = 12.dp))
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All", f == 0, { f = 0 }); Pill("Income", f == 1, { f = 1 }); Pill("Expenses", f == 2, { f = 2 })
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(rc.sheet)) {
            if (list.isEmpty()) Text(if (q.isBlank()) "Nothing here yet." else "Nothing matches “${q.trim()}”. Try part of the note, a category, a person's name, or the amount.", color = rc.sheetMuted, modifier = Modifier.padding(32.dp))
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 130.dp)) {
                groups.forEach { (day, items) ->
                    item(key = "h$day") {
                        val label = when (day) { LocalDate.now() -> "Today"; LocalDate.now().minusDays(1) -> "Yesterday"; else -> groupFmt.format(day) }
                        val net = items.sumOf { if (it.income) it.amount else -it.amount }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text((if (net >= 0) "+" else "−") + money(kotlin.math.abs(net)), color = rc.sheetMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    items(items, key = { it.id }) { t -> TxnRow(t) { nav.openTxn(t) } }
                }
            }
        }
    }
}

// ============================ INSIGHTS ============================

class InsData(val s: Long, val e: Long, val st: Stats, val daily: List<Pair<Long, Long>>, val ps: Long, val rec: List<Recurring>)

@Composable
fun InsightsScreen() {
    val rev = Store.rev
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sel by remember { mutableIntStateOf(-1) }
    val hidden = Store.hideBalance
    var data by remember { mutableStateOf<InsData?>(null) }
    LaunchedEffect(rev, offset) {
        data = withContext(Dispatchers.IO) {
            val (s0, e0) = Store.cycleBounds(offset); val (ps0, _) = Store.cycleBounds(offset - 1)
            InsData(s0, e0, Store.stats(s0, e0), Store.daily(s0, e0), ps0, Store.recurring())
        }
    }
    val d = data ?: run { Box(Modifier.fillMaxSize()); return }
    val s = d.s; val e = d.e; val st = d.st; val daily = d.daily
    val today = remember { LocalDate.now() }
    val startDate = remember(s) { Instant.ofEpochMilli(s).atZone(ZoneId.systemDefault()).toLocalDate() }
    val elapsed = if (offset == 0) (java.time.temporal.ChronoUnit.DAYS.between(startDate, today).toInt() + 1).coerceIn(1, daily.size) else daily.size
    // a line needs two points, so the first day of a cycle starts from zero
    val lead = if (elapsed == 1) 1 else 0
    val shown = List(lead) { 0L to 0L } + daily.take(elapsed)
    fun cum(sel: (Pair<Long, Long>) -> Long): List<Float> { var a = 0L; return shown.map { a += sel(it); a / 100f } }
    val inc = cum { it.first }; val sp = cum { it.second }; val sav = cum { it.first - it.second }.map { it.coerceAtLeast(0f) }
    val series = when (tab) { 1 -> listOf(inc); 2 -> listOf(sp); 3 -> listOf(sav); else -> listOf(sp, inc) }
    val colors = when (tab) { 1 -> listOf(Green); 2 -> listOf(Lavender); 3 -> listOf(Amber); else -> listOf(Lavender, Green) }
    val selIdx = if (sel in shown.indices) sel else shown.size - 1
    val dFmt = DateTimeFormatter.ofPattern("d MMM")
    val label = "${dFmt.format(startDate)} – ${dFmt.format(Instant.ofEpochMilli(e - 1).atZone(ZoneId.systemDefault()).toLocalDate())}"

    // honest comparison: this cycle so far vs the same number of days of the previous cycle
    val prevSame = remember(d, elapsed) { Store.stats(d.ps, d.ps + elapsed * 86_400_000L).spend }
    val pct = if (prevSame > 0) ((st.spend - prevSame) * 100.0 / prevSame).toInt() else null
    val top = st.byCat.firstOrNull()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Insights", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, modifier = Modifier.weight(1f))
                Text("‹", color = rc.onBg, fontSize = 26.sp, modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { if (offset > -11) { offset--; sel = -1 } }.named("The month before").widthIn(min = 48.dp).wrapContentWidth())
                Text(label, color = rc.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("›", color = if (offset < 0) rc.onBg else rc.muted.copy(alpha = 0.3f), fontSize = 26.sp, modifier = Modifier.clickable(enabled = offset < 0, role = androidx.compose.ui.semantics.Role.Button) { offset++; sel = -1 }.named("The month after").widthIn(min = 48.dp).wrapContentWidth())
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Income", "Spend", "Savings").forEachIndexed { i, n -> Pill(n, tab == i, { tab = i; sel = -1 }) }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 130.dp)) {
            item {
                AreaChart(series, colors, selIdx, { sel = it }, { i ->
                    val d = startDate.plusDays((i - lead).coerceAtLeast(0).toLong())
                    val v = when (tab) { 1 -> inc[i]; 2 -> sp[i]; 3 -> cum { it.first - it.second }[i]; else -> sp[i] }
                    if (hidden) "${dFmt.format(d)} · ••••" else "${dFmt.format(d)} · ${money((v * 100).toLong())}"
                }, Modifier.fillMaxWidth().height(210.dp).padding(horizontal = 20.dp))
            }
            item {
                Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Income", st.income, Green, hidden, Modifier.weight(1f))
                    StatTile("Spent", st.spend, Lavender, hidden, Modifier.weight(1f))
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFFB9AFFF), Color(0xFF8F82F5)))).padding(18.dp)) {
                    val before = if (offset == 0) "last cycle" else "the cycle before"
                    Text(if (offset == 0) "✨ This cycle" else "✨ $label", color = Ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(when {
                        pct == null && top == null -> "Nothing to compare yet. Add a few expenses and I'll start spotting patterns."
                        pct == null -> "${top!!.first} ${if (offset == 0) "leads your spending so far" else "led your spending"}."
                        pct > 0 -> "You've spent $pct% more than the same days $before."
                        pct < 0 -> "You've spent ${-pct}% less than the same days $before. Nice."
                        else -> "Spending is flat versus the same days $before."
                    }, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, modifier = Modifier.padding(top = 6.dp))
                    if (top != null && st.spend > 0 && !hidden) Text("${catOf(top.first).emoji} ${top.first} is your biggest: ${money(top.second)} (${(top.second * 100 / st.spend)}%)", color = Ink.copy(alpha = 0.75f), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (d.rec.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(rc.chip).padding(16.dp)) {
                    Text("🔁 Looks recurring", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Spotted from your own history. Worth a look if you forgot any.", color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                    d.rec.take(5).forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.name, color = rc.onBg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(if (hidden) "••••" else "${money(r.amount)} · every ~${r.everyDays}d", color = rc.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            run {
                val budgets = Store.budgets()
                if (budgets.isNotEmpty()) item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(rc.chip).padding(16.dp)) {
                        Text(if (offset == 0) "🎯 Budgets this cycle" else "🎯 Budgets", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
                        budgets.forEach { (name, limit) ->
                            val spent = st.byCat.firstOrNull { it.first == name }?.second ?: 0L
                            val frac = (spent.toFloat() / limit).coerceAtLeast(0f)
                            Column(Modifier.padding(vertical = 5.dp)) {
                                Row { Text("${catOf(name).emoji} $name", color = rc.onBg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text(if (hidden) "••••" else "${money(spent)} / ${money(limit)}", color = if (frac > 1f) Red else rc.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(rc.bg)) {
                                    Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (frac > 1f) Red else if (frac > 0.8f) Amber else Green))
                                }
                            }
                        }
                    }
                }
            }
            item { SectionTitle("Where it went", pad = 20.dp); Spacer(Modifier.height(8.dp)) }
            items(st.byCat.take(8), key = { it.first }) { (name, amt) ->
                val c = catOf(name)
                Column(Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.emoji}  $name", color = rc.onBg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(if (hidden) "••••" else money(amt), color = rc.onBg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(rc.chip)) {
                        Box(Modifier.fillMaxWidth((amt.toFloat() / (st.byCat.first().second.coerceAtLeast(1))).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color(c.colorHex)))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(title: String, paise: Long, color: Color, hidden: Boolean, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(rc.chip).padding(16.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(title, color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Amount(paise, 22.sp, rc.onBg, hidden)
    }
}

// ============================ ME ============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeScreen(nav: Nav) {
    val rev = Store.rev
    var name by remember(rev) { mutableStateOf(Store.userName) }
    var budget by remember(rev) { mutableStateOf(if (Store.monthlyBudget > 0) Store.monthlyBudget.toString() else "") }
    val accounts = remember(rev) { Store.accounts() }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmSample by remember { mutableStateOf(false) }
    val sample = remember(rev) { Store.hasDemo() }; val empty = remember(rev) { Store.isEmpty() }
    val here = androidx.compose.ui.platform.LocalContext.current
    var removeAcc by remember { mutableStateOf<Account?>(null) }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Me", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp) }
        item {
            Card("Profile") {
                Field(name, { name = it; Store.userName = it }, "Your name")
                Spacer(Modifier.height(8.dp))
                Field(budget, { v -> budget = v.filter { it.isDigit() }.take(9); Store.monthlyBudget = budget.toLongOrNull() ?: 0 }, "Monthly budget in ${CURRENCY.sign} (powers safe-to-spend)", keyboard = KeyboardType.Number)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Month starts on day", color = rc.onBg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Pill("−", false, { Store.cycleStartDay = Store.cycleStartDay - 1 }, label = "A day earlier"); Text("  ${Store.cycleStartDay}  ", color = rc.onBg, fontWeight = FontWeight.ExtraBold); Pill("+", false, { Store.cycleStartDay = Store.cycleStartDay + 1 }, label = "A day later")
                }
            }
        }
        item {
            Card("Appearance & privacy") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("System", Store.themeMode == 0, { Store.themeMode = 0 }); Pill("Light", Store.themeMode == 1, { Store.themeMode = 1 }); Pill("Dark", Store.themeMode == 2, { Store.themeMode = 2 })
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Hide balances", color = rc.onBg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(Store.hideBalance, { Store.hideBalance = it }, colors = SwitchDefaults.colors(checkedTrackColor = Green, checkedThumbColor = Ink))
                }
                val canLock = AppLock.possible(here)
                var lockMsg by remember { mutableStateOf("") }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Lock Rokda", color = rc.onBg, fontSize = 14.sp)
                        Text(when { lockMsg.isNotBlank() -> lockMsg; canLock -> "Asks for your fingerprint or screen lock when you open Rokda, and when you come back to it."
                            else -> "Set a screen lock on this phone first. Without one there is nothing to lock with." }, color = rc.muted, fontSize = 12.sp)
                    }
                    Switch(Store.appLock && canLock, { on ->
                        (here as? androidx.fragment.app.FragmentActivity)?.let { act -> AppLock.confirm(act, if (on) "Lock Rokda" else "Stop locking Rokda") { ok, m -> if (ok) Store.appLock = on; lockMsg = if (ok) "" else m } }
                    }, enabled = canLock, colors = SwitchDefaults.colors(checkedTrackColor = Green, checkedThumbColor = Ink))
                }
            }
        }
        item {
            Card("Money tools") {
                Text("Who owes whom, and monthly limits per category.", color = rc.muted, fontSize = 13.sp)
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Pill("🤝 Udhaar & splits", true, { nav.ledger() }); Pill("🎯 Budgets", false, { nav.budgets() }) }
            }
        }
        item {
            Card("Vault") {
                Text("Cards and bank-account details, encrypted on this phone and unlocked with your fingerprint or screen lock.", color = rc.muted, fontSize = 13.sp)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("💳 Cards", true, { nav.vault(0) }); Pill("🏦 Bank details", false, { nav.vault(1) }) }
            }
        }
        item {
            Card("Quick-add buttons") {
                Text("Your repeated payments, one tap on Home or in the widget. The first four go in the widget.", color = rc.muted, fontSize = 13.sp)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Edit buttons", true, { nav.editQuick() }) }
            }
        }
        item {
            Card("Scan & Pay") {
                Text("Scanned UPI QR codes open straight in:", color = rc.muted, fontSize = 13.sp)
                val ctxU = androidx.compose.ui.platform.LocalContext.current
                var showUpi by remember { mutableStateOf(false) }
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (Store.upiPackage != "ask") "Default: ${dev.openrokda.data.UpiApps.label(ctxU, Store.upiPackage)}  ▾" else "Default app  ▾", Store.upiPackage != "ask", { showUpi = true })
                    Pill("Ask each time", Store.upiPackage == "ask", { Store.upiPackage = "ask" })
                }
                if (showUpi) UpiAppSheet { showUpi = false }
                Text("Change it any time. You can also switch on the pay screen before you pay.", color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                Text("Put it everywhere you can reach it in one tap:", color = rc.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
                Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("＋ Scan widget", false, { nav.pinWidget(0) }); Pill("＋ Quick-add widget", false, { nav.pinWidget(2) })
                    Pill("＋ Scan + Add widget", false, { nav.pinWidget(3) }); Pill("＋ Balance widget", false, { nav.pinWidget(1) }); Pill("＋ Quick Settings tile", false, { nav.addTile() })
                }
                Text("Lock screen: Settings → Lock screen → Shortcuts → pick “Open Rokda Scan & Pay”.", color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item {
            Card("Accounts") {
                accounts.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { nav.editAccount(a.id) }, verticalAlignment = Alignment.CenterVertically) {
                        Text("${a.name}${if (a.last4.isNotBlank()) " ••${a.last4}" else ""}", color = rc.onBg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("Remove", color = Red, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.press("Remove ${a.name}") { removeAcc = a }.padding(8.dp))
                    }
                }
                Pill("＋ Add account", false, { nav.addAccount() })
            }
        }
        item {
            Card("Data") {
                Text("A backup is one file with every entry, account, person, split, budget and setting. Restore it here or on a new phone.", color = rc.muted, fontSize = 13.sp)
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Back up to a file", true, { nav.backup() }); Pill("Restore from a file", false, { nav.restore() })
                }
                Text("Card and bank account numbers stay in the vault and are never in the file. The rest is in it as plain text, so keep it where only you can open it.", color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Export CSV", false, { nav.exportCsv() })
                    if (sample) Pill("Remove sample data", false, { confirmSample = true }) else if (empty) Pill("Load sample data", false, { Store.loadDemo() })
                    Pill("Erase everything", false, { confirmClear = true })
                }
                Text("Export CSV is your entries as a spreadsheet. Everything stays on this phone until you save a file yourself.", color = rc.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item { Text("Rokda ${BuildConfig.VERSION_NAME} · About and privacy  ›", color = rc.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { nav.about() }.padding(vertical = 10.dp)) }
    }
    removeAcc?.let { a ->
        val n = Store.txnCountFor(a.id)
        ConfirmDialog("Remove ${a.name}?", if (n > 0) "Its $n transaction${if (n == 1) "" else "s"} will be deleted too, and its balance disappears from your total. This can't be undone." else "This account has no transactions. This can't be undone.",
            "Remove", { Store.deleteAccount(a.id); removeAcc = null }, { removeAcc = null })
    }
    if (confirmSample) RemoveSample { confirmSample = false }
    if (confirmClear) ConfirmDialog("Erase everything?", "Every account, entry, person, udhaar and budget goes, and so does the vault: all saved cards, PINs and bank details. Your name and quick-add buttons go too. It can't be undone.", "Erase it all", { Store.eraseAll(); dev.openrokda.widget.Widgets.refresh(here); confirmClear = false }, { confirmClear = false })
}

@Composable
internal fun Card(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (rc.dark) Color(0xFF131315) else Color.White).border(1.dp, if (rc.dark) Color(0xFF232327) else Color(0xFFEAEAE4), RoundedCornerShape(24.dp)).padding(16.dp)) {
        Text(title, color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
        content()
    }
}
