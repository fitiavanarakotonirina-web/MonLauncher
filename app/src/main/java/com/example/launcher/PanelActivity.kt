herepackage com.example.launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PanelUi { finish() } }
    }
}

@Composable
private fun PanelUi(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    val mods = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            Modules.all.forEach { m[it.id] = Modules.isOn(p, it.id) }
        }
    }
    var light by remember { mutableStateOf(p.getBoolean("light", false)) }
    val accent = Color(ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)])
    val white = Color(0xFFEAECF2)
    val grey = Color(0xFF8B93A7)
    val swColors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF171B25))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp)
        ) {
            Text("Panneau rapide", color = white, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.size(8.dp))

            Modules.all.filter { it.available }.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(m.title, color = white, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = mods[m.id] == true,
                        enabled = !(m.id == "float" && light),
                        onCheckedChange = { on ->
                            if (on && m.id == "float" && !Settings.canDrawOverlays(ctx)) {
                                Toast.makeText(
                                    ctx,
                                    "Autorise d'abord l'affichage par-dessus les apps (tableau de bord)",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                mods[m.id] = on
                                Modules.set(p, m.id, on)
                                if (m.id == "float") FloatService.sync(ctx)
                            }
                        },
                        colors = swColors
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mode léger", color = white, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = light,
                    onCheckedChange = { on ->
                        light = on
                        p.edit().putBoolean("light", on).apply()
                        if (on) {
                            mods["float"] = false
                            Modules.set(p, "float", false)
                            FloatService.sync(ctx)
                        }
                    },
                    colors = swColors
                )
            }

            Spacer(Modifier.size(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent)
                    .clickable {
                        val i = Intent(ctx, MainActivity::class.java)
                            .addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                            .putExtra("dashboard", true)
                        ctx.startActivity(i)
                        onClose()
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Ouvrir le tableau de bord", color = Color.White, fontSize = 15.sp)
            }
            Text(
                "Fermer", color = grey, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClose() }
                    .padding(top = 14.dp, bottom = 2.dp)
            )
        }
    }
}
