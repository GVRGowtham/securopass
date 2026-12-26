package io.github.gvrgowtham.securopass.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import io.github.gvrgowtham.securopass.MainActivity
import io.github.gvrgowtham.securopass.SecuroPassApp
import io.github.gvrgowtham.securopass.data.VaultRepository
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.security.VaultCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Native Android AutofillService for SecuroPass.
 *
 * - Matches target app package / browser webDomain against local metadata without decryption.
 * - If the 5-minute unlock session is active, decrypts matching credentials immediately for 1-tap fill.
 * - If locked, returns biometric-authenticated suggestions backed by [AutofillAuthActivity].
 * - Supports Save-on-submit so newly entered logins can be captured directly into SecuroPass.
 */
class SecuroAutofillService : AutofillService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val latestStructure = request.fillContexts.lastOrNull()?.structure
        if (latestStructure == null) {
            callback.onSuccess(null)
            return
        }

        val parsed = AutofillStructureParser.parse(latestStructure)
        if (!parsed.hasCredentialsFields || parsed.packageName == packageName) {
            callback.onSuccess(null)
            return
        }

        val job = serviceScope.launch {
            try {
                val container = (applicationContext as SecuroPassApp).container
                val allSummaries = container.vaultRepository.getAllSummaries()
                val matches = CredentialMatcher.findMatches(
                    entries = allSummaries,
                    webDomain = parsed.webDomain,
                    appPackageName = parsed.packageName
                ).take(MAX_SUGGESTIONS)

                val inlineRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    request.inlineSuggestionsRequest
                } else {
                    null
                }

                val responseBuilder = FillResponse.Builder()
                val activeDek = container.sessionManager.getActiveDekCopy()
                var addedDatasets = 0

                if (activeDek != null) {
                    try {
                        matches.forEachIndexed { idx, summary ->
                            val decrypted = container.vaultRepository.getDecryptedEntry(summary.id, activeDek)
                                ?: return@forEachIndexed
                            val datasetBuilder = Dataset.Builder()
                            AutofillPresentationHelper.applyDatasetPresentation(
                                context = this@SecuroAutofillService,
                                builder = datasetBuilder,
                                fields = parsed,
                                username = decrypted.username,
                                password = decrypted.password,
                                title = decrypted.title,
                                subtitle = decrypted.username.ifBlank { "SecuroPass" },
                                inlineRequest = inlineRequest,
                                inlineIndex = idx
                            )
                            responseBuilder.addDataset(datasetBuilder.build())
                            addedDatasets++
                        }
                    } finally {
                        VaultCrypto.wipe(activeDek)
                    }
                } else {
                    // Vault is locked: each matching entry opens biometric prompt before revealing secret
                    matches.forEachIndexed { idx, summary ->
                        val authIntent = AutofillAuthActivity.createIntent(
                            context = this@SecuroAutofillService,
                            entryId = summary.id,
                            usernameIds = ArrayList(parsed.usernameIds),
                            passwordIds = ArrayList(parsed.passwordIds)
                        )
                        val pendingIntent = PendingIntent.getActivity(
                            this@SecuroAutofillService,
                            REQUEST_CODE_BASE + idx,
                            authIntent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT
                        )
                        val datasetBuilder = Dataset.Builder()
                        AutofillPresentationHelper.applyDatasetPresentation(
                            context = this@SecuroAutofillService,
                            builder = datasetBuilder,
                            fields = parsed,
                            username = "",
                            password = "",
                            title = summary.title,
                            subtitle = "Tap & verify fingerprint",
                            inlineRequest = inlineRequest,
                            inlineIndex = idx
                        )
                        datasetBuilder.setAuthentication(pendingIntent.intentSender)
                        responseBuilder.addDataset(datasetBuilder.build())
                        addedDatasets++
                    }
                }

                // Register SaveInfo so Android offers to save newly entered credentials
                val saveIds = (parsed.usernameIds + parsed.passwordIds).distinct().toTypedArray()
                if (saveIds.isNotEmpty() && parsed.passwordIds.isNotEmpty()) {
                    val saveType = if (parsed.usernameIds.isNotEmpty()) {
                        SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD
                    } else {
                        SaveInfo.SAVE_DATA_TYPE_PASSWORD
                    }
                    responseBuilder.setSaveInfo(SaveInfo.Builder(saveType, saveIds).build())
                }

                if (addedDatasets > 0 || parsed.passwordIds.isNotEmpty()) {
                    callback.onSuccess(responseBuilder.build())
                } else {
                    callback.onSuccess(null)
                }
            } catch (e: Exception) {
                callback.onFailure(e.localizedMessage)
            }
        }

        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val latestStructure = request.fillContexts.lastOrNull()?.structure
        if (latestStructure == null) {
            callback.onSuccess()
            return
        }

        val parsed = AutofillStructureParser.parse(latestStructure)
        val username = parsed.usernameValue.orEmpty()
        val password = parsed.passwordValue.orEmpty()
        if (password.isBlank()) {
            callback.onSuccess()
            return
        }

        val domain = parsed.webDomain?.let { VaultRepository.normalizeDomain(it) }.orEmpty()
        val title = when {
            domain.isNotEmpty() -> domain.substringBefore('.').replaceFirstChar { it.uppercase() }
            !parsed.packageName.isNullOrBlank() ->
                parsed.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            else -> "Saved Login"
        }

        serviceScope.launch {
            val container = (applicationContext as SecuroPassApp).container
            val activeDek = container.sessionManager.getActiveDekCopy()
            if (activeDek != null) {
                try {
                    container.vaultRepository.saveEntry(
                        dek = activeDek,
                        title = title,
                        category = VaultCategory.LOGIN,
                        username = username,
                        password = password,
                        url = if (domain.isNotEmpty()) "https://$domain" else "",
                        websiteDomain = domain,
                        appPackageName = parsed.packageName.orEmpty(),
                        notes = "",
                        isFavorite = false
                    )
                    callback.onSuccess()
                } catch (e: Exception) {
                    callback.onFailure(e.localizedMessage)
                } finally {
                    VaultCrypto.wipe(activeDek)
                }
            } else {
                // Vault is locked — open MainActivity pre-populated so user confirms with fingerprint
                val saveIntent = Intent(this@SecuroAutofillService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_PREFILL_TITLE, title)
                    putExtra(EXTRA_PREFILL_USERNAME, username)
                    putExtra(EXTRA_PREFILL_PASSWORD, password)
                    putExtra(EXTRA_PREFILL_DOMAIN, domain)
                    putExtra(EXTRA_PREFILL_PACKAGE, parsed.packageName.orEmpty())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val pendingIntent = PendingIntent.getActivity(
                        this@SecuroAutofillService,
                        REQUEST_CODE_SAVE,
                        saveIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    callback.onSuccess(pendingIntent.intentSender)
                } else {
                    startActivity(saveIntent)
                    callback.onSuccess()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val MAX_SUGGESTIONS = 5
        private const val REQUEST_CODE_BASE = 2000
        private const val REQUEST_CODE_SAVE = 2999

        const val EXTRA_PREFILL_TITLE = "securo_prefill_title"
        const val EXTRA_PREFILL_USERNAME = "securo_prefill_username"
        const val EXTRA_PREFILL_PASSWORD = "securo_prefill_password"
        const val EXTRA_PREFILL_DOMAIN = "securo_prefill_domain"
        const val EXTRA_PREFILL_PACKAGE = "securo_prefill_package"
    }
}
