package dev.openrokda

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.openrokda.data.AppLock
import dev.openrokda.data.Store
import dev.openrokda.data.Txn
import dev.openrokda.scan.PayActivity
import dev.openrokda.scan.ScanActivity
import dev.openrokda.ui.BudgetSheet
import dev.openrokda.ui.LedgerScreen
import dev.openrokda.ui.LockScreen
import dev.openrokda.ui.TxnEditor
import dev.openrokda.widget.ActionsWidget
import dev.openrokda.scan.ScanTileService
import dev.openrokda.ui.AboutSheet
import dev.openrokda.ui.AccountEditSheet
import dev.openrokda.ui.AccountSheet
import dev.openrokda.ui.QuickEditSheet
import dev.openrokda.ui.VaultScreen
import dev.openrokda.ui.ActivityScreen
import dev.openrokda.ui.BottomBar
import dev.openrokda.ui.HomeScreen
import dev.openrokda.ui.InsightsScreen
import dev.openrokda.ui.MeScreen
import dev.openrokda.ui.Nav
import dev.openrokda.ui.Prefill
import dev.openrokda.ui.RokdaTheme
import dev.openrokda.ui.SmartSheet
import dev.openrokda.ui.TxnDialog
import dev.openrokda.ui.rc
import dev.openrokda.ui.rememberDataTools
import dev.openrokda.util.money
import dev.openrokda.widget.BalanceWidget
import dev.openrokda.widget.QuickAddWidget
import dev.openrokda.widget.ScanWidget
import dev.openrokda.widget.Widgets

class EditorState(val existing: Txn?, val type: Int, val prefill: Prefill?)

class MainActivity : FragmentActivity() {
    private val openHint = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        openHint.value = intent.getStringExtra("open")
        setContent {
            RokdaTheme(Store.themeMode) {
                Box(Modifier.fillMaxSize().background(rc.bg)) { App(openHint) }
                if (AppLock.locked) LockScreen()
                // with the lock on, the list of recent apps shows no picture of the money either
                val hide = Store.appLock
                LaunchedEffect(hide) {
                    if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
                    else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openHint.value = intent.getStringExtra("open")
    }

    override fun onResume() { super.onResume(); Widgets.refresh(this) }
}

@Composable
private fun App(openHint: androidx.compose.runtime.MutableState<String?>) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editor by remember { mutableStateOf<EditorState?>(null) }
    var ledgerOpen by remember { mutableStateOf(false) }
    var budgetsOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var smart by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Txn?>(null) }
    var vaultTab by remember { mutableStateOf<Int?>(null) }
    var vaultAcc by remember { mutableStateOf<Long?>(null) }
    var editAcc by remember { mutableStateOf<Long?>(null) }
    var quickEdit by remember { mutableStateOf(false) }

    val locked = AppLock.locked
    LaunchedEffect(openHint.value, locked) {
        if (locked) return@LaunchedEffect   // a shortcut's screen opens after the unlock, not over it
        when (openHint.value) { "add" -> editor = EditorState(null, 0, null); "income" -> editor = EditorState(null, 1, null); "ledger" -> ledgerOpen = true; "quick" -> quickEdit = true; "vault" -> vaultTab = 0 }
        openHint.value = null
    }

    val data = rememberDataTools()
    val nav = remember {
        Nav(
            scan = { ctx.startActivity(Intent(ctx, ScanActivity::class.java)) },
            add = { inc -> editor = EditorState(null, if (inc) 1 else 0, null) },
            smart = { smart = true },
            tab = { tab = it },
            prefill = { p -> editor = EditorState(null, 0, p) },
            addAccount = { account = true },
            openTxn = { open = it },
            pinWidget = { which ->
                val cls = when (which) { 0 -> ScanWidget::class.java; 1 -> BalanceWidget::class.java; 3 -> ActionsWidget::class.java; else -> QuickAddWidget::class.java }
                val m = AppWidgetManager.getInstance(ctx)
                if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(ctx, cls), null, null)
                else Toast.makeText(ctx, "Long-press the home screen → Widgets → Rokda", Toast.LENGTH_LONG).show()
            },
            addTile = {
                if (Build.VERSION.SDK_INT >= 33) {
                    ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(
                        ComponentName(ctx, ScanTileService::class.java), "Scan & Pay", Icon.createWithResource(ctx, R.drawable.ic_scan), ctx.mainExecutor) { }
                } else Toast.makeText(ctx, "Edit your Quick Settings and drag in “Scan & Pay”", Toast.LENGTH_LONG).show()
            },
            exportCsv = data.csv, backup = data.backup, restore = data.restore,
            editAccount = { editAcc = it },
            vault = { t -> vaultAcc = null; vaultTab = t },
            quick = { q ->
                val qa = if (q.account > 0 && Store.account(q.account) != null) q.account else Store.defaultAccountId()
                Store.addTxn(q.amount, false, q.cat, q.note.ifBlank { q.label }, qa, System.currentTimeMillis(), "quick")
                Toast.makeText(ctx, "${q.emoji} ${money(q.amount)} · ${q.label} · ${Store.account(qa)?.name ?: ""}", Toast.LENGTH_SHORT).show()
                Widgets.refresh(ctx)
            },
            editQuick = { quickEdit = true },
            retryPay = { p -> ctx.startActivity(Intent(ctx, PayActivity::class.java).putExtra("raw", p.raw).putExtra("amount", p.amount).putExtra("acc", p.account).putExtra("cat", p.cat).putExtra("pid", p.id).putExtra("split", p.split)) },
            ledger = { ledgerOpen = true },
            budgets = { budgetsOpen = true },
            about = { aboutOpen = true },
        )
    }

    BackHandler(enabled = ledgerOpen) { ledgerOpen = false }
    BackHandler(enabled = vaultTab != null && !ledgerOpen) { vaultTab = null; vaultAcc = null }
    BackHandler(enabled = editor != null) { editor = null }

    Box(Modifier.fillMaxSize()) {
        when (tab) {
            0 -> HomeScreen(nav)
            1 -> ActivityScreen(nav)
            2 -> InsightsScreen()
            else -> MeScreen(nav)
        }
        BottomBar(tab, { tab = it }, { nav.add(false) }, Modifier.align(Alignment.BottomCenter))
        vaultTab?.let { VaultScreen(it, vaultAcc) { vaultTab = null; vaultAcc = null } }
        if (ledgerOpen) LedgerScreen { ledgerOpen = false }
        editor?.let { e -> TxnEditor(e.existing, e.type, e.prefill) { editor = null } }
    }

    if (smart) SmartSheet(ctx) { smart = false }
    if (account) AccountSheet { account = false }
    open?.let { t -> TxnDialog(t, onEdit = { editor = EditorState(t, 0, null); open = null }, onDone = { open = null }) }
    if (aboutOpen) AboutSheet { aboutOpen = false }
    if (budgetsOpen) BudgetSheet { budgetsOpen = false }
    editAcc?.let { id -> AccountEditSheet(id, { editAcc = null }, { editAcc = null; vaultAcc = id; vaultTab = 1 }) }
    if (quickEdit) QuickEditSheet(ctx) { quickEdit = false }
}
