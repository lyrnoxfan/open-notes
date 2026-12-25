package com.example.privatenotes.data.backup

import android.net.Uri
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

data class ImportOutcome(
    val report: MergeReport,
    val safetyBackupFileName: String?,
)

/**
 * Import orchestration (§9.5).
 *
 * Legacy JSON is staged and validated before the safety backup. Streaming archives are
 * verified inside the restore transaction after the safety backup and roll back on failure.
 *
 * The safety backup is encrypted with the import password when one was given: the user who
 * just typed a password for a backup has said what they think a full copy of their notes
 * should look like on disk, and a silent plaintext copy would break that.
 */
class BackupImporter(
    private val source: BackupDocumentSource,
    private val merger: BackupMerger,
    private val localBackupManager: LocalBackupManager,
    private val streamingProvider: (() -> StreamingMediaArchive)? = null,
    private val stagingDirectory: File = File(checkNotNull(System.getProperty("java.io.tmpdir"))),
) {

    suspend fun import(uri: Uri, password: CharArray?): ImportOutcome = source.open(uri).buffered().use { input ->
        // A remote SAF provider may not support reopening the same document. Probe and
        // consume the same stream, even when the underlying descriptor is a pipe.
        val head = ByteArray(8)
        input.mark(head.size)
        var at = 0
        while (at < head.size) {
            val count = input.read(head, at, head.size - at)
            if (count <= 0) break
            at += count
        }
        input.reset()
        val staged = if (StreamingMediaArchive.isArchive(head)) null else {
            stageLegacy(input, BackupCrypto.isEncrypted(head), password)
        }
        staged.use {
            val safetyBackup = createSafetyBackup(password)
            val report = try {
                if (staged != null) {
                    merger.mergeStaged(staged)
                } else {
                    val service = streamingProvider?.invoke()
                        ?: throw BackupException(BackupErrorKind.INVALID_FORMAT, "流式备份恢复不可用")
                    service.restore(input, password ?: charArrayOf())
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: BackupException) {
                throw failure
            } catch (failure: javax.crypto.AEADBadTagException) {
                throw BackupException(BackupErrorKind.WRONG_PASSWORD_OR_CORRUPT, "密码错误或备份已损坏", failure)
            } catch (failure: Exception) {
                throw BackupException(BackupErrorKind.STORAGE, "Import failed and was rolled back", failure)
            }
            ImportOutcome(report, safetyBackup)
        }
    }

    private fun stageLegacy(input: InputStream, encrypted: Boolean, password: CharArray?): LegacyJsonMediaStager.StagedDocument {
        if (!stagingDirectory.isDirectory && !stagingDirectory.mkdirs()) {
            throw BackupException(BackupErrorKind.STORAGE, "Could not create temporary import storage")
        }
        if (!encrypted) return stageJson(input)
        val secret = password ?: throw BackupException(BackupErrorKind.INVALID_FORMAT, "A password is required for an encrypted backup")
        val temp = File.createTempFile("legacy-pnb-", ".json", stagingDirectory)
        try {
            BackupCrypto.decryptToTemporaryFile(input, secret, temp)
            return FileInputStream(temp).use { stageJson(it) }
        } finally {
            temp.delete()
        }
    }

    private fun stageJson(input: InputStream) = try {
        LegacyJsonMediaStager().stage(input, BackupJson(), stagingDirectory)
    } catch (failure: CancellationException) {
        throw failure
    } catch (failure: BackupException) {
        throw failure
    } catch (failure: IllegalStateException) {
        throw BackupException(BackupErrorKind.INVALID_FORMAT, "Backup JSON is malformed", failure)
    } catch (failure: IllegalArgumentException) {
        // Includes kotlinx.serialization.SerializationException.
        throw BackupException(BackupErrorKind.INVALID_FORMAT, "Backup JSON is malformed", failure)
    }

    private suspend fun createSafetyBackup(password: CharArray?): String? {
        if (!localBackupManager.isConfigured()) return null
        return try {
            // The manager zeroes the array it is handed; keep the caller's password intact.
            localBackupManager.backup(password?.copyOf()).fileName
        } catch (e: BackupException) {
            throw BackupException(
                BackupErrorKind.SAFETY_BACKUP_FAILED,
                "Import was cancelled because the pre-import safety backup failed",
                e,
                detail = e.detail ?: e.message,
            )
        }
    }

    /** Used by the settings screen to decide whether to prompt for a password. */
    suspend fun inspect(uri: Uri): BackupDocumentInfo = source.inspect(uri)
}
