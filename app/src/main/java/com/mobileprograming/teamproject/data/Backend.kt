package com.mobileprograming.teamproject.data

import android.content.Context
import android.content.SharedPreferences
import com.mobileprograming.teamproject.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 로그인 토큰과 내 정보. 앱을 다시 켜도 유지된다. */
class SessionStore internal constructor(private val prefs: SharedPreferences) {
    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val isLoggedIn: Boolean get() = token != null

    val user: User?
        get() {
            val id = prefs.getString(KEY_USER_ID, null) ?: return null
            return User(id, prefs.getString(KEY_EMAIL, "").orEmpty(), prefs.getString(KEY_NAME, "").orEmpty())
        }

    fun save(auth: AuthResponse) {
        prefs.edit().putString(KEY_TOKEN, auth.token).apply()
        saveUser(auth.user)
    }

    fun saveUser(user: User) {
        prefs.edit()
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_EMAIL, user.email)
            .putString(KEY_NAME, user.displayName)
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EMAIL = "email"
        const val KEY_NAME = "display_name"
    }
}

/** 서버 오류를 화면에서 쓰기 좋게 정리한 예외. status 0은 네트워크 오류. */
class ApiException(val status: Int, val code: String, message: String) : Exception(message) {
    val isUnauthorized: Boolean get() = status == 401
}

/** 앱 전역 서버 접근 지점. [TeamProjectApp]에서 init 한다. */
object Backend {
    const val NETWORK_ERROR = "network"

    lateinit var session: SessionStore
        private set
    lateinit var api: ApiService
        private set

    /** 화면이 닫혀도 끝까지 보내야 하는 저장 요청용 스코프. */
    val appScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    val baseUrl: String get() = BuildConfig.API_BASE_URL

    internal val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun init(context: Context) {
        if (::api.isInitialized) return
        session = SessionStore(context.getSharedPreferences("session", Context.MODE_PRIVATE))

        val auth = Interceptor { chain ->
            val token = session.token
            val request = chain.request().newBuilder().apply {
                if (token != null) header("Authorization", "Bearer $token")
            }.build()
            chain.proceed(request)
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(auth)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
                }
            }
            .build()
        api = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
    }

    /** 서버 호출을 감싸 모든 실패를 [ApiException]으로 바꾼다. */
    suspend fun <T> call(block: suspend ApiService.() -> T): T = try {
        api.block()
    } catch (e: HttpException) {
        throw e.toApiException()
    } catch (e: IOException) {
        throw ApiException(0, NETWORK_ERROR, e.message ?: "Network error")
    } catch (e: SerializationException) {
        throw ApiException(-1, "parse", e.message ?: "Unexpected response")
    }

    private fun HttpException.toApiException(): ApiException {
        val body = response()?.errorBody()?.string()
        val detail = body?.let { runCatching { json.decodeFromString<ErrorEnvelope>(it).error }.getOrNull() }
        return ApiException(code(), detail?.code ?: "http_${code()}", detail?.message ?: message())
    }
}
