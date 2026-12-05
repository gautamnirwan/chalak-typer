package com.chalaktyper.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class CreateInteractionRequest(
    val model: String,
    val input: String,
    @SerialName("system_instruction")
    val systemInstruction: String? = null,
    val store: Boolean = false,
    @SerialName("generation_config")
    val generationConfig: InteractionGenerationConfig? = null,
    @SerialName("response_format")
    val responseFormat: TextResponseFormatDto? = null
)

@Serializable
data class InteractionGenerationConfig(
    @SerialName("thinking_level")
    val thinkingLevel: String? = null,
    @SerialName("max_output_tokens")
    val maxOutputTokens: Int? = null
)

@Serializable
data class TextResponseFormatDto(
    val type: String = "text",
    @SerialName("mime_type")
    val mimeType: String = "application/json",
    val schema: JsonObject
)

@Serializable
data class InteractionResponse(
    val id: String? = null,
    val status: String? = null,
    val steps: List<InteractionStep> = emptyList(),
    val errors: List<InteractionError> = emptyList()
)

@Serializable
data class InteractionStep(
    val type: String? = null,
    val content: List<InteractionContent> = emptyList()
)

@Serializable
data class InteractionContent(
    val type: String? = null,
    val text: String? = null
)

@Serializable
data class InteractionError(
    val code: String? = null,
    val message: String? = null
)

@Serializable
data class GoogleApiErrorEnvelope(
    val error: GoogleApiErrorBody? = null
)

@Serializable
data class GoogleApiErrorBody(
    val code: JsonElement? = null,
    val message: String? = null,
    val status: String? = null
)

@Serializable
data class SmartReplySet(
    val positive: String,
    val neutral: String,
    val negative: String
)

enum class GeminiErrorType {
    MISSING_API_KEY,
    INVALID_API_KEY,
    QUOTA_EXCEEDED,
    NETWORK_ERROR,
    TIMEOUT,
    API_ERROR,
    EMPTY_RESPONSE
}

sealed interface GeminiResult<out T> {
    data class Success<T>(
        val data: T,
        val latencyMs: Long = 0L,
        val modelUsed: String = ""
    ) : GeminiResult<T>

    data class Failure(
        val type: GeminiErrorType,
        val message: String,
        val httpCode: Int? = null
    ) : GeminiResult<Nothing>
}
