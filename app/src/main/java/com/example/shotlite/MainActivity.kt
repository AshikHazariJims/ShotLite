package com.example.shotlite

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var enabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen(enabled) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enabled = isServiceEnabled()
    }

    private fun isServiceEnabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val cn = ComponentName(this, ShotService::class.java)
        return s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString())
    }
}

val palette = listOf(0xFF9E9E9E, 0xFFFFFFFF, 0xFF000000, 0xFF2196F3, 0xFFF44336, 0xFF4CAF50)

@Composable
fun Screen(enabled: Boolean) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE) }
    var button by remember { mutableStateOf(prefs.getBoolean("button", true)) }
    var volume by remember { mutableStateOf(prefs.getBoolean("volume", true)) }
    var toast by remember { mutableStateOf(prefs.getBoolean("toast", false)) }
    var size by remember { mutableStateOf(prefs.getInt("size", 40)) }
    var alphaPct by remember { mutableStateOf(prefs.getInt("alpha", 35)) }
    var color by remember { mutableStateOf(prefs.getInt("color", 0xFF9E9E9E.toInt())) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("ShotLite", fontSize = 26.sp)
        Text("Preview chhara silent screenshot", fontSize = 13.sp)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (enabled) "Service ON ✓" else "Service OFF. Ekbar Accessibility te on korte hobe", fontSize = 16.sp)
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text("Open Accessibility settings")
                }
                if (!enabled) {
                    Text(
                        "Installed apps > ShotLite > on koro. Jodi 'Restricted setting' bole block kore, niche button chepe App info khulo, ⋮ (3 dot) > 'Allow restricted settings', tarpor abar on koro.",
                        fontSize = 12.sp
                    )
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                    }) { Text("Open App info") }
                }
            }
        }

        SwitchRow("Floating button", button) { button = it; prefs.edit().putBoolean("button", it).apply() }
        SwitchRow("Volume Up + Down ekshathe", volume) { volume = it; prefs.edit().putBoolean("volume", it).apply() }
        SwitchRow("\"Saved\" toast dekhao", toast) { toast = it; prefs.edit().putBoolean("toast", it).apply() }

        Text("Button size: $size dp")
        Slider(value = size.toFloat(), onValueChange = { size = it.toInt(); prefs.edit().putInt("size", size).apply() }, valueRange = 20f..80f)

        Text("Transparency (opacity): $alphaPct%")
        Slider(value = alphaPct.toFloat(), onValueChange = { alphaPct = it.toInt(); prefs.edit().putInt("alpha", alphaPct).apply() }, valueRange = 10f..100f)

        Text("Color")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            palette.forEach { c ->
                val ci = c.toInt()
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(ci))
                        .border(if (ci == color) 3.dp else 1.dp, if (ci == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                        .clickable { color = ci; prefs.edit().putInt("color", ci).apply() }
                )
            }
        }

        Text("Preview")
        Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size.dp).alpha(alphaPct / 100f).clip(CircleShape).background(Color(color)))
        }

        OutlinedButton(onClick = {
            prefs.edit().putInt("x", -1).putInt("y", -1).putLong("rev", System.currentTimeMillis()).apply()
        }) { Text("Button position reset") }

        Text("Tip: button ta drag kore jekhane khushi rakho. Chhoto tap korle screenshot hobe.", fontSize = 12.sp)
    }
}

@Composable
fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
