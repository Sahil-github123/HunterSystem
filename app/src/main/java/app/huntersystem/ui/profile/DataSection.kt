package app.huntersystem.ui.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.BackupFile
import app.huntersystem.data.ImportCheck
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.Retention
import app.huntersystem.ui.calendar.longDate
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

class DataViewModel(private val c: AppContainer) : ViewModel() {
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var pendingImport by mutableStateOf<BackupFile?>(null)
    var confirmDelete by mutableStateOf(false)

    val summaryWeeks: StateFlow<Int> = c.data.weeklySummaries.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val cutoff: Long get() = c.data.detailCutoff()

    private fun job(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                message = "Something went wrong: ${e.message ?: e::class.simpleName}. Nothing was changed."
            } finally {
                busy = false
            }
        }
    }

    /** Writes a backup into the app's cache and opens the Android share sheet with it. */
    fun share(context: Context) = job {
        val text = c.data.exportJson()
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "backup").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            File(dir, fileName()).apply { writeText(text) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.backup", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Hunter System backup")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Save or send backup"))
        message = "Backup ready (${text.length / 1024 + 1} KB). Pick where to keep it."
    }

    /** Writes a backup to a file the user picked in the system "Save as" screen. */
    fun saveTo(context: Context, uri: Uri) = job {
        val text = c.data.exportJson()
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                ?: error("couldn't open the file")
        }
        message = "Backup saved (${text.length / 1024 + 1} KB)."
    }

    /** Reads and checks the picked file. Nothing changes until the user confirms. */
    fun read(context: Context, uri: Uri) = job {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        } ?: error("couldn't open the file")
        when (val check = c.data.check(text)) {
            is ImportCheck.Invalid -> message = check.reason
            is ImportCheck.Ready -> pendingImport = check.backup
        }
    }

    fun confirmImport(onDone: () -> Unit) {
        val backup = pendingImport ?: return
        pendingImport = null
        job {
            c.data.replaceWith(backup)
            c.data.rollUpOld()
            message = "Backup restored."
            onDone()
        }
    }

    fun deleteAll(onDone: () -> Unit) {
        confirmDelete = false
        job {
            c.data.deleteEverything()
            c.ranks.removeAllPhotos()
            onDone()
        }
    }

    companion object {
        fun fileName() = "hunter-backup-${LocalDate.now()}.json"
    }
}

/** Profile → Your data: backup, restore, delete. [onReset] gets whether a profile exists afterwards. */
@Composable
fun DataPanel(onReset: (hasProfile: Boolean) -> Unit) {
    val vm = hunterViewModel { DataViewModel(it) }
    val context = LocalContext.current
    val weeks by vm.summaryWeeks.collectAsStateWithLifecycle()

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.saveTo(context, uri)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.read(context, uri)
    }

    SystemPanel(title = "Your data", accent = HunterColors.Water) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "A backup is one small file with everything: profile, workouts and trackers. Keep it somewhere safe " +
                    "(Google Drive, Files, or send it to yourself). Restore it on a new phone with Import.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Full detail is kept for ${Retention.KEEP_DETAIL_MONTHS} months. Days before ${longDate(vm.cutoff)} are kept as " +
                    "weekly totals" + (if (weeks > 0) " ($weeks weeks so far)." else " (none yet)."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.share(context) }, enabled = !vm.busy, modifier = Modifier.weight(1f)) { Text("Share backup") }
                OutlinedButton(onClick = { saveLauncher.launch(DataViewModel.fileName()) }, enabled = !vm.busy, modifier = Modifier.weight(1f)) {
                    Text("Save to file")
                }
            }
            OutlinedButton(onClick = { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
                Text("Import backup…")
            }
            OutlinedButton(
                onClick = { vm.confirmDelete = true },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Delete all data") }
            vm.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = HunterColors.Water) }
        }
    }

    vm.pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = { vm.pendingImport = null },
            title = { Text("Replace everything?") },
            text = {
                Text(
                    backup.describe() + "\n\nEverything currently on this phone will be replaced by this backup. " +
                        "Export a backup first if you want to keep today's data.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.confirmImport { onReset(true) } }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { vm.pendingImport = null }) { Text("Cancel") } },
        )
    }

    if (vm.confirmDelete) {
        AlertDialog(
            onDismissRequest = { vm.confirmDelete = false },
            title = { Text("Delete all data?") },
            text = {
                Text(
                    "This deletes your profile, every workout and all tracker logs from this phone (today is " +
                        "${longDate(WorkoutRepository.today())}). It cannot be undone. Export a backup first if unsure.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteAll { onReset(false) } }) {
                    Text("Delete everything", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { vm.confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** "Restore from a backup" for the first screen of onboarding: pick a file, confirm, done. */
@Composable
fun RestoreFromBackup(onRestored: () -> Unit) {
    val vm = hunterViewModel(key = "restore") { DataViewModel(it) }
    val context = LocalContext.current
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.read(context, uri)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            enabled = !vm.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Restore from a backup file") }
        Text(
            "Have a backup from Profile → Data? Restore it here instead of setting up again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        vm.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = HunterColors.Water) }
    }
    vm.pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = { vm.pendingImport = null },
            title = { Text("Restore this backup?") },
            text = { Text(backup.describe()) },
            confirmButton = { TextButton(onClick = { vm.confirmImport(onRestored) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { vm.pendingImport = null }) { Text("Cancel") } },
        )
    }
}
