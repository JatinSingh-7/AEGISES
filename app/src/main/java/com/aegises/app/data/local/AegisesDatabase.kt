package com.aegises.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aegises.app.core.security.KeystorePassphraseManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        ScanRecordEntity::class,
        TrustedSenderEntity::class,
        AppAuditEntity::class,
        PermissionChangeEntity::class,
        BehaviourEventEntity::class,
        ContactedDomainEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AegisesDatabase : RoomDatabase() {
    abstract fun scanRecordDao(): ScanRecordDao
    abstract fun trustedSenderDao(): TrustedSenderDao
    abstract fun appAuditDao(): AppAuditDao
    abstract fun permissionChangeDao(): PermissionChangeDao
    abstract fun behaviourEventDao(): BehaviourEventDao
    abstract fun contactedDomainDao(): ContactedDomainDao

    companion object {
        const val DB_NAME = "aegises_encrypted.db"

        /**
         * Explicit non-destructive Room migration from schema v1 to v2:
         * Adds `isSimulated` column and index to `scan_records` so existing user history
         * is preserved intact with `isSimulated = 0`.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scan_records ADD COLUMN isSimulated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_scan_records_source ON scan_records(source)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_scan_records_isSimulated ON scan_records(isSimulated)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun createEncrypted(
            context: Context,
            passphraseManager: KeystorePassphraseManager,
        ): AegisesDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = passphraseManager.getOrCreateDatabasePassphrase()
            val factory = SupportOpenHelperFactory(passphrase)
            val db = Room.databaseBuilder(
                context.applicationContext,
                AegisesDatabase::class.java,
                DB_NAME,
            )
                .openHelperFactory(factory)
                .addMigrations(*ALL_MIGRATIONS)
                .build()
            passphrase.fill(0)
            return db
        }
    }
}
