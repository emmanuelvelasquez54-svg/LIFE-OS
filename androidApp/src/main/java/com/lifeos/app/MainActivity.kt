package com.lifeos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val Coral = Color(0xFFFF7A66)
internal val Ink = Color(0xFF201D26)
internal val Paper = Color(0xFFF6F1E7)
private val Dark = darkColorScheme(primary = Coral, onPrimary = Ink, background = Color(0xFF19171D),
    surface = Color(0xFF28262E), surfaceContainer = Color(0xFF232128), onSurface = Color(0xFFF3F1EC))
private val Light = lightColorScheme(primary = Color(0xFFB83C2B), background = Color(0xFFF3F1EC),
    surface = Color(0xFFFFFFFF), onSurface = Ink)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val dao = Db.get(this).items()
        setContent {
            var theme by remember { mutableStateOf(prefs.getString("theme", "Oscuro")!!) }
            val dark = theme == "Oscuro" || (theme == "Automático" && isSystemInDarkTheme())
            MaterialTheme(colorScheme = if (dark) Dark else Light) {
                App(dao, theme) { theme = it; prefs.edit().putString("theme", it).apply() }
            }
        }
    }
}

@Composable
private fun App(dao: ItemDao, theme: String, onTheme: (String) -> Unit) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val items by dao.all().collectAsState(initial = emptyList())
    var capture by rememberSaveable { mutableStateOf(false) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    Scaffold(
        floatingActionButton = { if (route != "Agenda") FloatingActionButton(onClick = { capture = true }) { Text("+", fontSize = 28.sp) } },
        bottomBar = {
            NavigationBar {
                listOf("Inicio" to "⌂", "Agenda" to "◷", "Tareas" to "✓", "Notas" to "✎", "Más" to "⋯").forEach { (name, icon) ->
                    NavigationBarItem(selected = route == name, label = { Text(name) }, icon = { Text(icon, fontSize = 20.sp) },
                        onClick = { nav.navigate(name) { popUpTo("Inicio"); launchSingleTop = true } })
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "Inicio", modifier = Modifier.padding(pad)) {
            val list: @Composable (String, List<Item>) -> Unit = { title, data ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Header(title) }
                    if (data.isEmpty()) item { Text("Nada por aquí. Toca + para capturar.") }
                    items(data, key = { it.id }) { x ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (x.isNote) Text("✎", Modifier.padding(12.dp))
                                else Checkbox(x.done, { scope.launch { dao.update(x.copy(done = it)) } })
                                Text(x.text, Modifier.weight(1f),
                                    textDecoration = if (x.done) TextDecoration.LineThrough else null)
                                TextButton({ scope.launch { dao.delete(x) } }) { Text("Borrar") }
                            }
                        }
                    }
                }
            }
            composable("Inicio") { DashboardScreen(dao, items) }
            composable("Agenda") { AgendaScreen() }
            composable("Tareas") { TasksScreen(items) }
            composable("Notas") { list("Notas rápidas", items.filter { it.isNote }) }
            composable("Más") {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Header("Apariencia")
                    listOf("Oscuro", "Claro", "Automático").forEach {
                        FilterChip(selected = theme == it, onClick = { onTheme(it) }, label = { Text(it) })
                    }
                }
            }
        }
    }
    if (capture) CaptureDialog({ capture = false }) { text, note ->
        scope.launch { dao.add(Item(text = text, isNote = note)) }
        capture = false
    }
}

@Composable
internal fun Header(title: String) {
    Column {
        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "CO"))))
        Text(title, fontFamily = FontFamily.Serif, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.width(150.dp).height(5.dp).background(Coral, RoundedCornerShape(3.dp)))
    }
}

@Composable
private fun CaptureDialog(onClose: () -> Unit, onSave: (String, Boolean) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Captura rápida") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, label = { Text("Escribe aquí") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !note, onClick = { note = false }, label = { Text("Tarea") })
                    FilterChip(selected = note, onClick = { note = true }, label = { Text("Nota") })
                }
            }
        },
        confirmButton = { TextButton({ onSave(text.trim(), note) }, enabled = text.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } }
    )
}
