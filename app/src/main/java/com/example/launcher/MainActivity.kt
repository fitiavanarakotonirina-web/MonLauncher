package com.example.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LauncherApp() }
    }
}

data class AppInfo(val label: String, val pkg: String, val icon: ImageBitmap)

private const val MAX_FAVS = 5

private fun prefs(c: Context) = c.getSharedPreferences("launcher", Context.MODE_PRIVATE)

private suspend fun loadApps(ctx: Context): List<AppInfo> = withContext(Dispatchers.Default) {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map {
            AppInfo(
                label = it.loadLabel(pm).toString(),
                pkg = it.activityInfo.packageName,
                icon = it.loadIcon(pm).toBitmap(112, 112).asImageBitmap()
            )
        }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

private fun launch(ctx: Context, pkg: String) {
    ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { ctx.startActivity(it) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherApp() {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }

    var dark by remember { mutableStateOf(p.getBoolean("dark", true)) }
    var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
    var favs by remember {
        mutableStateOf(p.getString("favs", "")!!.split(",").filter { it.isNotBlank() })
    }
    var drawer by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(drawer) { apps = loadApps(ctx) }

    SideEffect {
        val style = if (dark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        (ctx as ComponentActivity).enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    val bg = if (dark) Color(0xFF0B0D12) else Color(0xFFF4F5F8)
    val surface = if (dark) Color(0xFF171B25) else Color.White
    val text = if (dark) Color(0xFFEAECF2) else Color(0xFF12141A)
    val sub = if (dark) Color(0xFF8B93A7) else Color(0xFF5E6578)
    val accent = Color(0xFF7C9CFF)

    fun toggleFav(app: AppInfo) {
        favs = if (app.pkg in favs) {
            favs - app.pkg
        } else if (favs.size >= MAX_FAVS) {
            Toast.makeText(ctx, "Dock plein (max $MAX_FAVS)", Toast.LENGTH_SHORT).show()
            favs
        } else {
            favs + app.pkg
        }
        p.edit().putString("favs", favs.joinToString(",")).apply()
    }

    BackHandler(enabled = drawer) {
        drawer = false
        query = ""
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        // ---------- ACCUEIL ----------
        var now by remember { mutableStateOf(LocalDateTime.now()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = LocalDateTime.now()
                delay(1000L * (60 - now.second))
            }
        }
        val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
        val date = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
            .replaceFirstChar { it.uppercase() }

        var drag by remember { mutableStateOf(0f) }

        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = { if (drag < -120f) drawer = true },
                        onVerticalDrag = { _, dy -> drag += dy }
                    )
                }
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(surface)
                        .clickable {
                            dark = !dark
                            p.edit().putBoolean("dark", dark).apply()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (dark) "☀" else "☾", color = text, fontSize = 20.sp)
                }
            }

            Spacer(Modifier.weight(1f))
            Text(time, color = text, fontSize = 84.sp, fontWeight = FontWeight.Light)
            Text(date, color = sub, fontSize = 18.sp)
            Spacer(Modifier.weight(1.3f))

            Box(
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(surface)
                    .clickable { drawer = true }
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Text("⌃  Applications", color = sub, fontSize = 15.sp)
            }
            Spacer(Modifier.size(18.dp))

            // Dock
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(surface)
                    .padding(vertical = 14.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                val dockApps = favs.mapNotNull { f -> apps.find { it.pkg == f } }
                if (dockApps.isEmpty()) {
                    Text(
                        "Appui long sur une app dans le tiroir pour l'ajouter ici",
                        color = sub, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        dockApps.forEach { app ->
                            Image(
                                bitmap = app.icon,
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(54.dp)
                                    .combinedClickable(
                                        onClick = { launch(ctx, app.pkg) },
                                        onLongClick = { toggleFav(app) }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // ---------- TIROIR ----------
        if (drawer) {
            val filtered = apps.filter { it.label.contains(query, ignoreCase = true) }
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
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = surface,
                        unfocusedContainerColor = surface,
                        focusedTextColor = text,
                        unfocusedTextColor = text,
                        cursorColor = accent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.pkg }) { app ->
                        Column(
                            Modifier
                                .padding(vertical = 10.dp)
                                .combinedClickable(
                                    onClick = {
                                        launch(ctx, app.pkg)
                                        drawer = false
                                        query = ""
                                    },
                                    onLongClick = { toggleFav(app) }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                bitmap = app.icon,
                                contentDescription = app.label,
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                app.label,
                                color = if (app.pkg in favs) accent else text,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
