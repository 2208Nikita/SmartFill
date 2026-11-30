package ru.nikita.smartfill

import org.json.JSONObject

data class LoginEntry(
    val id: String,
    val title: String,
    val domain: String,
    val username: String,
    val password: String,
    val notes: String = ""
) {
    fun json() = JSONObject().put("id", id).put("title", title).put("domain", domain)
        .put("username", username).put("password", password).put("notes", notes)
    companion object {
        fun fromJson(o: JSONObject) = LoginEntry(
            o.optString("id"), o.optString("title"), o.optString("domain"),
            o.optString("username"), o.optString("password"), o.optString("notes")
        )
    }
}
