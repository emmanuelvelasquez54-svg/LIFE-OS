package com.lifeos.app

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val colors = listOf(0xFF478BFF, 0xFFFF7A66, 0xFFA98BFF, 0xFF35D0BA, 0xFFFFC24B, 0xFFFF77B7).map { Color(it) }
private val reminders = listOf(-1 to "Sin aviso", 0 to "A la hora", 10 to "10 min antes", 60 to "1 hora antes", 1440 to "1 día antes")
private val repeats = listOf("No se repite", "Cada día", "Cada semana", "Cada mes", "Cada año")
private val es = Locale("es", "CO")
private fun LocalDate.text(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, es))
private fun clock(min: Int) = "%02d:%02d".format(min / 60, min % 60)

internal fun Event.on(date: LocalDate): Boolean {
    val first = LocalDate.ofEpochDay(day)
    if (date.isBefore(first)) return false
    return when (repeat) {
        1 -> true
        2 -> date.dayOfWeek == first.dayOfWeek
        3 -> date.dayOfMonth == first.dayOfMonth
        4 -> date.dayOfMonth == first.dayOfMonth && date.month == first.month
        else -> date == first
    }
}

@Composable
fun AgendaScreen() {
    val context = LocalContext.current
    val dao = remember { Db.get(context).events() }
    val events by remember { dao.all() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var view by remember { mutableStateOf("Mes") }
    var editing by remember { mutableStateOf<Event?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(selected.text("MMMM yyyy").replaceFirstChar { it.uppercase() },
                fontFamily = FontFamily.Serif, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Mes", "Semana", "Próximos").forEach {
                    FilterChip(selected = view == it, onClick = { view = it }, label = { Text(it) })
                }
            }
            if (view != "Próximos") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    fun move(n: Long) { selected = if (view == "Mes") selected.plusMonths(n) else selected.plusWeeks(n) }
                    TextButton({ move(-1) }) { Text("‹ Antes") }
                    TextButton({ selected = LocalDate.now() }) { Text("Hoy") }
                    TextButton({ move(1) }) { Text("Después ›") }
                }
                Row { listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, fontSize = 12.sp) }
                } }
                val base = if (view == "Mes") selected.withDayOfMonth(1) else selected
                val start = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                repeat(if (view == "Mes") 6 else 1) { week ->
                    Row {
                        repeat(7) { d ->
                            val date = start.plusDays(week * 7L + d)
                            Column(Modifier.weight(1f).height(48.dp)
                                .background(if (date == selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .border(1.dp, if (date == LocalDate.now()) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { selected = date },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("${date.dayOfMonth}",
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (view == "Semana" || date.month == selected.month) 1f else 0.4f))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    events.filter { it.on(date) }.take(3).forEach {
                                        Box(Modifier.size(5.dp).background(colors[it.color], CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val days = if (view == "Próximos") (0L..60L).map { LocalDate.now().plusDays(it) } else listOf(selected)
            var shown = 0
            days.forEach { date ->
                val list = events.filter { it.on(date) }.sortedBy { it.start }
                if (list.isNotEmpty()) {
                    Text(date.text("EEEE d 'de' MMMM").replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold)
                    list.forEach { e ->
                        shown++
                        Card(Modifier.fillMaxWidth().clickable { editing = e }) {
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                Box(Modifier.width(8.dp).fillMaxHeight().background(colors[e.color]))
                                Column(Modifier.padding(12.dp)) {
                                    Text(e.title, fontWeight = FontWeight.Bold)
                                    Text(if (e.start < 0) "Todo el día" else "${clock(e.start)} – ${clock(e.end)}")
                                    if (e.place.isNotBlank()) Text(e.place)
                                }
                            }
                        }
                    }
                }
            }
            if (shown == 0) Text("No tienes eventos. Toca + para agregar uno.")
        }
        FloatingActionButton({ editing = Event(day = selected.toEpochDay(), remind = 10) },
            Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("+", fontSize = 28.sp) }
    }
    editing?.let { event ->
        EventDialog(event, { editing = null },
            onSave = {
                if (it.remind >= 0 && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch {
                    val id = dao.save(it)
                    Reminders.schedule(context, if (it.id == 0L) it.copy(id = id) else it)
                }; selected = LocalDate.ofEpochDay(it.day); editing = null },
            onDelete = { Reminders.cancel(context, event.id); scope.launch { dao.delete(event) }; editing = null })
    }
}

@Composable
private fun EventDialog(initial: Event, onClose: () -> Unit, onSave: (Event) -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var e by remember { mutableStateOf(initial) }
    val date = LocalDate.ofEpochDay(e.day)
    fun pickTime(current: Int, done: (Int) -> Unit) =
        TimePickerDialog(context, { _, h, m -> done(h * 60 + m) }, current / 60, current % 60, true).show()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (initial.id == 0L) "Nuevo evento" else "Editar evento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(e.title, { e = e.copy(title = it) }, label = { Text("Título") })
                OutlinedTextField(e.place, { e = e.copy(place = it) }, label = { Text("Lugar (opcional)") })
                TextButton({
                    DatePickerDialog(context, { _, y, m, d -> e = e.copy(day = LocalDate.of(y, m + 1, d).toEpochDay()) },
                        date.year, date.monthValue - 1, date.dayOfMonth).show()
                }) { Text("Fecha: " + date.text("d MMM yyyy")) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(e.start < 0, { e = if (it) e.copy(start = -1, end = -1) else e.copy(start = 540, end = 600) })
                    Text("  Todo el día")
                }
                if (e.start >= 0) Row {
                    TextButton({ pickTime(e.start) { e = e.copy(start = it, end = maxOf(e.end, minOf(it + 60, 1439))) } }) { Text("Desde ${clock(e.start)}") }
                    TextButton({ pickTime(e.end) { e = e.copy(end = maxOf(it, e.start)) } }) { Text("Hasta ${clock(e.end)}") }
                }
                TextButton({ e = e.copy(repeat = (e.repeat + 1) % repeats.size) }) { Text("Repetir: ${repeats[e.repeat]}") }
                TextButton({
                    val next = (reminders.indexOfFirst { it.first == e.remind } + 1) % reminders.size
                    e = e.copy(remind = reminders[next].first)
                }) { Text("Aviso: " + reminders.first { it.first == e.remind }.second) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEachIndexed { i, c ->
                        Box(Modifier.size(32.dp).background(c, CircleShape)
                            .border(3.dp, if (e.color == i) MaterialTheme.colorScheme.onSurface else c, CircleShape)
                            .clickable { e = e.copy(color = i) })
                    }
                }
                if (initial.id != 0L) TextButton(onDelete) { Text(if (initial.repeat > 0) "Eliminar toda la serie" else "Eliminar evento") }
            }
        },
        confirmButton = { TextButton({ onSave(e.copy(title = e.title.trim())) }, enabled = e.title.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } }
    )
}
