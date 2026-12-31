package com.lifeos.app

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate

private val priorities = listOf("Baja", "Media", "Alta")
private fun dueText(due: Long) = if (due < 0) "Sin fecha" else LocalDate.ofEpochDay(due).let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" }

@Composable
fun TasksScreen(items: List<Item>) {
    val context = LocalContext.current
    val db = remember { Db.get(context) }
    val projects by remember { db.projects().all() }.collectAsState(initial = emptyList())
    val events by remember { db.events().all() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf("Mi día") }
    var task by remember { mutableStateOf<Item?>(null) }
    var project by remember { mutableStateOf<Project?>(null) }
    val today = LocalDate.now()
    val tasks = items.filter { !it.isNote }.sortedWith(compareBy<Item> { it.done }.thenByDescending { it.priority })

    @Composable
    fun row(t: Item) {
        Card(Modifier.fillMaxWidth().clickable { task = t }) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(t.done, { scope.launch { db.items().update(t.copy(done = it, doing = false)) } })
                Column(Modifier.weight(1f)) {
                    Text(t.text)
                    val name = projects.firstOrNull { it.id == t.project }?.name
                    Text(listOfNotNull(priorities[t.priority], dueText(t.due), name).joinToString(" · "), fontSize = 12.sp)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header(view)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Mi día", "Lista", "Kanban", "Proyectos").forEach {
                FilterChip(selected = view == it, onClick = { view = it }, label = { Text(it) })
            }
        }
        when (view) {
            "Mi día" -> {
                Text("Horario", fontWeight = FontWeight.Bold)
                val plan = events.filter { it.on(today) }.sortedBy { it.start }
                if (plan.isEmpty()) Text("Sin eventos hoy. Agrégalos en Agenda.")
                plan.forEach {
                    Text((if (it.start < 0) "Todo el día" else "%02d:%02d".format(it.start / 60, it.start % 60)) + "  " + it.title)
                }
                Text("Para hoy y atrasadas", fontWeight = FontWeight.Bold)
                val due = tasks.filter { !it.done && it.due >= 0 && it.due <= today.toEpochDay() }
                if (due.isEmpty()) Text("Nada pendiente para hoy.")
                due.forEach { row(it) }
            }
            "Lista" -> {
                if (tasks.isEmpty()) Text("Toca + para crear una tarea.")
                tasks.forEach { row(it) }
            }
            "Kanban" -> listOf("Pendiente", "En curso", "Hecho").forEach { column ->
                val group = tasks.filter { column == if (it.done) "Hecho" else if (it.doing) "En curso" else "Pendiente" }
                Text("$column (${group.size})", fontWeight = FontWeight.Bold)
                group.forEach { row(it) }
            }
            else -> {
                Button({ project = Project(name = "") }) { Text("Nuevo proyecto") }
                projects.forEach { p ->
                    val own = tasks.filter { it.project == p.id }
                    val done = own.count { it.done }
                    Card(Modifier.fillMaxWidth().clickable { project = p }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            if (p.about.isNotBlank()) Text(p.about)
                            Text("$done de ${own.size} tareas", fontSize = 12.sp)
                            LinearProgressIndicator(progress = { if (own.isEmpty()) 0f else done.toFloat() / own.size },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    task?.let { original ->
        var t by remember(original) { mutableStateOf(original) }
        val date = if (t.due < 0) today else LocalDate.ofEpochDay(t.due)
        AlertDialog(
            onDismissRequest = { task = null },
            title = { Text("Tarea") },
            text = {
                Column {
                    OutlinedTextField(t.text, { t = t.copy(text = it) }, label = { Text("Título") })
                    TextButton({ t = t.copy(priority = (t.priority + 1) % 3) }) { Text("Prioridad: ${priorities[t.priority]}") }
                    TextButton({
                        DatePickerDialog(context, { _, y, m, d -> t = t.copy(due = LocalDate.of(y, m + 1, d).toEpochDay()) },
                            date.year, date.monthValue - 1, date.dayOfMonth).show()
                    }) { Text("Fecha: ${dueText(t.due)}") }
                    TextButton({
                        val ids = listOf(0L) + projects.map { it.id }
                        t = t.copy(project = ids[(ids.indexOf(t.project) + 1) % ids.size])
                    }) { Text("Proyecto: " + (projects.firstOrNull { it.id == t.project }?.name ?: "Ninguno")) }
                    TextButton({ t = t.copy(doing = !t.doing, done = false) }) { Text(if (t.doing) "En curso ✓" else "Marcar en curso") }
                    TextButton({ scope.launch { db.items().delete(original) }; task = null }) { Text("Eliminar") }
                }
            },
            confirmButton = { TextButton({ scope.launch { db.items().update(t) }; task = null }, enabled = t.text.isNotBlank()) { Text("Guardar") } },
            dismissButton = { TextButton({ task = null }) { Text("Cancelar") } }
        )
    }
    project?.let { original ->
        var p by remember(original) { mutableStateOf(original) }
        AlertDialog(
            onDismissRequest = { project = null },
            title = { Text("Proyecto") },
            text = {
                Column {
                    OutlinedTextField(p.name, { p = p.copy(name = it) }, label = { Text("Nombre") })
                    OutlinedTextField(p.about, { p = p.copy(about = it) }, label = { Text("Descripción") })
                    if (original.id != 0L) TextButton({
                        scope.launch { db.projects().release(original.id); db.projects().delete(original) }; project = null
                    }) { Text("Eliminar proyecto (conserva sus tareas)") }
                }
            },
            confirmButton = { TextButton({ scope.launch { db.projects().save(p) }; project = null }, enabled = p.name.isNotBlank()) { Text("Guardar") } },
            dismissButton = { TextButton({ project = null }) { Text("Cancelar") } }
        )
    }
}
