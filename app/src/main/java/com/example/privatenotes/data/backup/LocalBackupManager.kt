package com.example.privatenotes.data.backup

import com.example.privatenotes.data.repository.TimeSource
import kotlinx.coroutines.CancellationException

data class LocalBackupResult(
    val fileName: String,
    val encrypted: Boolean,
    val sizeBytes: Long,
)

/**
 * One local backup run (§9.2).
 *
 * The sequence is: snapshot, serialise, optionally encrypt, write, read back and compare,
 * then and only then record success. Old files are pruned afterwards and only beyond the
 * retention window; the newest backup is never deleted to make room for itself.
 */
class LocalBackupManager(
    private val archive: BackupArchiveService,
    private val directory: BackupDirectory,
    private val statusStore: BackupStatusStore,
    private val timeSource: TimeSource,
    /**
     * How many files to keep. A provider rather than a value: the user can change it in settings,
     * and 0 means "keep every backup" - the notes are all in each file either way.
     */
    private val retention: () -> Int = { statusStore.status.value.localRetention },
    /** Fixed count for tests, which should not have to reach into the store. */
    private val fixedRetention: Int? = null,
) {

    fun isConfigured(): Boolean = directory.isConfigured()

    suspend fun backup(password: CharArray? = null): LocalBackupResult {
        if (!directory.isConfigured()) {
            password?.fill('\u0000')
            throw BackupException(BackupErrorKind.NOT_CONFIGURED, "No local backup directory is configured")
        }
        try {
            archive.prepare(password).use { archived ->
            val stored = directory.writeBackupFile(
                baseName = archived.fileName,
                mimeType = if (archived.encrypted || archived.fileName.endsWith(".pns")) MIME_ENCRYPTED else MIME_PLAINTEXT,
                file = archived.file,
            )
            statusStore.markLocalSuccess(timeSource.nowMillis())
            pruneOldBackups(stored.name)
            return LocalBackupResult(
                fileName = stored.name,
                encrypted = archived.encrypted,
                sizeBytes = stored.sizeBytes,
            )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            statusStore.markLocalFailure(e.kind, timeSource.nowMillis(), e.detail ?: e.message)
            throw e
        } catch (e: Exception) {
            statusStore.markLocalFailure(BackupErrorKind.UNKNOWN, timeSource.nowMillis(), e.message)
            throw BackupException(BackupErrorKind.UNKNOWN, "Local backup failed", e)
        } finally {
            password?.fill('\u0000')
        }
    }

    /**
     * Retention failure must not turn a successful, verified backup into a failure. The new
     * file may sort below older names within the same second due to the random suffix.
     */
    private suspend fun pruneOldBackups(justWritten: String) {
        try {
            val keep = fixedRetention ?: retention()
            if (keep <= 0) return // 0 = keep every backup file
            backupsToPrune(directory.listBackupFiles(), justWritten, keep).forEach { directory.delete(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Retention failure must not turn a successful, verified backup into a failure.
        }
    }

    companion object {
        /** 30 daily files is a month of history; 0 keeps every file. */
        const val DEFAULT_RETENTION = BackupStatus.DEFAULT_LOCAL_RETENTION

        private const val MIME_PLAINTEXT = "application/json"
        private const val MIME_ENCRYPTED = "application/octet-stream"
    }
}

internal fun backupsToPrune(
    files: List<BackupDirectoryEntry>,
    justWritten: String,
    keep: Int,
): List<BackupDirectoryEntry> {
    // A provider may take time to show the verified file. Defer cleanup in that case.
    if (keep <= 0 || files.none { it.name == justWritten }) return emptyList()
    return files.filterNot { it.name == justWritten || it.name.startsWith("private-notes-media-") }
        .sortedByDescending { it.name }
        .drop(keep - 1)
}
