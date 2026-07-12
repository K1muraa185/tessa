package com.ruslan.tessa

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.ServiceCompat
import java.util.Locale

/**
 * Головний рушій Тесси: постійно слухає слово «Тесса», далі слухає команду,
 * запитує Claude, виконує дії та відповідає голосом.
 */
class TessaService : Service(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var sr: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    private enum class Mode { WAKE, COMMAND }
    private var mode = Mode.WAKE
    private var busy = false   // говорить або думає — тоді не слухаємо

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        Notif.channels(this)
        startFg()
        tts = TextToSpeech(this, this)

        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr?.setRecognitionListener(listener)
        }
        // Даємо TTS ініціалізуватись, тоді починаємо слухати.
        main.postDelayed({ listen() }, 1500)
    }

    private fun startFg() {
        val n = Notif.service(this)
        if (Build.VERSION.SDK_INT >= 30) {
            ServiceCompat.startForeground(
                this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(1, n)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("uk", "UA")
        }
    }

    // ---------------- Слухання ----------------
    private fun listen() {
        if (busy) return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        try {
            sr?.startListening(i)
        } catch (e: Exception) {
            main.postDelayed({ listen() }, 800)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(b: Bundle) {
            val list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = (list?.firstOrNull() ?: "").lowercase(Locale("uk"))
            handle(text)
        }

        override fun onError(error: Int) {
            if (!busy) main.postDelayed({ listen() }, 400)
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rms: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partial: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handle(text: String) {
        if (text.isBlank()) {
            if (!busy) main.postDelayed({ listen() }, 300)
            return
        }
        when (mode) {
            Mode.WAKE -> {
                if (text.contains("тесс")) {
                    // Прибираємо слово-активатор; якщо після нього вже є команда — виконуємо одразу.
                    val cmd = text.replace(Regex("тесс\\S*"), "").trim()
                    if (cmd.length > 2) {
                        process(cmd)
                    } else {
                        mode = Mode.COMMAND
                        speak("Слухаю, " + Prefs.name(this))
                    }
                } else {
                    main.postDelayed({ listen() }, 200)
                }
            }
            Mode.COMMAND -> process(text)
        }
    }

    // ---------------- Мозок ----------------
    private fun process(cmd: String) {
        busy = true
        try { sr?.cancel() } catch (e: Exception) {}
        val sys = Tessa.system(this)
        ClaudeClient.send(Prefs.apiKey(this), sys, cmd) { reply, err ->
            main.post {
                mode = Mode.WAKE
                if (reply != null) {
                    val spoken = ActionExecutor.process(this, reply)
                    speak(if (spoken.isBlank()) "Готово, " + Prefs.name(this) else spoken)
                } else {
                    speak("Вибач, " + Prefs.name(this) + ", сталася помилка звʼязку.")
                }
            }
        }
    }

    // ---------------- Мовлення ----------------
    private fun speak(t: String) {
        busy = true
        try { sr?.cancel() } catch (e: Exception) {}
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                busy = false
                main.post { listen() }
            }
            @Deprecated("deprecated in API level 21")
            override fun onError(utteranceId: String?) {
                busy = false
                main.post { listen() }
            }
        })
        val id = "u" + System.currentTimeMillis()
        tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    override fun onDestroy() {
        super.onDestroy()
        try { sr?.destroy() } catch (e: Exception) {}
        try { tts.shutdown() } catch (e: Exception) {}
    }
}
