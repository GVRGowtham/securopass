package io.github.gvrgowtham.securopass.autofill

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import io.github.gvrgowtham.securopass.SecuroPassApp

/**
 * Transparent trampoline Activity launched by Android's Autofill framework when the user
 * selects a locked SecuroPass suggestion. Prompts fingerprint authentication, starts the
 * 5-minute unlock session, decrypts the selected credential, and returns the filled [Dataset].
 */
class AutofillAuthActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID)
        val usernameIds = getParcelableIdList(EXTRA_USERNAME_IDS)
        val passwordIds = getParcelableIdList(EXTRA_PASSWORD_IDS)

        if (entryId.isNullOrBlank() || (usernameIds.isEmpty() && passwordIds.isEmpty())) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val container = (applicationContext as SecuroPassApp).container
        container.keyCoordinator.requireUnlockedDek(
            activity = this,
            scope = lifecycleScope,
            title = "Autofill with SecuroPass",
            subtitle = "Verify fingerprint to fill credentials",
            onUnlocked = { dek ->
                val entry = container.vaultRepository.getDecryptedEntry(entryId, dek)
                if (entry == null) {
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                    return@requireUnlockedDek
                }

                @Suppress("DEPRECATION")
                val datasetBuilder = Dataset.Builder()
                val presentation = AutofillPresentationHelper.buildDropdownPresentation(
                    context = this@AutofillAuthActivity,
                    title = entry.title,
                    subtitle = entry.username.ifBlank { "SecuroPass" }
                )
                usernameIds.forEach { id ->
                    @Suppress("DEPRECATION")
                    datasetBuilder.setValue(id, AutofillValue.forText(entry.username), presentation)
                }
                passwordIds.forEach { id ->
                    @Suppress("DEPRECATION")
                    datasetBuilder.setValue(id, AutofillValue.forText(entry.password), presentation)
                }

                val reply = Intent().apply {
                    putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, datasetBuilder.build())
                }
                setResult(Activity.RESULT_OK, reply)
                finish()
            },
            onError = {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        )
    }

    private fun getParcelableIdList(key: String): List<AutofillId> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, AutofillId::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<AutofillId>(key).orEmpty()
        }
    }

    companion object {
        private const val EXTRA_ENTRY_ID = "securo_autofill_entry_id"
        private const val EXTRA_USERNAME_IDS = "securo_autofill_username_ids"
        private const val EXTRA_PASSWORD_IDS = "securo_autofill_password_ids"

        fun createIntent(
            context: Context,
            entryId: String,
            usernameIds: ArrayList<AutofillId>,
            passwordIds: ArrayList<AutofillId>
        ): Intent = Intent(context, AutofillAuthActivity::class.java).apply {
            putExtra(EXTRA_ENTRY_ID, entryId)
            putParcelableArrayListExtra(EXTRA_USERNAME_IDS, usernameIds)
            putParcelableArrayListExtra(EXTRA_PASSWORD_IDS, passwordIds)
        }
    }
}
