package com.aegises.app

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aegises.app.core.security.KeystorePassphraseManager
import com.aegises.app.data.local.AegisesDatabase
import com.aegises.app.data.local.ScanRecordEntity
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.local.TrustedSenderEntity
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.engine.OnDeviceMlClassifier
import com.aegises.app.service.notification.NotificationHelper
import com.aegises.app.service.sms.IncomingSmsProcessor
import com.aegises.app.service.sms.SmsManagerHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented database & on-device integration tests:
 * - Room DAOs & simulated-record isolation
 * - Real Room MIGRATION_1_2 preserving existing v1 data without destructive wipe
 * - Real Android Keystore AES-256-GCM passphrase wrapping + SQLCipher encryption
 * - Real LiteRT (.tflite) on-device inference
 * - Shared IncomingSmsProcessor pipeline for simulated SMS
 */
@RunWith(AndroidJUnit4::class)
class AegisesDatabaseTest {

    private lateinit var db: AegisesDatabase

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AegisesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun keystorePassphraseManagerWrapsAndUnwrapsConsistently() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mgr = KeystorePassphraseManager(context)
        val first = mgr.getOrCreateDatabasePassphrase()
        val second = mgr.getOrCreateDatabasePassphrase()
        assertEquals(32, first.size)
        assertTrue(first.contentEquals(second))
    }

    @Test
    fun encryptedSqlCipherDatabaseOpensWritesAndReads() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mgr = KeystorePassphraseManager(context)
        val encryptedDb = AegisesDatabase.createEncrypted(context, mgr)
        try {
            val id = encryptedDb.scanRecordDao().insert(
                ScanRecordEntity(
                    timestampMs = System.currentTimeMillis(),
                    source = "MANUAL_TEXT",
                    sender = "AD-SBIINB-S",
                    contentPreview = "Encrypted SQLCipher verification test",
                    score = 10,
                    verdict = "LOW_RISK",
                    reasonsJson = "[]",
                    indicatorsCsv = "",
                    headerSummary = null,
                    mlSummary = null,
                    recommendedActionsJson = "[]",
                    strongEvidenceOverride = false,
                    isSimulated = false,
                ),
            )
            assertTrue(id > 0L)
            val fetched = encryptedDb.scanRecordDao().getById(id)
            assertEquals("Encrypted SQLCipher verification test", fetched?.contentPreview)
            assertFalse(fetched!!.isSimulated)
            encryptedDb.scanRecordDao().deleteById(id)
        } finally {
            encryptedDb.close()
        }
    }

    @Test
    fun roomMigration1To2PreservesExistingScanRecordsWithoutDataLoss() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "aegises_migration_test_1_2.db"
        context.deleteDatabase(dbName)

        // 1. Create a genuine v1 SQLite database matching schema v1 (no isSimulated column)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `scan_records` (
                                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    `timestampMs` INTEGER NOT NULL,
                                    `source` TEXT NOT NULL,
                                    `sender` TEXT,
                                    `contentPreview` TEXT NOT NULL,
                                    `score` INTEGER NOT NULL,
                                    `verdict` TEXT NOT NULL,
                                    `reasonsJson` TEXT NOT NULL,
                                    `indicatorsCsv` TEXT NOT NULL,
                                    `headerSummary` TEXT,
                                    `mlSummary` TEXT,
                                    `recommendedActionsJson` TEXT NOT NULL,
                                    `strongEvidenceOverride` INTEGER NOT NULL,
                                    `userFeedback` TEXT
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_records_timestampMs` ON `scan_records` (`timestampMs`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_records_verdict` ON `scan_records` (`verdict`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_records_source` ON `scan_records` (`source`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `trusted_senders` (
                                    `normalizedSender` TEXT NOT NULL,
                                    `displaySender` TEXT NOT NULL,
                                    `note` TEXT NOT NULL,
                                    `addedAtMs` INTEGER NOT NULL,
                                    PRIMARY KEY(`normalizedSender`)
                                )
                                """.trimIndent(),
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `app_audits` (
                                    `packageName` TEXT NOT NULL,
                                    `appName` TEXT NOT NULL,
                                    `versionName` TEXT NOT NULL,
                                    `isSystemApp` INTEGER NOT NULL,
                                    `isSideloaded` INTEGER NOT NULL,
                                    `installerLabel` TEXT NOT NULL,
                                    `targetSdk` INTEGER NOT NULL,
                                    `signingCertSha256` TEXT NOT NULL,
                                    `grantedDangerousCsv` TEXT NOT NULL,
                                    `unusualPermissionsCsv` TEXT NOT NULL,
                                    `miningIndicatorsCsv` TEXT NOT NULL,
                                    `inferredCategory` TEXT NOT NULL,
                                    `riskScore` INTEGER NOT NULL,
                                    `verdict` TEXT NOT NULL,
                                    `reasonsJson` TEXT NOT NULL,
                                    `scannedAtMs` INTEGER NOT NULL,
                                    PRIMARY KEY(`packageName`)
                                )
                                """.trimIndent(),
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `permission_changes` (
                                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    `packageName` TEXT NOT NULL,
                                    `appName` TEXT NOT NULL,
                                    `permission` TEXT NOT NULL,
                                    `changeType` TEXT NOT NULL,
                                    `previousRiskScore` INTEGER NOT NULL,
                                    `newRiskScore` INTEGER NOT NULL,
                                    `detectedAtMs` INTEGER NOT NULL
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_permission_changes_detectedAtMs` ON `permission_changes` (`detectedAtMs`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_permission_changes_packageName` ON `permission_changes` (`packageName`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `behaviour_events` (
                                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    `packageName` TEXT,
                                    `appName` TEXT NOT NULL,
                                    `signalType` TEXT NOT NULL,
                                    `summary` TEXT NOT NULL,
                                    `evidence` TEXT NOT NULL,
                                    `severity` TEXT NOT NULL,
                                    `source` TEXT NOT NULL,
                                    `detectedAtMs` INTEGER NOT NULL
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_behaviour_events_detectedAtMs` ON `behaviour_events` (`detectedAtMs`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_behaviour_events_source` ON `behaviour_events` (`source`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `contacted_domains` (
                                    `domain` TEXT NOT NULL,
                                    `hitCount` INTEGER NOT NULL,
                                    `protocol` TEXT NOT NULL,
                                    `isSuspicious` INTEGER NOT NULL,
                                    `reason` TEXT,
                                    `firstSeenMs` INTEGER NOT NULL,
                                    `lastSeenMs` INTEGER NOT NULL,
                                    PRIMARY KEY(`domain`)
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_contacted_domains_lastSeenMs` ON `contacted_domains` (`lastSeenMs`)")

                            val values = ContentValues().apply {
                                put("timestampMs", 1735200000000L)
                                put("source", "SMS_INCOMING")
                                put("sender", "+919000019900")
                                put("contentPreview", "Pre-migration v1 scam record")
                                put("score", 88)
                                put("verdict", "LIKELY_SCAM")
                                put("reasonsJson", "[]")
                                put("indicatorsCsv", "sender:+919000019900")
                                put("recommendedActionsJson", "[]")
                                put("strongEvidenceOverride", 1)
                            }
                            db.insert("scan_records", SQLiteDatabase.CONFLICT_REPLACE, values)
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        // 2. Open with Room v2 using ONLY real MIGRATION_1_2 (no destructive migration)
        val migratedDb = Room.databaseBuilder(context, AegisesDatabase::class.java, dbName)
            .addMigrations(AegisesDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val all = migratedDb.scanRecordDao().observeAll().first()
            assertEquals("Expected v1 row to survive MIGRATION_1_2", 1, all.size)
            assertEquals("Pre-migration v1 scam record", all.first().contentPreview)
            assertFalse("Migrated v1 row must default isSimulated=false", all.first().isSimulated)
            assertEquals(1, migratedDb.scanRecordDao().observeRealOnly().first().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun simulatedRecordsStayExcludedFromRealQueriesAndClearSimulatedOnlyDeletesSimulated() = runBlocking {
        val dao = db.scanRecordDao()
        val now = System.currentTimeMillis()
        dao.insert(
            ScanRecordEntity(
                timestampMs = now,
                source = "SMS_INCOMING",
                sender = "AD-SBIINB-T",
                contentPreview = "Real bank SMS",
                score = 5,
                verdict = "LOW_RISK",
                reasonsJson = "[]",
                indicatorsCsv = "",
                headerSummary = null,
                mlSummary = null,
                recommendedActionsJson = "[]",
                strongEvidenceOverride = false,
                isSimulated = false,
            ),
        )
        dao.insert(
            ScanRecordEntity(
                timestampMs = now,
                source = "SMS_INCOMING",
                sender = "+919000010011",
                contentPreview = "Simulated KYC phishing SMS",
                score = 90,
                verdict = "LIKELY_SCAM",
                reasonsJson = "[]",
                indicatorsCsv = "",
                headerSummary = null,
                mlSummary = null,
                recommendedActionsJson = "[]",
                strongEvidenceOverride = true,
                isSimulated = true,
            ),
        )

        assertEquals(2, dao.observeAll().first().size)
        assertEquals(1, dao.observeRealOnly().first().size)
        assertEquals(1, dao.getRealSince(now - 60_000L).size)
        assertEquals(1, dao.observeSimulatedOnly().first().size)

        dao.deleteAllSimulated()

        assertEquals(1, dao.observeAll().first().size)
        assertEquals(1, dao.observeRealOnly().first().size)
        assertEquals(0, dao.observeSimulatedOnly().first().size)
    }

    @Test
    fun incomingSmsProcessorProcessesSimulatedSmsThroughRealEngineWithoutPollutingRealScans() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = SettingsDataStore(context)
        val repo = AegisesRepository(context, db, settings, KeystorePassphraseManager(context))
        val classifier = OnDeviceMlClassifier(context = context)
        val engine = HybridDetectionEngine(mlClassifier = classifier)
        val processor = IncomingSmsProcessor(
            detectionEngine = engine,
            repository = repo,
            smsHelper = SmsManagerHelper(context),
            settingsDataStore = settings,
            notificationHelper = NotificationHelper(context),
        )
        try {
            val outcome = processor.processIncomingSms(
                sender = "+919000010028",
                body = "Aapka SBI bank khata aaj band ho jayega. Turant KYC update karo: https://sbi-yono-kyc.example/update",
                timestampMs = System.currentTimeMillis(),
                isSimulated = true,
                persistToTelephonyInbox = false,
                postNotifications = false,
            )
            assertTrue(outcome.scanId > 0L)
            assertFalse(outcome.persistedToTelephonyInbox)
            assertTrue(outcome.result.isSimulated)
            assertTrue("Expected high risk score from real engine, got ${outcome.result.score}", outcome.result.score >= 70)
            assertEquals(0, repo.observeRealScans().first().size)
            assertEquals(1, repo.observeSimulatedScans().first().size)
        } finally {
            classifier.close()
        }
    }

    @Test
    fun onDeviceLiteRtClassifierRunsRealTfliteInferenceOnDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val classifier = OnDeviceMlClassifier(context = context)
        try {
            val scam = classifier.predict(
                "WINNER!! You have been selected to receive a £900 prize reward! Call now to claim.",
                isDevanagari = false,
                isHinglish = false,
            )
            val ham = classifier.predict(
                "Hey, I will reach home by 7 pm tonight, see you soon.",
                isDevanagari = false,
                isHinglish = false,
            )
            assertTrue("Expected scam prob > 0.7 on-device, got ${scam.scamProbability} (${scam.runtimeEngine})", scam.scamProbability > 0.7f)
            assertTrue("Expected ham prob < 0.3 on-device, got ${ham.scamProbability} (${ham.runtimeEngine})", ham.scamProbability < 0.3f)
        } finally {
            classifier.close()
        }
    }

    @Test
    fun insertsUpdatesDeletesAndClearsScanRecordsAndTrustedSenders() = runBlocking {
        val scanDao = db.scanRecordDao()
        val id = scanDao.insert(
            ScanRecordEntity(
                timestampMs = 1700000000000L,
                source = "SMS_INCOMING",
                sender = "+919876543210",
                contentPreview = "SBI KYC blocked",
                score = 92,
                verdict = "LIKELY_SCAM",
                reasonsJson = "[]",
                indicatorsCsv = "sender:+919876543210",
                headerSummary = null,
                mlSummary = "LiteRT: 95%",
                recommendedActionsJson = "[]",
                strongEvidenceOverride = true,
                isSimulated = false,
            ),
        )
        assertTrue(id > 0L)
        assertEquals(1, scanDao.observeAll().first().size)

        scanDao.updateFeedback(id, "SCAM")
        assertEquals("SCAM", scanDao.getById(id)?.userFeedback)

        scanDao.deleteById(id)
        assertNull(scanDao.getById(id))

        val trustedDao = db.trustedSenderDao()
        trustedDao.upsert(TrustedSenderEntity("vm-hdfcbk-s", "VM-HDFCBK-S", "My bank", 1700000000000L))
        assertTrue(trustedDao.isTrusted("vm-hdfcbk-s"))
        trustedDao.deleteAll()
        assertFalse(trustedDao.isTrusted("vm-hdfcbk-s"))
    }
}
