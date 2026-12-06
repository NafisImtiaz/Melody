package com.melody.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        EqPresetEntity::class,
        SafFolderEntity::class,
        ExcludedFolderEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class MelodyDatabase : RoomDatabase() {
    abstract fun melodyDao(): MelodyDao
}
