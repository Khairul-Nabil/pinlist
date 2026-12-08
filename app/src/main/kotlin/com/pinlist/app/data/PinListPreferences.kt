package com.pinlist.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pinlist_prefs")

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val userId: String,
    val githubUsername: String,
)

class PinListPreferences(private val context: Context) {
    private object Keys {
        val IS_PINNING_ENABLED = booleanPreferencesKey("is_pinning_enabled")
        val SEEDED_DEFAULTS = booleanPreferencesKey("seeded_defaults")

        val ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        val EXPIRES_AT_MS = longPreferencesKey("auth_expires_at_ms")
        val USER_ID = stringPreferencesKey("auth_user_id")
        val GITHUB_USERNAME = stringPreferencesKey("auth_github_username")
        val PKCE_VERIFIER = stringPreferencesKey("auth_pkce_verifier")
    }

    val isPinningEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.IS_PINNING_ENABLED] ?: true
    }

    val authSessionFlow: Flow<AuthSession?> = context.dataStore.data.map { prefs ->
        val token = prefs[Keys.ACCESS_TOKEN]
        val refresh = prefs[Keys.REFRESH_TOKEN]
        val userId = prefs[Keys.USER_ID]
        if (token.isNullOrBlank() || refresh.isNullOrBlank() || userId.isNullOrBlank()) {
            null
        } else {
            AuthSession(
                accessToken = token,
                refreshToken = refresh,
                expiresAtMs = prefs[Keys.EXPIRES_AT_MS] ?: 0L,
                userId = userId,
                githubUsername = prefs[Keys.GITHUB_USERNAME].orEmpty(),
            )
        }
    }

    suspend fun isPinningEnabled(): Boolean = isPinningEnabledFlow.first()

    suspend fun setPinningEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_PINNING_ENABLED] = enabled
        }
    }

    suspend fun isSeeded(): Boolean {
        return context.dataStore.data.map { prefs ->
            prefs[Keys.SEEDED_DEFAULTS] ?: false
        }.first()
    }

    suspend fun markSeeded() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SEEDED_DEFAULTS] = true
        }
    }

    suspend fun getAuthSession(): AuthSession? = authSessionFlow.first()

    suspend fun saveAuthSession(session: AuthSession) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT_MS] = session.expiresAtMs
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.GITHUB_USERNAME] = session.githubUsername
        }
    }

    suspend fun clearAuthSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT_MS)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.GITHUB_USERNAME)
            prefs.remove(Keys.PKCE_VERIFIER)
        }
    }

    suspend fun savePkceVerifier(verifier: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PKCE_VERIFIER] = verifier
        }
    }

    suspend fun consumePkceVerifier(): String? {
        var result: String? = null
        context.dataStore.edit { prefs ->
            result = prefs[Keys.PKCE_VERIFIER]
            prefs.remove(Keys.PKCE_VERIFIER)
        }
        return result
    }
}
