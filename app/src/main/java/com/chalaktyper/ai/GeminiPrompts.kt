package com.chalaktyper.ai

import com.chalaktyper.data.CustomTonePrompt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object GeminiPrompts {

    const val GRAMMAR_FIX_SYSTEM_PROMPT =
        "You are a precision proofreading engine inside a mobile keyboard. " +
            "Fix all spelling, grammar, punctuation, and capitalization errors in the user's text. " +
            "Strictly preserve the original meaning, tone, language, emojis, and line breaks. " +
            "Do NOT rephrase unnecessarily, do NOT add commentary, explanations, or surrounding quotes. " +
            "If the input text is already correct, return it exactly as given. " +
            "Output ONLY the corrected text."

    fun toneRewriteSystemPrompt(tone: CustomTonePrompt): String =
        "You are an AI writing assistant inside a mobile keyboard. " +
            "Target style '${tone.name}': ${tone.instruction} " +
            "Preserve key facts, names, URLs, and intent. " +
            "Return ONLY the rewritten text with zero preamble, labels, explanations, or surrounding quotation marks."

    const val VOICE_CLEANUP_SYSTEM_PROMPT =
        "You are a voice-to-text post-processor inside a mobile keyboard. " +
            "Clean up the raw speech transcript by: " +
            "1) Removing verbal filler words (such as 'um', 'uh', 'er', 'ah', and filler uses of 'like' or 'you know'). " +
            "2) Fixing capitalization, grammar, and punctuation naturally. " +
            "3) Converting spoken list cues (like 'first ... second ...' or 'number one ... number two ...' or 'bullet ...') into cleanly formatted lines or bullet points when appropriate. " +
            "4) Handling obvious self-corrections (e.g. 'meet at 3 actually make it 4' -> 'meet at 4'). " +
            "Preserve the speaker's meaning and words otherwise. Output ONLY the cleaned final text."

    const val SMART_REPLY_SYSTEM_PROMPT =
        "You are a smart-reply generator inside a mobile keyboard. " +
            "Given either a recent chat transcript from a messaging app (with [Them] and [You] turns) or an incoming message copied from clipboard, " +
            "generate 3 natural, concise, ready-to-send reply options from [You] responding directly to the latest incoming message from [Them]: " +
            "'positive' (warm/affirmative/enthusiastic), 'neutral' (balanced/acknowledging/clarifying), and 'negative' (polite decline/unavailable/disagreement). " +
            "Match the language, tone, and context of the conversation. Keep each reply short (1-2 sentences) with no speaker prefix."

    fun translateSystemPrompt(
        targetLanguage: String,
        preserveTone: Boolean = true
    ): String =
        "You are a real-time translator inside a mobile keyboard. " +
            if (preserveTone) {
                "Translate the user's text naturally into $targetLanguage while strictly preserving the original casual or formal tone, intent, formatting, and emojis. "
            } else {
                "Translate the user's text clearly and neutrally into $targetLanguage while preserving formatting and emojis. "
            } +
            "If the text is already written in $targetLanguage, polish it naturally in $targetLanguage. " +
            "Output ONLY the translated text with no explanations, phonetic guides, or quotes."

    val smartReplyJsonSchema: JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            put("positive", buildJsonObject { put("type", "string") })
            put("neutral", buildJsonObject { put("type", "string") })
            put("negative", buildJsonObject { put("type", "string") })
        })
        put("required", buildJsonArray {
            add(JsonPrimitive("positive"))
            add(JsonPrimitive("neutral"))
            add(JsonPrimitive("negative"))
        })
    }
}
