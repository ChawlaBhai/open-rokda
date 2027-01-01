package dev.openrokda.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.openrokda.data.Store
import dev.openrokda.data.UpiApps

/** Every UPI app installed on this phone, whatever it is. Picking one makes it the default. */
@Composable
fun UpiAppSheet(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { UpiApps.installed(ctx) }
    val cur = Store.upiPackage
    Sheet(onDone) {
        Text("Default payment app", color = rc.onSheet, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("Everything on this phone that can take a UPI payment. The one you pick opens first.", color = rc.sheetMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        if (apps.isEmpty()) Text("No UPI app found on this phone.", color = rc.sheetMuted, fontSize = 14.sp)
        apps.forEach { a ->
            val on = cur == a.pkg
            Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) Green.copy(alpha = 0.18f) else Color(0xFFECECE6))
                .clickable { Store.upiPackage = a.pkg; onDone() }.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(a.label, color = rc.onSheet, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (on) Text("✓", color = GreenDeep, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
}
