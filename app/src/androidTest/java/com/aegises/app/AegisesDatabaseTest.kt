package com.aegises.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aegises.app.core.security.KeystorePassphraseManager
import com.aegises.app.data.local.AegisesDatabase
import com.aegises.app.data.local.ScanRecordEntity
import com.aegises.app.data.local.TrustedSenderEntity
import com.aegises.app.domain.engine.OnDeviceMlClassifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented database test running on Android device/emulator:
 * verifies Room DAOs AND real Android Keystore AES-256-GCM passphrase wrapping + SQLCipher encryption.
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
                ),
            )
            assertTrue(id > 0L)
            val fetched = encryptedDb.scanRecordDao().getById(id)
            assertEquals("Encrypted SQLCipher verification test", fetched?.contentPreview)
            encryptedDb.scanRecordDao().deleteById(id)
        } finally {
            encryptedDb.close()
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
