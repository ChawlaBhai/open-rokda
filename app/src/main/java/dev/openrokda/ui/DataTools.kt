package dev.openrokda.ui

import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.openrokda.data.AppLock
import dev.openrokda.data.Backup
import dev.openrokda.data.Store
import dev.openrokda.data.csvOf
import dev.openrokda.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The three ways data leaves or comes back as a file. Each opens the phone's own file picker; the app needs no storage permission for it. */
class DataTools(val backup: () -> Unit, val restore: () -> Unit, val csv: () -> Unit)

private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

@Composable
fun rememberDataTools(): DataTools {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<Backup.File?>(null) }
    var told by remember { mutableStateOf<Pair<String, String>?>(null) }

    /** Makes the text off the main thread and writes it to the file the person chose. A file that couldn't be filled isn't left behind empty. */
    fun save(uri: Uri?, working: String, done: String, failed: String, text: () -> String) {
        AppLock.errand(false)
        if (uri == null) return
        scope.launch {
            busy = working
            val ok = withContext(Dispatchers.IO) {
                try { val bytes = text().toByteArray(); ctx.contentResolver.openOutputStream(uri, "w")!!.use { it.write(bytes) }; true }
                catch (e: Throwable) { try { DocumentsContract.deleteDocument(ctx.contentResolver, uri) } catch (_: Exception) {}; false }
            }
            busy = ""
            Toast.makeText(ctx, if (ok) done else failed, Toast.LENGTH_LONG).show()
        }
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        save(uri, "Writing the backup…", "Backup saved", "Couldn't save the backup there. Try another folder.") { Store.backupJson() }
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        save(uri, "Writing the CSV…", "CSV saved", "Couldn't save the CSV there. Try another folder.") {
            csvOf(Store.txns(Int.MAX_VALUE), Store.accounts().associate { it.id to it.name }, ZoneId.systemDefault())
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        AppLock.errand(false)
        if (uri != null) scope.launch {
            busy = "Reading the backup…"
            val r = withContext(Dispatchers.IO) {
                try { Result.success(Store.checkBackup(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }.toString(Charsets.UTF_8))) }
                catch (e: Throwable) { Result.failure(e) }
            }
            busy = ""
            r.onSuccess { found = it }.onFailure { told = "Can't restore this file" to "${(it as? Backup.Bad)?.message ?: Backup.DAMAGED} Nothing was changed." }
        }
    }

    found?.let { f ->
        val made = if (f.made > 0) "Made on ${DateTimeFormatter.ofPattern("d MMM yyyy").format(Instant.ofEpochMilli(f.made).atZone(ZoneId.systemDefault()))}" else "Made"
        val holds = "$made${if (f.appVersion.isNotBlank()) " with Rokda ${f.appVersion}" else ""}. It holds ${plural(f.count("txns"), "entry", "entries")}, ${plural(f.count("accounts"), "account")} and ${plural(f.count("people"), "person", "people")}."
        val empty = remember(f) { Store.isEmpty() }
        ConfirmDialog("Restore this backup?",
            "$holds\n\n${if (empty) "Your entries, accounts, people, budgets and settings come back as they were." else "Everything in the app now is replaced by it: entries, accounts, people, budgets and settings. This can't be undone."}\n\nCard and bank account numbers are never in a backup. On a new phone, type them again in the vault.",
            "Restore", {
                found = null
                scope.launch {
                    busy = "Restoring…"
                    val err = withContext(Dispatchers.IO) { try { Store.restore(f); null } catch (e: Throwable) { e } }
                    busy = ""
                    Widgets.refresh(ctx)
                    told = if (err == null) "Restored" to "Everything from the backup is here." else "Couldn't restore" to "${(err as? Backup.Bad)?.message ?: "Something went wrong while restoring."} Nothing was changed."
                }
            }, { found = null })
    }
    told?.let { (title, body) ->
        AlertDialog(onDismissRequest = { told = null }, containerColor = rc.sheet,
            title = { Text(title, color = rc.onSheet, fontWeight = FontWeight.ExtraBold) }, text = { Text(body, color = rc.sheetMuted) },
            confirmButton = { TextButton({ told = null }) { Text("OK", color = rc.onSheet, fontWeight = FontWeight.Bold) } })
    }
    if (busy.isNotEmpty()) Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Text(busy, color = rc.onSheet, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(rc.sheet).padding(horizontal = 24.dp, vertical = 18.dp))
    }

    return remember {
        val day = { LocalDate.now().toString() }
        DataTools(
            backup = { AppLock.errand(true); saveBackup.launch("rokda-backup-${day()}.json") },
            restore = { AppLock.errand(true); pick.launch(arrayOf("*/*")) },
            csv = { AppLock.errand(true); saveCsv.launch("rokda-${day()}.csv") },
        )
    }
}
