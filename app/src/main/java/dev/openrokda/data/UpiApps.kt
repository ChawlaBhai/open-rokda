package dev.openrokda.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager

data class UpiApp(val pkg: String, val label: String)

/** UPI apps installed on this phone, found by asking Android who handles upi://pay (nothing is hard-coded). */
object UpiApps {
    fun installed(ctx: Context): List<UpiApp> {
        val pm = ctx.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=test@upi&cu=INR"))
        return pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { UpiApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }.filter { it.pkg != ctx.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun label(ctx: Context, pkg: String): String =
        if (pkg == "ask") "your UPI app" else try { val pm = ctx.packageManager; pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() } catch (_: Exception) { "UPI app" }
}
