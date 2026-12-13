package com.oracole.readit.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.SSLException

/** 调用结果 */
sealed interface AiResult {
    data class Ok(val content: String, val usage: Usage) : AiResult
    data class Fail(val kind: ErrorKind, val detail: String = "") : AiResult {
        fun withDetail(message: String) = if (detail.isBlank()) message else "$message\n$detail"
    }
}

enum class ErrorKind {
    NO_KEY, INVALID_KEY, INSUFFICIENT_BALANCE, RATE_LIMIT,
    NETWORK, TIMEOUT, EMPTY_CONTENT, TRUNCATED, PARSE_ERROR, UNKNOWN
}

data class Usage(
    val promptTokens: Int,
    val completionTokens: Int,
    val cacheHitTokens: Int,
    val cacheMissTokens: Int
) {
    /** 按 deepseek-flash 高峰价估算，单位：微元（1e-6 元） */
    fun costMicro(): Long {
        val inHit = cacheHitTokens * 0.04  / 1_000_000.0 * 1_000_000
        val inMiss = cacheMissTokens * 2.0 / 1_000_000.0 * 1_000_000
        val out = completionTokens * 8.0 / 1_000_000.0 * 1_000_000
        return (inHit + inMiss + out).toLong()
    }
}

// 发起任务时取快照。即使中途改设置，同一次翻译的各批也只访问原来的服务。
data class ChatApi(val baseUrl: String, val model: String, val protocol: String) {
    val endpoint = baseUrl.trimEnd('/') + "/chat/completions"

    internal fun requestBody(
        systemPrompt: String, userPrompt: String, maxTokens: Int, thinkingLevel: String?
    ) = JSONObject().apply {
        put("model", model)
        put("messages", JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userPrompt))
        })
        when (protocol) {
            Thinking.DEEPSEEK -> {
                val type = if (thinkingLevel == null) "disabled" else "enabled"
                put("thinking", JSONObject().put("type", type))
                if (thinkingLevel != null) put("reasoning_effort", thinkingLevel)
                put("response_format", JSONObject().put("type", "json_object"))
            }
            Thinking.GENERIC -> if (thinkingLevel != null) put("reasoning_effort", thinkingLevel)
            Thinking.NONE -> Unit
            else -> error("未知思考协议：$protocol")
        }
        put("max_tokens", maxTokens)
        put("stream", false)
    }.toString()
}

object DeepSeekClient {

    // 发一次 chat completion 请求
    // timeoutMs 是连接与读取超时
    suspend fun chat(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 512,
        api: ChatApi,
        timeoutMs: Int = 30_000,
        /** null：DeepSeek 显式关闭，通用协议交给服务商决定。 */
        thinkingLevel: String? = null,
        /** 用途标签，只用于日志 */
        tag: String = ""
    ): AiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext AiResult.Fail(ErrorKind.NO_KEY)

        var conn: HttpURLConnection? = null
        try {
            val body = api.requestBody(systemPrompt, userPrompt, maxTokens, thinkingLevel)
            conn = (URL(api.endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { r: BufferedReader -> r.readText() } ?: ""

            if (tag.isNotEmpty()) {
                com.oracole.readit.util.AiLog.record(
                    tag, systemPrompt, userPrompt,
                    if (code == 200) text else "HTTP $code: ${text.take(300)}"
                )
            }

            if (code == 200) return@withContext parseSuccess(text)
            val kind = when (code) {
                401 -> ErrorKind.INVALID_KEY
                402 -> ErrorKind.INSUFFICIENT_BALANCE
                429 -> ErrorKind.RATE_LIMIT
                else -> ErrorKind.UNKNOWN
            }
            AiResult.Fail(kind, "HTTP $code: ${text.take(300)}")
        } catch (e: java.net.SocketTimeoutException) {
            AiResult.Fail(ErrorKind.TIMEOUT)
        } catch (e: SSLException) {
            AiResult.Fail(ErrorKind.NETWORK)
        } catch (e: java.io.IOException) {
            AiResult.Fail(ErrorKind.NETWORK)
        } catch (e: Exception) {
            AiResult.Fail(ErrorKind.UNKNOWN, e.message ?: "")
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseSuccess(text: String): AiResult = runCatching {
        val root = JSONObject(text)
        val choice = root.getJSONArray("choices").getJSONObject(0)
        val finish = choice.optString("finish_reason", "")
        val content = choice.getJSONObject("message").optString("content", "")
        if (content.isBlank()) {
            // 被截断时内容可能是空的（思考链把预算吃光了）
            return if (finish == "length") AiResult.Fail(ErrorKind.TRUNCATED)
            else AiResult.Fail(ErrorKind.EMPTY_CONTENT)
        }
        // 有内容但 finish=length：要看内容本身完不完整
        //   JSON 能解析 → 思考链撑满上限但正文完整，可用
        //   JSON 解析不了 → 正文也被截断，必须报 TRUNCATED
        // 不区分的话，调用方只会收到格式异常，看不出真实原因
        if (finish == "length") {
            val complete = runCatching { org.json.JSONObject(stripFence(content)) }.isSuccess
            if (!complete) return AiResult.Fail(ErrorKind.TRUNCATED)
        }

        val u = root.optJSONObject("usage")
        val usage = Usage(
            promptTokens = u?.optInt("prompt_tokens") ?: 0,
            completionTokens = u?.optInt("completion_tokens") ?: 0,
            cacheHitTokens = u?.optInt("prompt_cache_hit_tokens") ?: 0,
            cacheMissTokens = u?.optInt("prompt_cache_miss_tokens") ?: 0
        )
        AiResult.Ok(content, usage)
    }.getOrElse { AiResult.Fail(ErrorKind.PARSE_ERROR) }

    /** 测试连接：发一个极短的请求，验证 Key 与网络 */
    suspend fun testKey(apiKey: String, api: ChatApi): AiResult = chat(
        apiKey = apiKey,
        api = api,
        systemPrompt = "你是助手。输出 json。",
        userPrompt = "返回 json：{\"ok\":true}",
        maxTokens = 32,
        timeoutMs = 20_000
    )
}
