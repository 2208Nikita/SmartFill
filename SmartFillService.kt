package ru.nikita.smartfill

import android.service.autofill.*
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.app.assist.AssistStructure
import android.os.CancellationSignal
import android.widget.RemoteViews
import android.content.Intent
import android.app.PendingIntent
import android.content.Context
import android.os.Bundle

class SmartFillService : AutofillService() {
    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure ?: run { callback.onSuccess(null); return }
        val fields = mutableListOf<AutofillId>()
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null
        var webDomain: String? = null
        for (i in 0 until structure.windowNodeCount) {
            collect(structure.getWindowNodeAt(i).rootViewNode, fields) { id, hint, type, web ->
                if (webDomain == null) webDomain = web
                val h = hint?.lowercase().orEmpty()
                if (usernameId == null && (h.contains("username") || h.contains("email") || h.contains("login"))) usernameId = id
                if (passwordId == null && (h.contains("password") || type == 0x00000080)) passwordId = id
            }
        }
        val domain = webDomain ?: request.clientState?.getString("package")
        val matches = VaultStore.load(this).filter { entry ->
            val d = domain.orEmpty().lowercase()
            d.isNotBlank() && (d == entry.domain.lowercase() || d.endsWith(".${entry.domain.lowercase()}") || entry.domain.equals(request.clientState?.getString("package"), true))
        }
        if (usernameId == null && passwordId == null) { callback.onSuccess(null); return }
        val response = FillResponse.Builder()
        val saveIds = listOfNotNull(usernameId, passwordId).toTypedArray()
        if (saveIds.isNotEmpty()) {
            response.setSaveInfo(SaveInfo.Builder(
                SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD,
                saveIds
            ).build())
        }
        matches.take(8).forEach { entry ->
            val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                setTextViewText(android.R.id.text1, "${entry.title} — ${entry.username}")
            }
            val dataset = Dataset.Builder(presentation)
            usernameId?.let { dataset.setValue(it, AutofillValue.forText(entry.username)) }
            passwordId?.let { dataset.setValue(it, AutofillValue.forText(entry.password)) }
            response.addDataset(dataset.build())
        }
        callback.onSuccess(response.build())
    }

    private fun collect(node: AssistStructure.ViewNode, ids: MutableList<AutofillId>, visit: (AutofillId, String?, Int, String?) -> Unit) {
        val id = node.autofillId
        if (id != null && node.autofillType != android.view.View.AUTOFILL_TYPE_NONE) {
            visit(id, node.autofillHints?.firstOrNull(), node.inputType, node.webDomain)
        }
        for (i in 0 until node.childCount) collect(node.getChildAt(i), ids, visit)
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) { callback.onSuccess(); return }
        var user = ""
        var pass = ""
        var domain = ""
        fun scan(node: AssistStructure.ViewNode) {
            if (domain.isBlank()) domain = node.webDomain.orEmpty()
            val hints = node.autofillHints?.joinToString(" ")?.lowercase().orEmpty()
            val value = node.autofillValue?.textValue?.toString().orEmpty()
            if (hints.contains("password") || node.inputType == 0x00000080) pass = value
            else if (hints.contains("username") || hints.contains("email") || hints.contains("login")) user = value
            for (i in 0 until node.childCount) scan(node.getChildAt(i))
        }
        for (i in 0 until structure.windowNodeCount) scan(structure.getWindowNodeAt(i).rootViewNode)
        if (user.isNotBlank() && pass.isNotBlank() && domain.isNotBlank()) {
            val list = VaultStore.load(this)
            list.removeAll { it.domain.equals(domain, true) && it.username.equals(user, true) }
            list.add(LoginEntry(java.util.UUID.randomUUID().toString(), domain, domain, user, pass))
            VaultStore.save(this, list)
        }
        callback.onSuccess()
    }
}
