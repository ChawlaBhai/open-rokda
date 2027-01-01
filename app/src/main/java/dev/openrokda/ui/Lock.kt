package dev.openrokda.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import dev.openrokda.R
import dev.openrokda.data.AppLock

/**
 * Covers the whole app while it is locked. It is a window of its own, so it also lies over a sheet or a dialog that was open
 * when the app was left; what was half typed underneath is still there after the unlock.
 */
@Composable
fun LockScreen() {
    val act = LocalContext.current as FragmentActivity
    val owner = LocalLifecycleOwner.current
    var msg by remember { mutableStateOf("") }
    fun ask() = AppLock.ask(act) { msg = it }
    // asked once each time the app locks, and only when the app is really in front
    LaunchedEffect(AppLock.round) { owner.lifecycle.withResumed { ask() } }
    Dialog(onDismissRequest = { act.moveTaskToBack(true) }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(rc.bg).systemBarsPadding().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(painterResource(R.drawable.logo_wordmark), "Rokda", tint = Color.Unspecified, modifier = Modifier.height(34.dp))
            Text("Rokda is locked", color = rc.onBg, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(top = 22.dp))
            Text("Unlock with your fingerprint, face or screen lock.", color = rc.muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            // what the phone said when it didn't open, such as too many tries
            if (msg.isNotBlank()) Text(msg, color = rc.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
            Pill("Unlock", true, { ask() })
        }
    }
}
