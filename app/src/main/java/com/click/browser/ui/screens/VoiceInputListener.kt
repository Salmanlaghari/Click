package com.click.browser.ui.screens

import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer

/**
 * Named [RecognitionListener] for AI-chat voice input.
 *
 * Named [RecognitionListener] instantiated directly from Kotlin. R8 keeps
 * interface-override dispatch intact, so no broad keep rule is needed for
 * this class (see app/proguard-rules.pro).
 */
class VoiceInputListener(
    private val onResult: (String) -> Unit,
    private val onEnd: () -> Unit
) : RecognitionListener {

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit

    override fun onError(error: Int) {
        // Any error (no match, no speech, network…) just ends the session;
        // the UI stays on whatever text was already typed.
        onEnd()
    }

    override fun onResults(results: Bundle?) {
        val heard = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
        if (heard.isNotBlank()) onResult(heard)
        onEnd()
    }

    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
