package com.athathin.plandeck

import com.athathin.plandeck.updates.UpdateColors
import com.athathin.plandeck.updates.Look
import com.athathin.plandeck.updates.Updates
import com.athathin.plandeck.updates.UpdatesHost
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.athathin.plandeck.data.Ics
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.ui.PairDialog
import com.athathin.plandeck.ui.Pd
import com.athathin.plandeck.ui.PlanDeckTheme
import com.athathin.plandeck.ui.PlanScreen
import com.athathin.plandeck.ui.newEvent
import com.athathin.plandeck.ui.newTask
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.time.LocalDate

class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var contactsAnswer: ((Boolean) -> Unit)? = null
    private val askContactsLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { contactsAnswer?.invoke(it); contactsAnswer = null }
    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.spoken = it }
    }
    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        runCatching { contentResolver.openOutputStream(uri, "wt")?.use { it.write(vm.backupText().toByteArray()) } }
            .onSuccess { vm.message = "Backup saved." }.onFailure { vm.message = "Couldn't save the backup: ${it.message}" }
    }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            ?.let { vm.restore(it) } ?: run { vm.message = "Couldn't read that file." }
    }
    private val openCalendar = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull().orEmpty()
        val zip = name.endsWith(".zip", true) || contentResolver.getType(uri)?.contains("zip") == true
        runCatching { contentResolver.openInputStream(uri)?.use { Ics.read(it, zip) } }.getOrNull()
            ?.let { vm.importCalendar(it) } ?: run { vm.message = "That isn't a calendar file PlanDeck can read." }
    }

    fun askContacts(answer: (Boolean) -> Unit) {
        contactsAnswer = answer
        askContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
    }

    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say it, like \"dentist tomorrow at 3pm\"")
        runCatching { speech.launch(intent) }.onFailure { vm.message = "Speech input isn't available on this phone." }
    }

    fun exportBackup() = saveBackup.launch("PlanDeck backup ${LocalDate.now()}.json")
    fun importBackup() = openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
    fun importCalendar() = openCalendar.launch(arrayOf("text/calendar", "application/zip", "application/x-zip-compressed", "application/octet-stream"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // (reopened from the recent apps, the old intent comes again: it was handled then)
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handle(intent)
        Look.init(this)
        Updates.init(this, "PlanDeck", selfUpdate = true) { UpdateColors(Pd.Background, Pd.Panel, Pd.Line, Pd.Text, Pd.Muted, Pd.Accent) }
        setContent {
            PlanDeckTheme {
                UpdatesHost()
                Box(Modifier.fillMaxSize().background(Pd.Background)) {
                    PlanScreen(vm)
                    if (vm.showPairing) PairDialog(vm, onScan = ::scan)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.start()
        Alarms.check(this)
        Widgets.draw(this)
        askForNotificationsOnce()
    }

    override fun onStop() {
        vm.stop()
        super.onStop()
    }

    /** Reminders need notifications: asked once (Settings shows it when they are off). */
    private fun askForNotificationsOnce() {
        val repo = Repo.get(this)
        if (repo.notificationsAsked || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        repo.notificationsAsked = true
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun requestNotifications() {
        val refused = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||   // (older Android has no question to ask)
            (!shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) && Repo.get(this).notificationsAsked && !Alarms.canNotify(this))
        if (refused) openNotificationSettings() else askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun openNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    /** A plandeck://pair link, or a widget or notification asking for a page, a new item or a task. */
    private fun handle(intent: Intent?) {
        intent ?: return
        val data = intent.data
        // shared text (from another app): Quick add with it
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            vm.quickAdd = listOfNotNull(subject?.takeIf { it.isNotBlank() && !shared.startsWith(it) }, shared).joinToString("\n").trim()
            intent.action = null
            return
        }
        if (data?.scheme == "plandeck") {
            vm.pairWithLink(data.toString())
            return
        }
        // what is open is kept before something else takes its place
        if (intent.hasExtra(EXTRA_ADD) || intent.hasExtra(EXTRA_OPEN)) {
            vm.saveOpenEditor?.invoke()
            vm.editing = null
            vm.quickAdd = null
            vm.showSearch = false
            vm.showSettings = false
        }
        when (intent.getStringExtra(EXTRA_PAGE)) {
            "today" -> vm.page = Page.Today
            "calendar" -> vm.page = Page.Calendar
            "tasks" -> vm.page = Page.Tasks
            "notes" -> vm.page = Page.Notes
        }
        val plan = vm.plan.value
        when (intent.getStringExtra(EXTRA_ADD)) {
            "task" -> vm.editing = Editing.Task(newTask(plan, null), isNew = true)
            "event" -> vm.editing = Editing.Event(newEvent(LocalDate.now()), isNew = true)
            "note" -> vm.editing = Editing.NoteText(Note(), isNew = true)
            "quick" -> vm.quickAdd = ""
            "speak" -> { vm.quickAdd = ""; listen() }
            "search" -> vm.showSearch = true
        }
        intent.getStringExtra(EXTRA_OPEN)?.let { id ->
            plan.tasks.firstOrNull { it.id == id }?.let { vm.editing = Editing.Task(it, isNew = false) }
            plan.notes.firstOrNull { it.id == id }?.let { vm.page = Page.Notes; vm.editing = Editing.NoteText(it, isNew = false) }
        }
        intent.removeExtra(EXTRA_ADD)
        intent.removeExtra(EXTRA_OPEN)
    }

    /** Play services' QR scanner: no camera permission needed, it runs in Play services. */
    private fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(this, options).startScan()
            .addOnSuccessListener { vm.pairWithLink(it.rawValue) }
            .addOnFailureListener { vm.pairError = "The QR scanner isn't available on this phone. Type the code instead." }
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val EXTRA_ADD = "add"
        const val EXTRA_OPEN = "open"
    }
}
