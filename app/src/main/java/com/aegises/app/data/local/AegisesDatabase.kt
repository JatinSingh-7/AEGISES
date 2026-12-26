package com.aegises.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 1,
    exportSchema = false,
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
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            passphrase.fill(0)
            return db
        }
    }
}
