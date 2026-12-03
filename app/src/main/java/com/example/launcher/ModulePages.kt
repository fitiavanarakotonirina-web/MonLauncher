package com.example.launcher

import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

class Pal(
    val bg: Color,
    val surface: Color,
    val text: Color,
    val sub: Color,
    val accent: Color
)

val PAGE_MODULES = setOf("game", "shortcuts", "profiles")

private val SHORTCUT_KEYS = listOf("sc_torch", "sc_bright", "sc_rot", "sc_vol", "sc_data")

private fun plural(n: Int, one: String, many: String): String =
    "$n " + (if (n > 1) many else one)

fun moduleSummary(p: SharedPreferences, id: String): String? {
    return when (id) {
        "game" -> {
            var n = 0
            if (p.getBoolean("game_dnd", true)) n++
            if (p.getBoolean("game_bright", true)) n++
            if (p.getBoolean("game_rot", false)) n++
            if (p.getBoolean("game_vol", false)) n++
            plural(n, "réglage", "réglages")
        }
        "shortcuts" -> plural(SHORTCUT_KEYS.count { p.getBoolean(it, true) }, "raccourci", "raccourcis")
        "profiles" -> plural(Profiles.load(p).size, "profil", "profils")
        else -> null
    }
}

@Composable
private fun MpSwitch(checked: Boolean, enabled: Boolean, pal: Pal, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        enabled = enabled,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(checkedTrackColor = pal.accent, checkedThumbColor = Color.White)
    )
}

@Composable
private fun MpCard(
    title: String,
    pal: Pal,
    checked: Boolean?,
    onChange: (Boolean) -> Unit = {},
    subtitle: String? = null,
    content: (@Composable () -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(pal.surface)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = pal.text, fontSize = 15.sp)
                if (subtitle != null) Text(subtitle, color = pal.sub, fontSize = 12.sp)
            }
            if (checked != null) MpSwitch(checked, true, pal, onChange)
        }
        if (content != null && checked != false) {
            Column(Modifier.padding(top = 10.dp)) { content() }
        }
    }
}

@Composable
private fun MpChips(options: List<String>, selected: Int, pal: Pal, onSelect: (Int) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) pal.accent else pal.sub.copy(alpha = 0.18f))
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(label, color = if (sel) Color.White else pal.text, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MpButton(label: String, pal: Pal, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.sub.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, color = pal.text, fontSize = 13.sp)
    }
}

@Composable
private fun MpSlider(
    value: Float, from: Float, to: Float, label: String, pal: Pal, onChange: (Float) -> Unit
) {
    Text(label, color = pal.sub, fontSize = 12.sp)
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = from..to,
        colors = SliderDefaults.colors(
            thumbColor = pal.accent,
            activeTrackColor = pal.accent,
            inactiveTrackColor = pal.sub.copy(alpha = 0.25f)
        )
    )
}

@Composable
private fun MpHeader(
    title: String,
    pal: Pal,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "‹", color = pal.text, fontSize = 30.sp,
            modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 14.dp, vertical = 4.dp)
        )
        Text(
            title, color = pal.text, fontSize = 22.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) trailing()
    }
}

@Composable
private fun MpAppPicker(
    title: String,
    apps: List<AppEntry>,
    selected: Set<String>,
    pal: Pal,
    onToggle: (String) -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.surface,
        title = { Text(title, color = pal.text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(apps, key = { it.pkg }) { app ->
                    val has = app.pkg in selected
                    Text(
                        (if (has) "✓  " else "     ") + app.label,
                        color = if (has) pal.accent else pal.text,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(app.pkg) }
                            .padding(vertical = 10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("OK", color = pal.accent) }
        }
    )
}

@Composable
fun ModulePage(
    id: String,
    pal: Pal,
    apps: List<AppEntry>,
    tabs: List<HomeTab>,
    tick: Int,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    when (id) {
        "game" -> GamePage(pal, apps, tick, onBack, onChanged)
        "shortcuts" -> ShortcutsPage(pal, tick, onBack, onChanged)
        "profiles" -> ProfilesPage(pal, apps, tabs, tick, onBack, onChanged)
        else -> {
        }
    }
}

@Composable
private fun GamePage(pal: Pal, apps: List<AppEntry>, tick: Int, onBack: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    var modOn by remember { mutableStateOf(Modules.isOn(p, "game")) }
    var active by remember { mutableStateOf(GameMode.isOn(p)) }
    var dnd by remember { mutableStateOf(p.getBoolean("game_dnd", true)) }
    var dndLevel by remember { mutableStateOf(p.getInt("game_dnd_level", 1)) }
    var bright by remember { mutableStateOf(p.getBoolean("game_bright", true)) }
    var brightVal by remember { mutableStateOf(p.getInt("game_bright_val", 128).toFloat()) }
    var rot by remember { mutableStateOf(p.getBoolean("game_rot", false)) }
    var vol by remember { mutableStateOf(p.getBoolean("game_vol", false)) }
    var volVal by remember { mutableStateOf(p.getInt("game_vol_val", 50).toFloat()) }
    var games by remember { mutableStateOf(p.getStringSet("game_apps", emptySet<String>())!!.toSet()) }
    var pick by remember { mutableStateOf(false) }
    val canWrite = remember(tick) { Tools.canWriteSettings(ctx) }
    val dndOk = remember(tick) { Tools.hasDndAccess(ctx) }

    Column(
        Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().padding(horizontal = 16.dp)
    ) {
        MpHeader("Mode jeu", pal, onBack) {
            MpSwitch(modOn, true, pal) { on ->
                modOn = on
                Modules.set(p, "game", on)
                if (!on) {
                    GameMode.disable(ctx)
                    active = false
                }
                onChanged()
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MpCard(
                title = "Activer maintenant",
                pal = pal,
                checked = active,
                onChange = { on ->
                    if (on) GameMode.enable(ctx) else GameMode.disable(ctx)
                    active = GameMode.isOn(p)
                }
            )

            MpCard(
                title = "Ne pas déranger",
                pal = pal,
                checked = dnd,
                onChange = { on ->
                    dnd = on
                    p.edit().putBoolean("game_dnd", on).apply()
                }
            ) {
                MpChips(listOf("Tout autoriser", "Alarmes seules", "Silence total"), dndLevel, pal) { i ->
                    dndLevel = i
                    p.edit().putInt("game_dnd_level", i).apply()
                }
                if (!dndOk) {
                    Spacer(Modifier.size(8.dp))
                    MpButton("Autoriser l'accès Ne pas déranger", pal) { Tools.requestDndAccess(ctx) }
                }
            }

            MpCard(
                title = "Luminosité fixe",
                pal = pal,
                checked = bright,
                onChange = { on ->
                    bright = on
                    p.edit().putBoolean("game_bright", on).apply()
                }
            ) {
                MpSlider(
                    brightVal, 1f, 255f, "${(brightVal * 100 / 255).toInt()} %", pal
                ) {
                    brightVal = it
                    p.edit().putInt("game_bright_val", it.toInt()).apply()
                }
                if (!canWrite) {
                    MpButton("Autoriser la modification des réglages système", pal) {
                        Tools.requestWriteSettings(ctx)
                    }
                }
            }

            MpCard(
                title = "Verrouiller la rotation",
                pal = pal,
                checked = rot,
                onChange = { on ->
                    rot = on
                    p.edit().putBoolean("game_rot", on).apply()
                }
            )

            MpCard(
                title = "Volume média",
                pal = pal,
                checked = vol,
                onChange = { on ->
                    vol = on
                    p.edit().putBoolean("game_vol", on).apply()
                }
            ) {
                MpSlider(volVal, 0f, 100f, "${volVal.toInt()} %", pal) {
                    volVal = it
                    p.edit().putInt("game_vol_val", it.toInt()).apply()
                }
            }

            MpCard(
                title = "Mes jeux",
                pal = pal,
                checked = null,
                subtitle = "${games.size} app(s)"
            ) {
                MpButton("Choisir mes jeux", pal) { pick = true }
                games.forEach { pkg ->
                    Text(
                        "▶  " + (apps.find { it.pkg == pkg }?.label ?: pkg),
                        color = pal.text, fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.size(40.dp))
        }
    }

    if (pick) {
        MpAppPicker(
            title = "Mes jeux",
            apps = apps,
            selected = games,
            pal = pal,
            onToggle = { pkg ->
                val n = if (pkg in games) games - pkg else games + pkg
                games = n
                p.edit().putStringSet("game_apps", HashSet(n)).apply()
            },
            onClose = { pick = false }
        )
    }
}

@Composable
private fun ShortcutsPage(pal: Pal, tick: Int, onBack: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    var modOn by remember { mutableStateOf(Modules.isOn(p, "shortcuts")) }
    var torch by remember { mutableStateOf(p.getBoolean("sc_torch", true)) }
    var bright by remember { mutableStateOf(p.getBoolean("sc_bright", true)) }
    var rot by remember { mutableStateOf(p.getBoolean("sc_rot", true)) }
    var vol by remember { mutableStateOf(p.getBoolean("sc_vol", true)) }
    var data by remember { mutableStateOf(p.getBoolean("sc_data", true)) }
    val canWrite = remember(tick) { Tools.canWriteSettings(ctx) }

    Column(
        Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().padding(horizontal = 16.dp)
    ) {
        MpHeader("Raccourcis", pal, onBack) {
            MpSwitch(modOn, true, pal) { on ->
                modOn = on
                Modules.set(p, "shortcuts", on)
                onChanged()
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MpCard(
                title = "Lampe torche", pal = pal, checked = torch,
                onChange = { on ->
                    torch = on
                    p.edit().putBoolean("sc_torch", on).apply()
                }
            )
            MpCard(
                title = "Luminosité", pal = pal, checked = bright,
                onChange = { on ->
                    bright = on
                    p.edit().putBoolean("sc_bright", on).apply()
                }
            )
            MpCard(
                title = "Rotation automatique", pal = pal, checked = rot,
                onChange = { on ->
                    rot = on
                    p.edit().putBoolean("sc_rot", on).apply()
                }
            )
            MpCard(
                title = "Volume média", pal = pal, checked = vol,
                onChange = { on ->
                    vol = on
                    p.edit().putBoolean("sc_vol", on).apply()
                }
            )
            MpCard(
                title = "Données mobiles", pal = pal, checked = data,
                onChange = { on ->
                    data = on
                    p.edit().putBoolean("sc_data", on).apply()
                }
            )
            if (!canWrite) {
                MpCard(title = "Autorisation", pal = pal, checked = null) {
                    MpButton("Autoriser la modification des réglages système", pal) {
                        Tools.requestWriteSettings(ctx)
                    }
                }
            }
            Spacer(Modifier.size(40.dp))
        }
    }
}

@Composable
private fun ProfilesPage(
    pal: Pal,
    apps: List<AppEntry>,
    tabs: List<HomeTab>,
    tick: Int,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    var modOn by remember { mutableStateOf(Modules.isOn(p, "profiles")) }
    var list by remember { mutableStateOf(Profiles.load(p)) }
    var editId by remember { mutableStateOf<String?>(null) }
    val cur = list.find { it.id == editId }

    BackHandler(enabled = cur != null) { editId = null }

    if (cur != null) {
        ProfileEditor(
            profile = cur,
            pal = pal,
            apps = apps,
            tabs = tabs,
            tick = tick,
            onBack = { editId = null },
            onApplied = onChanged,
            onSave = { np ->
                list = list.map { if (it.id == np.id) np else it }
                Profiles.save(p, list)
            }
        )
    } else {
        Column(
            Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().padding(horizontal = 16.dp)
        ) {
            MpHeader("Profils", pal, onBack) {
                MpSwitch(modOn, true, pal) { on ->
                    modOn = on
                    Modules.set(p, "profiles", on)
                    onChanged()
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                list.forEach { pr ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(pal.surface)
                            .padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable { editId = pr.id }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(pr.name, color = pal.text, fontSize = 15.sp)
                            Text(
                                plural(pr.o.length(), "réglage", "réglages"),
                                color = pal.sub, fontSize = 12.sp
                            )
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(pal.accent)
                                .clickable {
                                    Profiles.apply(ctx, pr)
                                    onChanged()
                                    Toast.makeText(
                                        ctx, "Profil « ${pr.name} » appliqué", Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Appliquer", color = Color.White, fontSize = 13.sp)
                        }
                        Text(
                            "✕", color = pal.sub, fontSize = 16.sp,
                            modifier = Modifier
                                .clickable {
                                    list = list.filter { it.id != pr.id }
                                    Profiles.save(p, list)
                                }
                                .padding(12.dp)
                        )
                    }
                }
                MpButton("＋ Nouveau profil", pal) {
                    val np = Profile("p" + System.currentTimeMillis(), "Nouveau profil", JSONObject())
                    list = list + np
                    Profiles.save(p, list)
                    editId = np.id
                }
                Spacer(Modifier.size(40.dp))
            }
        }
    }
}

@Composable
private fun ProfileEditor(
    profile: Profile,
    pal: Pal,
    apps: List<AppEntry>,
    tabs: List<HomeTab>,
    tick: Int,
    onBack: () -> Unit,
    onApplied: () -> Unit,
    onSave: (Profile) -> Unit
) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var o by remember(profile.id) { mutableStateOf(JSONObject(profile.o.toString())) }
    var pickApps by remember { mutableStateOf(false) }
    val canWrite = remember(tick) { Tools.canWriteSettings(ctx) }
    val dndOk = remember(tick) { Tools.hasDndAccess(ctx) }

    val timeouts = listOf(15000, 30000, 60000, 120000, 300000, 600000)
    val timeoutLabels = listOf("15 s", "30 s", "1 min", "2 min", "5 min", "10 min")
    val settingMods = Modules.all.filter { it.available && it.id != "tabs" && it.id != "profiles" }

    fun change(block: (JSONObject) -> Unit) {
        val n = JSONObject(o.toString())
        block(n)
        o = n
        onSave(Profile(profile.id, name, n))
    }

    fun toggle(key: String, on: Boolean, default: Any) {
        change { n ->
            if (on) n.put(key, default) else n.remove(key)
        }
    }

    val activeMods: Set<String> = run {
        val a = o.optJSONArray("mods")
        val s = HashSet<String>()
        if (a != null) {
            for (i in 0 until a.length()) s.add(a.getString(i))
        }
        s
    }
    val profileApps: List<String> = run {
        val a = o.optJSONArray("apps")
        val l = ArrayList<String>()
        if (a != null) {
            for (i in 0 until a.length()) l.add(a.getString(i))
        }
        l
    }

    BackHandler(enabled = false) { }

    Column(
        Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().padding(horizontal = 16.dp)
    ) {
        MpHeader("Profil", pal, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            TextField(
                value = name,
                onValueChange = {
                    name = it
                    onSave(Profile(profile.id, it, o))
                },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = pal.surface,
                    unfocusedContainerColor = pal.surface,
                    focusedTextColor = pal.text,
                    unfocusedTextColor = pal.text,
                    cursorColor = pal.accent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MpButton("Appliquer maintenant", pal) {
                    Profiles.apply(ctx, Profile(profile.id, name, o))
                    onApplied()
                    Toast.makeText(ctx, "Profil appliqué", Toast.LENGTH_SHORT).show()
                }
                MpButton("Copier le mode jeu", pal) {
                    change { n ->
                        n.put("game", true)
                        if (p.getBoolean("game_dnd", true)) n.put("dnd", p.getInt("game_dnd_level", 1))
                        if (p.getBoolean("game_bright", true)) n.put("bright", p.getInt("game_bright_val", 128))
                        if (p.getBoolean("game_rot", false)) n.put("rot", false)
                        if (p.getBoolean("game_vol", false)) n.put("vol", p.getInt("game_vol_val", 50))
                    }
                }
            }
            if (!canWrite) {
                MpButton("Autoriser la modification des réglages système", pal) {
                    Tools.requestWriteSettings(ctx)
                }
            }
            if (!dndOk) {
                MpButton("Autoriser l'accès Ne pas déranger", pal) { Tools.requestDndAccess(ctx) }
            }
            Spacer(Modifier.size(8.dp))

            MpCard(
                title = "Mode jeu", pal = pal, checked = o.has("game"),
                onChange = { on -> toggle("game", on, true) }
            ) {
                MpChips(listOf("Activer", "Désactiver"), if (o.optBoolean("game", true)) 0 else 1, pal) { i ->
                    change { it.put("game", i == 0) }
                }
            }

            MpCard(
                title = "Ne pas déranger", pal = pal, checked = o.has("dnd"),
                onChange = { on -> toggle("dnd", on, 1) }
            ) {
                MpChips(listOf("Tout autoriser", "Alarmes seules", "Silence total"), o.optInt("dnd", 1), pal) { i ->
                    change { it.put("dnd", i) }
                }
            }

            MpCard(
                title = "Luminosité", pal = pal, checked = o.has("bright"),
                onChange = { on -> toggle("bright", on, 0) }
            ) {
                val b = o.optInt("bright", 0)
                MpChips(listOf("Automatique", "Manuelle"), if (b <= 0) 0 else 1, pal) { i ->
                    change { n ->
                        if (i == 0) {
                            n.put("bright", 0)
                        } else if (n.optInt("bright", 0) <= 0) {
                            n.put("bright", 128)
                        }
                    }
                }
                if (b > 0) {
                    MpSlider(b.toFloat(), 1f, 255f, "${b * 100 / 255} %", pal) { v ->
                        change { it.put("bright", v.toInt().coerceAtLeast(1)) }
                    }
                }
            }

            MpCard(
                title = "Rotation", pal = pal, checked = o.has("rot"),
                onChange = { on -> toggle("rot", on, true) }
            ) {
                MpChips(listOf("Automatique", "Verrouillée"), if (o.optBoolean("rot", true)) 0 else 1, pal) { i ->
                    change { it.put("rot", i == 0) }
                }
            }

            MpCard(
                title = "Volume média", pal = pal, checked = o.has("vol"),
                onChange = { on -> toggle("vol", on, 50) }
            ) {
                val v = o.optInt("vol", 50)
                MpSlider(v.toFloat(), 0f, 100f, "$v %", pal) { nv ->
                    change { it.put("vol", nv.toInt()) }
                }
            }

            MpCard(
                title = "Mise en veille de l'écran", pal = pal, checked = o.has("timeout"),
                onChange = { on -> toggle("timeout", on, 60000) }
            ) {
                MpChips(timeoutLabels, timeouts.indexOf(o.optInt("timeout", 60000)), pal) { i ->
                    change { it.put("timeout", timeouts[i]) }
                }
            }

            MpCard(
                title = "Lampe torche", pal = pal, checked = o.has("torch"),
                onChange = { on -> toggle("torch", on, false) }
            ) {
                MpChips(listOf("Allumer", "Éteindre"), if (o.optBoolean("torch", false)) 0 else 1, pal) { i ->
                    change { it.put("torch", i == 0) }
                }
            }

            MpCard(
                title = "Onglet affiché", pal = pal, checked = o.has("tab"),
                onChange = { on -> toggle("tab", on, tabs.firstOrNull()?.id ?: "") }
            ) {
                MpChips(
                    tabs.map { it.name },
                    tabs.indexOfFirst { it.id == o.optString("tab", "") },
                    pal
                ) { i ->
                    change { it.put("tab", tabs[i].id) }
                }
            }

            MpCard(
                title = "Thème", pal = pal, checked = o.has("dark"),
                onChange = { on -> toggle("dark", on, true) }
            ) {
                MpChips(listOf("Sombre", "Clair"), if (o.optBoolean("dark", true)) 0 else 1, pal) { i ->
                    change { it.put("dark", i == 0) }
                }
            }

            MpCard(
                title = "Mode léger", pal = pal, checked = o.has("light"),
                onChange = { on -> toggle("light", on, true) }
            ) {
                MpChips(listOf("Activer", "Désactiver"), if (o.optBoolean("light", true)) 0 else 1, pal) { i ->
                    change { it.put("light", i == 0) }
                }
            }

            MpCard(
                title = "Apps à lancer", pal = pal, checked = o.has("apps"),
                onChange = { on -> toggle("apps", on, JSONArray()) }
            ) {
                MpButton("Choisir les apps", pal) { pickApps = true }
                profileApps.forEach { pkg ->
                    Text(
                        "▶  " + (apps.find { it.pkg == pkg }?.label ?: pkg),
                        color = pal.text, fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            MpCard(
                title = "Modules actifs", pal = pal, checked = o.has("mods"),
                onChange = { on ->
                    toggle(
                        "mods", on,
                        JSONArray(settingMods.filter { Modules.isOn(p, it.id) }.map { it.id })
                    )
                }
            ) {
                settingMods.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(m.title, color = pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        MpSwitch(m.id in activeMods, true, pal) { on ->
                            val ns = if (on) activeMods + m.id else activeMods - m.id
                            change { it.put("mods", JSONArray(ns.toList())) }
                        }
                    }
                }
            }
            Spacer(Modifier.size(40.dp))
        }
    }

    if (pickApps) {
        MpAppPicker(
            title = "Apps à lancer",
            apps = apps,
            selected = profileApps.toSet(),
            pal = pal,
            onToggle = { pkg ->
                val ns = if (pkg in profileApps) profileApps - pkg else profileApps + pkg
                change { it.put("apps", JSONArray(ns)) }
            },
            onClose = { pickApps = false }
        )
    }
}
