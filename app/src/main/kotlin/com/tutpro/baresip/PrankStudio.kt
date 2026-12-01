package com.tutpro.baresip

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Date

private val presets = mapOf(
    "Paket für den Gartenzwerg" to listOf("Guten Tag! Ist bei Ihnen ein Gartenzwerg zu Hause?", "Hier liegt ein Paket. Der Empfänger trägt laut Beschreibung eine rote Mütze.", "Dann frage ich beim Nachbarn. Danke fürs Mitspielen!"),
    "Fundbüro" to listOf("Schönen guten Tag vom Fundbüro. Vermissen Sie eine einzelne Schwimmflosse?", "Die zweite ist laut Zeugin noch im Schwimmbad unterwegs.", "Fall gelöst. Vielen Dank und einen schönen Tag!")
)

@Composable
internal fun PrankStudio(ctx: Context, dial: (String, String) -> Unit, canDial: () -> Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("PrankSim · Gesprächsstudio") }
    if (!open) return
    val prefs = remember { ctx.getSharedPreferences("pranksim", Context.MODE_PRIVATE) }
    var voices by remember { mutableStateOf(emptyList<String>()) }
    var notice by remember { mutableStateOf("") }
    val speech = remember { BoardVoice(ctx) { names, info -> voices = names; notice = info } }
    DisposableEffect(speech) { onDispose { speech.close() } }
    var voice by remember { mutableStateOf(prefs.getString("voice", "") ?: "") }
    var gain by remember { mutableFloatStateOf(prefs.getFloat("gain", .85f)) }
    var live by rememberSaveable { mutableStateOf(false) }
    var number by rememberSaveable { mutableStateOf("") }
    var sim by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var lines by rememberSaveable { mutableStateOf("") }
    var custom by remember { mutableStateOf(prefs.getString("scenes", "{}") ?: "{}") }
    val scenes = remember(custom) {
        presets.toMutableMap().apply {
            val stored = JSONObject(custom)
            stored.keys().forEach { k -> val a = stored.getJSONArray(k); put(k, List(a.length()) { a.getString(it) }) }
        }
    }
    var scene by rememberSaveable { mutableStateOf(prefs.getString("scene", presets.keys.first()) ?: presets.keys.first()) }
    var pool by remember { mutableStateOf(prefs.getStringSet("pool", emptySet()).orEmpty().toSet()) }
    var history by remember { mutableStateOf(prefs.getString("history", "[]") ?: "[]") }
    fun record(message: String) {
        val old = JSONArray(history)
        val updated = JSONArray().put(DateFormat.getDateTimeInstance().format(Date()) + " · " + message)
        for (i in 0 until minOf(49, old.length())) updated.put(old.getString(i))
        history = updated.toString()
        prefs.edit().putString("history", history).apply()
    }
    var active by remember { mutableStateOf<Call?>(null) }
    var connected by remember { mutableStateOf(false) }
    var dialing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            active = Call.calls().firstOrNull()
            connected = active?.let { it.status == "connected" && !it.held && !it.onhold } == true
            dialing = !canDial()
            delay(180)
        }
    }
    fun end() {
        speech.stop()
        if (live) active?.let { if (Call.ofCallp(it.callp) === it) Api.ua_hangup(it.ua.uap, it.callp, 0, "") }
        else { if (sim.isNotEmpty()) record("Simulation beendet · $sim"); sim = "" }
    }
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Gesprächsstudio", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = { open = false }) { Text("Zur Telefonie") }
                }
                Row {
                    FilterChip(selected = !live, enabled = !dialing, onClick = { speech.stop(); live = false }, label = { Text("Offline") })
                    Spacer(Modifier.width(10.dp))
                    FilterChip(selected = live, enabled = sim.isEmpty(), onClick = { speech.stop(); live = true }, label = { Text("SIP live") })
                }
                if (live) {
                    Text("Je Absender ein SIP-Konto mit vom Provider fest zugewiesener Rufnummer. Konten unter Telefonie → Konten einrichten. Gespräche ins Telefonnetz können kostenpflichtig sein.")
                    BaresipService.uas.value.forEach { ua ->
                        val id = ua.account.aor
                        Row {
                            Checkbox(checked = id in pool, onCheckedChange = {
                                pool = if (it) pool + id else pool - id
                                prefs.edit().putStringSet("pool", pool).apply()
                            })
                            Text(id, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                    OutlinedTextField(number, { number = it }, label = { Text("Zielrufnummer oder SIP-Adresse") }, singleLine = true)
                    Button(onClick = {
                        val available = BaresipService.uas.value.filter { it.account.aor in pool && Api.ua_isregistered(it.uap) }
                            .map { it.account.aor }.sorted()
                        val last = prefs.getString("last", "")
                        if (available.isEmpty()) notice = "Kein registriertes SIP-Konto im Pool."
                        else if (canDial()) {
                            val id = available[(available.indexOf(last) + 1) % available.size]
                            prefs.edit().putString("last", id).apply()
                            dial(number.trim(), id)
                        }
                    }, enabled = number.isNotBlank() && !dialing) { Text("Über Rufnummernpool anrufen") }
                    active?.let { Text((if (connected) "Verbunden" else "Anruf") + " · " + it.peerUri) }
                } else {
                    Text(if (sim.isEmpty()) "Lokale Hörprobe auf diesem Gerät." else "Simulierte Absendernummer · $sim")
                    Button(onClick = {
                        val rng = SecureRandom()
                        val previous = prefs.getString("simLast", "")
                        do { sim = "000" + (1..9).joinToString("") { rng.nextInt(10).toString() } } while (sim == previous)
                        prefs.edit().putString("simLast", sim).apply()
                        record("Simulation gestartet · $sim")
                    }, enabled = sim.isEmpty() && !dialing) { Text("Simulation starten") }
                }
                if (active != null && live || sim.isNotEmpty() && !live)
                    Button(onClick = { end() }) { Text("Gespräch beenden") }
                Text("Szenario", style = MaterialTheme.typography.titleLarge)
                scenes.keys.forEach { key ->
                    FilterChip(selected = scene == key, onClick = {
                        scene = key; prefs.edit().putString("scene", key).apply()
                    }, label = { Text(key) })
                }
                OutlinedButton(onClick = { editing = !editing }) { Text("Eigenes Szenario") }
                if (editing) {
                    OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") })
                    OutlinedTextField(lines, { lines = it.take(8000) }, label = { Text("Ein Satz pro Taste und Zeile") })
                    Button(onClick = {
                        val key = name.trim()
                        val phrases = lines.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (key in scenes || phrases.any { it.length > 500 }) notice = "Neuen Namen und höchstens 500 Zeichen je Taste verwenden."
                        else {
                            custom = JSONObject(custom).put(key, JSONArray(phrases)).toString()
                            scene = key; prefs.edit().putString("scenes", custom).putString("scene", key).apply()
                            editing = false; name = ""; lines = ""
                        }
                    }, enabled = name.isNotBlank() && lines.isNotBlank()) { Text("Speichern") }
                }
                Text("Deutsche Stimme", style = MaterialTheme.typography.titleMedium)
                var menu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { menu = true }, enabled = voices.isNotEmpty()) { Text(voice.takeIf { it in voices } ?: voices.firstOrNull() ?: "Keine Stimme verfügbar") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        voices.forEach { v -> DropdownMenuItem(text = { Text(v) }, onClick = {
                            voice = v; prefs.edit().putString("voice", v).apply(); menu = false
                        }) }
                    }
                }
                Text("Einspiellautstärke · " + (gain * 100).toInt() + " %")
                Slider(value = gain, onValueChange = { gain = it }, onValueChangeFinished = { prefs.edit().putFloat("gain", gain).apply() })
                scenes[scene].orEmpty().forEach { phrase ->
                    Button(onClick = {
                        if (!live || active?.let { Call.ofCallp(it.callp) === it && it.status == "connected" } == true)
                            speech.speak(phrase, voice, gain, if (live) active else null)
                    }, enabled = voices.isNotEmpty() && (if (live) connected else sim.isNotEmpty())) { Text(phrase) }
                }
                OutlinedButton(onClick = { speech.stop() }) { Text("Einspielung stoppen") }
                if (notice.isNotBlank()) Text(notice)
                Text("Simulationsverlauf", style = MaterialTheme.typography.titleMedium)
                val entries = JSONArray(history)
                for (i in 0 until entries.length()) Text(entries.getString(i))
            }
        }
    }
}
