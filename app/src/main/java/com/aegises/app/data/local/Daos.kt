package com.aegises.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScanRecordEntity): Long

    @Query("SELECT * FROM scan_records ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records WHERE isSimulated = 0 ORDER BY timestampMs DESC")
    fun observeRealOnly(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records WHERE isSimulated = 1 ORDER BY timestampMs DESC")
    fun observeSimulatedOnly(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records WHERE isSimulated = 0 ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScanRecordEntity?

    @Query("SELECT * FROM scan_records WHERE isSimulated = 0 AND timestampMs >= :sinceMs ORDER BY timestampMs DESC")
    suspend fun getRealSince(sinceMs: Long): List<ScanRecordEntity>

    @Query("UPDATE scan_records SET userFeedback = :feedback WHERE id = :id")
    suspend fun updateFeedback(id: Long, feedback: String?)

    @Query("DELETE FROM scan_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scan_records WHERE isSimulated = 1")
    suspend fun deleteAllSimulated()

    @Query("DELETE FROM scan_records")
    suspend fun deleteAll()
}

@Dao
interface TrustedSenderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrustedSenderEntity)

    @Query("SELECT * FROM trusted_senders ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<TrustedSenderEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM trusted_senders WHERE normalizedSender = :normalized)")
    suspend fun isTrusted(normalized: String): Boolean

    @Query("DELETE FROM trusted_senders WHERE normalizedSender = :normalized")
    suspend fun remove(normalized: String)

    @Query("DELETE FROM trusted_senders")
    suspend fun deleteAll()
}

@Dao
interface AppAuditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AppAuditEntity>)

    @Query("SELECT * FROM app_audits ORDER BY riskScore DESC, appName ASC")
    fun observeAll(): Flow<List<AppAuditEntity>>

    @Query("SELECT * FROM app_audits")
    suspend fun getAllSnapshot(): List<AppAuditEntity>

    @Query("SELECT * FROM app_audits WHERE packageName = :pkg LIMIT 1")
    suspend fun getByPackage(pkg: String): AppAuditEntity?

    @Query("DELETE FROM app_audits")
    suspend fun deleteAll()
}

@Dao
interface PermissionChangeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<PermissionChangeEntity>)

    @Query("SELECT * FROM permission_changes ORDER BY detectedAtMs DESC LIMIT 200")
    fun observeAll(): Flow<List<PermissionChangeEntity>>

    @Query("DELETE FROM permission_changes")
    suspend fun deleteAll()
}

@Dao
interface BehaviourEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: BehaviourEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<BehaviourEventEntity>)

    @Query("SELECT * FROM behaviour_events ORDER BY detectedAtMs DESC LIMIT 200")
    fun observeAll(): Flow<List<BehaviourEventEntity>>

    @Query("DELETE FROM behaviour_events")
    suspend fun deleteAll()
}

@Dao
interface ContactedDomainDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ContactedDomainEntity)

    @Query("SELECT * FROM contacted_domains WHERE domain = :domain LIMIT 1")
    suspend fun getByDomain(domain: String): ContactedDomainEntity?

    @Query("SELECT * FROM contacted_domains ORDER BY lastSeenMs DESC LIMIT 300")
    fun observeAll(): Flow<List<ContactedDomainEntity>>

    @Query("DELETE FROM contacted_domains")
    suspend fun deleteAll()
}
