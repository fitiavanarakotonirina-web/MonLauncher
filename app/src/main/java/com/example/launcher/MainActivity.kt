package com.example.launcher

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val resumeTick = mutableStateOf(0)
val openDashboard = mutableStateOf(false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra("dashboard", false) == true) openDashboard.value = true
        setContent { LauncherApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("dashboard", false)) openDashboard.value = true
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = resumeTick.value + 1
        FloatService.sync(this)
    }
}

data class AppEntry(val label: String, val pkg: String)

data class HomeTab(val id: String, val name: String, val apps: List<String>, val bg: String)

private val BG_COLORS = listOf(
    0xFF000000L, 0xFF0D1B2AL, 0xFF1B1030L, 0xFF0F2A1DL,
    0xFF2A0F14L, 0xFF2B2E36L, 0xFFF4F5F8L
)

object IconCache {
    private val cache = HashMap<String, ImageBitmap>()

    fun get(pm: PackageManager, pkg: String): ImageBitmap? {
        cache[pkg]?.let { return it }
        return try {
            val b = pm.getApplicationIcon(pkg).toBitmap(112, 112).asImageBitmap()
            cache[pkg] = b
            b
        } catch (e: Exception) {
            null
        }
    }

    fun clear() {
        cache.clear()
    }
}

private fun loadTabs(p: SharedPreferences): List<HomeTab> {
    val raw = p.getString("tabs_json", null)
    if (raw != null) {
        try {
            val arr = JSONArray(raw)
            val out = ArrayList<HomeTab>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val a = o.getJSONArray("apps")
                val apps = ArrayList<String>()
                for (j in 0 until a.length()) apps.add(a.getString(j))
                out.add(HomeTab(o.getString("id"), o.getString("name"), apps, o.optString("bg", "")))
            }
            if (out.isNotEmpty()) return out
        } catch (e: Exception) {
        }
    }
    val old = (p.getString("favs", "") ?: "").split(",").filter { it.isNotBlank() }
    return listOf(HomeTab("t1", "Favoris", old, ""))
}

private fun tabsJson(list: List<HomeTab>): String {
    val arr = JSONArray()
    list.forEach { t ->
        arr.put(
            JSONObject()
                .put("id", t.id)
                .put("name", t.name)
                .put("bg", t.bg)
                .put("apps", JSONArray(t.apps))
        )
    }
    return arr.toString()
}

private fun normalized(apps: List<String>, cells: Int): MutableList<String> {
    val slots = MutableList(cells) { "" }
    val overflow = ArrayList<String>()
    apps.forEachIndexed { i, pkg ->
        if (pkg.isNotEmpty()) {
            if (i < cells) slots[i] = pkg else overflow.add(pkg)
        }
    }
    val rest = ArrayList<String>()
    for (pkg in overflow) {
        val free = slots.indexOf("")
        if (free >= 0) slots[free] = pkg else rest.add(pkg)
    }
    slots.addAll(rest)
    return slots
}

private fun trimEnd(l: List<String>): List<String> {
    var n = l.size
    while (n > 0 && l[n - 1].isEmpty()) n--
    return l.subList(0, n).toList()
}

class Cfg(private val p: SharedPreferences) {
    var dark by mutableStateOf(p.getBoolean("dark", true))
    var iconDp by mutableStateOf(p.getFloat("iconDp", 54f))
    var cols by mutableStateOf(p.getInt("cols", 4))
    var accentIdx by mutableStateOf(p.getInt("accent", 0))
    var clock by mutableStateOf(p.getBoolean("clock", true))
    var light by mutableStateOf(p.getBoolean("light", false))
    var tabsBottom by mutableStateOf(p.getBoolean("tabsBottom", true))
    var swipeUp by mutableStateOf(p.getBoolean("swipeUp", false))
    var active by mutableStateOf(p.getInt("activeTab", 0))
    var tabs by mutableStateOf(loadTabs(p))
    var hidden by mutableStateOf((p.getStringSet("hidden", emptySet<String>()) ?: emptySet<String>()).toSet())
    val mods = mutableStateMapOf<String, Boolean>().also { m ->
        Modules.all.forEach { m[it.id] = Modules.isOn(p, it.id) }
    }

    fun reloadMods() {
        Modules.all.forEach { mods[it.id] = Modules.isOn(p, it.id) }
        light = p.getBoolean("light", false)
        dark = p.getBoolean("dark", true)
        active = p.getInt("activeTab", 0)
    }

    fun setMod(id: String, on: Boolean) {
        mods[id] = on
        Modules.set(p, id, on)
    }

    fun save() {
        p.edit()
            .putBoolean("dark", dark)
            .putFloat("iconDp", iconDp)
            .putInt("cols", cols)
            .putInt("accent", accentIdx)
            .putBoolean("clock", clock)
            .putBoolean("light", light)
            .putBoolean("tabsBottom", tabsBottom)
            .putBoolean("swipeUp", swipeUp)
            .putInt("activeTab", active)
            .putString("tabs_json", tabsJson(tabs))
            .putStringSet("hidden", hidden)
            .apply()
    }
}

private suspend fun loadApps(ctx: Context): List<AppEntry> = withContext(Dispatchers.Default) {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

private suspend fun loadBg(ctx: Context, id: String): ImageBitmap? = withContext(Dispatchers.Default) {
    val f = File(ctx.filesDir, "bg_$id.img")
    if (!f.exists()) return@withContext null
    try {
        val dm = ctx.resources.displayMetrics
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= dm.widthPixels && o.outHeight / (s * 2) >= dm.heightPixels) s *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        BitmapFactory.decodeFile(f.path, o2)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

private fun openApp(ctx: Context, pkg: String) {
    ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { ctx.startActivity(it) }
}

private fun openOverlaySettings(ctx: Context) {
    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
    ctx.startActivity(i)
}

@Composable
private fun fieldColors(container: Color, text: Color, accent: Color) =
    TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        focusedTextColor = text,
        unfocusedTextColor = text,
        cursorColor = accent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent
    )

@Composable
private fun AppIcon(pkg: String, size: Dp, modifier: Modifier = Modifier) {
    val pm = LocalContext.current.packageManager
    val bmp = remember(pkg) { IconCache.get(pm, pkg) }
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = modifier.size(size))
    } else {
        Box(modifier.size(size))
    }
}

@Composable
private fun RoundBtn(label: String, bg: Color, color: Color, touch: Dp = 44.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(touch).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = color, fontSize = 20.sp)
        }
    }
}

@Composable
private fun Pill(label: String, bg: Color, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(label, color = color, fontSize = 14.sp)
    }
}

@Composable
private fun SectionTitle(t: String, color: Color) {
    Text(
        t.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun MenuItem(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String, checked: Boolean, onChange: (Boolean) -> Unit,
    text: Color, accent: Color
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabBar(
    tabs: List<HomeTab>,
    activeIdx: Int,
    onHome: Color,
    accent: Color,
    onSelect: (Int) -> Unit,
    onMenu: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { i, t ->
            val sel = i == activeIdx
            Column(
                Modifier
                    .combinedClickable(
                        onClick = { onSelect(i) },
                        onLongClick = { onMenu(t.id) }
                    )
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    t.name,
                    color = if (sel) onHome else onHome.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Spacer(Modifier.size(4.dp))
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (sel) accent else Color.Transparent)
                )
            }
        }
        Box(
            Modifier
                .clickable(onClick = onAdd)
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            Text("＋", color = onHome.copy(alpha = 0.5f), fontSize = 14.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherApp() {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    val cfg = remember { Cfg(p) }
    val scope = rememberCoroutineScope()
    val tick = resumeTick.value

    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    var drawer by remember { mutableStateOf(false) }
    var dash by openDashboard
    var moduleOpen by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var pickQuery by remember { mutableStateOf("") }
    var pickTab by remember { mutableStateOf<String?>(null) }
    var placeIdx by remember { mutableStateOf<Int?>(null) }
    var moving by remember { mutableStateOf<String?>(null) }
    var menuApp by remember { mutableStateOf<String?>(null) }
    var cellsState by remember { mutableStateOf(24) }
    var menuTab by remember { mutableStateOf<String?>(null) }
    var bgTab by remember { mutableStateOf<String?>(null) }
    var nameTarget by remember { mutableStateOf<String?>(null) }
    var nameText by remember { mutableStateOf("") }
    var addTo by remember { mutableStateOf<AppEntry?>(null) }
    var bgImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var bgVersion by remember { mutableStateOf(0) }
    var pendingBg by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var drag by remember { mutableStateOf(0f) }
    var fSize by remember { mutableStateOf(p.getFloat("float_size", 44f)) }
    var fAlpha by remember { mutableStateOf(p.getFloat("float_alpha", 0.85f)) }
    var askLight by remember { mutableStateOf(false) }

    val overlayOk = remember(tick, dash) { Settings.canDrawOverlays(ctx) }

    val tabsOn = cfg.mods["tabs"] == true
    val tabs = cfg.tabs
    val activeIdx = cfg.active.coerceIn(0, tabs.size - 1)
    val tab = tabs[activeIdx]

    LaunchedEffect(tick) {
        cfg.reloadMods()
        apps = loadApps(ctx)
    }

    LaunchedEffect(Unit) {
        if (!p.getBoolean("light_asked", false)) {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            if (am.isLowRamDevice || mi.totalMem < 3L * 1024L * 1024L * 1024L) {
                askLight = true
            } else {
                p.edit().putBoolean("light_asked", true).apply()
            }
        }
    }

    LaunchedEffect(tick, cfg.clock) {
        if (cfg.clock) {
            while (true) {
                now = LocalDateTime.now()
                delay(1000L * (60 - now.second))
            }
        }
    }

    LaunchedEffect(tab.id, tab.bg, bgVersion, tabsOn, cfg.light) {
        bgImage = if (tabsOn && tab.bg == "img" && !cfg.light) loadBg(ctx, tab.id) else null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = pendingBg
        if (uri != null && id != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        File(ctx.filesDir, "bg_$id.img").outputStream().use { out ->
                            input.copyTo(out)
                        }
                    }
                }
                cfg.tabs = cfg.tabs.map { if (it.id == id) it.copy(bg = "img") else it }
                cfg.save()
                bgVersion++
            }
        }
    }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val dark = cfg.dark
    val accent = Color(ACCENT_LIST[cfg.accentIdx.coerceIn(0, ACCENT_LIST.size - 1)])
    val bg = if (dark) Color(0xFF0B0D12) else Color(0xFFF4F5F8)
    val surface = if (dark) Color(0xFF171B25) else Color.White
    val text = if (dark) Color(0xFFEAECF2) else Color(0xFF12141A)
    val sub = if (dark) Color(0xFF8B93A7) else Color(0xFF5E6578)

    val homeBgColor: Color? =
        if (tabsOn && tab.bg.startsWith("c:")) Color(tab.bg.removePrefix("c:").toLong()) else null
    val hasImg = tabsOn && bgImage != null
    val homeBase = homeBgColor ?: bg
    val onHome = when {
        hasImg -> Color.White
        homeBgColor != null -> if (homeBgColor.luminance() > 0.5f) Color(0xFF12141A) else Color(0xFFEAECF2)
        else -> text
    }
    val overlayScreen = drawer || dash || pickTab != null
    val barsDark = if (overlayScreen) dark else (hasImg || homeBase.luminance() < 0.5f)

    SideEffect {
        val style = if (barsDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        (ctx as ComponentActivity).enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    fun closeDrawer() {
        drawer = false
        query = ""
        IconCache.clear()
    }

    fun selectTab(i: Int) {
        cfg.active = i
        cfg.save()
        moving = null
    }

    fun toggleApp(tabId: String, pkg: String) {
        cfg.tabs = cfg.tabs.map { t ->
            if (t.id != tabId) {
                t
            } else {
                val l = t.apps.toMutableList()
                val i = l.indexOf(pkg)
                if (i >= 0) {
                    l[i] = ""
                } else {
                    val free = l.indexOf("")
                    if (free >= 0) l[free] = pkg else l.add(pkg)
                }
                t.copy(apps = trimEnd(l))
            }
        }
        cfg.save()
    }

    fun placeApp(tabId: String, pkg: String, target: Int) {
        val cells = cellsState
        cfg.tabs = cfg.tabs.map { t ->
            if (t.id != tabId) {
                t
            } else {
                val l = normalized(t.apps, cells)
                while (l.size <= target) l.add("")
                val from = l.indexOf(pkg)
                val other = l[target]
                if (from >= 0) l[from] = other
                l[target] = pkg
                t.copy(apps = trimEnd(l))
            }
        }
        cfg.save()
    }

    fun removeApp(tabId: String, pkg: String) {
        val cells = cellsState
        cfg.tabs = cfg.tabs.map { t ->
            if (t.id != tabId) {
                t
            } else {
                val l = normalized(t.apps, cells)
                val i = l.indexOf(pkg)
                if (i >= 0) l[i] = ""
                t.copy(apps = trimEnd(l))
            }
        }
        cfg.save()
    }

    fun moveTab(id: String, d: Int) {
        val activeId = cfg.tabs[activeIdx].id
        val l = cfg.tabs.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + d
        if (i < 0 || j < 0 || j >= l.size) return
        val t = l.removeAt(i)
        l.add(j, t)
        cfg.tabs = l
        cfg.active = l.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
        cfg.save()
    }

    fun deleteTab(id: String) {
        if (cfg.tabs.size <= 1) return
        File(ctx.filesDir, "bg_$id.img").delete()
        val l = cfg.tabs.filter { it.id != id }
        cfg.tabs = l
        cfg.active = cfg.active.coerceIn(0, l.size - 1)
        cfg.save()
        bgVersion++
    }

    fun setBg(id: String, v: String) {
        if (v != "img") File(ctx.filesDir, "bg_$id.img").delete()
        cfg.tabs = cfg.tabs.map { if (it.id == id) it.copy(bg = v) else it }
        cfg.save()
        bgVersion++
    }

    fun setLight(on: Boolean) {
        cfg.light = on
        cfg.save()
        if (on) {
            cfg.setMod("float", false)
            FloatService.sync(ctx)
        }
        bgVersion++
    }

    fun setModule(id: String, on: Boolean) {
        if (id == "float" && on && cfg.light) {
            Toast.makeText(ctx, "Indisponible en mode léger", Toast.LENGTH_SHORT).show()
            return
        }
        cfg.setMod(id, on)
        if (id == "float") {
            if (on) {
                if (!Settings.canDrawOverlays(ctx)) {
                    openOverlaySettings(ctx)
                } else if (Build.VERSION.SDK_INT >= 33) {
                    notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            FloatService.sync(ctx)
        }
        if (id == "game" && !on) GameMode.disable(ctx)
    }

    fun disableAll() {
        Modules.all.forEach { cfg.setMod(it.id, false) }
        GameMode.disable(ctx)
        FloatService.sync(ctx)
    }

    BackHandler(enabled = overlayScreen || moving != null) {
        if (pickTab != null) {
            pickTab = null
            placeIdx = null
            pickQuery = ""
            IconCache.clear()
        } else if (moduleOpen != null) {
            moduleOpen = null
        } else if (dash) {
            dash = false
        } else if (drawer) {
            closeDrawer()
        } else {
            moving = null
        }
    }

    Box(Modifier.fillMaxSize().background(homeBase)) {

        // ---------- ACCUEIL ----------
        if (!overlayScreen) {
            val bmp = bgImage
            if (hasImg && bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
            }

            val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
            val date = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
                .replaceFirstChar { it.uppercase() }
            val tabsTop = tabsOn && !cfg.tabsBottom
            val tabsBottomOn = tabsOn && cfg.tabsBottom

            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (cfg.clock) {
                        Column(Modifier.weight(1f)) {
                            Text(time, color = onHome, fontSize = 34.sp, fontWeight = FontWeight.Light)
                            Text(date, color = onHome.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    RoundBtn("⚙", onHome.copy(alpha = 0.08f), onHome.copy(alpha = 0.7f), touch = 60.dp) {
                        dash = true
                    }
                }

                if (tabsTop) {
                    Spacer(Modifier.size(8.dp))
                    TabBar(
                        tabs = tabs,
                        activeIdx = activeIdx,
                        onHome = onHome,
                        accent = accent,
                        onSelect = { selectTab(it) },
                        onMenu = { menuTab = it },
                        onAdd = {
                            nameText = ""
                            nameTarget = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        Modifier.fillMaxWidth().height(1.dp).background(onHome.copy(alpha = 0.08f))
                    )
                }

                Spacer(Modifier.size(10.dp))

                Box(Modifier.weight(1f)) {
                    if (tabsOn) {
                        Column(Modifier.fillMaxSize()) {
                            val mv = moving
                            if (mv != null) {
                                val mvName = apps.find { it.pkg == mv }?.label ?: mv
                                Text(
                                    "Touche la case de destination pour « $mvName »   ✕",
                                    color = accent,
                                    fontSize = 13.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { moving = null }
                                        .padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }

                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                val cellH = cfg.iconDp.dp + 24.dp
                                val rows = (maxHeight / cellH).toInt().coerceAtLeast(1)
                                val cols = cfg.cols
                                val cells = rows * cols
                                SideEffect { cellsState = cells }
                                val slots = normalized(tab.apps, cells).take(cells)

                                Column(Modifier.fillMaxSize()) {
                                    for (r in 0 until rows) {
                                        Row(Modifier.fillMaxWidth().height(cellH)) {
                                            for (c in 0 until cols) {
                                                val idx = r * cols + c
                                                val pkg = slots[idx]
                                                val installed = pkg.isNotEmpty() &&
                                                    (apps.isEmpty() || apps.any { it.pkg == pkg })
                                                val isMoving = moving != null && pkg == moving
                                                Box(
                                                    Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .combinedClickable(
                                                            onClick = {
                                                                val m = moving
                                                                if (m != null) {
                                                                    placeApp(tab.id, m, idx)
                                                                    moving = null
                                                                } else if (installed) {
                                                                    openApp(ctx, pkg)
                                                                }
                                                            },
                                                            onLongClick = {
                                                                if (moving == null) {
                                                                    if (installed) {
                                                                        menuApp = pkg
                                                                    } else {
                                                                        placeIdx = idx
                                                                        pickQuery = ""
                                                                        pickTab = tab.id
                                                                    }
                                                                }
                                                            }
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (installed) {
                                                        Box(
                                                            Modifier
                                                                .size(cfg.iconDp.dp + 8.dp)
                                                                .then(
                                                                    if (isMoving) {
                                                                        Modifier.border(
                                                                            2.dp, accent, RoundedCornerShape(16.dp)
                                                                        )
                                                                    } else {
                                                                        Modifier
                                                                    }
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            AppIcon(pkg, cfg.iconDp.dp)
                                                        }
                                                    } else if (moving != null) {
                                                        Box(
                                                            Modifier
                                                                .size(cfg.iconDp.dp)
                                                                .border(
                                                                    1.dp,
                                                                    onHome.copy(alpha = 0.25f),
                                                                    RoundedCornerShape(16.dp)
                                                                )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (tabsBottomOn) {
                    Box(
                        Modifier.fillMaxWidth().height(1.dp).background(onHome.copy(alpha = 0.08f))
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (cfg.swipeUp) {
                                Modifier.pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragStart = { drag = 0f },
                                        onDragEnd = { if (drag < -60f) drawer = true },
                                        onVerticalDrag = { _, dy -> drag += dy }
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tabsBottomOn) {
                        TabBar(
                            tabs = tabs,
                            activeIdx = activeIdx,
                            onHome = onHome,
                            accent = accent,
                            onSelect = { selectTab(it) },
                            onMenu = { menuTab = it },
                            onAdd = {
                                nameText = ""
                                nameTarget = ""
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Box(
                        Modifier
                            .size(width = 72.dp, height = 56.dp)
                            .clickable { drawer = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⌃", color = onHome.copy(alpha = 0.6f), fontSize = 22.sp)
                    }
                }
            }
        }

        // ---------- TIROIR ----------
        if (drawer) {
            val filtered = apps.filter {
                it.pkg !in cfg.hidden && it.label.contains(query, ignoreCase = true)
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .background(bg)
                    .systemBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.size(12.dp))
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher une application", color = sub) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors(surface, text, accent),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cfg.cols),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.pkg }) { app ->
                        Column(
                            Modifier
                                .padding(vertical = 10.dp)
                                .combinedClickable(
                                    onClick = {
                                        openApp(ctx, app.pkg)
                                        closeDrawer()
                                    },
                                    onLongClick = { addTo = app }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AppIcon(app.pkg, cfg.iconDp.dp)
                            Spacer(Modifier.size(6.dp))
                            Text(
                                app.label,
                                color = text,
                                fontSize = if (cfg.cols >= 5) 11.sp else 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // ---------- CHOIX DES APPS ----------
        val pt = tabs.find { it.id == pickTab }
        if (pt != null) {
            val filtered = apps.filter {
                it.pkg !in cfg.hidden && it.label.contains(pickQuery, ignoreCase = true)
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .background(bg)
                    .systemBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (placeIdx != null) "Choisir l'app" else "Apps de « ${pt.name} »",
                        color = text, fontSize = 20.sp,
                        fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                    )
                    Pill(if (placeIdx != null) "Annuler" else "OK", accent, Color.White) {
                        pickTab = null
                        placeIdx = null
                        pickQuery = ""
                        IconCache.clear()
                    }
                }
                Spacer(Modifier.size(12.dp))
                TextField(
                    value = pickQuery,
                    onValueChange = { pickQuery = it },
                    placeholder = { Text("Rechercher", color = sub) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors(surface, text, accent),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.pkg }) { app ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val pi = placeIdx
                                    if (pi != null) {
                                        placeApp(pt.id, app.pkg, pi)
                                        placeIdx = null
                                        pickTab = null
                                        pickQuery = ""
                                        IconCache.clear()
                                    } else {
                                        toggleApp(pt.id, app.pkg)
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(app.pkg, 36.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                app.label, color = text, fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (placeIdx == null) {
                                Switch(
                                    checked = app.pkg in pt.apps,
                                    onCheckedChange = { toggleApp(pt.id, app.pkg) },
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = accent,
                                        checkedThumbColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------- TABLEAU DE BORD ----------
        if (dash) {
            val mo = moduleOpen
            if (mo != null) {
                ModulePage(
                    id = mo,
                    pal = Pal(bg = bg, surface = surface, text = text, sub = sub, accent = accent),
                    apps = apps.filter { it.pkg !in cfg.hidden },
                    tabs = tabs,
                    tick = tick,
                    onBack = { moduleOpen = null },
                    onChanged = { cfg.reloadMods() }
                )
            } else {
                val sliderColors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = surface
                )
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .background(bg)
                        .systemBarsPadding()
                        .padding(horizontal = 16.dp)
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Tableau de bord", color = text, fontSize = 26.sp,
                                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                            )
                            RoundBtn("✕", surface, text) { dash = false }
                        }
                    }
                    item {
                        Row(Modifier.padding(top = 12.dp)) {
                            Pill("Tout désactiver", surface, text) { disableAll() }
                        }
                    }

                    item { SectionTitle("Modules", sub) }
                    items(Modules.all, key = { it.id }) { m ->
                        val on = cfg.mods[m.id] == true
                        val blocked = m.id == "float" && cfg.light
                        val needPerm = m.id == "float" && on && !overlayOk && !blocked
                        val hasPage = m.available && m.id in PAGE_MODULES
                        val summary = if (hasPage && on) moduleSummary(p, m.id) else null
                        val status = when {
                            !m.available -> "Bientôt"
                            blocked -> "Indisponible en mode léger"
                            needPerm -> "Autorisation requise"
                            on -> "Actif"
                            else -> "Désactivé"
                        }
                        val statusColor = when {
                            needPerm -> Color(0xFFFFB066)
                            on && m.available && !blocked -> accent
                            else -> sub
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(surface)
                                .clickable(enabled = needPerm || hasPage) {
                                    if (needPerm) openOverlaySettings(ctx) else moduleOpen = m.id
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(m.title, color = if (m.available) text else sub, fontSize = 16.sp)
                                Text(m.desc, color = sub, fontSize = 12.sp)
                                if (m.warn != null) {
                                    Text(m.warn, color = sub, fontSize = 11.sp)
                                }
                                Text(
                                    if (summary != null) "$status · $summary" else status,
                                    color = statusColor, fontSize = 12.sp
                                )
                            }
                            if (hasPage) {
                                Text(
                                    "›", color = sub, fontSize = 24.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                            Switch(
                                checked = on && m.available && !blocked,
                                enabled = m.available && !blocked,
                                onCheckedChange = { v -> setModule(m.id, v) },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = accent,
                                    checkedThumbColor = Color.White
                                )
                            )
                        }
                    }

                    if (cfg.mods["float"] == true && !cfg.light) {
                        item { SectionTitle("Bouton flottant", sub) }
                        item {
                            Column {
                                Text("Taille : ${fSize.toInt()} dp", color = text, fontSize = 16.sp)
                                Slider(
                                    value = fSize,
                                    onValueChange = {
                                        fSize = it
                                        p.edit().putFloat("float_size", it).apply()
                                    },
                                    valueRange = 32f..64f,
                                    colors = sliderColors
                                )
                            }
                        }
                        item {
                            Column {
                                Text(
                                    "Opacité : ${(fAlpha * 100).toInt()} %",
                                    color = text, fontSize = 16.sp
                                )
                                Slider(
                                    value = fAlpha,
                                    onValueChange = {
                                        fAlpha = it
                                        p.edit().putFloat("float_alpha", it).apply()
                                    },
                                    valueRange = 0.3f..1f,
                                    colors = sliderColors
                                )
                            }
                        }
                    }

                    item { SectionTitle("Panneau rapide", sub) }
                    item {
                        Text(
                            "Pour ouvrir le panneau depuis n'importe quelle app : tire le panneau de réglages rapides, touche le crayon d'édition, puis glisse la tuile « Mon Launcher » dans la liste active.",
                            color = sub, fontSize = 13.sp
                        )
                    }

                    item { SectionTitle("Performance", sub) }
                    item {
                        SwitchRow("Mode léger", cfg.light, { setLight(it) }, text, accent)
                    }
                    item {
                        Text(
                            "Coupe le bouton flottant et les images de fond. Recommandé sur les téléphones à faible mémoire.",
                            color = sub, fontSize = 12.sp
                        )
                    }

                    item { SectionTitle("Tiroir d'applications", sub) }
                    item {
                        SwitchRow(
                            "Balayer vers le haut pour l'ouvrir", cfg.swipeUp,
                            {
                                cfg.swipeUp = it
                                cfg.save()
                            },
                            text, accent
                        )
                    }
                    item {
                        Text(
                            "Le balayage se fait sur la bande du bas de l'accueil. La flèche ⌃ ouvre toujours le tiroir.",
                            color = sub, fontSize = 12.sp
                        )
                    }

                    item { SectionTitle("Apparence", sub) }
                    item {
                        SwitchRow("Thème sombre", cfg.dark, {
                            cfg.dark = it
                            cfg.save()
                        }, text, accent)
                    }
                    item {
                        SwitchRow("Onglets en bas", cfg.tabsBottom, {
                            cfg.tabsBottom = it
                            cfg.save()
                        }, text, accent)
                    }
                    item {
                        SwitchRow("Afficher l'horloge", cfg.clock, {
                            cfg.clock = it
                            cfg.save()
                        }, text, accent)
                    }
                    item {
                        Column {
                            Text("Taille des icônes : ${cfg.iconDp.toInt()} dp", color = text, fontSize = 16.sp)
                            Slider(
                                value = cfg.iconDp,
                                onValueChange = {
                                    cfg.iconDp = it
                                    cfg.save()
                                },
                                valueRange = 40f..72f,
                                colors = sliderColors
                            )
                        }
                    }
                    item {
                        Column {
                            Text("Colonnes : ${cfg.cols}", color = text, fontSize = 16.sp)
                            Slider(
                                value = cfg.cols.toFloat(),
                                onValueChange = {
                                    cfg.cols = Math.round(it)
                                    cfg.save()
                                },
                                valueRange = 3f..6f,
                                steps = 2,
                                colors = sliderColors
                            )
                        }
                    }
                    item {
                        Column {
                            Text("Couleur d'accent", color = text, fontSize = 16.sp)
                            Spacer(Modifier.size(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ACCENT_LIST.forEachIndexed { i, c ->
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(c))
                                            .then(
                                                if (i == cfg.accentIdx) Modifier.border(3.dp, text, CircleShape)
                                                else Modifier
                                            )
                                            .clickable {
                                                cfg.accentIdx = i
                                                cfg.save()
                                            }
                                    )
                                }
                            }
                        }
                    }

                    item { SectionTitle("Applications masquées", sub) }
                    item {
                        Text(
                            "Les apps activées sont cachées du tiroir.",
                            color = sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    items(apps, key = { it.pkg }) { app ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(app.pkg, 32.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                app.label, color = text, fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = app.pkg in cfg.hidden,
                                onCheckedChange = { on ->
                                    cfg.hidden = if (on) cfg.hidden + app.pkg else cfg.hidden - app.pkg
                                    cfg.save()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = accent,
                                    checkedThumbColor = Color.White
                                )
                            )
                        }
                    }
                    item { Spacer(Modifier.size(40.dp)) }
                }
            }
        }

        // ---------- MENU D'UNE APP ----------
        val ma = menuApp
        if (ma != null) {
            val lbl = apps.find { it.pkg == ma }?.label ?: ma
            AlertDialog(
                onDismissRequest = { menuApp = null },
                containerColor = surface,
                title = { Text(lbl, color = text) },
                text = {
                    Column {
                        MenuItem("Déplacer", text) {
                            moving = ma
                            menuApp = null
                        }
                        MenuItem("Retirer de cet onglet", Color(0xFFFF6B6B)) {
                            removeApp(tab.id, ma)
                            menuApp = null
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { menuApp = null }) { Text("Fermer", color = accent) }
                }
            )
        }

        // ---------- MENU D'UN ONGLET ----------
        val mt = tabs.find { it.id == menuTab }
        if (mt != null) {
            val idx = tabs.indexOfFirst { it.id == mt.id }
            AlertDialog(
                onDismissRequest = { menuTab = null },
                containerColor = surface,
                title = { Text(mt.name, color = text) },
                text = {
                    Column {
                        MenuItem("Renommer", text) {
                            nameText = mt.name
                            nameTarget = mt.id
                            menuTab = null
                        }
                        MenuItem("Choisir les apps", text) {
                            pickQuery = ""
                            placeIdx = null
                            pickTab = mt.id
                            menuTab = null
                        }
                        MenuItem("Fond de l'onglet", text) {
                            bgTab = mt.id
                            menuTab = null
                        }
                        if (idx > 0) MenuItem("Déplacer vers la gauche", text) { moveTab(mt.id, -1) }
                        if (idx < tabs.size - 1) MenuItem("Déplacer vers la droite", text) { moveTab(mt.id, 1) }
                        if (tabs.size > 1) MenuItem("Supprimer", Color(0xFFFF6B6B)) {
                            deleteTab(mt.id)
                            menuTab = null
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { menuTab = null }) { Text("Fermer", color = accent) }
                }
            )
        }

        // ---------- NOM D'UN ONGLET ----------
        nameTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { nameTarget = null },
                containerColor = surface,
                title = {
                    Text(if (target.isEmpty()) "Nouvel onglet" else "Renommer", color = text)
                },
                text = {
                    TextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        singleLine = true,
                        colors = fieldColors(bg, text, accent)
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val n = nameText.trim().ifEmpty { "Onglet" }
                        if (target.isEmpty()) {
                            val t = HomeTab("t" + System.currentTimeMillis(), n, emptyList(), "")
                            cfg.tabs = cfg.tabs + t
                            cfg.active = cfg.tabs.size - 1
                        } else {
                            cfg.tabs = cfg.tabs.map { if (it.id == target) it.copy(name = n) else it }
                        }
                        cfg.save()
                        nameTarget = null
                    }) { Text("OK", color = accent) }
                },
                dismissButton = {
                    TextButton(onClick = { nameTarget = null }) { Text("Annuler", color = sub) }
                }
            )
        }

        // ---------- FOND D'UN ONGLET ----------
        val bt = tabs.find { it.id == bgTab }
        if (bt != null) {
            AlertDialog(
                onDismissRequest = { bgTab = null },
                containerColor = surface,
                title = { Text("Fond de « ${bt.name} »", color = text) },
                text = {
                    Column {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BG_COLORS.forEach { c ->
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(1.dp, sub, CircleShape)
                                        .clickable {
                                            setBg(bt.id, "c:$c")
                                            bgTab = null
                                        }
                                )
                            }
                        }
                        if (cfg.light) {
                            Text(
                                "Mode léger : les images de fond sont désactivées.",
                                color = sub, fontSize = 12.sp,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        } else {
                            MenuItem("Choisir une image", text) {
                                pendingBg = bt.id
                                bgTab = null
                                picker.launch("image/*")
                            }
                        }
                        MenuItem("Fond par défaut", text) {
                            setBg(bt.id, "")
                            bgTab = null
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { bgTab = null }) { Text("Fermer", color = accent) }
                }
            )
        }

        // ---------- AJOUTER UNE APP A UN ONGLET (depuis le tiroir) ----------
        addTo?.let { app ->
            AlertDialog(
                onDismissRequest = { addTo = null },
                containerColor = surface,
                title = { Text("Ajouter « ${app.label} » à…", color = text) },
                text = {
                    Column {
                        tabs.forEach { t ->
                            val has = app.pkg in t.apps
                            MenuItem((if (has) "✓  " else "     ") + t.name, if (has) accent else text) {
                                toggleApp(t.id, app.pkg)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { addTo = null }) { Text("OK", color = accent) }
                }
            )
        }

        // ---------- PROPOSITION MODE LEGER ----------
        if (askLight) {
            AlertDialog(
                onDismissRequest = {
                    p.edit().putBoolean("light_asked", true).apply()
                    askLight = false
                },
                containerColor = surface,
                title = { Text("Mode léger ?", color = text) },
                text = {
                    Text(
                        "Ce téléphone semble avoir peu de mémoire. Le mode léger coupe le bouton flottant et les images de fond pour économiser les ressources. Tu peux le changer à tout moment dans le tableau de bord.",
                        color = sub, fontSize = 14.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        setLight(true)
                        p.edit().putBoolean("light_asked", true).apply()
                        askLight = false
                    }) { Text("Activer", color = accent) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        p.edit().putBoolean("light_asked", true).apply()
                        askLight = false
                    }) { Text("Plus tard", color = sub) }
                }
            )
        }
    }
}
