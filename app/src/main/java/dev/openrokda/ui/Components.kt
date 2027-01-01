package dev.openrokda.ui

import dev.openrokda.util.CURRENCY
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.data.Account
import dev.openrokda.data.Txn
import dev.openrokda.util.catOf
import dev.openrokda.util.money
import dev.openrokda.util.moneyParts
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Big money text with dimmed decimals: ₹3,67,289.00 */
@Composable
fun Amount(paise: Long, size: TextUnit, color: Color, hidden: Boolean = false, decColor: Color = color.copy(alpha = 0.45f), modifier: Modifier = Modifier) {
    val (w, d) = moneyParts(paise)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(CURRENCY.sign, style = Num, fontSize = maxOf(size.value * 0.62f, 12f).sp, color = decColor, modifier = Modifier.padding(bottom = size.value.dp * 0.09f, end = 2.dp))
        Text(if (hidden) "••••••" else w, style = Num, fontSize = size, color = color, letterSpacing = (-1).sp)
        if (!hidden) Text(".$d", style = Num, fontSize = maxOf(size.value * 0.5f, 12f).sp, color = decColor, modifier = Modifier.padding(bottom = size.value.dp * 0.09f))
    }
}

private val cardBrushes = listOf(
    listOf(Color(0xFF71E58A), Color(0xFF3FBF5B)), listOf(Color(0xFFB9AFFF), Color(0xFF8F82F5)),
    listOf(Color(0xFFFFFFFF), Color(0xFFE4E4DE)), listOf(Color(0xFFFFC83D), Color(0xFFFFAD00)),
)

@Composable
fun AccountCardView(a: Account, balance: Long, hidden: Boolean, modifier: Modifier = Modifier) {
    val ci = a.color.coerceIn(0, 3)
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(cardBrushes[ci]))) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width * 0.9f, size.height * 1.05f)
            for (i in 1..4) drawCircle(Color.Black.copy(alpha = 0.045f), radius = size.minDimension * (0.35f + i * 0.28f), center = c, style = Stroke(width = size.minDimension * 0.14f))
        }
        Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(a.kind.uppercase(), color = Ink.copy(alpha = 0.55f), fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.2.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Ink.copy(alpha = 0.09f)).padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Text(if (a.last4.isBlank()) "•••• •••• ••••" else "••••  ••••  ••••  ${a.last4}", color = Ink.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 1.sp)
            Column {
                Text("Balance", color = Ink.copy(alpha = 0.55f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Amount(balance, 28.sp, Ink, hidden, Ink.copy(alpha = 0.5f))
            }
        }
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun TxnRow(t: Txn, onClick: () -> Unit) {
    val cat = catOf(t.cat)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(cat.colorHex).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(cat.emoji, fontSize = 20.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(t.note.ifBlank { t.cat }, color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            val d = Instant.ofEpochMilli(t.ts).atZone(ZoneId.systemDefault()).toLocalDate()
            val label = when (d) { LocalDate.now() -> "Today"; LocalDate.now().minusDays(1) -> "Yesterday"; else -> dayFmt.format(d) }
            val tag = when { t.split.isBlank() -> ""; t.account == 0L -> " · ⚖ you owe"; else -> " · ⚖ yours ${money(t.mine)}" }
            Text("${t.cat} · $label$tag", color = rc.sheetMuted, fontSize = 12.sp)
        }
        Text((if (t.income) "+" else "−") + money(t.amount, true), color = if (t.income) GreenDeep else rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

/** [label] is what a screen reader says, for a pill that shows only a sign. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, onSheet: Boolean = false, label: String? = null) {
    val bg = if (selected) Green else if (onSheet) Color(0xFFE9E9E3) else rc.chip
    val fg = if (selected) Ink else if (onSheet) Ink else rc.onBg
    Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).clickable(role = Role.Button, onClick = onClick).named(label).padding(horizontal = 16.dp, vertical = 9.dp))
}

/** What a screen reader says for a control that shows only a sign or a picture. */
fun Modifier.named(label: String?): Modifier = if (label == null) this else semantics { contentDescription = label }

/** A word or a sign you can press: at least 48 dp each way to touch, the word itself in the middle, and a name when the sign needs one. */
fun Modifier.press(label: String? = null, onClick: () -> Unit): Modifier =
    clickable(role = Role.Button, onClick = onClick).named(label).sizeIn(minWidth = 48.dp, minHeight = 48.dp).wrapContentSize()

/** A round 40 dp button in a 48 dp place to touch, with a name for the screen reader. */
@Composable
fun RoundButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, visible: Dp = 40.dp, color: Color = rc.chip, content: @Composable () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(visible).clip(CircleShape).background(color), contentAlignment = Alignment.Center) { content() }
    }
}

/** Smooth area/line chart with drag-to-inspect and a floating value bubble. */
@Composable
fun AreaChart(series: List<List<Float>>, colors: List<Color>, selected: Int, onSelect: (Int) -> Unit, bubble: (Int) -> String, modifier: Modifier = Modifier) {
    val n = series.firstOrNull()?.size ?: 0
    val maxV = (series.flatMap { it }.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val tm = rememberTextMeasurer()
    val hap = LocalHapticFeedback.current
    val muted = rc.muted
    Canvas(modifier
        .pointerInput(n) { detectTapGestures { o -> if (n > 1) onSelect(((o.x / size.width) * (n - 1)).roundToInt().coerceIn(0, n - 1)) } }
        .pointerInput(n) { detectHorizontalDragGestures { ch, _ ->
            if (n > 1) { val i = ((ch.position.x / size.width) * (n - 1)).roundToInt().coerceIn(0, n - 1); if (i != selected) { hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) } }
        } }) {
        if (n < 2) return@Canvas
        val top = 46f; val bot = size.height - 8f
        fun px(i: Int) = i.toFloat() / (n - 1) * size.width
        fun py(v: Float) = bot - (v / maxV) * (bot - top)
        series.forEachIndexed { si, s ->
            val path = Path(); path.moveTo(px(0), py(s[0]))
            for (i in 1 until n) { val mx = (px(i - 1) + px(i)) / 2; path.cubicTo(mx, py(s[i - 1]), mx, py(s[i]), px(i), py(s[i])) }
            if (si == 0) {
                val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                drawPath(fill, Brush.verticalGradient(listOf(colors[0].copy(alpha = 0.34f), Color.Transparent)))
            }
            drawPath(path, colors[si], style = Stroke(width = 5f, cap = StrokeCap.Round))
        }
        val sel = selected.coerceIn(0, n - 1)
        val x = px(sel)
        drawLine(muted.copy(alpha = 0.5f), Offset(x, top - 6f), Offset(x, size.height), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        series.forEachIndexed { si, s -> drawCircle(Color.White, 11f, Offset(x, py(s[sel]))); drawCircle(colors[si], 7f, Offset(x, py(s[sel]))) }
        val txt = tm.measure(bubble(sel), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink))
        val bw = txt.size.width + 28f; val bh = txt.size.height + 16f
        val bx = (x - bw / 2).coerceIn(0f, size.width - bw)
        drawRoundRect(colors[0], Offset(bx, 0f), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2))
        drawText(txt, topLeft = Offset(bx + 14f, 8f))
    }
}

@Composable
fun Numpad(onKey: (String) -> Unit) {
    val hap = LocalHapticFeedback.current
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "⌫")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFECECE6))
                        .clickable { hap.performHapticFeedback(HapticFeedbackType.VirtualKey); onKey(k) }, contentAlignment = Alignment.Center) {
                        if (k == "⌫") Icon(Icons.Rounded.Backspace, "Delete the last digit", tint = Ink, modifier = Modifier.size(22.dp))
                        else Text(k, color = Ink, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

private data class NavItem(val icon: ImageVector, val label: String)

/** 4 tabs + the raised green Add button in the middle. */
@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(NavItem(Icons.Rounded.Home, "Home"), NavItem(Icons.Rounded.SwapVert, "Activity"), NavItem(Icons.Rounded.PieChart, "Insights"), NavItem(Icons.Rounded.Person, "Me"))
    val hap = LocalHapticFeedback.current
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(34.dp)).clip(RoundedCornerShape(34.dp))
            .background(if (rc.dark) Color(0xFF17171A) else Color.White).height(68.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..1) Tab(items[i], selected == i) { hap.performHapticFeedback(HapticFeedbackType.VirtualKey); onSelect(i) }
            Spacer(Modifier.width(76.dp))
            for (i in 2..3) Tab(items[i], selected == i) { hap.performHapticFeedback(HapticFeedbackType.VirtualKey); onSelect(i) }
        }
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-22).dp).size(72.dp).shadow(16.dp, CircleShape, ambientColor = Green, spotColor = Green)
            .clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF7CEB93), Green))).clickable { hap.performHapticFeedback(HapticFeedbackType.LongPress); onAdd() },
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, "Add transaction", tint = Ink, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(item: NavItem, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clickable(onClick = onClick, role = Role.Tab, indication = null, interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()).semantics { selected = on },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(item.icon, null, tint = if (on) Green else rc.muted, modifier = Modifier.size(25.dp))
        Text(item.label, color = if (on) Green else rc.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}, onSheet: Boolean = false, pad: Dp = 20.dp) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, color = if (onSheet) rc.onSheet else rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        if (action != null) Text(action, color = if (onSheet) rc.sheetMuted else rc.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAction))
    }
}
