package io.github.gvrgowtham.securopass.autofill

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId

data class ParsedAutofillFields(
    val packageName: String?,
    val webDomain: String?,
    val usernameIds: List<AutofillId>,
    val passwordIds: List<AutofillId>,
    val usernameValue: String? = null,
    val passwordValue: String? = null
) {
    val hasCredentialsFields: Boolean
        get() = usernameIds.isNotEmpty() || passwordIds.isNotEmpty()
}

/**
 * Traverses an Android [AssistStructure] to locate username/email and password fields
 * across both native Android apps and mobile browsers (Chrome, Firefox, Brave, Edge, etc.).
 */
object AutofillStructureParser {

    fun parse(structure: AssistStructure): ParsedAutofillFields {
        val usernameIds = mutableListOf<AutofillId>()
        val passwordIds = mutableListOf<AutofillId>()
        var webDomain: String? = null
        var packageName: String? = structure.activityComponent?.packageName
        var usernameValue: String? = null
        var passwordValue: String? = null

        for (i in 0 until structure.windowNodeCount) {
            val rootNode = structure.getWindowNodeAt(i).rootViewNode ?: continue
            traverseNode(
                node = rootNode,
                onDomain = { domain -> if (webDomain == null) webDomain = domain },
                onPackage = { pkg -> if (packageName == null) packageName = pkg },
                onUsername = { id, value ->
                    if (id !in usernameIds) usernameIds += id
                    if (usernameValue.isNullOrBlank() && !value.isNullOrBlank()) {
                        usernameValue = value
                    }
                },
                onPassword = { id, value ->
                    if (id !in passwordIds) passwordIds += id
                    if (passwordValue.isNullOrBlank() && !value.isNullOrBlank()) {
                        passwordValue = value
                    }
                }
            )
        }

        return ParsedAutofillFields(
            packageName = packageName,
            webDomain = webDomain,
            usernameIds = usernameIds,
            passwordIds = passwordIds,
            usernameValue = usernameValue,
            passwordValue = passwordValue
        )
    }

    private fun traverseNode(
        node: AssistStructure.ViewNode,
        onDomain: (String) -> Unit,
        onPackage: (String) -> Unit,
        onUsername: (AutofillId, String?) -> Unit,
        onPassword: (AutofillId, String?) -> Unit
    ) {
        val domain = node.webDomain
        if (!domain.isNullOrBlank()) {
            onDomain(domain)
        }
        val idPkg = node.idPackage
        if (!idPkg.isNullOrBlank() && idPkg != "android") {
            onPackage(idPkg)
        }

        val autofillId = node.autofillId
        if (autofillId != null && node.autofillType != View.AUTOFILL_TYPE_NONE) {
            val fieldKind = classifyNode(node)
            val currentValue = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
            when (fieldKind) {
                FieldKind.PASSWORD -> onPassword(autofillId, currentValue)
                FieldKind.USERNAME -> onUsername(autofillId, currentValue)
                FieldKind.NONE -> Unit
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChildAt(i) ?: continue
            traverseNode(child, onDomain, onPackage, onUsername, onPassword)
        }
    }

    internal enum class FieldKind { USERNAME, PASSWORD, NONE }

    private fun classifyNode(node: AssistStructure.ViewNode): FieldKind {
        // 1. Explicit Android autofillHints
        val hints = node.autofillHints?.map { it.lowercase() }.orEmpty()
        if (hints.any { it.contains("password") }) return FieldKind.PASSWORD
        if (hints.any {
                it == View.AUTOFILL_HINT_USERNAME ||
                    it == View.AUTOFILL_HINT_EMAIL_ADDRESS ||
                    it.contains("username") ||
                    it.contains("email")
            }
        ) {
            return FieldKind.USERNAME
        }

        // 2. WebView / Browser HTML attributes
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null && htmlInfo.tag.equals("input", ignoreCase = true)) {
            val attrs = htmlInfo.attributes?.associate { it.first.lowercase() to it.second.lowercase() }.orEmpty()
            val type = attrs["type"].orEmpty()
            val autoComplete = attrs["autocomplete"].orEmpty()
            if (type == "password" || autoComplete.contains("password")) {
                return FieldKind.PASSWORD
            }
            if (type == "email" ||
                autoComplete.contains("username") ||
                autoComplete.contains("email")
            ) {
                return FieldKind.USERNAME
            }
        }

        // 3. InputType bitmask checks
        val inputType = node.inputType
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            ) {
                return FieldKind.PASSWORD
            }
            if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            ) {
                return FieldKind.USERNAME
            }
        }

        // 4. Heuristic fallback on idEntry / hint text
        val combinedText = listOfNotNull(node.idEntry, node.hint)
            .joinToString(" ")
            .lowercase()

        if (isPasswordHeuristic(combinedText)) return FieldKind.PASSWORD
        if (isUsernameHeuristic(combinedText)) return FieldKind.USERNAME

        return FieldKind.NONE
    }

    internal fun isPasswordHeuristic(text: String): Boolean {
        if (text.isBlank()) return false
        return PASSWORD_KEYWORDS.any { text.contains(it) }
    }

    internal fun isUsernameHeuristic(text: String): Boolean {
        if (text.isBlank()) return false
        return USERNAME_KEYWORDS.any { text.contains(it) }
    }

    private val PASSWORD_KEYWORDS = listOf("password", "passwd", "passcode", "pwd")
    private val USERNAME_KEYWORDS = listOf("username", "user_name", "email", "e-mail", "login", "userid", "account")
}
