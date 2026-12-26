package io.github.gvrgowtham.securopass.data.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult
    data class ResolutionRequired(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Failed(val message: String) : DriveAuthResult
}

/**
 * Authorizes strictly the narrow Google Drive `drive.appdata` scope so SecuroPass
 * can ONLY access its own hidden app data folder and can never see the user's regular Drive files.
 */
class DriveAuthManager(private val context: Context) {

    private val authClient = Identity.getAuthorizationClient(context.applicationContext)

    suspend fun authorizeDriveAppData(): DriveAuthResult = try {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()
        val result = authClient.authorize(request).await()
        val pendingIntent = result.pendingIntent
        val token = result.accessToken
        when {
            result.hasResolution() && pendingIntent != null ->
                DriveAuthResult.ResolutionRequired(pendingIntent)
            !token.isNullOrBlank() ->
                DriveAuthResult.Authorized(token)
            else ->
                DriveAuthResult.Failed("Google authorization returned no access token.")
        }
    } catch (e: Exception) {
        DriveAuthResult.Failed(e.localizedMessage ?: "Google Drive authorization failed.")
    }

    /**
     * Silently retrieves a fresh OAuth access token for background WorkManager uploads.
     * Returns null if interactive consent is required again.
     */
    suspend fun getAccessTokenSilently(): String? = try {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()
        val result = authClient.authorize(request).await()
        if (!result.hasResolution()) result.accessToken else null
    } catch (_: Exception) {
        null
    }

    fun extractTokenFromActivityResult(data: Intent?): String? {
        if (data == null) return null
        return try {
            authClient.getAuthorizationResultFromIntent(data).accessToken
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
