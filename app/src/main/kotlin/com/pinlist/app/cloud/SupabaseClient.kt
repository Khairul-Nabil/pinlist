package com.pinlist.app.cloud

import android.net.Uri
import android.util.Base64
import com.pinlist.app.data.AuthSession
import com.pinlist.app.data.NoteEntity
import com.pinlist.app.data.NoteTypes
import com.pinlist.app.data.TaskEntity
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class SupabaseAuthException(val statusCode: Int, message: String) : IOException(message)

class SupabaseClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    fun generatePkceVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun buildGitHubAuthUri(codeVerifier: String): Uri {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        return Uri.parse("${SupabaseConfig.SUPABASE_URL}/auth/v1/authorize")
            .buildUpon()
            .appendQueryParameter("provider", "github")
            .appendQueryParameter("redirect_to", SupabaseConfig.REDIRECT_URI)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "s256")
            .build()
    }

    fun exchangePkceCode(code: String, codeVerifier: String): AuthSession {
        val bodyJson = JSONObject().apply {
            put("auth_code", code)
            put("code_verifier", codeVerifier)
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/auth/v1/token?grant_type=pkce")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        return executeAuthRequest(request)
    }

    fun refreshSession(refreshToken: String): AuthSession {
        val bodyJson = JSONObject().apply {
            put("refresh_token", refreshToken)
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/auth/v1/token?grant_type=refresh_token")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        return executeAuthRequest(request)
    }

    fun fetchUserFromAccessToken(accessToken: String, refreshToken: String, expiresInSec: Long): AuthSession {
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/auth/v1/user")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw SupabaseAuthException(response.code, "User fetch failed: $raw")
            }
            val userJson = JSONObject(raw)
            return AuthSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMs = System.currentTimeMillis() + expiresInSec * 1000L,
                userId = userJson.getString("id"),
                githubUsername = extractGithubUsername(userJson),
            )
        }
    }

    fun fetchAllTasks(accessToken: String): List<TaskEntity> {
        val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/tasks" +
            "?select=id,title,is_completed,sort_order,created_at,updated_at" +
            "&order=sort_order.asc,created_at.desc"
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw SupabaseAuthException(response.code, "Fetch tasks failed: $raw")
            }
            val array = JSONArray(raw)
            val result = ArrayList<TaskEntity>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(
                    TaskEntity(
                        remoteId = obj.getString("id"),
                        title = obj.getString("title"),
                        isCompleted = obj.optBoolean("is_completed", false),
                        sortOrder = obj.optInt("sort_order", i),
                        createdAt = parseIsoMillis(obj.optString("created_at")),
                        updatedAt = parseIsoMillis(obj.optString("updated_at")),
                        pendingSync = false,
                        isDeleted = false,
                    ),
                )
            }
            return result
        }
    }

    fun upsertTasks(accessToken: String, userId: String, tasks: List<TaskEntity>) {
        if (tasks.isEmpty()) return
        val array = JSONArray()
        for (task in tasks) {
            array.put(
                JSONObject().apply {
                    put("id", task.remoteId)
                    put("user_id", userId)
                    put("title", task.title)
                    put("is_completed", task.isCompleted)
                    put("sort_order", task.sortOrder)
                    put("created_at", formatIsoMillis(task.createdAt))
                    put("updated_at", formatIsoMillis(task.updatedAt))
                },
            )
        }

        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/rest/v1/tasks")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(array.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Upsert failed: $raw")
            }
        }
    }

    fun deleteTasks(accessToken: String, remoteIds: List<String>) {
        if (remoteIds.isEmpty()) return
        val inFilter = remoteIds.joinToString(",")
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/rest/v1/tasks?id=in.($inFilter)")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Delete failed: $raw")
            }
        }
    }

    fun fetchAllNotes(accessToken: String): List<NoteEntity> {
        val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/notes" +
            "?select=id,note_type,title,body,items,left_header,right_header,group_name,is_pinned,sort_order,created_at,updated_at" +
            "&order=is_pinned.desc,sort_order.asc,updated_at.desc"
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw SupabaseAuthException(response.code, "Fetch notes failed: $raw")
            }
            val array = JSONArray(raw)
            val result = ArrayList<NoteEntity>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val itemsJson = obj.optJSONArray("items")?.toString() ?: "[]"
                result.add(
                    NoteEntity(
                        remoteId = obj.getString("id"),
                        noteType = obj.optString("note_type", NoteTypes.NORMAL),
                        title = obj.optString("title", ""),
                        body = obj.optString("body", ""),
                        itemsJson = itemsJson,
                        leftHeader = obj.optString("left_header", "Topic / Item / Offer"),
                        rightHeader = obj.optString("right_header", "Action / Time / Deadline"),
                        groupName = obj.optString("group_name", ""),
                        isPinned = obj.optBoolean("is_pinned", false),
                        sortOrder = obj.optInt("sort_order", i),
                        createdAt = parseIsoMillis(obj.optString("created_at")),
                        updatedAt = parseIsoMillis(obj.optString("updated_at")),
                        pendingSync = false,
                        isDeleted = false,
                    ),
                )
            }
            return result
        }
    }

    fun upsertNotes(accessToken: String, userId: String, notes: List<NoteEntity>) {
        if (notes.isEmpty()) return
        val array = JSONArray()
        for (note in notes) {
            val itemsArray = runCatching {
                JSONArray(note.itemsJson.ifBlank { "[]" })
            }.getOrElse { JSONArray() }
            array.put(
                JSONObject().apply {
                    put("id", note.remoteId)
                    put("user_id", userId)
                    put("note_type", note.noteType)
                    put("title", note.title)
                    put("body", note.body)
                    put("items", itemsArray)
                    put("left_header", note.leftHeader)
                    put("right_header", note.rightHeader)
                    put("group_name", note.groupName)
                    put("is_pinned", note.isPinned)
                    put("sort_order", note.sortOrder)
                    put("created_at", formatIsoMillis(note.createdAt))
                    put("updated_at", formatIsoMillis(note.updatedAt))
                },
            )
        }

        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/rest/v1/notes")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(array.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Upsert notes failed: $raw")
            }
        }
    }

    fun deleteNotes(accessToken: String, remoteIds: List<String>) {
        if (remoteIds.isEmpty()) return
        val inFilter = remoteIds.joinToString(",")
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/rest/v1/notes?id=in.($inFilter)")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Delete notes failed: $raw")
            }
        }
    }

    fun uploadVoiceAudio(
        accessToken: String,
        storagePath: String,
        file: File,
        mimeType: String,
    ) {
        val cleanPath = storagePath.trimStart('/')
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/storage/v1/object/voice-notes/$cleanPath")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("x-upsert", "true")
            .post(file.asRequestBody(mimeType.toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Upload voice audio failed: $raw")
            }
        }
    }

    fun downloadVoiceAudio(
        accessToken: String,
        storagePath: String,
        destFile: File,
    ): Boolean {
        val cleanPath = storagePath.trimStart('/')
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/storage/v1/object/authenticated/voice-notes/$cleanPath")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body ?: return false
            body.byteStream().use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return destFile.exists() && destFile.length() > 0L
        }
    }

    fun deleteVoiceObjects(accessToken: String, storagePaths: List<String>) {
        val cleanPaths = storagePaths.map { it.trimStart('/') }.filter { it.isNotEmpty() }.distinct()
        if (cleanPaths.isEmpty()) return
        val bodyJson = JSONObject().apply {
            put("prefixes", JSONArray(cleanPaths))
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.SUPABASE_URL}/storage/v1/object/voice-notes")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            // Ignore missing storage objects cleanly on delete.
            if (!response.isSuccessful && response.code != 404) {
                val raw = response.body?.string().orEmpty()
                throw SupabaseAuthException(response.code, "Delete voice audio failed: $raw")
            }
        }
    }

    fun openRealtimeSocket(listener: WebSocketListener): WebSocket {
        val wsUrl = "${SupabaseConfig.REALTIME_WS_URL}?apikey=${SupabaseConfig.SUPABASE_ANON_KEY}&vsn=1.0.0"
        val request = Request.Builder().url(wsUrl).build()
        return httpClient.newWebSocket(request, listener)
    }

    private fun executeAuthRequest(request: Request): AuthSession {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw SupabaseAuthException(response.code, "Auth request failed: $raw")
            }
            val json = JSONObject(raw)
            val accessToken = json.getString("access_token")
            val refreshToken = json.getString("refresh_token")
            val expiresIn = json.optLong("expires_in", 3600L)
            val userJson = json.optJSONObject("user")
            if (userJson != null) {
                return AuthSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                    userId = userJson.getString("id"),
                    githubUsername = extractGithubUsername(userJson),
                )
            }
            return fetchUserFromAccessToken(accessToken, refreshToken, expiresIn)
        }
    }

    private fun extractGithubUsername(userJson: JSONObject): String {
        val meta = userJson.optJSONObject("user_metadata")
        val handle = meta?.optString("user_name").orEmpty()
            .ifBlank { meta?.optString("preferred_username").orEmpty() }
            .ifBlank { userJson.optString("email") }
        return handle.ifBlank { "GitHub User" }
    }

    private fun parseIsoMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching {
            OffsetDateTime.parse(raw).toInstant().toEpochMilli()
        }.getOrElse {
            runCatching { Instant.parse(raw).toEpochMilli() }
                .getOrDefault(System.currentTimeMillis())
        }
    }

    private fun formatIsoMillis(millis: Long): String {
        return DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(millis))
    }
}
