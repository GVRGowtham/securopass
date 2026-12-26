package io.github.gvrgowtham.securopass.autofill

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.autofill.Dataset
import android.service.autofill.InlinePresentation
import android.view.autofill.AutofillValue
import android.view.inputmethod.InlineSuggestionsRequest
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.v1.InlineSuggestionUi
import io.github.gvrgowtham.securopass.R

object AutofillPresentationHelper {

    fun buildDropdownPresentation(
        context: Context,
        title: String,
        subtitle: String
    ): RemoteViews = RemoteViews(context.packageName, R.layout.autofill_item).apply {
        setTextViewText(R.id.autofill_title, title)
        setTextViewText(R.id.autofill_subtitle, subtitle)
    }

    @SuppressLint("RestrictedApi")
    @RequiresApi(Build.VERSION_CODES.R)
    fun buildInlinePresentationOrNull(
        context: Context,
        inlineRequest: InlineSuggestionsRequest?,
        index: Int,
        title: String,
        subtitle: String
    ): InlinePresentation? {
        val specs = inlineRequest?.inlinePresentationSpecs ?: return null
        if (specs.isEmpty()) return null
        val spec = specs[index.coerceAtMost(specs.lastIndex)]
        val supportedVersions = UiVersions.getVersions(spec.style)
        if (UiVersions.INLINE_UI_VERSION_1 !in supportedVersions) return null

        val attribution = PendingIntent.getActivity(
            context,
            9000 + index,
            Intent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val slice = InlineSuggestionUi.newContentBuilder(attribution)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setStartIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .build()
            .slice

        return InlinePresentation(slice, spec, false)
    }

    @Suppress("DEPRECATION")
    fun applyDatasetPresentation(
        context: Context,
        builder: Dataset.Builder,
        fields: ParsedAutofillFields,
        username: String?,
        password: String?,
        title: String,
        subtitle: String,
        inlineRequest: InlineSuggestionsRequest?,
        inlineIndex: Int
    ) {
        val dropdown = buildDropdownPresentation(context, title, subtitle)
        val inline = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            buildInlinePresentationOrNull(context, inlineRequest, inlineIndex, title, subtitle)
        } else {
            null
        }

        fun setField(id: android.view.autofill.AutofillId, value: AutofillValue?) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inline != null) {
                builder.setValue(id, value, dropdown, inline)
            } else {
                builder.setValue(id, value, dropdown)
            }
        }

        fields.usernameIds.forEach { id ->
            setField(id, username?.let { AutofillValue.forText(it) })
        }
        fields.passwordIds.forEach { id ->
            setField(id, password?.let { AutofillValue.forText(it) })
        }
    }
}
