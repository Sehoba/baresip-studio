package com.tutpro.baresip

import android.content.Context
import android.media.AudioFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID

/** Synthesis runs on the TTS service. Only the still-current utterance may reach RTP. */
internal class BoardVoice(val context: Context, val changed: (List<String>, String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var request: String? = null
    private var destination: Call? = null
    private var volume = 1f
    private var output: File? = null
    private var closed = false
    private var voices = emptyList<android.speech.tts.Voice>()
    private val tts = TextToSpeech(context.applicationContext) { status ->
        main.post { if (!closed) initialize(status) }
    }
    private fun initialize(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            voices = tts.voices.orEmpty().filter {
                it.locale.language == Locale.GERMAN.language && !it.isNetworkConnectionRequired &&
                    "notInstalled" !in it.features.orEmpty()
            }.sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }.thenBy { it.name })
        }
        changed(voices.map { it.name }, if (voices.isEmpty()) "Bitte deutsche Offline-Stimme in der Android-Sprachausgabe installieren." else "")
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            private var captureId = ""
            private var rate = 0
            private var channels = 0
            private var pcm = ByteArrayOutputStream()
            private var valid = false
            override fun onStart(id: String) {}
            @Synchronized override fun onBeginSynthesis(id: String, sampleRate: Int, format: Int, channelCount: Int) {
                captureId = id
                rate = sampleRate
                channels = channelCount
                valid = format == AudioFormat.ENCODING_PCM_16BIT && channels in 1..2
                pcm = ByteArrayOutputStream()
            }
            @Synchronized override fun onAudioAvailable(id: String, audio: ByteArray) {
                if (id == captureId && valid) {
                    if (pcm.size() + audio.size <= 12000000) pcm.write(audio) else valid = false
                }
            }
            @Synchronized override fun onDone(id: String) {
                val mono = if (id == captureId && valid) {
                    val data = ByteBuffer.wrap(pcm.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    ShortArray(data.remaining() / channels) {
                        val left = data.get().toInt()
                        if (channels == 1) left.toShort() else ((left + data.get()) / 2).toShort()
                    }
                } else shortArrayOf()
                val hz = rate
                main.post {
                    if (request != id || closed) return@post
                    output?.delete()
                    val call = destination ?: return@post
                    if (Call.ofCallp(call.callp) !== call || call.status != "connected" ||
                        mono.isEmpty() || !Api.boardClip(call.callp, mono, hz, volume))
                        report("Einspielung fehlgeschlagen. Verbindung und Stimmenformat prüfen.")
                }
            }
            @Deprecated("Android callback")
            override fun onError(id: String) {
                main.post { if (!closed && request == id) { output?.delete(); report("Sprachausgabe fehlgeschlagen.") } }
            }
        })
    }
    private fun report(message: String) = changed(voices.map { it.name }, message)
    fun stop() {
        request = null
        tts.stop()
        output?.delete()
        output = null
        destination?.let { if (Call.ofCallp(it.callp) === it && it.status == "connected")
            Api.boardClip(it.callp, shortArrayOf(), 16000, 0f) }
        destination = null
    }
    fun speak(text: String, voice: String, gain: Float, call: Call?) {
        stop()
        val chosen = voices.find { it.name == voice } ?: voices.firstOrNull() ?: return
        if (tts.setVoice(chosen) == TextToSpeech.ERROR) { report("Stimme nicht verfügbar."); return }
        val id = UUID.randomUUID().toString()
        request = id
        destination = call
        volume = gain
        val code = if (call == null) {
            val options = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, gain) }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, options, id)
        } else {
            val file = File.createTempFile("pranksim-", ".wav", context.cacheDir)
            output = file
            tts.synthesizeToFile(text, Bundle(), file, id)
        }
        if (code == TextToSpeech.ERROR) { stop(); report("Stimme konnte nicht gestartet werden.") }
    }
    fun close() { closed = true; stop(); tts.shutdown() }
}
