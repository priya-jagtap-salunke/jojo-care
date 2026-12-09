package `in`.jojocare.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val Context.dataStore by preferencesDataStore("jojo_session")

const val ApiBase = "https://oclc-strips-nokia-joins.trycloudflare.com"

data class UserSession(val access: String, val refresh: String, val role: String, val userId: String, val name: String)

object TokenHolder {
    @Volatile var access: String? = null
    @Volatile var refresh: String? = null
}

class SessionStore(private val context: Context) {
    val current = MutableStateFlow<UserSession?>(null)
    val baseUrl = MutableStateFlow(ApiBase)

    suspend fun load() {
        val prefs = context.dataStore.data.first()
        baseUrl.value = ApiBase
        if (prefs[Keys.base] != ApiBase) {
            context.dataStore.edit { it[Keys.base] = ApiBase }
        }
        val access = prefs[Keys.access]
        current.value = if (access.isNullOrBlank()) null else UserSession(
            access, prefs[Keys.refresh].orEmpty(), prefs[Keys.role].orEmpty(), prefs[Keys.id].orEmpty(), prefs[Keys.name].orEmpty(),
        )
        TokenHolder.access = current.value?.access
        TokenHolder.refresh = current.value?.refresh
    }

    suspend fun signIn(auth: AuthResponse) {
        val signedIn = UserSession(auth.accessToken, auth.refreshToken, auth.role, auth.userId, auth.name)
        TokenHolder.access = signedIn.access
        TokenHolder.refresh = signedIn.refresh
        current.value = signedIn
        withContext(NonCancellable) {
            context.dataStore.edit {
                it[Keys.access] = auth.accessToken
                it[Keys.refresh] = auth.refreshToken
                it[Keys.role] = auth.role
                it[Keys.id] = auth.userId
                it[Keys.name] = auth.name
            }
        }
    }

    suspend fun setBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        context.dataStore.edit { it[Keys.base] = clean }
        baseUrl.value = clean
    }

    suspend fun clear() {
        context.dataStore.edit {
            it.remove(Keys.access)
            it.remove(Keys.refresh)
            it.remove(Keys.role)
            it.remove(Keys.id)
            it.remove(Keys.name)
        }
        current.value = null
        TokenHolder.access = null
        TokenHolder.refresh = null
    }

    private object Keys {
        val access = stringPreferencesKey("access")
        val refresh = stringPreferencesKey("refresh")
        val role = stringPreferencesKey("role")
        val id = stringPreferencesKey("user_id")
        val name = stringPreferencesKey("name")
        val base = stringPreferencesKey("base_url")
    }
}

class ApiException(val code: Int, message: String) : Exception(message)

class ApiClient(private val session: SessionStore) {
    @PublishedApi
    internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
    private val mutex = Mutex()
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .protocols(listOf(Protocol.HTTP_1_1))
        .addInterceptor { chain ->
            val token = TokenHolder.access
            val request = if (token.isNullOrBlank()) chain.request()
            else chain.request().newBuilder().header("Authorization", "Bearer $token").build()
            chain.proceed(request)
        }
        .build()

    @PublishedApi
    internal fun url(path: String) = session.baseUrl.value.trimEnd('/') + path

    suspend inline fun <reified T> get(path: String): T {
        try {
            return json.decodeFromString(call("GET", path, null))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SerializationException) {
            if (!coroutineContext.isActive) throw e
            delay(500)
            coroutineContext.ensureActive()
            return json.decodeFromString(call("GET", path, null))
        }
    }
    suspend inline fun <reified B, reified T> post(path: String, body: B): T = json.decodeFromString(call("POST", path, json.encodeToString(body)))
    suspend inline fun <reified B, reified T> put(path: String, body: B): T = json.decodeFromString(call("PUT", path, json.encodeToString(body)))
    suspend fun bytes(path: String): ByteArray = callBytes("GET", path)

    suspend inline fun <reified T> upload(path: String, fields: Map<String, String>, file: ByteArray, filename: String, mime: String = "image/jpeg"): T {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).apply {
            fields.forEach { (key, value) -> addFormDataPart(key, value) }
            addFormDataPart("file", filename, file.toRequestBody(mime.toMediaType()))
        }.build()
        return json.decodeFromString(execute(Request.Builder().url(url(path)).post(body).build()))
    }

    suspend fun call(method: String, path: String, jsonBody: String?): String {
        val builder = Request.Builder().url(url(path))
        val payload = (jsonBody ?: "{}").toRequestBody("application/json".toMediaType())
        when (method) {
            "POST" -> builder.post(payload)
            "PUT" -> builder.put(payload)
            else -> builder.get()
        }
        val request = builder.build()
        try {
            return execute(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (method != "GET" || !e.isTransientFailure() || !coroutineContext.isActive) throw e
            delay(500)
            coroutineContext.ensureActive()
            return execute(request)
        }
    }

    suspend fun callBytes(method: String, path: String): ByteArray {
        val builder = Request.Builder().url(url(path))
        if (method == "GET") builder.get()
        return executeBytes(builder.build())
    }

    private fun skipRefresh(path: String): Boolean {
        return path.contains("/auth/login") || path.contains("/auth/register") || path.contains("/auth/refresh") ||
            path.contains("/otp/") || path.contains("/password/reset") || path.contains("/auth/employee/otp") ||
            path.contains("/auth/client/otp")
    }

    @PublishedApi
    internal suspend fun execute(request: Request, retried: Boolean = false): String = withContext(Dispatchers.IO) {
        try {
            val outcome = http.newCall(request).await().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.code == 401 && !retried && !skipRefresh(request.url.encodedPath)) {
                    if (refresh()) return@use null
                    session.clear()
                }
                if (!response.isSuccessful) {
                    val message = runCatching { json.decodeFromString<ErrorBody>(text).error }.getOrDefault(text.ifBlank { "Request failed" })
                    throw ApiException(response.code, message)
                }
                text
            }
            outcome ?: execute(request.newBuilder().header("Authorization", "Bearer ${TokenHolder.access}").build(), true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            if (!coroutineContext.isActive) throw CancellationException(e.message, e)
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            throw IOException("Cannot reach the JOJO CARE server ($detail).", e)
        }
    }

    private fun Throwable.isTransientFailure(): Boolean {
        when (this) {
            is CancellationException -> return false
            is IOException -> return true
            is ApiException -> if (code == 408 || code == 429 || code == 502 || code == 503 || code == 504) return true
        }
        val next = cause ?: return false
        if (next === this) return false
        return next.isTransientFailure()
    }

    private suspend fun executeBytes(request: Request): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(request).await().use { response ->
            val bytes = response.body?.bytes() ?: byteArrayOf()
            if (!response.isSuccessful) {
                val message = runCatching { json.decodeFromString<ErrorBody>(bytes.decodeToString()).error }.getOrDefault("Download failed")
                throw ApiException(response.code, message)
            }
            return@use bytes
        }
    }

    private suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val token = TokenHolder.refresh ?: return@withLock false
            try {
                val request = Request.Builder().url(url("/api/v1/auth/refresh"))
                    .post(json.encodeToString(RefreshBody(token)).toRequestBody("application/json".toMediaType()))
                    .build()
                http.newCall(request).await().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) return@use false
                    session.signIn(json.decodeFromString<AuthResponse>(text))
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }
        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) { _, _, _ -> response.close() }
            else response.close()
        }
    })
}
