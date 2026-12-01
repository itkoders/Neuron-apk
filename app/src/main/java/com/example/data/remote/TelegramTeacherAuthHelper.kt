package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Telegram Login Widget authentication for NEW teacher accounts.
 * The Telegram bot token remains server-side; only a one-time Firebase custom token
 * is returned after the server verifies Telegram's signed payload.
 */
object TelegramTeacherAuthHelper {
    private const val CREATE_URL =
        "https://us-central1-neuron-talim-nazorati.cloudfunctions.net/createTeacherTelegramLogin"
    private const val POLL_URL =
        "https://us-central1-neuron-talim-nazorati.cloudfunctions.net/pollTeacherTelegramLogin"
    private const val LOGIN_TIMEOUT_MS = 5 * 60 * 1000L
    private const val POLL_INTERVAL_MS = 1800L

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun signIn(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val start = postJson(CREATE_URL, JSONObject())
            val requestId = start.optString("requestId")
            val pollSecret = start.optString("pollSecret")
            val loginUrl = start.optString("loginUrl")
            if (requestId.isBlank() || pollSecret.isBlank() || loginUrl.isBlank()) {
                throw IllegalStateException("Telegram kirish so‘rovini yaratib bo‘lmadi.")
            }

            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(loginUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }

            val deadline = SystemClock.elapsedRealtime() + LOGIN_TIMEOUT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                val poll = postJson(
                    POLL_URL,
                    JSONObject().put("requestId", requestId).put("pollSecret", pollSecret)
                )
                when (poll.optString("status")) {
                    "pending", "processing" -> delay(POLL_INTERVAL_MS)
                    "expired" -> throw IllegalStateException(
                        "Telegram tasdiqlash vaqti tugadi. Qayta urinib ko‘ring."
                    )
                    "confirmed" -> {
                        val customToken = poll.optString("customToken")
                        if (customToken.isBlank()) {
                            throw IllegalStateException("Xavfsiz kirish tokeni olinmadi.")
                        }
                        Firebase.auth.signInWithCustomToken(customToken).await()
                        return@withContext Result.success(Unit)
                    }
                    "used" -> throw IllegalStateException(
                        "Bu kirish so‘rovi allaqachon ishlatilgan. Qayta urinib ko‘ring."
                    )
                    else -> throw IllegalStateException(
                        poll.optString("error").ifBlank { "Telegram orqali kirishda xatolik." }
                    )
                }
            }
            Result.failure(
                IllegalStateException(
                    "Vaqt tugadi. Telegram sahifasida tasdiqlashni yakunlab, qayta urinib ko‘ring."
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(
                IllegalStateException(
                    error.localizedMessage ?: "Telegram orqali kirishda xatolik yuz berdi."
                )
            )
        }
    }

    private fun postJson(url: String, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val trimmed = raw.trimStart()
            if (trimmed.startsWith("<") || !trimmed.startsWith("{")) {
                throw IllegalStateException(
                    "Telegram serveri JSON emas, HTML javob qaytardi (HTTP ${response.code}). " +
                        "Server funksiyalari hali joylanmagan yoki manzil noto‘g‘ri."
                )
            }
            val json = try {
                JSONObject(raw)
            } catch (_: Exception) {
                throw IllegalStateException(
                    "Telegram serveridan noto‘g‘ri JSON javobi keldi (HTTP ${response.code})."
                )
            }
            if (!response.isSuccessful) {
                throw IllegalStateException(
                    json.optString("error").ifBlank {
                        "Server xatosi (${response.code}). Keyinroq qayta urinib ko‘ring."
                    }
                )
            }
            return json
        }
    }
}
