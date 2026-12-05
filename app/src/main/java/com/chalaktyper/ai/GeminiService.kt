package com.chalaktyper.ai

import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.CustomTonePrompt
import com.chalaktyper.data.GeminiModelOption
import com.chalaktyper.data.ThinkingLevelOption
import com.chalaktyper.ime.ChatScreenContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class GeminiService(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val retryDelayMs: (Int) -> Long = { attempt -> if (attempt == 0) 600L else 1400L }
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun fixGrammar(
        text: String,
        settings: AppSettings
    ): GeminiResult<String> {
        if (text.isBlank()) {
            return GeminiResult.Failure(GeminiErrorType.EMPTY_RESPONSE, "No text to fix.")
        }
        return executeTextInteraction(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            thinkingLevel = settings.thinkingLevel,
            systemInstruction = GeminiPrompts.GRAMMAR_FIX_SYSTEM_PROMPT,
            userInput = text
        )
    }

    suspend fun rewriteTone(
        text: String,
        tone: CustomTonePrompt,
        settings: AppSettings
    ): GeminiResult<String> {
        if (text.isBlank()) {
            return GeminiResult.Failure(GeminiErrorType.EMPTY_RESPONSE, "No text to rewrite.")
        }
        return executeTextInteraction(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            thinkingLevel = settings.thinkingLevel,
            systemInstruction = GeminiPrompts.toneRewriteSystemPrompt(tone),
            userInput = text
        )
    }

    suspend fun cleanVoiceTranscript(
        rawTranscript: String,
        settings: AppSettings
    ): GeminiResult<String> {
        if (rawTranscript.isBlank()) {
            return GeminiResult.Failure(GeminiErrorType.EMPTY_RESPONSE, "No speech detected.")
        }
        return executeTextInteraction(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            thinkingLevel = settings.thinkingLevel,
            systemInstruction = GeminiPrompts.VOICE_CLEANUP_SYSTEM_PROMPT,
            userInput = rawTranscript
        )
    }

    suspend fun translateText(
        text: String,
        targetLanguage: String,
        settings: AppSettings
    ): GeminiResult<String> {
        if (text.isBlank()) {
            return GeminiResult.Failure(GeminiErrorType.EMPTY_RESPONSE, "No text to translate.")
        }
        return executeTextInteraction(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            thinkingLevel = settings.thinkingLevel,
            systemInstruction = GeminiPrompts.translateSystemPrompt(
                targetLanguage = targetLanguage,
                preserveTone = settings.preserveToneOnTranslate
            ),
            userInput = text
        )
    }

    suspend fun generateSmartRepliesForThread(
        chatContext: ChatScreenContext,
        settings: AppSettings
    ): GeminiResult<SmartReplySet> {
        if (chatContext.messages.isEmpty()) {
            return GeminiResult.Failure(
                GeminiErrorType.EMPTY_RESPONSE,
                "No visible chat messages found on screen."
            )
        }
        return requestSmartReplies(
            userPrompt = chatContext.formatForGeminiPrompt(),
            settings = settings
        )
    }

    suspend fun generateSmartReplies(
        incomingMessage: String,
        settings: AppSettings
    ): GeminiResult<SmartReplySet> {
        if (incomingMessage.isBlank()) {
            return GeminiResult.Failure(
                GeminiErrorType.EMPTY_RESPONSE,
                "Clipboard has no message to reply to."
            )
        }
        return requestSmartReplies(
            userPrompt = "Incoming message:\n$incomingMessage",
            settings = settings
        )
    }

    private suspend fun requestSmartReplies(
        userPrompt: String,
        settings: AppSettings
    ): GeminiResult<SmartReplySet> {
        val rawResult = executeInteraction(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            thinkingLevel = settings.thinkingLevel,
            systemInstruction = GeminiPrompts.SMART_REPLY_SYSTEM_PROMPT,
            userInput = userPrompt,
            responseFormat = TextResponseFormatDto(
                type = "text",
                mimeType = "application/json",
                schema = GeminiPrompts.smartReplyJsonSchema
            )
        )
        return when (rawResult) {
            is GeminiResult.Failure -> rawResult
            is GeminiResult.Success -> {
                val parsed = parseSmartReplyJson(rawResult.data)
                if (parsed != null) {
                    GeminiResult.Success(
                        data = parsed,
                        latencyMs = rawResult.latencyMs,
                        modelUsed = rawResult.modelUsed
                    )
                } else {
                    GeminiResult.Failure(
                        GeminiErrorType.API_ERROR,
                        "Could not parse smart replies from Gemini."
                    )
                }
            }
        }
    }

    suspend fun validateApiKey(
        apiKey: String,
        model: GeminiModelOption,
        thinkingLevel: ThinkingLevelOption
    ): GeminiResult<String> {
        return executeTextInteraction(
            apiKey = apiKey.trim(),
            model = model,
            thinkingLevel = thinkingLevel,
            systemInstruction = "Respond with exactly: OK",
            userInput = "Connection check"
        )
    }

    private suspend fun executeTextInteraction(
        apiKey: String,
        model: GeminiModelOption,
        thinkingLevel: ThinkingLevelOption,
        systemInstruction: String,
        userInput: String
    ): GeminiResult<String> = executeInteraction(
        apiKey = apiKey,
        model = model,
        thinkingLevel = thinkingLevel,
        systemInstruction = systemInstruction,
        userInput = userInput,
        responseFormat = null
    )

    private suspend fun executeInteraction(
        apiKey: String,
        model: GeminiModelOption,
        thinkingLevel: ThinkingLevelOption,
        systemInstruction: String,
        userInput: String,
        responseFormat: TextResponseFormatDto?
    ): GeminiResult<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext GeminiResult.Failure(
                GeminiErrorType.MISSING_API_KEY,
                "Add your Gemini API key in Chalak Typer Settings."
            )
        }

        val payload = CreateInteractionRequest(
            model = model.modelId,
            input = userInput,
            systemInstruction = systemInstruction,
            store = false,
            generationConfig = InteractionGenerationConfig(
                thinkingLevel = thinkingLevel.resolveForModel(model)
            ),
            responseFormat = responseFormat
        )

        val requestBody = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val endpoint = baseUrl.trimEnd('/') + "/v1/interactions"
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-goog-api-key", trimmedKey)
            .addHeader("Api-Revision", API_REVISION)
            .post(requestBody)
            .build()

        val startNanos = System.nanoTime()
        var lastFailure: GeminiResult.Failure? = null

        for (attempt in 0..MAX_TRANSIENT_RETRIES) {
            try {
                val response = httpClient.newCall(request).await()
                val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L
                val result = response.use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        mapHttpError(resp.code, rawBody)
                    } else {
                        parseInteractionSuccess(rawBody, latencyMs, model.modelId)
                    }
                }
                if (result is GeminiResult.Failure &&
                    result.httpCode in TRANSIENT_RETRY_CODES &&
                    attempt < MAX_TRANSIENT_RETRIES
                ) {
                    lastFailure = result
                    val waitMs = retryDelayMs(attempt).coerceAtLeast(0L)
                    if (waitMs > 0L) delay(waitMs)
                    continue
                }
                return@withContext result
            } catch (e: SocketTimeoutException) {
                lastFailure = GeminiResult.Failure(
                    GeminiErrorType.TIMEOUT,
                    "Gemini request timed out. Please try again."
                )
                return@withContext lastFailure
            } catch (e: IOException) {
                return@withContext GeminiResult.Failure(
                    GeminiErrorType.NETWORK_ERROR,
                    "Network error: ${e.message ?: "Check internet connection."}"
                )
            }
        }

        return@withContext lastFailure ?: GeminiResult.Failure(
            GeminiErrorType.API_ERROR,
            "Gemini servers temporarily overloaded (HTTP 503). Please try again."
        )
    }

    internal fun parseInteractionSuccess(
        rawBody: String,
        latencyMs: Long,
        modelId: String
    ): GeminiResult<String> {
        val parsed = runCatching {
            json.decodeFromString<InteractionResponse>(rawBody)
        }.getOrElse {
            return GeminiResult.Failure(
                GeminiErrorType.API_ERROR,
                "Unexpected response format from Gemini."
            )
        }

        if (parsed.status == "failed" || parsed.errors.isNotEmpty()) {
            val errMsg = parsed.errors.firstOrNull()?.message
                ?: "Gemini failed to complete this interaction."
            return GeminiResult.Failure(GeminiErrorType.API_ERROR, errMsg)
        }

        val textOutput = parsed.steps
            .asSequence()
            .filter { it.type == "model_output" }
            .flatMap { it.content.asSequence() }
            .filter { it.type == "text" && !it.text.isNullOrBlank() }
            .mapNotNull { it.text }
            .joinToString("\n")
            .trim()

        if (textOutput.isEmpty()) {
            return GeminiResult.Failure(
                GeminiErrorType.EMPTY_RESPONSE,
                "Gemini returned an empty response."
            )
        }

        return GeminiResult.Success(
            data = textOutput,
            latencyMs = latencyMs,
            modelUsed = modelId
        )
    }

    internal fun parseSmartReplyJson(rawText: String): SmartReplySet? {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return runCatching {
            json.decodeFromString<SmartReplySet>(cleaned)
        }.getOrNull()?.takeIf {
            it.positive.isNotBlank() && it.neutral.isNotBlank() && it.negative.isNotBlank()
        }
    }

    internal fun mapHttpError(code: Int, rawBody: String): GeminiResult.Failure {
        val apiMessage = runCatching {
            json.decodeFromString<GoogleApiErrorEnvelope>(rawBody).error?.message
        }.getOrNull() ?: runCatching {
            json.decodeFromString<InteractionResponse>(rawBody).errors.firstOrNull()?.message
        }.getOrNull()

        return when (code) {
            400 -> GeminiResult.Failure(
                type = if (apiMessage?.contains("API key", ignoreCase = true) == true) {
                    GeminiErrorType.INVALID_API_KEY
                } else {
                    GeminiErrorType.API_ERROR
                },
                message = apiMessage ?: "Invalid Gemini API request (400).",
                httpCode = code
            )
            401, 403 -> GeminiResult.Failure(
                type = GeminiErrorType.INVALID_API_KEY,
                message = apiMessage ?: "Invalid or unauthorized Gemini API key.",
                httpCode = code
            )
            429 -> GeminiResult.Failure(
                type = GeminiErrorType.QUOTA_EXCEEDED,
                message = apiMessage ?: "Gemini rate limit reached. Wait a moment and retry.",
                httpCode = code
            )
            503 -> GeminiResult.Failure(
                type = GeminiErrorType.API_ERROR,
                message = apiMessage?.let {
                    "$it (HTTP 503 — Gemini servers busy, try again or switch model)"
                } ?: "Gemini servers temporarily overloaded (HTTP 503). Retry or try Gemini 4 Hydrogen / 3.5 Flash-Lite.",
                httpCode = code
            )
            else -> GeminiResult.Failure(
                type = GeminiErrorType.API_ERROR,
                message = apiMessage ?: "Gemini service error (HTTP $code).",
                httpCode = code
            )
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWith(Result.failure(e))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        const val API_REVISION = "2026-05-20"
        private const val MAX_TRANSIENT_RETRIES = 2
        private val TRANSIENT_RETRY_CODES = setOf(500, 502, 503, 504)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
