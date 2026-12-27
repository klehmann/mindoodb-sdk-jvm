package de.mindoo.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.mindoo.mindoodb.Doc
import de.mindoo.mindoodb.MindooException
import de.mindoo.mindoodb.OwnDevice
import de.mindoo.mindoodb.Reach
import de.mindoo.mindoodb.Sort
import de.mindoo.mindoodb.Tenant
import de.mindoo.mindoodb.field
import de.mindoo.mindoodb.fieldsOf
import de.mindoo.mindoodb.observe
import java.io.File
import java.net.InetAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data class Note(val title: String = "", val done: Boolean = false, val author: String = "")

sealed interface Screen {
    data object Loading : Screen
    data object Setup : Screen
    /** There are notes, or a request to join, and the password is missing. */
    data object Locked : Screen
    data class Waiting(val code: String) : Screen
    data object Notes : Screen
}

/**
 * The notes on screen follow the database: whoever changes it, the query runs again. The password is typed at each start and
 * only kept in memory. An app of your own can have a random one in the keychain of the system instead.
 */
class NoteStore(private val dir: File) {
    var screen by mutableStateOf<Screen>(Screen.Loading)
        private set
    var notes by mutableStateOf<List<Doc<Note>>>(emptyList())
        private set
    var status by mutableStateOf("")
        private set
    var syncing by mutableStateOf(false)
        private set
    /** The code to compare, as long as another device of this person has to approve this one. */
    var unapproved by mutableStateOf<String?>(null)
        private set
    /** Other devices of this person that wait here. */
    var devices by mutableStateOf<List<OwnDevice>>(emptyList())
        private set
    var problem by mutableStateOf<String?>(null)
    var search by mutableStateOf("")
        private set
    val hasServer get() = tenant?.server != null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tenant: Tenant? = null
    private var list: Job? = null
    private var password = ""
    private var author = ""
    private val device = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("Computer")
    private val authorFile = File(dir.path + ".author")

    init {
        run({ screen = Screen.Setup }) {
            screen = if (Tenant.exists(dir) || Tenant.waitingCode(dir) != null) Screen.Locked else Screen.Setup
        }
    }

    fun unlock(typed: String) = start(typed, Screen.Locked) {
        author = authorFile.takeIf { it.exists() }?.readText().orEmpty()
        if (Tenant.exists(dir)) show(Tenant.open(dir, typed)) else screen = Screen.Waiting(Tenant.waitingCode(dir)!!)
    }
    fun create(name: String, typed: String) = start(typed, Screen.Setup) {
        show(Tenant.create(dir, "Notes", name, typed))
        remember(name)
    }
    fun join(link: String, name: String, typed: String) = start(typed, Screen.Setup) {
        screen = Screen.Waiting(Tenant.askToJoin(dir, link, name, typed, device))
        remember(name)
    }
    private fun remember(name: String) {
        author = name.substringBefore("/")
        authorFile.writeText(author)
    }
    private fun start(typed: String, before: Screen, f: suspend () -> Unit) {
        password = typed
        screen = Screen.Loading
        run({ screen = before }, f)
    }
    suspend fun enter() {
        try {
            Tenant.enter(dir, password)?.let { if (tenant == null) show(it) }
        } catch (e: MindooException) {
            problem = e.message
            screen = Screen.Locked
        }
    }
    private fun show(t: Tenant) {
        tenant = t
        screen = Screen.Notes
        checkDevices()
        follow()
        // So that it also works in a network without internet.
        if (hasServer) with { it.startDirect(device, Reach.NETWORK) }
    }

    fun find(text: String) {
        search = text
        follow()
    }
    private fun follow() {
        val found = if (search.isEmpty()) null else field("title") contains search
        val order = listOf(Sort.ascending("done"), Sort.ascending("title"))
        list?.cancel()
        list = with { it[DB].observe<Note>(found, order).collect { rows -> notes = rows } }
    }
    fun add(title: String) = with { it[DB].create(Note(title, author = author)) }
    fun toggle(note: Doc<Note>) = with { it[DB].update(note.docId, fieldsOf("done" to !note.fields.done)) }
    fun delete(note: Doc<Note>) = with { it[DB].delete(note.docId) }
    private fun checkDevices() = with {
        unapproved = if (it.isApproved()) null else it.deviceCode
        devices = it.waitingDevices()
    }
    fun decide(device: OwnDevice, approve: Boolean) = with {
        it.decide(device, approve)
        checkDevices()
    }

    suspend fun sync() {
        val t = tenant ?: return
        if (syncing) return
        syncing = true
        try {
            val r = t.sync(DB) { status = "${if (it.isSending) "Sending" else "Receiving"}, ${(it.fraction * 100).toInt()} %" }
            status = if (r.received + r.sent > 0u) "Received ${r.received}, sent ${r.sent}" else ""
            // New keys may show notes that were there already.
            if (unapproved != null) follow()
            checkDevices()
        } catch (e: MindooException) {
            syncNearby(t)
        } finally {
            syncing = false
        }
    }

    /** Without the server everything goes on, also with others who are here. */
    private suspend fun syncNearby(t: Tenant) {
        status = "Not synced"
        for (device in t.devices().filter { it.isNearby }) try {
            t.sync(DB, device = device)
            status = "Synced with ${device.label}"
        } catch (e: MindooException) {
            System.err.println("sync with ${device.label}: ${e.message}")
        }
    }

    private fun with(f: suspend (Tenant) -> Unit) = run { tenant?.let { f(it) } }
    private fun run(failed: () -> Unit = {}, f: suspend () -> Unit) = scope.launch {
        try {
            f()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.message
            failed()
        }
    }
    fun close() {
        scope.cancel()
        tenant?.close()
    }
    private companion object {
        const val DB = "notes"
    }
}
