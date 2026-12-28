package com.melody.app.data.scanner

import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.common.truth.Truth.assertThat
import com.melody.app.data.db.TrackEntity
import com.melody.app.di.DatabaseModule
import org.junit.Test
import java.lang.reflect.Proxy

class IncrementalScanAndMigrationTest {

    private fun baseTrack(
        dateModifiedSec: Long = 1_700_000_000L,
        fileSizeBytes: Long = 34_567_890L,
        sampleRateHz: Int = 96_000,
        cueEndMs: Long = 0L,
        folderPath: String = "/storage/emulated/0/Music/Album",
        albumArtUri: String? = "melody-art://track?uri=content%3A%2F%2Fmedia%2F1&prio=EMBEDDED_FIRST",
        lrcPath: String? = "/storage/emulated/0/Music/Album/song.lrc"
    ): TrackEntity = TrackEntity(
        id = 42L,
        uri = "content://media/external/audio/media/1",
        title = "Song",
        artist = "Artist",
        albumArtist = "Artist",
        album = "Album",
        genre = "Rock",
        year = 2024,
        trackNumber = 1,
        discNumber = 1,
        durationMs = 240_000L,
        sampleRateHz = sampleRateHz,
        bitDepth = 24,
        bitrateKbps = 2304,
        format = "FLAC",
        folderPath = folderPath,
        albumArtUri = albumArtUri,
        lrcPath = lrcPath,
        cueStartMs = 0L,
        cueEndMs = cueEndMs,
        dateAddedSec = 1_699_000_000L,
        dateModifiedSec = dateModifiedSec,
        fileSizeBytes = fileSizeBytes
    )

    @Test
    fun canReuseExistingTrack_returnsTrueWhenFingerprintArtAndLrcMatch() {
        val existing = baseTrack()

        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isTrue()

        // User-saved /lyrics/track_ lrcPath stays reusable even when no sidecar .lrc exists
        val withUserLyrics = existing.copy(lrcPath = "/data/user/0/com.melody.app/files/lyrics/track_42.lrc")
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = withUserLyrics,
                forceFullScan = false,
                rowDateModifiedSec = withUserLyrics.dateModifiedSec,
                rowFileSizeBytes = withUserLyrics.fileSizeBytes,
                expectedFolderPath = withUserLyrics.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = withUserLyrics.albumArtUri,
                expectedSidecarLrcPath = null
            )
        ).isTrue()
    }

    @Test
    fun canReuseExistingTrack_returnsFalseOnChangedFingerprintMigratedRowForceFullOrCue() {
        val existing = baseTrack()

        // Missing existing track
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = null,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // dateModifiedSec changed
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec + 1L,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // fileSizeBytes changed
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes + 128L,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // Migrated v7 row with dateModifiedSec == 0L or fileSizeBytes == 0L
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing.copy(dateModifiedSec = 0L),
                forceFullScan = false,
                rowDateModifiedSec = 0L,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing.copy(fileSizeBytes = 0L),
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = 0L,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // forceFullScan == true
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = true,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // CUE-split track (cueEndMs > 0L)
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing.copy(cueEndMs = 120_000L),
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // Unprobed sampleRateHz == 0
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing.copy(sampleRateHz = 0),
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // Excluded folder or changed folder path
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = true,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = "/storage/emulated/0/Music/Moved",
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // Album art URI changed (e.g., new cover.jpg or changed priority)
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = "melody-art://track?uri=content%3A%2F%2Fmedia%2F1&folder=file%3A%2F%2Fcover.jpg&prio=FOLDER_FIRST",
                expectedSidecarLrcPath = existing.lrcPath
            )
        ).isFalse()

        // Sidecar .lrc added or removed
        assertThat(
            MediaScanner.canReuseExistingTrack(
                existing = existing,
                forceFullScan = false,
                rowDateModifiedSec = existing.dateModifiedSec,
                rowFileSizeBytes = existing.fileSizeBytes,
                expectedFolderPath = existing.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = existing.albumArtUri,
                expectedSidecarLrcPath = null
            )
        ).isFalse()
    }

    @Test
    fun migration7To8_addsFingerprintColumnsMatchingTrackEntity() {
        val migration = DatabaseModule.MIGRATION_7_8
        assertThat(migration.startVersion).isEqualTo(7)
        assertThat(migration.endVersion).isEqualTo(8)

        val executedSql = mutableListOf<String>()
        val recordingDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
                return@newProxyInstance null
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        migration.migrate(recordingDb)

        assertThat(executedSql).containsExactly(
            "ALTER TABLE tracks ADD COLUMN dateModifiedSec INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE tracks ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0"
        ).inOrder()

        // Verify TrackEntity defaults match the migration's DEFAULT 0
        val defaultTrack = TrackEntity(
            uri = "content://media/external/audio/media/99",
            title = "Default",
            artist = "Artist",
            albumArtist = "Artist",
            album = "Album",
            genre = "Genre",
            year = 2024,
            trackNumber = 1,
            discNumber = 1,
            durationMs = 1000L,
            sampleRateHz = 44100,
            bitDepth = 16,
            bitrateKbps = 320,
            format = "MP3",
            folderPath = "/Music",
            albumArtUri = null
        )
        assertThat(defaultTrack.dateModifiedSec).isEqualTo(0L)
        assertThat(defaultTrack.fileSizeBytes).isEqualTo(0L)
    }
}
