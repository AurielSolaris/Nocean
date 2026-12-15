package app.auriel.nocean.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val WORK = "nocean-automatic-backups"

fun scheduleBackups(context: Context, enabled: Boolean, hours: Int) {
    val manager = WorkManager.getInstance(context)
    if (!enabled) {
        manager.cancelUniqueWork(WORK)
        return
    }
    val request = PeriodicWorkRequestBuilder<BackupWorker>(hours.toLong(), TimeUnit.HOURS).build()
    manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
}

// Only rotate archives recorded by this installation for this particular folder.
internal fun expiredBackups(history: List<String>, keep: Int) = history.dropLast(keep.coerceAtLeast(1))

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences("backups", Context.MODE_PRIVATE)
        val folder = prefs.getString("folder", null) ?: return@withContext Result.success()
        fun enabled() = prefs.getBoolean("enabled", false) && prefs.getString("folder", null) == folder
        if (!enabled()) return@withContext Result.success()
        val resolver = applicationContext.contentResolver
        val tree = Uri.parse(folder)
        val repo = NoteRepository.get(applicationContext)
        try {
            repo.loaded.first { it }
            if (!enabled()) return@withContext Result.success()
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = "nocean-auto-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.zip"
            val target = checkNotNull(DocumentsContract.createDocument(resolver, root, "application/zip", name))
            try {
                checkNotNull(resolver.openOutputStream(target)).use { ZipBackup.export(repo, it) }
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, target) }
                throw e
            }

            val key = "history:$folder"
            val history = prefs.getString(key, null)?.lines().orEmpty().toMutableList()
            history.add(target.toString())
            var cleanupFailed = false
            prefs.edit().putString(key, history.joinToString("\n")).apply()
            for (old in expiredBackups(history, prefs.getInt("keep", 5))) {
                if (!enabled()) break
                try {
                    if (DocumentsContract.deleteDocument(resolver, Uri.parse(old))) history.remove(old)
                    else cleanupFailed = true
                } catch (_: java.io.FileNotFoundException) {
                    history.remove(old)
                } catch (_: Exception) {
                    cleanupFailed = true
                }
            }
            prefs.edit().putString(key, history.joinToString("\n")).apply()
            if (enabled()) prefs.edit().putLong("lastBackup", System.currentTimeMillis())
                .putString("error", if (cleanupFailed) "Some older backups could not be removed." else null).apply()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (enabled()) prefs.edit().putString("error", "Backup failed. Check storage and folder access.").apply()
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
