package com.ddi.platform.core.di

import android.content.Context
import com.ddi.platform.BuildConfig
import com.ddi.platform.core.data.OutboxRepository
import com.ddi.platform.core.data.local.DdiDatabase
import com.ddi.platform.core.data.remote.DdiApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.UUID
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit

/**
 * Manual dependency container.
 *
 * §31.1 specifies Hilt. This scaffold deliberately uses a hand-rolled
 * container so the module graph stays reviewable in one file and no
 * annotation-processing beyond Room/KSP is needed to reach a first compile.
 * Migrating to Hilt (or splitting into the §31.1 core/feature Gradle modules)
 * is mechanical from here: every dependency is constructed in this one place.
 * Recorded as a deviation in README.md.
 */

/** Supplies the OIDC access token once auth lands (§14.1). Null = signed out. */
fun interface TokenProvider {
    fun accessToken(): String?
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: DdiDatabase = DdiDatabase.create(appContext)

    /**
     * Locally generated install id, persisted in app-private preferences.
     * Registered with the server as a device (§30.8) after sign-in.
     * Not a secret and not a hardware identifier.
     */
    val deviceId: String = run {
        val prefs = appContext.getSharedPreferences("ddi_install", Context.MODE_PRIVATE)
        prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
    }

    // TODO(§14.1): replace with the OIDC session store (Keystore-backed).
    // Until then every request is unauthenticated and the server must reject
    // it — which is the correct failure mode for a scaffold.
    private val tokenProvider = TokenProvider { null }

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("X-Request-Id", UUID.randomUUID().toString())
                .header("X-Device-Id", deviceId)
            tokenProvider.accessToken()?.let { builder.header("Authorization", "Bearer $it") }
            chain.proceed(builder.build())
        }
        .apply {
            if (BuildConfig.DEBUG) {
                // Headers only, never bodies: payloads can carry OTPs/contacts (§31.12).
                addInterceptor(
                    HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.HEADERS),
                )
            }
        }
        .build()

    val api: DdiApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(DdiApi::class.java)

    val outboxRepository: OutboxRepository = OutboxRepository(
        pendingOperationDao = database.pendingOperationDao(),
        cachedAssignmentDao = database.cachedAssignmentDao(),
        deviceId = deviceId,
    )

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
    }
}
