package com.chalaktyper.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.util.Locale

class VoiceInputController(
    private val context: Context,
    private val callback: Callback
) {

    interface Callback {
        fun onVoiceStarted()
        fun onVoicePartialResult(partialText: String)
        fun onVoiceRmsChanged(rmsdB: Float)
        fun onVoiceFinalResult(transcript: String)
        fun onVoiceError(message: String, needsPermission: Boolean = false)
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening: Boolean = false
    private var lastPartialTranscript: String = ""

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startListening() {
        if (!hasAudioPermission()) {
            callback.onVoiceError(
                message = "Microphone permission is required for AI Voice Typing.",
                needsPermission = true
            )
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callback.onVoiceError("No speech recognition service is available on this device.")
            return
        }

        cancel()
        lastPartialTranscript = ""

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            speechRecognizer = it
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                callback.onVoiceStarted()
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                callback.onVoiceRmsChanged(rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                if (error == SpeechRecognizer.ERROR_NO_MATCH && lastPartialTranscript.isNotBlank()) {
                    val recovered = lastPartialTranscript
                    lastPartialTranscript = ""
                    callback.onVoiceFinalResult(recovered)
                    return
                }
                val needsPerm = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                callback.onVoiceError(mapErrorMessage(error), needsPermission = needsPerm)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty()
                    .ifEmpty { lastPartialTranscript.trim() }
                lastPartialTranscript = ""
                if (transcript.isNotEmpty()) {
                    callback.onVoiceFinalResult(transcript)
                } else {
                    callback.onVoiceError("Could not hear speech clearly. Try again.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    lastPartialTranscript = partial
                    callback.onVoicePartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        isListening = true
        callback.onVoiceStarted()
        recognizer.startListening(intent)
    }

    fun stopAndFinalize() {
        if (isListening) {
            isListening = false
            runCatching { speechRecognizer?.stopListening() }
        } else if (lastPartialTranscript.isNotBlank()) {
            val recovered = lastPartialTranscript
            lastPartialTranscript = ""
            callback.onVoiceFinalResult(recovered)
        }
    }

    fun cancel() {
        isListening = false
        lastPartialTranscript = ""
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun destroy() {
        cancel()
    }

    private fun mapErrorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio capture error."
        SpeechRecognizer.ERROR_CLIENT -> "Voice recognition cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Grant microphone permission in Settings."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs network access."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Try again."
        SpeechRecognizer.ERROR_SERVER -> "Speech service error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
        else -> "Voice input error ($error)."
    }
}
