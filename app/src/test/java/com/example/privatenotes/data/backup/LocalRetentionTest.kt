package com.example.privatenotes.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.privatenotes.data.local.AppDatabase
import com.example.privatenotes.data.repository.TimeSource
import com.example.privatenotes.security.FakeSecretCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The retention setting: how many backup files to keep, with 0 meaning "keep every one".
 *
 * Each backup already contains every note - the snapshot reads allNotes() - so this is about the
 * number of history files on disk, never about how many notes a backup carries.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalRetentionTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var statusStore: BackupStatusStore
    private lateinit var directory: FakeBackupDirectory
    private lateinit var manager: LocalBackupManager
    private val now = 1_730_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(BackupStatusStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        statusStore = BackupStatusStore(context, FakeSecretCipher())
        statusStore.setLocalDirectory("content://test/tree", "Backups")
        directory = FakeBackupDirectory()
        val archive = BackupArchiveService(
            snapshotReader = BackupSnapshotReader(database, TimeSource { now }),
            json = BackupJson(),
            appVersionProvider = AppVersionProvider(context),
        )
        manager = LocalBackupManager(archive, directory, statusStore, TimeSource { now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun keepsEveryFileWhenRetentionIsZero() = runBlocking {
        statusStore.setLocalRetention(0)
        repeat(5) { manager.backup() }
        assertEquals("0 means unlimited history", 5, directory.files.size)
    }

    @Test
    fun keepsTheConfiguredNumberOfFiles() = runBlocking {
        statusStore.setLocalRetention(3)
        repeat(6) { manager.backup() }
        assertEquals("only the newest 3 files remain", 3, directory.files.size)
        assertTrue("the newest file is never pruned", directory.files.isNotEmpty())
    }

    @Test
    fun protectsManualExportAndJustVerifiedFile() = runBlocking {
        val manual = "private-notes-media-123.pnm"
        directory.files[manual] = byteArrayOf(1)
        directory.files["private-notes-20990101T000000Z-ffffff.pns"] = byteArrayOf(2)
        statusStore.setLocalRetention(1)
        repeat(3) {
            val written = manager.backup()
            assertEquals(setOf(manual, written.fileName), directory.files.keys)
        }
    }

    @Test
    fun defaultIsThirtyAndClampsNegative() {
        assertEquals(30, statusStore.status.value.localRetention)
        statusStore.setLocalRetention(90)
        assertEquals(90, statusStore.status.value.localRetention)
        statusStore.setLocalRetention(-5)
        assertEquals("negative values clamp to 0 (keep all)", 0, statusStore.status.value.localRetention)
    }
}

class BackupRetentionPolicyTest {
    private fun entry(name: String) = BackupDirectoryEntry(name, name, 1, 0)
    private val newest = entry("private-notes-20261223T000000Z-000000.pns")
    private val earlier = entry("private-notes-20261223T000000Z-ffffff.pns")
    private val manual = entry("private-notes-media-123.pnm")
    private val files = listOf(earlier, manual, newest)

    @Test fun sameSecondAndManualExports() {
        assertEquals(listOf(earlier), backupsToPrune(files, newest.name, 1))
        assertTrue(backupsToPrune(files, newest.name, 2).isEmpty())
    }

    @Test fun noCleanupForUnlimitedOrStaleListing() {
        assertTrue(backupsToPrune(files, newest.name, 0).isEmpty())
        assertTrue(backupsToPrune(files, "missing", 1).isEmpty())
    }
}
