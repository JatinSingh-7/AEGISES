package com.aegises.app.di

import android.content.Context
import com.aegises.app.core.security.KeystorePassphraseManager
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.local.AegisesDatabase
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.AppScannerEngine
import com.aegises.app.domain.engine.FraudIntelligenceEngine
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.engine.IndianSenderHeaderParser
import com.aegises.app.domain.engine.LinkAnalyzer
import com.aegises.app.domain.engine.OfflineAssistantEngine
import com.aegises.app.domain.engine.OnDeviceMlClassifier
import com.aegises.app.domain.engine.SafeApkAnalyzer
import com.aegises.app.domain.engine.ScamRulesEngine
import com.aegises.app.service.advanced.BehaviourCollector
import com.aegises.app.service.advanced.ShizukuBridge
import com.aegises.app.service.notification.NotificationHelper
import com.aegises.app.service.ocr.ScreenshotOcrEngine
import com.aegises.app.service.sms.IncomingSmsProcessor
import com.aegises.app.service.sms.SmsManagerHelper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideKeystorePassphraseManager(@ApplicationContext context: Context): KeystorePassphraseManager =
        KeystorePassphraseManager(context)

    @Provides @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        passphraseManager: KeystorePassphraseManager,
    ): AegisesDatabase = AegisesDatabase.createEncrypted(context, passphraseManager)

    @Provides @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): SettingsDataStore =
        SettingsDataStore(context)

    @Provides @Singleton
    fun provideConnectivityObserver(@ApplicationContext context: Context): ConnectivityObserver =
        ConnectivityObserver(context)

    @Provides @Singleton
    fun provideRepository(
        @ApplicationContext context: Context,
        db: AegisesDatabase,
        settingsDataStore: SettingsDataStore,
        passphraseManager: KeystorePassphraseManager,
    ): AegisesRepository = AegisesRepository(context, db, settingsDataStore, passphraseManager)

    @Provides @Singleton
    fun provideIndianSenderHeaderParser(): IndianSenderHeaderParser = IndianSenderHeaderParser()

    @Provides @Singleton
    fun provideScamRulesEngine(): ScamRulesEngine = ScamRulesEngine()

    @Provides @Singleton
    fun provideLinkAnalyzer(): LinkAnalyzer = LinkAnalyzer()

    @Provides @Singleton
    fun provideMlClassifier(@ApplicationContext context: Context): OnDeviceMlClassifier =
        OnDeviceMlClassifier(context = context)

    @Provides @Singleton
    fun provideHybridDetectionEngine(
        headerParser: IndianSenderHeaderParser,
        rulesEngine: ScamRulesEngine,
        linkAnalyzer: LinkAnalyzer,
        mlClassifier: OnDeviceMlClassifier,
    ): HybridDetectionEngine = HybridDetectionEngine(headerParser, rulesEngine, linkAnalyzer, mlClassifier)

    @Provides @Singleton
    fun provideFraudIntelligenceEngine(): FraudIntelligenceEngine = FraudIntelligenceEngine()

    @Provides @Singleton
    fun provideAppScannerEngine(@ApplicationContext context: Context): AppScannerEngine =
        AppScannerEngine(context)

    @Provides @Singleton
    fun provideSafeApkAnalyzer(@ApplicationContext context: Context): SafeApkAnalyzer =
        SafeApkAnalyzer(context)

    @Provides @Singleton
    fun provideOfflineAssistantEngine(): OfflineAssistantEngine = OfflineAssistantEngine()

    @Provides @Singleton
    fun provideScreenshotOcrEngine(@ApplicationContext context: Context): ScreenshotOcrEngine =
        ScreenshotOcrEngine(context)

    @Provides @Singleton
    fun provideSmsManagerHelper(@ApplicationContext context: Context): SmsManagerHelper =
        SmsManagerHelper(context)

    @Provides @Singleton
    fun provideIncomingSmsProcessor(
        detectionEngine: HybridDetectionEngine,
        repository: AegisesRepository,
        smsHelper: SmsManagerHelper,
        settingsDataStore: SettingsDataStore,
        notificationHelper: NotificationHelper,
    ): IncomingSmsProcessor = IncomingSmsProcessor(
        detectionEngine = detectionEngine,
        repository = repository,
        smsHelper = smsHelper,
        settingsDataStore = settingsDataStore,
        notificationHelper = notificationHelper,
    )

    @Provides @Singleton
    fun provideNotificationHelper(@ApplicationContext context: Context): NotificationHelper =
        NotificationHelper(context)

    @Provides @Singleton
    fun provideShizukuBridge(@ApplicationContext context: Context): ShizukuBridge =
        ShizukuBridge(context)

    @Provides @Singleton
    fun provideBehaviourCollector(
        @ApplicationContext context: Context,
        repository: AegisesRepository,
        appScanner: AppScannerEngine,
        shizukuBridge: ShizukuBridge,
    ): BehaviourCollector = BehaviourCollector(context, repository, appScanner, shizukuBridge)
}
