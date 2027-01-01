package dev.openrokda.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.BuildConfig

/** What stays on the phone, and what is asked for and why. */
@Composable
fun AboutSheet(onDone: () -> Unit) {
    @Composable fun part(title: String, body: String) = Column(Modifier.padding(top = 14.dp)) {
        Text(title, color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        Text(body, color = rc.sheetMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
    Sheet(onDone) {
        Spacer(Modifier.height(28.dp))   // the sheet fills the screen: keep the title clear of the clock
        Text("Rokda", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        Text("Version ${BuildConfig.VERSION_NAME}. A notebook for your money. It writes, it never pays.", color = rc.sheetMuted, fontSize = 13.sp)
        part("What stays here", "Everything. Entries, people, budgets and cards are kept on this phone. No account, no server for them, no ads, no tracking. The app has no internet permission.")
        part("What leaves", "Only what you send or save yourself: a reminder, a backup file, a CSV export, shared bank details, or a payment you hand to your UPI app. If Android's own backup is on, it may keep a copy of your entries in your Google account. Saved card numbers in that copy can't be opened.")
        part("Lost phone, lost cards", "There is no spare key to the vault. Remove the app or your screen lock, and the saved numbers are gone. Keep the plastic.")
        Text("What it asks your phone for", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp))
        val asks = listOf(
            "Camera" to "To read a QR code when you open the scanner. The picture isn't kept.",
            "NFC" to "To fill in your own card when you hold it to the phone. Only after you press that button in the vault.",
            "Fingerprint" to "To open the vault, and the app itself if you switch on its lock. The phone checks it and only tells Rokda yes or no.",
            "Vibration" to "A small buzz when a scan or a widget button has worked.",
        )
        asks.forEach { (what, why) -> part(what, why) }
    }
}
