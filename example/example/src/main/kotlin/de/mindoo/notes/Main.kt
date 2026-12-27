package de.mindoo.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The first argument is the directory for the notes. With another one the app can run twice, as two people. */
fun main(args: Array<String>) {
    val store = NoteStore(File(args.firstOrNull() ?: "${System.getProperty("user.home")}/.mindoodb-notes/team"))
    application {
        Window({ store.close(); exitApplication() }, title = "MindooDB Notes", state = rememberWindowState(size = DpSize(520.dp, 760.dp))) {
            App(store)
        }
    }
}

@Composable
fun App(store: NoteStore) {
    MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            when (val s = store.screen) {
                Screen.Loading -> Centered { CircularProgressIndicator() }
                Screen.Setup -> Setup(store)
                Screen.Locked -> Locked(store)
                is Screen.Waiting -> Waiting(store, s.code)
                Screen.Notes -> Notes(store)
            }
            store.problem?.let {
                AlertDialog({ store.problem = null }, { TextButton({ store.problem = null }) { Text("OK") } },
                    title = { Text("That did not work") }, text = { Text(it) })
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally, content)

@Composable
private fun PasswordField(value: String, change: (String) -> Unit, done: () -> Unit = {}) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { done() })

@Composable
private fun Setup(store: NoteStore) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    val isReady = name.isNotBlank() && password.isNotEmpty()
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp)) {
        Text("MindooDB Notes", style = MaterialTheme.typography.headlineLarge)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name and organization") }, placeholder = { Text("Anna Smith/Acme") }, singleLine = true)
        PasswordField(password, { password = it })
        Button({ store.create(name, password) }, Modifier.fillMaxWidth(), enabled = isReady) { Text("Start on this computer") }
        Text("Your notes stay on this computer, encrypted. No account, no server.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text("Invitation link") }, maxLines = 3)
        OutlinedButton({ store.join(link.trim(), name, password) }, Modifier.fillMaxWidth(), enabled = isReady && link.isNotBlank()) {
            Text("Ask to join")
        }
    }
}

@Composable
private fun Locked(store: NoteStore) {
    var password by remember { mutableStateOf("") }
    val open = { if (password.isNotEmpty()) store.unlock(password) }
    Centered {
        Text("MindooDB Notes", style = MaterialTheme.typography.headlineLarge)
        PasswordField(password, { password = it }, open)
        Button(open, Modifier.fillMaxWidth(), enabled = password.isNotEmpty()) { Text("Open") }
    }
}

@Composable
private fun Waiting(store: NoteStore, code: String) {
    LaunchedEffect(code) {
        while (true) {
            store.enter()
            delay(15_000)
        }
    }
    Centered {
        CircularProgressIndicator()
        Text("Waiting to be let in", style = MaterialTheme.typography.titleLarge)
        Text("Compare this code with your administrator:\n$code", textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Notes(store: NoteStore) {
    var new by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val add = {
        if (new.isNotBlank()) store.add(new.trim())
        new = ""
    }
    LaunchedEffect(Unit) {
        while (store.hasServer) {
            store.sync()
            delay(5000)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar({ Text("Notes") }, actions = {
                if (store.hasServer) TextButton({ scope.launch { store.sync() } }, enabled = !store.syncing) { Text("Sync") }
            })
        },
        bottomBar = { Text(store.status, Modifier.fillMaxWidth().padding(8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall) },
    ) { inner ->
        Column(Modifier.padding(inner).padding(horizontal = 16.dp)) {
            OutlinedTextField(store.search, store::find, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
            store.unapproved?.let {
                Text("Approve this device on your other one to see the notes. Its code is $it.", Modifier.padding(vertical = 12.dp))
            }
            store.devices.forEach { device ->
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                        Text("Is ${device.label} your device?", style = MaterialTheme.typography.titleMedium)
                        Text("Code ${device.code}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ store.decide(device, true) }) { Text("Approve") }
                            OutlinedButton({ store.decide(device, false) }) { Text("No") }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(new, { new = it }, Modifier.weight(1f), label = { Text("New note") }, singleLine = true, enabled = store.unapproved == null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() })
                TextButton(add, enabled = new.isNotBlank()) { Text("Add") }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(store.notes, { it.docId }) { note ->
                    ListItem(
                        { Text(note.fields.title, textDecoration = if (note.fields.done) TextDecoration.LineThrough else null) },
                        Modifier.animateItem().clickable { store.toggle(note) },
                        supportingContent = { Text(note.fields.author) },
                        leadingContent = { Checkbox(note.fields.done, { store.toggle(note) }) },
                        trailingContent = { TextButton({ store.delete(note) }) { Text("Delete") } },
                    )
                }
            }
        }
    }
}
