package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Keeps token responses accepted by older Ptilo versions readable by Shaft's token decoder. */
internal object ShaftOAuthResponseCompatibility : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body ?: return response
        if (!response.isSuccessful) return response
        val raw = body.string()
        val normalized = runCatching { normalize(raw) }.getOrDefault(raw)
        return response.newBuilder().body(normalized.toResponseBody(body.contentType())).build()
    }

    private fun normalize(raw: String): String {
        val root = Json.parseToJsonElement(raw) as? JsonObject ?: return raw
        val values = root.toMutableMap()
        values.putIfAbsent("refresh_token", JsonPrimitive(""))
        values.putIfAbsent("expires_in", JsonPrimitive(3600))
        val user = root["user"] as? JsonObject
            ?: (root["response"] as? JsonObject)?.get("user") as? JsonObject
        if (user != null) {
            val userValues = user.toMutableMap()
            userValues.putIfAbsent("name", JsonPrimitive("Pixiv User"))
            val images = user["profile_image_urls"] as? JsonObject
            if (images != null && "px_170x170" !in images && "medium" in images) {
                userValues["profile_image_urls"] = JsonObject(images + ("px_170x170" to images.getValue("medium")))
            }
            values["user"] = JsonObject(userValues)
        }
        return JsonObject(values).toString()
    }
}
