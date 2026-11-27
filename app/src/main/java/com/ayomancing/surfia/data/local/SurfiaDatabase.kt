package com.ayomancing.surfia.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Surfia's local database. It is a cache of what the server has (Firestore stays the source of
 * record), so a schema change simply drops and refills it: no migrations to maintain.
 */
@Database(
    entities = [
        ChildEntity::class, RuleEntity::class, IncidentEntity::class, VisitEntity::class,
        AppUsageEntity::class, CacheOwnerEntity::class,
    ],
    // 2: page rules (RuleEntity.key, path) and the child devices' protection reports. The cache is rebuilt from the server on a version change.
    // 4: app usage, app rules (RuleEntity.kind, appName) and the app's name on incidents.
    // 5: per-child rules (RuleEntity.childId).
    version = 5,
    exportSchema = false,
)
abstract class SurfiaDatabase : RoomDatabase() {
    abstract fun familyDao(): FamilyDao

    companion object {
        private const val NAME = "surfia.db"

        /** The on-disk database of the real app. */
        fun onDisk(context: Context): SurfiaDatabase =
            Room.databaseBuilder(context.applicationContext, SurfiaDatabase::class.java, NAME)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        /** Demo mode: sample data must not outlive the process, so nothing is written to disk. */
        fun inMemory(context: Context): SurfiaDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, SurfiaDatabase::class.java).build()
    }
}
