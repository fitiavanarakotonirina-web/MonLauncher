package com.example.launcher

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.SharedPreferences
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AgendaCat(val id: String, val name: String, val color: Long)

data class AgendaItem(
    val id: String,
    val title: String,
    val isTask: Boolean,
    val date: String,
    val time: String,
    val note: String,
    val cat: String,
    val repeat: Int,
    val done: Set<String>
)

data class AgendaData(val cats: List<AgendaCat>, val items: List<AgendaItem>)

data class AgendaRow(val item: AgendaItem, val day: LocalDate)

val agendaRev = mutableStateOf(0)

private val REPEATS = listOf("Aucune", "Chaque jour", "Chaque semaine", "Chaque mois", "Chaque année")

private val PALETTE = listOf(
    0xFF7C9CFFL, 0xFFB388FFL, 0xFFFF7EB6L, 0xFF6EE7A8L,
    0xFFFFB066L, 0xFFFF6B6BL, 0xFF4DD0E1L, 0xFFFFD54FL
)

object AgendaStore {
    private val DEFAULT_CATS = listOf(
        AgendaCat("c_perso", "Perso", 0xFF7C9CFFL),
        AgendaCat("c_travail", "Travail", 0xFFFFB066L)
    )

    fun load(p: SharedPreferences): AgendaData {
        val raw = p.getString("agenda_json", null) ?: return AgendaData(DEFAULT_CATS, emptyList())
        return try {
            val root = JSONObject(raw)
            val ca = root.getJSONArray("cats")
            val cats = ArrayList<AgendaCat>()
            for (i in 0 until ca.length()) {
                val o = ca.getJSONObject(i)
                cats.add(AgendaCat(o.getString("id"), o.getString("name"), o.getLong("color")))
            }
            val ia = root.getJSONArray("items")
            val items = ArrayList<AgendaItem>()
            for (i in 0 until ia.length()) {
                val o = ia.getJSONObject(i)
                val d = o.optJSONArray("done")
                val ds = HashSet<String>()
                if (d != null) {
                    for (j in 0 until d.length()) ds.add(d.getString(j))
                }
                items.add(
                    AgendaItem(
                        o.getString("id"),
                        o.getString("title"),
                        o.getBoolean("task"),
                        o.optString("date", ""),
                        o.optString("time", ""),
                        o.optString("note", ""),
                        o.optString("cat", ""),
                        o.optInt("repeat", 0),
                        ds
                    )
                )
            }
            AgendaData(if (cats.isEmpty()) DEFAULT_CATS else cats, items)
        } catch (e: Exception) {
            AgendaData(DEFAULT_CATS, emptyList())
        }
    }

    fun save(p: SharedPreferences, d: AgendaData) {
        val ca = JSONArray()
        d.cats.forEach { c ->
            ca.put(JSONObject().put("id", c.id).put("name", c.name).put("color", c.color))
        }
        val ia = JSONArray()
        d.items.forEach { it0 ->
            ia.put(
                JSONObject()
                    .put("id", it0.id)
                    .put("title", it0.title)
                    .put("task", it0.isTask)
                    .put("date", it0.date)
                    .put("time", it0.time)
                    .put("note", it0.note)
                    .put("cat", it0.cat)
                    .put("repeat", it0.repeat)
                    .put("done", JSONArray(it0.done.toList()))
            )
        }
        p.edit()
            .putString("agenda_json", JSONObject().put("cats", ca).put("items", ia).toString())
            .apply()
        agendaRev.value = agendaRev.value + 1
    }
}

fun parseDate(s: String): LocalDate? = try {
    if (s.isEmpty()) null else LocalDate.parse(s)
} catch (e: Exception) {
    null
}

fun occursOn(item: AgendaItem, day: LocalDate): Boolean {
    val start = parseDate(item.date) ?: return false
    if (day.isBefore(start)) return false
    return when (item.repeat) {
        1 -> true
        2 -> day.dayOfWeek == start.dayOfWeek
        3 -> day.dayOfMonth == minOf(start.dayOfMonth, day.lengthOfMonth())
        4 -> day.monthValue == start.monthValue &&
            day.dayOfMonth == minOf(start.dayOfMonth, day.lengthOfMonth())
        else -> day == start
    }
}

fun doneKey(item: AgendaItem, day: LocalDate): String = when {
    item.date.isEmpty() -> "-"
    item.repeat == 0 -> item.date
    else -> day.toString()
}

fun agendaBadge(p: SharedPreferences): Int {
    val d = AgendaStore.load(p)
    val today = LocalDate.now()
    val nowT = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    var n = 0
    for (item in d.items) {
        if (item.isTask) {
            val start = parseDate(item.date) ?: continue
            if (item.repeat == 0) {
                if (!start.isAfter(today) && doneKey(item, start) !in item.done) n++
            } else if (occursOn(item, today) && doneKey(item, today) !in item.done) {
                n++
            }
        } else if (occursOn(item, today) && (item.time.isEmpty() || item.time >= nowT)) {
            n++
        }
    }
    return n
}

fun rowsForDay(d: AgendaData, day: LocalDate, overdue: Boolean): List<AgendaRow> {
    val late = ArrayList<AgendaRow>()
    val current = ArrayList<AgendaRow>()
    for (item in d.items) {
        if (occursOn(item, day)) {
            current.add(AgendaRow(item, day))
        } else if (overdue && item.isTask && item.repeat == 0) {
            val s = parseDate(item.date)
            if (s != null && s.isBefore(day) && doneKey(item, s) !in item.done) {
                late.add(AgendaRow(item, s))
            }
        }
    }
    val sorted = current.sortedBy { if (it.item.time.isEmpty()) "99:99" else it.item.time }
    return late.sortedBy { it.item.date } + sorted
}

private fun capital(s: String): String = s.replaceFirstChar { it.uppercase() }

private fun prettyDate(s: String): String {
    val d = parseDate(s) ?: return s
    return capital(d.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())))
}

@Composable
private fun agFieldColors(pal: Pal) = TextFieldDefaults.colors(
    focusedContainerColor = pal.bg,
    unfocusedContainerColor = pal.bg,
    focusedTextColor = pal.text,
    unfocusedTextColor = pal.text,
    cursorColor = pal.accent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent
)

@Composable
fun AgChip(label: String, selected: Boolean, pal: Pal, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) pal.accent else pal.sub.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Color.White else pal.text, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun TopChip(label: String, selected: Boolean, onHome: Color, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent else onHome.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) Color.White else onHome.copy(alpha = 0.8f),
            fontSize = 13.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun AgSection(t: String, onHome: Color) {
    Text(
        t.uppercase(), color = onHome.copy(alpha = 0.5f), fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AgendaRowView(
    row: AgendaRow,
    color: Color,
    done: Boolean,
    showDate: Boolean,
    onHome: Color,
    accent: Color,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val item = row.item
    val today = LocalDate.now()
    val late = item.isTask && item.repeat == 0 && item.date.isNotEmpty() &&
        row.day.isBefore(today) && !done
    val parts = ArrayList<String>()
    if (late) parts.add("En retard")
    if (item.time.isNotEmpty()) parts.add(item.time)
    if (showDate && item.date.isNotEmpty()) parts.add(prettyDate(row.day.toString()))
    if (item.repeat > 0) parts.add("↻")
    if (item.note.isNotEmpty()) parts.add(item.note.lines().first())
    val sub = parts.joinToString(" · ")

    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onEdit, onLongClick = onDelete)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.isTask) {
            Box(Modifier.size(40.dp).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (done) accent else Color.Transparent)
                        .border(1.5.dp, if (done) accent else color, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) Text("✓", color = Color.White, fontSize = 14.sp)
                }
            }
        } else {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = if (done) onHome.copy(alpha = 0.45f) else onHome,
                fontSize = 15.sp,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    color = if (late) Color(0xFFFF6B6B) else onHome.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    selected: LocalDate,
    today: LocalDate,
    data: AgendaData,
    onHome: Color,
    accent: Color,
    catColor: (String) -> Color,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val offset = month.atDay(1).dayOfWeek.value - 1
    val len = month.lengthOfMonth()
    val rows = (offset + len + 6) / 7
    val title = capital(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())))

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", color = onHome, fontSize = 26.sp,
                modifier = Modifier.clickable(onClick = onPrev).padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Text(
                title, color = onHome, fontSize = 16.sp, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Text(
                "›", color = onHome, fontSize = 26.sp,
                modifier = Modifier.clickable(onClick = onNext).padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach { l ->
                Text(
                    l, color = onHome.copy(alpha = 0.5f), fontSize = 12.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
            }
        }
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dn = r * 7 + c - offset + 1
                    if (dn in 1..len) {
                        val day = month.atDay(dn)
                        val isSel = day == selected
                        val isToday = day == today
                        val dots = data.items.filter { occursOn(it, day) }.map { it.cat }.distinct().take(3)
                        Column(
                            Modifier.weight(1f).height(46.dp).clickable { onPick(day) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) accent else Color.Transparent)
                                    .then(
                                        if (isToday && !isSel) Modifier.border(1.dp, accent, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "$dn",
                                    color = if (isSel) Color.White else onHome,
                                    fontSize = 13.sp
                                )
                            }
                            Row(
                                Modifier.height(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                dots.forEach { id ->
                                    Box(Modifier.size(4.dp).clip(CircleShape).background(catColor(id)))
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f).height(46.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemEditor(
    initial: AgendaItem,
    isNew: Boolean,
    cats: List<AgendaCat>,
    pal: Pal,
    onSave: (AgendaItem) -> Unit,
    onCancel: () -> Unit
) {
    val ctx = LocalContext.current
    var isTask by remember { mutableStateOf(initial.isTask) }
    var title by remember { mutableStateOf(initial.title) }
    var date by remember { mutableStateOf(initial.date) }
    var time by remember { mutableStateOf(initial.time) }
    var rep by remember { mutableStateOf(initial.repeat) }
    var cat by remember {
        mutableStateOf(if (cats.any { it.id == initial.cat }) initial.cat else cats.first().id)
    }
    var note by remember { mutableStateOf(initial.note) }

    fun pickDate() {
        val d = parseDate(date) ?: LocalDate.now()
        DatePickerDialog(
            ctx,
            { _, y, m, day -> date = LocalDate.of(y, m + 1, day).toString() },
            d.year, d.monthValue - 1, d.dayOfMonth
        ).show()
    }

    fun pickTime() {
        val h = if (time.length == 5) (time.substring(0, 2).toIntOrNull() ?: 9) else 9
        val mi = if (time.length == 5) (time.substring(3, 5).toIntOrNull() ?: 0) else 0
        TimePickerDialog(
            ctx,
            { _, hh, mm -> time = String.format(Locale.US, "%02d:%02d", hh, mm) },
            h, mi, true
        ).show()
    }

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = pal.surface,
        title = { Text(if (isNew) "Nouvel élément" else "Modifier", color = pal.text) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgChip("Événement", !isTask, pal) {
                        isTask = false
                        if (date.isEmpty()) date = LocalDate.now().toString()
                    }
                    AgChip("Tâche", isTask, pal) { isTask = true }
                }
                Spacer(Modifier.size(10.dp))
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    placeholder = { Text("Titre", color = pal.sub) },
                    colors = agFieldColors(pal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgChip(
                        if (date.isEmpty()) "Date : aucune" else "Date : " + prettyDate(date),
                        date.isNotEmpty(), pal
                    ) { pickDate() }
                    if (isTask && date.isNotEmpty()) {
                        AgChip("Retirer", false, pal) {
                            date = ""
                            rep = 0
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgChip(
                        if (time.isEmpty()) "Heure : aucune" else "Heure : $time",
                        time.isNotEmpty(), pal
                    ) { pickTime() }
                    if (time.isNotEmpty()) AgChip("Retirer", false, pal) { time = "" }
                }
                if (date.isNotEmpty()) {
                    Spacer(Modifier.size(10.dp))
                    Text("Répétition", color = pal.sub, fontSize = 12.sp)
                    Spacer(Modifier.size(4.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        REPEATS.forEachIndexed { i, l -> AgChip(l, rep == i, pal) { rep = i } }
                    }
                }
                Spacer(Modifier.size(10.dp))
                Text("Catégorie", color = pal.sub, fontSize = 12.sp)
                Spacer(Modifier.size(4.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cats.forEach { c ->
                        val sel = c.id == cat
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) pal.accent else pal.sub.copy(alpha = 0.18f))
                                .clickable { cat = c.id }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.color)))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                c.name,
                                color = if (sel) Color.White else pal.text,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.size(10.dp))
                TextField(
                    value = note,
                    onValueChange = { note = it },
                    minLines = 2,
                    placeholder = { Text("Note (facultatif)", color = pal.sub) },
                    colors = agFieldColors(pal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank()) {
                    val d = if (!isTask && date.isEmpty()) LocalDate.now().toString() else date
                    onSave(
                        initial.copy(
                            title = title.trim(),
                            isTask = isTask,
                            date = d,
                            time = time,
                            note = note.trim(),
                            cat = cat,
                            repeat = if (d.isEmpty()) 0 else rep
                        )
                    )
                }
            }) { Text("Enregistrer", color = pal.accent) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Annuler", color = pal.sub) }
        }
    )
}

@Composable
private fun CatEditDialog(
    cat: AgendaCat,
    pal: Pal,
    onSave: (AgendaCat) -> Unit,
    onClose: () -> Unit
) {
    var name by remember { mutableStateOf(cat.name) }
    var color by remember { mutableStateOf(cat.color) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.surface,
        title = { Text("Catégorie", color = pal.text) },
        text = {
            Column {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Nom", color = pal.sub) },
                    colors = agFieldColors(pal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PALETTE.forEach { c ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .then(
                                    if (c == color) Modifier.border(3.dp, pal.text, CircleShape)
                                    else Modifier
                                )
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) onSave(cat.copy(name = name.trim(), color = color))
            }) { Text("OK", color = pal.accent) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Annuler", color = pal.sub) }
        }
    )
}

@Composable
private fun CatsDialog(
    cats: List<AgendaCat>,
    pal: Pal,
    onChange: (List<AgendaCat>) -> Unit,
    onClose: () -> Unit
) {
    var editing by remember { mutableStateOf<AgendaCat?>(null) }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.surface,
        title = { Text("Catégories", color = pal.text) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                cats.forEach { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { editing = c }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(c.color)))
                        Spacer(Modifier.size(12.dp))
                        Text(c.name, color = pal.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        if (cats.size > 1) {
                            Text(
                                "✕", color = pal.sub, fontSize = 16.sp,
                                modifier = Modifier
                                    .clickable { onChange(cats.filter { it.id != c.id }) }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Row {
                    AgChip("＋ Nouvelle catégorie", false, pal) {
                        editing = AgendaCat("c" + System.currentTimeMillis(), "", PALETTE[0])
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("OK", color = pal.accent) }
        }
    )

    editing?.let { e ->
        CatEditDialog(
            cat = e,
            pal = pal,
            onSave = { nc ->
                onChange(
                    if (cats.any { it.id == nc.id }) cats.map { if (it.id == nc.id) nc else it }
                    else cats + nc
                )
                editing = null
            },
            onClose = { editing = null }
        )
    }
}

@Composable
fun AgendaView(
    onHome: Color,
    accent: Color,
    pal: Pal,
    p: SharedPreferences,
    modifier: Modifier = Modifier
) {
    var data by remember { mutableStateOf(AgendaStore.load(p)) }
    var mode by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editor by remember { mutableStateOf<AgendaItem?>(null) }
    var deleteItem by remember { mutableStateOf<AgendaItem?>(null) }
    var catsOpen by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())

    fun commit(nd: AgendaData) {
        data = nd
        AgendaStore.save(p, nd)
    }

    fun catColor(id: String): Color =
        Color(data.cats.find { it.id == id }?.color ?: data.cats.first().color)

    fun toggleDone(row: AgendaRow) {
        val key = doneKey(row.item, row.day)
        commit(
            data.copy(
                items = data.items.map {
                    if (it.id == row.item.id) {
                        it.copy(done = if (key in it.done) it.done - key else it.done + key)
                    } else {
                        it
                    }
                }
            )
        )
    }

    fun saveItem(n: AgendaItem) {
        val exists = data.items.any { it.id == n.id }
        commit(
            data.copy(
                items = if (exists) data.items.map { if (it.id == n.id) n else it } else data.items + n
            )
        )
    }

    fun openNew() {
        val date = when (mode) {
            3 -> ""
            1 -> selected.toString()
            else -> today.toString()
        }
        editor = AgendaItem(
            "i" + System.currentTimeMillis(), "", mode == 3, date, "", "",
            data.cats.first().id, 0, emptySet()
        )
    }

    val renderRow: @Composable (AgendaRow, Boolean) -> Unit = { row, showDate ->
        AgendaRowView(
            row = row,
            color = catColor(row.item.cat),
            done = doneKey(row.item, row.day) in row.item.done,
            showDate = showDate,
            onHome = onHome,
            accent = accent,
            onToggle = { toggleDone(row) },
            onEdit = { editor = row.item },
            onDelete = { deleteItem = row.item }
        )
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Aujourd'hui", "Mois", "À venir", "Tâches").forEachIndexed { i, l ->
                    TopChip(l, mode == i, onHome, accent) { mode = i }
                }
                TopChip("Catégories", false, onHome, accent) { catsOpen = true }
            }
            Box(
                Modifier.size(48.dp).clickable { openNew() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", color = Color.White, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.size(6.dp))

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (mode) {
                0 -> {
                    AgSection(capital(today.format(dayFmt)), onHome)
                    val rows = rowsForDay(data, today, true)
                    if (rows.isEmpty()) {
                        Text(
                            "Rien de prévu aujourd'hui.",
                            color = onHome.copy(alpha = 0.55f), fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    rows.forEach { renderRow(it, false) }
                }
                1 -> {
                    MonthGrid(
                        month = month,
                        selected = selected,
                        today = today,
                        data = data,
                        onHome = onHome,
                        accent = accent,
                        catColor = { id -> catColor(id) },
                        onPrev = { month = month.minusMonths(1) },
                        onNext = { month = month.plusMonths(1) },
                        onPick = { selected = it }
                    )
                    AgSection(capital(selected.format(dayFmt)), onHome)
                    val rows = rowsForDay(data, selected, selected == today)
                    if (rows.isEmpty()) {
                        Text(
                            "Rien ce jour-là.",
                            color = onHome.copy(alpha = 0.55f), fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    rows.forEach { renderRow(it, false) }
                }
                2 -> {
                    var count = 0
                    for (k in 1..30) {
                        val day = today.plusDays(k.toLong())
                        val rows = rowsForDay(data, day, false)
                        if (rows.isNotEmpty()) {
                            AgSection(capital(day.format(dayFmt)), onHome)
                            rows.forEach { renderRow(it, false) }
                            count += rows.size
                        }
                    }
                    if (count == 0) {
                        Text(
                            "Rien dans les 30 prochains jours.",
                            color = onHome.copy(alpha = 0.55f), fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
                else -> {
                    val undated = data.items.filter { it.isTask && it.date.isEmpty() }
                    val planned = data.items
                        .filter {
                            it.isTask && it.date.isNotEmpty() && it.repeat == 0 &&
                                doneKey(it, today) !in it.done
                        }
                        .sortedBy { it.date }
                    AgSection("Sans date", onHome)
                    if (undated.isEmpty()) {
                        Text(
                            "Aucune tâche sans date.",
                            color = onHome.copy(alpha = 0.55f), fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    undated.forEach { renderRow(AgendaRow(it, today), false) }
                    AgSection("Planifiées", onHome)
                    if (planned.isEmpty()) {
                        Text(
                            "Aucune tâche planifiée.",
                            color = onHome.copy(alpha = 0.55f), fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    planned.forEach { renderRow(AgendaRow(it, parseDate(it.date) ?: today), true) }
                }
            }
        }
    }

    editor?.let { ed ->
        ItemEditor(
            initial = ed,
            isNew = data.items.none { it.id == ed.id },
            cats = data.cats,
            pal = pal,
            onSave = {
                saveItem(it)
                editor = null
            },
            onCancel = { editor = null }
        )
    }

    deleteItem?.let { di ->
        AlertDialog(
            onDismissRequest = { deleteItem = null },
            containerColor = pal.surface,
            title = { Text("Supprimer ?", color = pal.text) },
            text = {
                Text(
                    "« ${di.title} »" + if (di.repeat > 0) " et toutes ses répétitions." else ".",
                    color = pal.sub, fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    commit(data.copy(items = data.items.filter { it.id != di.id }))
                    deleteItem = null
                }) { Text("Supprimer", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteItem = null }) { Text("Annuler", color = pal.sub) }
            }
        )
    }

    if (catsOpen) {
        CatsDialog(
            cats = data.cats,
            pal = pal,
            onChange = { commit(data.copy(cats = it)) },
            onClose = { catsOpen = false }
        )
    }
}
