package com.ddi.platform.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * §31.5 rules honored here:
 * - No destructive migration fallback, ever: it would delete
 *   `pending_operations` / `pending_evidence` and lose driver work.
 *   Every schema bump needs a tested Migration + exported schema (§32.6).
 * - Schema export is configured in app/build.gradle.kts (room.schemaLocation).
 *
 * Not yet wired (README "What remains"): SQLCipher-class encryption with a
 * Keystore-held key (§13.1). Until then this database must only hold
 * scaffold/preview data.
 */
@Database(
    entities = [
        CachedAssignmentEntity::class,
        PendingOperationEntity::class,
        PendingEvidenceEntity::class,
        TrackingBufferEntity::class,
        SyncStateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class DdiDatabase : RoomDatabase() {
    abstract fun cachedAssignmentDao(): CachedAssignmentDao
    abstract fun pendingOperationDao(): PendingOperationDao
    abstract fun pendingEvidenceDao(): PendingEvidenceDao
    abstract fun trackingBufferDao(): TrackingBufferDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        fun create(context: Context): DdiDatabase =
            Room.databaseBuilder(context.applicationContext, DdiDatabase::class.java, "ddi.db")
                // Deliberately no fallbackToDestructiveMigration() — see class doc.
                .build()
    }
}
