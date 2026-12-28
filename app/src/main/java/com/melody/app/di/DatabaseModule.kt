package com.melody.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.melody.app.BuildConfig
import com.melody.app.data.db.MelodyDao
import com.melody.app.data.db.MelodyDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_album_albumArtist` ON `tracks` (`album`, `albumArtist`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_isFavourite` ON `tracks` (`isFavourite`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_dateAddedSec` ON `tracks` (`dateAddedSec`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_playCount` ON `tracks` (`playCount`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_lastPlayedAtMs` ON `tracks` (`lastPlayedAtMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_title` ON `tracks` (`title`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_folderPath` ON `tracks` (`folderPath`)")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tracks` ADD COLUMN `favouriteOrder` INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `playlists` ADD COLUMN `modifiedAtMs` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE `playlists` SET `modifiedAtMs` = `createdAtMs` WHERE `modifiedAtMs` = 0")
            db.execSQL("ALTER TABLE `playlists` ADD COLUMN `pinnedAtMs` INTEGER NOT NULL DEFAULT 0")
        }
    }

    internal val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN dateModifiedSec INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE tracks ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Provides
    @Singleton
    fun provideMelodyDatabase(@ApplicationContext context: Context): MelodyDatabase {
        return Room.databaseBuilder(
            context,
            MelodyDatabase::class.java,
            "melody_library.db"
        ).addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
            .fallbackToDestructiveMigrationFrom(1, 2, 3)
            .apply {
                if (BuildConfig.DEBUG) {
                    fallbackToDestructiveMigration()
                }
            }
            .build()
    }

    @Provides
    fun provideMelodyDao(database: MelodyDatabase): MelodyDao = database.melodyDao()
}
