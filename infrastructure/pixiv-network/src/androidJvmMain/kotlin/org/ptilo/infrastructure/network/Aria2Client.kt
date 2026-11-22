package org.ptilo.infrastructure.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.ptilo.core.domain.PtiloSettings
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 远程 NAS 下载 Aria2 JSON-RPC 客户端助手。
 * 支持 aria2.addUri, aria2.getVersion, aria2.tellStatus。
 */
class Aria2Client(
    private val httpClient: OkHttpClient = defaultClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * aria2.addUri — 提交下载任务到远程 aria2，返回任务 GID。
     */
    @Throws(IOException::class)
    fun addUri(
        rpcUrl: String,
        secret: String = "",
        fileUrl: String,
        out: String = "",
        dir: String = "",
        headers: List<String> = emptyList()
    ): String {
        val options = buildJsonObject {
            if (out.isNotBlank()) put("out", out)
            if (dir.isNotBlank()) put("dir", dir)
            if (headers.isNotEmpty()) {
                put("header", buildJsonArray { headers.forEach { add(JsonPrimitive(it)) } })
            }
        }
        val params = buildJsonArray {
            if (secret.isNotBlank()) {
                add(JsonPrimitive("token:$secret"))
            }
            add(buildJsonArray { add(JsonPrimitive(fileUrl)) })
            add(options)
        }
        val result = call(rpcUrl, "aria2.addUri", params)
        return result.jsonPrimitive.content
    }

    /**
     * aria2.getVersion — 测试 RPC 连接与获取版本号。
     */
    @Throws(IOException::class)
    fun getVersion(rpcUrl: String, secret: String = ""): String {
        val params = buildJsonArray {
            if (secret.isNotBlank()) {
                add(JsonPrimitive("token:$secret"))
            }
        }
        val result = call(rpcUrl, "aria2.getVersion", params)
        return result.jsonObject["version"]?.jsonPrimitive?.content.orEmpty()
    }

    /**
     * aria2.tellStatus — 查询任务状态。
     */
    @Throws(IOException::class)
    fun tellStatus(rpcUrl: String, secret: String = "", gid: String): JsonObject {
        val params = buildJsonArray {
            if (secret.isNotBlank()) {
                add(JsonPrimitive("token:$secret"))
            }
            add(JsonPrimitive(gid))
        }
        val result = call(rpcUrl, "aria2.tellStatus", params)
        return result.jsonObject
    }

    /**
     * 依据当前应用设置便捷分发下载任务到 NAS。
     */
    fun dispatch(
        settings: PtiloSettings,
        fileUrl: String,
        outFilename: String = "",
        headers: List<String> = listOf("Referer: https://app-api.pixiv.net/")
    ): Result<String> {
        val rpcUrl = settings.shaftNative.aria2RpcUrl.trim()
        if (rpcUrl.isBlank()) {
            return Result.failure(IllegalStateException("Aria2 RPC 端点未配置"))
        }
        return runCatching {
            addUri(
                rpcUrl = rpcUrl,
                secret = settings.shaftNative.aria2RpcSecret.trim(),
                fileUrl = fileUrl,
                out = outFilename,
                dir = settings.shaftNative.aria2RemoteDir.trim(),
                headers = headers
            )
        }
    }

    private fun call(rpcUrl: String, method: String, params: JsonArray): JsonElement {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", "ptilo")
            put("method", method)
            put("params", params)
        }
        val request = Request.Builder()
            .url(rpcUrl)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            parseRpcError(body)?.let { throw IOException(it) }
            if (!response.isSuccessful) {
                throw IOException("Aria2 HTTP ${response.code}: ${body.take(160)}")
            }
            val root = try {
                json.parseToJsonElement(body).jsonObject
            } catch (e: Exception) {
                throw IOException("Aria2 响应解析失败: ${body.take(160)}")
            }
            return root["result"] ?: throw IOException("Aria2 响应缺少 result 字段: ${body.take(160)}")
        }
    }

    private fun parseRpcError(bodyText: String): String? {
        if (bodyText.isBlank()) return null
        return try {
            val root = json.parseToJsonElement(bodyText).jsonObject
            val error = root["error"]?.jsonObject ?: return null
            val msg = error["message"]?.jsonPrimitive?.content
            val code = error["code"]?.jsonPrimitive?.intOrNull
            msg ?: "Aria2 错误代码 $code"
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()

        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
