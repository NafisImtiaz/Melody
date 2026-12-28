package com.melody.app.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "tracks",
    indices = [
        Index("album"),
        Index("artist"),
        Index("genre"),
        Index("uri", unique = true),
        Index(value = ["album", "albumArtist"]),
        Index(value = ["isFavourite"]),
        Index(value = ["dateAddedSec"]),
        Index(value = ["playCount"]),
        Index(value = ["lastPlayedAtMs"]),
        Index(value = ["title"]),
        Index(value = ["folderPath"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uri: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val discNumber: Int,
    val durationMs: Long,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val format: String,
    val folderPath: String,
    val albumArtUri: String?,
    val lrcPath: String? = null,
    val replayGainTrackDb: Float = 0f,
    val replayGainAlbumDb: Float = 0f,
    val cueStartMs: Long = 0L,
    val cueEndMs: Long = 0L,
    val isFavourite: Boolean = false,
    val favouriteOrder: Int = 0,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val dateAddedSec: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val fileSizeBytes: Long = 0L
) {
    val isHiRes: Boolean
        get() = bitDepth >= 24 || sampleRateHz > 48000
}

@Immutable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val coverArtUri: String? = null,
    val modifiedAtMs: Long = createdAtMs,
    val pinnedAtMs: Long = 0L
) {
    val isPinned: Boolean
        get() = pinnedAtMs > 0L

    companion object {
        const val MAX_PINNED_PLAYLISTS = 3
    }
}

@Immutable
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int
)

@Immutable
@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val bandsJson: String,
    val preAmpDb: Float = 0f,
    val crossfeedEnabled: Boolean = false,
    val crossfeedLevel: Float = 0.35f,
    val isBuiltIn: Boolean = false
)

@Immutable
@Entity(tableName = "saf_folders")
data class SafFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "excluded_folders")
data class ExcludedFolderEntity(
    @PrimaryKey val path: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class AlbumSummary(
    val album: String,
    val albumArtist: String,
    val year: Int,
    val trackCount: Int,
    val albumArtUri: String?
)

@Immutable
data class ArtistSummary(
    val artist: String,
    val albumCount: Int,
    val trackCount: Int,
    val albumArtUri: String?
)

@Immutable
data class GenreSummary(
    val genre: String,
    val trackCount: Int
)

@Immutable
data class PlaylistTrackCount(
    val playlistId: Long,
    val trackCount: Int
)
