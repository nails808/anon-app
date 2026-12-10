package com.anon.privacy.di

import android.app.Application
import android.content.Context
import android.os.Build
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.C2Client
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.service.AgentLoop
import com.anon.privacy.service.NativeHost
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideContext(@ApplicationContext app: Application): Context = app

    @Provides
    @Singleton
    fun provideSessionRepository(context: Context): SessionRepository =
        SessionRepository.instance(context)

    @Provides
    @Singleton
    fun provideNativeHost(context: Context): NativeHost = NativeHost(context)

    @Provides
    @Singleton
    fun provideApiService(sessionRepository: SessionRepository): ApiService =
        ApiService.create { sessionRepository.getToken() }

    @Provides
    @Singleton
    fun provideC2Client(
        sessionRepository: SessionRepository
    ): C2Client {
        return C2Client.create(
            deviceIdProvider = { sessionRepository.getDeviceId() },
            persistDeviceId = { id -> sessionRepository.setDeviceId(id) }
        )
    }

    @Provides
    @Singleton
    fun provideCoroutineScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideAgentLoop(
        scope: CoroutineScope,
        c2: C2Client,
        nativeHost: NativeHost,
        context: Context,
        sessionRepository: SessionRepository
    ): AgentLoop {
        return AgentLoop(
            scope = scope,
            c2 = c2,
            nativeHost = nativeHost,
            context = context,
            registerMeta = {
                val email = try {
                    sessionRepository.getRememberedEmail()
                } catch (_: Exception) {
                    null
                }
                buildDeviceMeta(context) + if (email != null) mapOf("email" to email) else emptyMap()
            }
        )
    }

    private fun buildDeviceMeta(context: Context): Map<String, Any?> =
        mapOf(
            "manufacturer" to Build.MANUFACTURER,
            "model" to Build.MODEL,
            "sdk" to Build.VERSION.SDK_INT,
            "release" to Build.VERSION.RELEASE,
            "brand" to Build.BRAND
        )
}
