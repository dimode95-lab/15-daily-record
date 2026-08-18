package com.dimo.dailyrecord

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * 안드로이드 내장 음성 인식으로 받아쓰기.
 *
 * 일기처럼 길게 말하는 용도라 두 가지를 신경 썼다.
 * - 말하는 도중 잠깐 쉬어도 끊기지 않도록 침묵 허용 시간을 넉넉히 준다.
 * - 그래도 인식기가 한 문장 단위로 끝내버리므로, 사용자가 멈추라고 하기 전까지
 *   자동으로 다시 듣기를 시작해 이어 붙인다.
 *
 * 반드시 메인 스레드에서 만들고 호출할 것(SpeechRecognizer 요구사항).
 */
class VoiceDictation(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null

    /** 사용자가 "그만"이라고 하기 전까지 계속 듣는다. */
    private var keepListening = false

    /** 연속 실패가 쌓이면 무한 재시도를 멈춘다. */
    private var consecutiveErrors = 0

    /** 인식 중인 문장(아직 확정 전). 화면에 실시간으로 보여준다. */
    var onPartial: ((String) -> Unit)? = null

    /** 확정된 한 문장. 앞의 내용에 이어 붙이면 된다. */
    var onFinal: ((String) -> Unit)? = null

    var onListeningChange: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** 듣는 중인지는 이 객체가 스스로 안다 — 화면 상태를 거쳐 판단하면 어긋날 수 있다. */
    val isListening: Boolean get() = keepListening

    /** 켜져 있으면 끄고, 꺼져 있으면 켠다. 켜는 경우에만 true를 돌려준다. */
    fun toggle(): Boolean {
        if (keepListening) {
            stop()
            return false
        }
        start()
        return true
    }

    fun start() {
        if (!isAvailable) {
            onError?.invoke("이 기기에서 음성 인식을 쓸 수 없어요")
            return
        }
        keepListening = true
        consecutiveErrors = 0
        onListeningChange?.invoke(true)
        listenOnce()
    }

    fun stop() {
        keepListening = false
        recognizer?.stopListening()
        onListeningChange?.invoke(false)
    }

    fun destroy() {
        keepListening = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun listenOnce() {
        val speech = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            recognizer = it
            it.setRecognitionListener(listener)
        }
        speech.startListening(buildIntent())
    }

    private fun buildIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        // 생각하느라 말이 끊겨도 기다려 준다
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 30_000L)
        // 안드로이드 13+ 는 문장부호까지 넣어준다 — 긴 글에서 읽기가 크게 나아진다
        if (Build.VERSION.SDK_INT >= 33) {
            putExtra(
                RecognizerIntent.EXTRA_ENABLE_FORMATTING,
                RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY
            )
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            firstResult(partialResults)?.let { onPartial?.invoke(it) }
        }

        override fun onResults(results: Bundle?) {
            consecutiveErrors = 0
            firstResult(results)?.takeIf { it.isNotBlank() }?.let { onFinal?.invoke(it) }
            if (keepListening) listenOnce() else onListeningChange?.invoke(false)
        }

        override fun onError(error: Int) {
            // 말을 안 한 채 시간이 지난 것은 실패가 아니라 "아직 기다리는 중"으로 본다
            val silent = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (keepListening && silent && consecutiveErrors < MAX_SILENT_RETRIES) {
                consecutiveErrors++
                listenOnce()
                return
            }
            if (!silent) onError?.invoke(message(error))
            keepListening = false
            onListeningChange?.invoke(false)
        }
    }

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun message(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 필요해요"
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "네트워크가 불안정해요. 잠시 후 다시 해보세요"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "음성 인식이 사용 중이에요. 잠시 후 다시"
        SpeechRecognizer.ERROR_AUDIO -> "마이크를 열 수 없어요"
        else -> "음성 인식에 실패했어요"
    }

    private companion object {
        const val MAX_SILENT_RETRIES = 3
    }
}
