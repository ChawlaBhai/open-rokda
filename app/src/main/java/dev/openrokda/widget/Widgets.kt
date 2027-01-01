package dev.openrokda.widget

import dev.openrokda.util.CURRENCY
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.openrokda.MainActivity
import dev.openrokda.R
import dev.openrokda.data.Store
import dev.openrokda.scan.ScanActivity
import dev.openrokda.util.money

object Widgets {
    fun refresh(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        for (cls in listOf(ScanWidget::class.java, BalanceWidget::class.java, QuickAddWidget::class.java, ActionsWidget::class.java)) {
            val ids = m.getAppWidgetIds(ComponentName(ctx, cls))
            if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setClass(ctx, cls)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }

    fun scanIntent(ctx: Context, req: Int): PendingIntent =
        PendingIntent.getActivity(ctx, req, Intent(ctx, ScanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun openIntent(ctx: Context, req: Int, open: String?): PendingIntent =
        PendingIntent.getActivity(ctx, req, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (open != null) putExtra("open", open) }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** Big green one-tap button: straight to the camera. */
class ScanWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_scan)
            v.setOnClickPendingIntent(R.id.root, Widgets.scanIntent(ctx, 11))
            m.updateAppWidget(id, v)
        }
    }
}

/** Tiny 1x1 green "+": straight to the Add transaction screen. */
class AddWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_add)
            v.setOnClickPendingIntent(R.id.root, Widgets.openIntent(ctx, 51, "add"))
            m.updateAppWidget(id, v)
        }
    }
}

/** Two big buttons side by side: Scan & Pay, and + Add transaction. */
class ActionsWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_actions)
            v.setOnClickPendingIntent(R.id.a_scan, Widgets.scanIntent(ctx, 41))
            v.setOnClickPendingIntent(R.id.a_add, Widgets.openIntent(ctx, 42, "add"))
            m.updateAppWidget(id, v)
        }
    }
}

/** Safe-to-spend today + scan / add buttons. */
class BalanceWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        Store.init(ctx)
        val safe = Store.safeToSpend()
        val (s, e) = Store.cycleBounds()
        val spent = Store.stats(s, e).spend
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_balance)
            if (Store.hideBalance) { v.setTextViewText(R.id.w_amount, "${CURRENCY.sign} ••••") } else
                v.setTextViewText(R.id.w_amount, if (safe != null) money(safe.first) else money(Store.totalBalance()))
            v.setTextViewText(R.id.w_label, if (safe != null) "SAFE TO SPEND TODAY" else "TOTAL BALANCE")
            v.setTextViewText(R.id.w_sub, if (safe != null) "${safe.second} days left · spent ${money(spent)} this month" else "Spent ${money(spent)} this month")
            v.setOnClickPendingIntent(R.id.root, Widgets.openIntent(ctx, 20, null))
            v.setOnClickPendingIntent(R.id.w_scan, Widgets.scanIntent(ctx, 21))
            v.setOnClickPendingIntent(R.id.w_add, Widgets.openIntent(ctx, 22, "add"))
            m.updateAppWidget(id, v)
        }
    }
}

/** Four one-tap expense buttons (editable in the app). Each tap runs QuickAddActivity, which logs the expense and closes. */
class QuickAddWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        Store.init(ctx)
        val slots = listOf(R.id.q1, R.id.q2, R.id.q3, R.id.q4)
        val items = Store.quickItems()
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_quick)
            slots.forEachIndexed { i, slot ->
                val q = items.getOrNull(i)
                if (q == null) { v.setTextViewText(slot, "＋"); v.setOnClickPendingIntent(slot, Widgets.openIntent(ctx, 300 + i, "quick")) }
                else {
                    v.setTextViewText(slot, "${q.emoji} ${money(q.amount)}\n${q.label}")
                    v.setOnClickPendingIntent(slot, PendingIntent.getActivity(ctx, 100 + i,
                        Intent(ctx, QuickAddActivity::class.java).putExtra("i", i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
            }
            m.updateAppWidget(id, v)
        }
    }
}
