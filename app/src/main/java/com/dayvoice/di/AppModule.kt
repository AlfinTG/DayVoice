package com.dayvoice.di

import android.content.Context
import androidx.room.Room
import com.dayvoice.data.ai.OpenAiCompatibleProvider
import com.dayvoice.data.local.DayvoiceDatabase
import com.dayvoice.data.local.DiaryEntryDao
import com.dayvoice.data.local.DraftDao
import com.dayvoice.data.prefs.DataStoreSettingsRepository
import com.dayvoice.data.repository.RoomEntryRepository
import com.dayvoice.data.security.KeystoreCrypto
import com.dayvoice.data.speech.AndroidSpeechProvider
import com.dayvoice.domain.ai.AiWritingProvider
import com.dayvoice.domain.repository.EntryRepository
import com.dayvoice.domain.repository.SettingsRepository
import com.dayvoice.domain.voice.SpeechProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Provides
    @Singleton
    fun provideKeystoreCrypto(@ApplicationContext context: Context): KeystoreCrypto =
        KeystoreCrypto(context)
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        crypto: KeystoreCrypto
    ): DayvoiceDatabase {
        System.loadLibrary("sqlcipher")
        val factory = SupportOpenHelperFactory(crypto.databasePassphrase())
        return Room.databaseBuilder(context, DayvoiceDatabase::class.java, DayvoiceDatabase.NAME)
            .openHelperFactory(factory)
            .build()
    }

    @Provides
    fun provideEntryDao(database: DayvoiceDatabase): DiaryEntryDao = database.entryDao()

    @Provides
    fun provideDraftDao(database: DayvoiceDatabase): DraftDao = database.draftDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {

    @Binds
    @Singleton
    abstract fun bindEntryRepository(impl: RoomEntryRepository): EntryRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSpeechProvider(impl: AndroidSpeechProvider): SpeechProvider

    @Binds
    @Singleton
    abstract fun bindAiProvider(impl: OpenAiCompatibleProvider): AiWritingProvider
}
