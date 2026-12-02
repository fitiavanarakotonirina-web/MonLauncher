package com.example.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

val panelTick = mutableStateOf(0)

private val WHITE = Color(0xFFEAECF2)
private val GREY = Color(0xFF8B93A7)

class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PanelUi { finish() } }
    }

    override fun onResume() {
        super.onResume()
        panelTick.value = panelTick.value + 1
    }
}

private fun launchables(ctx: Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.second }
        .sortedBy { it.first.lowercase() }
}

private fun labelOf(pm: PackageManager, pkg: String): String = try {
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

@Composable
private fun PTitle(t: String) {
    Text(
        t.uppercase(), color = GREY, fontSize = 11.sp,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun PBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF232838))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, color = WHITE, fontSize = 13.sp)
    }
}

@Composable
private fun PRow(
    title: String,
    sub: String?,
    checked: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) WHITE else GREY, fontSize = 15.sp)
            if (sub != null) Text(sub, color = GREY, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White)
        )
    }
}

@Composable
private fun PanelUi(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    val tick = panelTick.value
    val accent = Color(ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)])

    val mods = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            Modules.all.forEach { m[it.id] = Modules.isOn(p, it.id) }
        }
    }
    var light by remember { mutableStateOf(p.getBoolean("light", false)) }
    var gameOn by remember { mutableStateOf(GameMode.isOn(p)) }
    var torch by remember { mutableStateOf(p.getBoolean("torch_on", false)) }
    var bright by remember { mutableStateOf(Tools.getBrightness(ctx).toFloat()) }
    var rot by remember { mutableStateOf(Tools.autoRotate(ctx)) }
    var optDnd by remember { mutableStateOf(p.getBoolean("game_dnd", true)) }
    var optBright by remember { mutableStateOf(p.getBoolean("game_bright", true)) }
    var optBrightVal by remember { mutableStateOf(p.getInt("game_bright_val", 128).toFloat()) }
    var optRot by remember { mutableStateOf(p.getBoolean("game_rot", false)) }
    var games by remember {
        mutableStateOf(p.getStringSet("game_apps", emptySet<String>())!!.toSet())
    }
    var profiles by remember { mutableStateOf(Profiles.load(p)) }
    var pickGames by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf(false) }
    var nameText by remember { mutableStateOf("") }

    val canWrite = remember(tick) { Tools.canWriteSettings(ctx) }
    val dndOk = remember(tick) { Tools.hasDndAccess(ctx) }
    val hasTorch = remember { Tools.hasTorch(ctx) }
    val apps = remember { launchables(ctx) }

    LaunchedEffect(tick) {
        Modules.all.forEach { mods[it.id] = Modules.isOn(p, it.id) }
        gameOn = GameMode.isOn(p)
        bright = Tools.getBrightness(ctx).toFloat()
        rot = Tools.autoRotate(ctx)
        light = p.getBoolean("light", false)
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = accent,
        activeTrackColor = accent,
        inactiveTrackColor = Color(0xFF2B3040)
    )

    fun refreshMods() {
        Modules.all.forEach { mods[it.id] = Modules.isOn(p, it.id) }
        gameOn = GameMode.isOn(p)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .width(320.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF171B25))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("Panneau rapide", color = WHITE, fontSize = 18.sp, fontWeight = FontWeight.Medium)

            PTitle("Modules")
            Modules.all.filter { it.available }.forEach { m ->
                val blocked = m.id == "float" && light
                PRow(
                    m.title,
                    if (blocked) "Indisponible en mode léger" else null,
                    mods[m.id] == true && !blocked,
                    accent,
                    enabled = !blocked
                ) { on ->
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
                        if (m.id == "game" && !on) {
                            GameMode.disable(ctx)
                            gameOn = false
                        }
                    }
                }
            }
            PRow("Mode léger", null, light, accent) { on ->
                light = on
                p.edit().putBoolean("light", on).apply()
                if (on) {
                    mods["float"] = false
                    Modules.set(p, "float", false)
                    FloatService.sync(ctx)
                }
            }

            // ---------- RACCOURCIS ----------
            if (mods["shortcuts"] == true) {
                PTitle("Raccourcis")
                if (hasTorch) {
                    PRow("Lampe torche", null, torch, accent) { on ->
                        if (Tools.setTorch(ctx, on)) {
                            torch = on
                            p.edit().putBoolean("torch_on", on).apply()
                        } else {
                            Toast.makeText(ctx, "Lampe indisponible", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                if (canWrite) {
                    Text("Luminosité", color = WHITE, fontSize = 15.sp)
                    Slider(
                        value = bright,
                        onValueChange = {
                            bright = it
                            Tools.setBrightness(ctx, it.toInt())
                        },
                        valueRange = 1f..255f,
                        colors = sliderColors
                    )
                    PRow("Rotation automatique", null, rot, accent) { on ->
                        rot = on
                        Tools.setAutoRotate(ctx, on)
                    }
                } else {
                    PBtn("Autoriser la modification des réglages système") {
                        Tools.requestWriteSettings(ctx)
                    }
                }
                PBtn("Données mobiles : ouvrir le réglage") { Tools.openMobileData(ctx) }
            }

            // ---------- MODE JEU ----------
            if (mods["game"] == true) {
                PTitle("Mode jeu")
                PRow("Mode jeu actif", null, gameOn, accent) { on ->
                    if (on) GameMode.enable(ctx) else GameMode.disable(ctx)
                    gameOn = GameMode.isOn(p)
                }
                PRow(
                    "Ne pas déranger",
                    "Les alarmes restent autorisées",
                    optDnd,
                    accent
                ) { on ->
                    optDnd = on
                    p.edit().putBoolean("game_dnd", on).apply()
                }
package com.example.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

val panelTick = mutableStateOf(0)

private val WHITE = Color(0xFFEAECF2)
private val GREY = Color(0xFF8B93A7)

class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PanelUi { finish() } }
    }

    override fun onResume() {
        super.onResume()
        panelTick.value = panelTick.value + 1
    }
}

private fun launchables(ctx: Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.second }
        .sortedBy { it.first.lowercase() }
}

private fun labelOf(pm: PackageManager, pkg: String): String = try {
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

@Composable
private fun PTitle(t: String) {
    Text(
        t.uppercase(), color = GREY, fontSize = 11.sp,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun PBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF232838))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, color = WHITE, fontSize = 13.sp)
    }
}

@Composable
private fun PRow(
    title: String,
    sub: String?,
    checked: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) WHITE else GREY, fontSize = 15.sp)
            if (sub != null) Text(sub, color = GREY, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White)
        )
    }
}

@Composable
private fun PanelUi(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    val tick = panelTick.value
    val accent = Color(ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)])

    val mods = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            Modules.all.forEach { m[it.id] = Modules.isOn(p, it.id) }
        }
    }
    var light by remember { mutableStateOf(p.getBoolean("light", false)) }
    var gameOn by remember { mutableStateOf(GameMode.isOn(p)) }
    var torch by remember { mutableStateOf(p.getBoolean("torch_on", false)) }
    var bright by remember { mutableStateOf(Tools.getBrightness(ctx).toFloat()) }
    var rot by remember { mutableStateOf(Tools.autoRotate(ctx)) }
    var optDnd by remember { mutableStateOf(p.getBoolean("game_dnd", true)) }
    var optBright by remember { mutableStateOf(p.getBoolean("game_bright", true)) }
    var optBrightVal by remember { mutableStateOf(p.getInt("game_bright_val", 128).toFloat()) }
    var optRot by remember { mutableStateOf(p.getBoolean("game_rot", false)) }
    var games by remember {
        mutableStateOf(p.getStringSet("game_apps", emptySet<String>())!!.toSet())
    }
    var profiles by remember { mutableStateOf(Profiles.load(p)) }
    var pickGames by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf(false) }
    var nameText by remember { mutableStateOf("") }

    val canWrite = remember(tick) { Tools.canWriteSettings(ctx) }
    val dndOk = remember(tick) { Tools.hasDndAccess(ctx) }
    val hasTorch = remember { Tools.hasTorch(ctx) }
    val apps = remember { launchables(ctx) }

    LaunchedEffect(tick) {
        Modules.all.forEach { mods[it.id] = Modules.isOn(p, it.id) }
        gameOn = GameMode.isOn(p)
        bright = Tools.getBrightness(ctx).toFloat()
        rot = Tools.autoRotate(ctx)
        light = p.getBoolean("light", false)
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = accent,
        activeTrackColor = accent,
        inactiveTrackColor = Color(0xFF2B3040)
    )

    fun refreshMods() {
        Modules.all.forEach { mods[it.id] = Modules.isOn(p, it.id) }
        gameOn = GameMode.isOn(p)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .width(320.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF171B25))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("Panneau rapide", color = WHITE, fontSize = 18.sp, fontWeight = FontWeight.Medium)

            PTitle("Modules")
            Modules.all.filter { it.available }.forEach { m ->
                val blocked = m.id == "float" && light
                PRow(
                    m.title,
                    if (blocked) "Indisponible en mode léger" else null,
                    mods[m.id] == true && !blocked,
                    accent,
                    enabled = !blocked
                ) { on ->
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
                        if (m.id == "game" && !on) {
                            GameMode.disable(ctx)
                            gameOn = false
                        }
                    }
                }
            }
            PRow("Mode léger", null, light, accent) { on ->
                light = on
                p.edit().putBoolean("light", on).apply()
                if (on) {
                    mods["float"] = false
                    Modules.set(p, "float", false)
                    FloatService.sync(ctx)
                }
            }

            // ---------- RACCOURCIS ----------
            if (mods["shortcuts"] == true) {
                PTitle("Raccourcis")
                if (hasTorch) {
                    PRow("Lampe torche", null, torch, accent) { on ->
                        if (Tools.setTorch(ctx, on)) {
                            torch = on
                            p.edit().putBoolean("torch_on", on).apply()
                        } else {
                            Toast.makeText(ctx, "Lampe indisponible", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                if (canWrite) {
                    Text("Luminosité", color = WHITE, fontSize = 15.sp)
                    Slider(
                        value = bright,
                        onValueChange = {
                            bright = it
                            Tools.setBrightness(ctx, it.toInt())
                        },
                        valueRange = 1f..255f,
                        colors = sliderColors
                    )
                    PRow("Rotation automatique", null, rot, accent) { on ->
                        rot = on
                        Tools.setAutoRotate(ctx, on)
                    }
                } else {
                    PBtn("Autoriser la modification des réglages système") {
                        Tools.requestWriteSettings(ctx)
                    }
                }
                PBtn("Données mobiles : ouvrir le réglage") { Tools.openMobileData(ctx) }
            }

            // ---------- MODE JEU ----------
            if (mods["game"] == true) {
                PTitle("Mode jeu")
                PRow("Mode jeu actif", null, gameOn, accent) { on ->
                    if (on) GameMode.enable(ctx) else GameMode.disable(ctx)
                    gameOn = GameMode.isOn(p)
                }
                PRow(
                    "Ne pas déranger",
                    "Les alarmes restent autorisées",
                    optDnd,
                    accent
                ) { on ->
                    optDnd = on
                    p.edit().putBoolean("game_dnd", on).apply()
                }
                if (optDnd && !dndOk) {
                    PBtn("Autoriser l'accès Ne pas déranger") { Tools.requestDndAccess(ctx) }
                }
                PRow("Luminosité fixe", null, optBright, accent) { on ->
                    optBright = on
                    p.edit().putBoolean("game_bright", on).apply()
                }
                if (optBright) {
                    Slider(
                        value = optBrightVal,
                        onValueChange = {
                            optBrightVal = it
                            p.edit().putInt("game_bright_val", it.toInt()).apply()
                        },
                        valueRange = 1f..255f,
                        colors = sliderColors
                    )
                    if (!canWrite) {
                        PBtn("Autoriser la modification des réglages système") {
                            Tools.requestWriteSettings(ctx)
                        }
                    }
                }
                PRow("Verrouiller la rotation", null, optRot, accent) { on ->
                    optRot = on
                    p.edit().putBoolean("game_rot", on).apply()
                }
                Text(
                    "Les options s'appliquent à la prochaine activation du mode.",
                    color = GREY, fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )

                PBtn("Choisir mes jeux (${games.size})") { pickGames = true }
                games.forEach { pkg ->
                    Text(
                        "▶  " + labelOf(ctx.packageManager, pkg),
                        color = WHITE, fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val it = ctx.packageManager.getLaunchIntentForPackage(pkg)
                                if (it != null) {
                                    GameMode.enable(ctx)
                                    gameOn = GameMode.isOn(p)
                                    ctx.startActivity(it)
                                    onClose()
                                }
                            }
                            .padding(vertical = 10.dp)
                    )
                }
            }

            // ---------- PROFILS ----------
            if (mods["profiles"] == true) {
                PTitle("Profils")
                profiles.forEach { pr ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            pr.name, color = WHITE, fontSize = 15.sp,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    Profiles.apply(ctx, pr)
                                    refreshMods()
                                    Toast.makeText(
                                        ctx, "Profil « ${pr.name} » appliqué", Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(vertical = 12.dp)
                        )
                        Text(
                            "↻", color = GREY, fontSize = 18.sp,
                            modifier = Modifier
                                .clickable {
                                    profiles = profiles.map {
                                        if (it.id == pr.id) Profiles.snapshot(p, it.id, it.name) else it
                                    }
                                    Profiles.save(p, profiles)
                                    Toast.makeText(ctx, "Profil mis à jour", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp)
                        )
                        Text(
                            "✕", color = GREY, fontSize = 16.sp,
                            modifier = Modifier
                                .clickable {
                                    profiles = profiles.filter { it.id != pr.id }
                                    Profiles.save(p, profiles)
                                }
                                .padding(12.dp)
                        )
                    }
                }
                PBtn("＋ Enregistrer l'état actuel") {
                    nameText = ""
                    nameDialog = true
                }
            }

            Spacer(Modifier.size(14.dp))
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
                "Fermer", color = GREY, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClose() }
                    .padding(top = 14.dp, bottom = 2.dp)
            )
        }
    }

    if (pickGames) {
        AlertDialog(
            onDismissRequest = { pickGames = false },
            containerColor = Color(0xFF171B25),
            title = { Text("Mes jeux", color = WHITE) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { (label, pkg) ->
                        val has = pkg in games
                        Text(
                            (if (has) "✓  " else "     ") + label,
                            color = if (has) accent else WHITE,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val n = if (has) games - pkg else games + pkg
                                    games = n
                                    p.edit().putStringSet("game_apps", HashSet(n)).apply()
                                }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickGames = false }) { Text("OK", color = accent) }
            }
        )
    }

    if (nameDialog) {
        AlertDialog(
            onDismissRequest = { nameDialog = false },
            containerColor = Color(0xFF171B25),
            title = { Text("Nouveau profil", color = WHITE) },
            text = {
                TextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF0B0D12),
                        unfocusedContainerColor = Color(0xFF0B0D12),
                        focusedTextColor = WHITE,
                        unfocusedTextColor = WHITE,
                        cursorColor = accent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = nameText.trim().ifEmpty { "Profil" }
                    profiles = profiles + Profiles.snapshot(p, "p" + System.currentTimeMillis(), n)
                    Profiles.save(p, profiles)
                    nameDialog = false
                }) { Text("Enregistrer", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { nameDialog = false }) { Text("Annuler", color = GREY) }
            }
        )
    }
}                if (optDnd && !dndOk) {
                    PBtn("Autoriser l'accès Ne pas déranger") { Tools.requestDndAccess(ctx) }
                }
                PRow("Luminosité fixe", null, optBright, accent) { on ->
                    optBright = on
                    p.edit().putBoolean("game_bright", on).apply()
                }
                if (optBright) {
                    Slider(
                        value = optBrightVal,
                        onValueChange = {
                            optBrightVal = it
                            p.edit().putInt("game_bright_val", it.toInt()).apply()
                        },
                        valueRange = 1f..255f,
                        colors = sliderColors
                    )
                    if (!canWrite) {
                        PBtn("Autoriser la modification des réglages système") {
                            Tools.requestWriteSettings(ctx)
                        }
                    }
                }
                PRow("Verrouiller la rotation", null, optRot, accent) { on ->
                    optRot = on
                    p.edit().putBoolean("game_rot", on).apply()
                }
                Text(
                    "Les options s'appliquent à la prochaine activation du mode.",
                    color = GREY, fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )

                PBtn("Choisir mes jeux (${games.size})") { pickGames = true }
                games.forEach { pkg ->
                    Text(
                        "▶  " + labelOf(ctx.packageManager, pkg),
                        color = WHITE, fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val it = ctx.packageManager.getLaunchIntentForPackage(pkg)
                                if (it != null) {
                                    GameMode.enable(ctx)
                                    gameOn = GameMode.isOn(p)
                                    ctx.startActivity(it)
                                    onClose()
                                }
                            }
                            .padding(vertical = 10.dp)
                    )
                }
            }

            // ---------- PROFILS ----------
            if (mods["profiles"] == true) {
                PTitle("Profils")
                profiles.forEach { pr ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            pr.name, color = WHITE, fontSize = 15.sp,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                              Profiles.apply(ctx, pr)
                                    refreshMods()
                                    Toast.makeText(
                                        ctx, "Profil « ${pr.name} » appliqué", Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(vertical = 12.dp)
                        )
                        Text(
                            "↻", color = GREY, fontSize = 18.sp,
                            modifier = Modifier
                                .clickable {
                                    profiles = profiles.map {
                                        if (it.id == pr.id) Profiles.snapshot(p, it.id, it.name) else it
                                    }
                                    Profiles.save(p, profiles)
                                    Toast.makeText(ctx, "Profil mis à jour", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp)
                        )
                        Text(
                            "✕", color = GREY, fontSize = 16.sp,
                            modifier = Modifier
                                .clickable {
                                    profiles = profiles.filter { it.id != pr.id }
                                    Profiles.save(p, profiles)
                                }
                                .padding(12.dp)
                        )
                    }
                }
                PBtn("＋ Enregistrer l'état actuel") {
                    nameText = ""
                    nameDialog = true
                }
            }

            Spacer(Modifier.size(14.dp))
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
                "Fermer", color = GREY, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClose() }
                    .padding(top = 14.dp, bottom = 2.dp)
            )
        }
