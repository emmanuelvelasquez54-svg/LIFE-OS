package com.lifeos.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private val catalog = linkedMapOf(
    "next" to "Próximo evento", "tasks" to "Tareas", "progress" to "Progreso", "clock" to "Reloj",
    "today" to "Agenda de hoy", "notes" to "Notas recientes", "count" to "Cuenta regresiva", "week" to "Mi semana"
)
private val tapes = listOf(0xFF478BFF, 0xFFFF7A66, 0xFFA98BFF, 0xFF35D0BA, 0xFFFFC24B, 0xFFFF77B7, 0xFF8FD65A, 0xFF478BFF).map { Color(it) }
private const val DEFAULT = "next:1,progress:0,clock:0,tasks:1,today:1"

private data class Widget(val key: String, val wide: Boolean)

@Composable
fun DashboardScreen(dao: ItemDao, items: List<Item>) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("dashboards", Context.MODE_PRIVATE) }
    val events by remember { Db.get(context).events().all() }.collectAsState(initial = emptyList())
    var board by remember { mutableStateOf(prefs.getString("current", "Personal")!!) }
    fun load(name: String) = prefs.getString(name, DEFAULT)!!.split(",").filter { it.isNotBlank() }
        .map { Widget(it.substringBefore(":"), it.endsWith(":1")) }.filter { it.key in catalog }
    var widgets by remember { mutableStateOf(load(board)) }
    var editing by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf(false) }
    fun save(list: List<Widget>) {
        widgets = list
        prefs.edit().putString(board, list.joinToString(",") { "${it.key}:${if (it.wide) 1 else 0}" }).apply()
    }
    fun move(i: Int, step: Int) {
        val j = i + step
        if (j in widgets.indices) save(widgets.toMutableList().also { it[i] = widgets[j]; it[j] = widgets[i] })
    }
    // Widgets anchos ocupan una fila; los compactos van de dos en dos
    val rows = mutableListOf<MutableList<Int>>()
    widgets.forEachIndexed { i, w ->
        val last = rows.lastOrNull()
        if (!w.wide && !editing && last != null && last.size == 1 && !widgets[last[0]].wide) last.add(i)
        else rows.add(mutableListOf(i))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Header("Buenos días")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Personal", "Estudios", "Trabajo", "Proyectos", "Finanzas", "Creatividad").forEach {
                FilterChip(selected = board == it, label = { Text(it) },
                    onClick = { board = it; widgets = load(it); prefs.edit().putString("current", it).apply() })
            }
        }
        Row {
            TextButton({ editing = !editing }) { Text(if (editing) "Listo" else "Personalizar") }
            TextButton({ gallery = true }) { Text("+ Widget") }
        }
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { i ->
                    val w = widgets[i]
                    Column(Modifier.weight(1f)) {
                        WidgetCard(w, dao, items, events)
                        if (editing) Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton({ move(i, -1) }) { Text("Subir") }
                            TextButton({ move(i, 1) }) { Text("Bajar") }
                            TextButton({ save(widgets.toMutableList().also { it[i] = w.copy(wide = !w.wide) }) }) {
                                Text(if (w.wide) "Compacto" else "Ancho")
                            }
                            TextButton({ save(widgets - w) }) { Text("Quitar") }
                        }
                    }
                }
                if (row.size == 1 && !widgets[row[0]].wide && !editing) Spacer(Modifier.weight(1f))
            }
        }
        if (widgets.isEmpty()) Text("Este panel está vacío. Toca + Widget.")
    }
    if (gallery) AlertDialog(
        onDismissRequest = { gallery = false },
        title = { Text("Galería de widgets") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val free = catalog.filterKeys { key -> widgets.none { it.key == key } }
                if (free.isEmpty()) Text("Ya agregaste todos.")
                free.forEach { (key, name) -> TextButton({ save(widgets + Widget(key, false)); gallery = false }) { Text(name) } }
            }
        },
        confirmButton = { TextButton({ gallery = false }) { Text("Cerrar") } }
    )
}

@Composable
private fun WidgetCard(w: Widget, dao: ItemDao, items: List<Item>, events: List<Event>) {
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000); now = LocalDateTime.now() } }
    val today = now.toLocalDate()
    val minute = now.hour * 60 + now.minute
    val upcoming = (0L..366L).asSequence().flatMap { n ->
        val date = today.plusDays(n)
        events.filter { it.on(date) && (n > 0 || it.start < 0 || it.start >= minute) }.sortedBy { it.start }.map { date to it }
    }.firstOrNull()
    val tasks = items.filter { !it.isNote }
    val tape = tapes[catalog.keys.indexOf(w.key)]
    val paper = w.key == "next"
    val ink = if (paper) Ink else MaterialTheme.colorScheme.onSurface
    val fill = if (paper) Paper else MaterialTheme.colorScheme.surface
    fun time(e: Event) = if (e.start < 0) "Todo el día" else "%02d:%02d".format(e.start / 60, e.start % 60)

    Column(Modifier.fillMaxWidth()
        .drawBehind { drawRoundRect(Color(0xFF0D0C10), Offset(4.dp.toPx(), 5.dp.toPx()), size, CornerRadius(18.dp.toPx())) }
        .background(fill, RoundedCornerShape(18.dp))) {
        Box(Modifier.padding(start = 16.dp).width(46.dp).height(8.dp).background(tape, RoundedCornerShape(0.dp, 0.dp, 6.dp, 6.dp)))
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(Modifier.padding(16.dp, 8.dp, 16.dp, 16.dp)) {
                Text(catalog.getValue(w.key).uppercase(), fontSize = 11.sp)
                when (w.key) {
                    "next" -> {
                        Text(upcoming?.second?.title ?: "Sin eventos", fontFamily = FontFamily.Serif, fontSize = 24.sp)
                        upcoming?.let { Text("${it.first.dayOfMonth}/${it.first.monthValue} · ${time(it.second)}") }
                    }
                    "clock" -> Text("%02d:%02d".format(now.hour, now.minute), fontFamily = FontFamily.Serif, fontSize = 34.sp)
                    "progress" -> {
                        val done = tasks.count { it.done }
                        Text("$done/${tasks.size}", fontFamily = FontFamily.Serif, fontSize = 34.sp)
                        LinearProgressIndicator(progress = { if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size },
                            modifier = Modifier.fillMaxWidth(), color = tape)
                    }
                    "count" -> {
                        Text(upcoming?.let { "${ChronoUnit.DAYS.between(today, it.first)} días" } ?: "—",
                            fontFamily = FontFamily.Serif, fontSize = 28.sp)
                        Text(upcoming?.second?.title ?: "Agrega un evento")
                    }
                    "today" -> {
                        val list = events.filter { it.on(today) }.sortedBy { it.start }
                        if (list.isEmpty()) Text("Día libre")
                        list.forEach { Text("${time(it)}  ${it.title}") }
                    }
                    "week" -> (0L..6L).forEach { n ->
                        val date: LocalDate = today.plusDays(n)
                        Text("${date.dayOfMonth}/${date.monthValue}  ${"●".repeat(events.count { it.on(date) }.coerceAtMost(6))}")
                    }
                    "notes" -> {
                        val notes = items.filter { it.isNote }.take(3)
                        if (notes.isEmpty()) Text("Sin notas")
                        notes.forEach { Text("• ${it.text}") }
                    }
                    "tasks" -> {
                        if (tasks.isEmpty()) Text("Toca + para crear una")
                        tasks.forEach { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(t.done, { scope.launch { dao.update(t.copy(done = it)) } })
                                Text(t.text, Modifier.weight(1f), textDecoration = if (t.done) TextDecoration.LineThrough else null)
                                TextButton({ scope.launch { dao.delete(t) } }) { Text("✕") }
                            }
                        }
                    }
                }
            }
        }
    }
}
