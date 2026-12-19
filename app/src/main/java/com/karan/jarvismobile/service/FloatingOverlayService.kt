package com.karan.jarvismobile.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.karan.jarvismobile.R
import com.karan.jarvismobile.ai.AgentExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class FloatingOverlayService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var params: WindowManager.LayoutParams

    private lateinit var tvLiveStatus: TextView
    private lateinit var etCommand: EditText
    private lateinit var panelContainer: LinearLayout
    private lateinit var btnEmergencyStop: TextView

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentJob: Job? = null
    private var executor: AgentExecutor? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        tts = TextToSpeech(this, this)
        setupOverlay()
    }

    private fun startForegroundNotification() {
        val channelId = "jarvis_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Jarvis Floating Agent",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Jarvis Mobile AI Active")
            .setContentText("Floating bubble par tap karke koi bhi command dein.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(1001, notification)
    }

    private fun setupOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        overlayView = LayoutInflater.from(this).inflate(R.layout.layout_floating_overlay, null)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 220
        }

        val btnBubble = overlayView.findViewById<TextView>(R.id.btnBubble)
        btnEmergencyStop = overlayView.findViewById(R.id.btnEmergencyStop)
        panelContainer = overlayView.findViewById(R.id.panelContainer)
        tvLiveStatus = overlayView.findViewById(R.id.tvLiveStatus)
        etCommand = overlayView.findViewById(R.id.etCommand)
        val btnClosePanel = overlayView.findViewById<TextView>(R.id.btnClosePanel)
        val btnMic = overlayView.findViewById<Button>(R.id.btnMic)
        val btnRun = overlayView.findViewById<Button>(R.id.btnRun)

        // Allow dragging the floating bubble
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var isClick = true

        btnBubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isClick = false
                    params.x = initX + dx
                    params.y = initY + dy
                    windowManager.updateViewLayout(overlayView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        togglePanel(panelContainer.visibility != View.VISIBLE)
                    }
                    true
                }
                else -> false
            }
        }

        btnClosePanel.setOnClickListener { togglePanel(false) }

        btnEmergencyStop.setOnClickListener {
            executor?.stop()
            currentJob?.cancel()
            btnEmergencyStop.visibility = View.GONE
            tvLiveStatus.text = "Emergency Stop pressed."
        }

        btnRun.setOnClickListener {
            val cmd = etCommand.text.toString().trim()
            if (cmd.isNotEmpty()) {
                etCommand.setText("")
                executeCommand(cmd)
            }
        }

        btnMic.setOnClickListener { startVoiceInput() }

        windowManager.addView(overlayView, params)
        updateFocusFlag(false)
    }

    private fun togglePanel(show: Boolean) {
        panelContainer.visibility = if (show) View.VISIBLE else View.GONE
        updateFocusFlag(show)
    }

    private fun updateFocusFlag(focusable: Boolean) {
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        windowManager.updateViewLayout(overlayView, params)
    }

    private fun startVoiceInput() {
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    tvLiveStatus.text = "Sun raha hoon... boliye"
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull().orEmpty()
                    if (spoken.isNotEmpty()) {
                        etCommand.setText(spoken)
                        executeCommand(spoken)
                    } else {
                        tvLiveStatus.text = "Awaaz samajh nahi aayi."
                    }
                }
                override fun onError(error: Int) {
                    tvLiveStatus.text = "Mic error ($error). Dobara try karein."
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        }
        speechRecognizer?.startListening(intent)
    }

    private fun executeCommand(command: String) {
        togglePanel(false)
        btnEmergencyStop.visibility = View.VISIBLE
        executor?.stop()
        currentJob?.cancel()

        executor = AgentExecutor(
            context = applicationContext,
            onStatusUpdate = { status -> tvLiveStatus.text = status },
            onSpeak = { msg -> speakOut(msg) }
        )

        currentJob = serviceScope.launch {
            try {
                executor?.runGoal(command)
            } finally {
                btnEmergencyStop.visibility = View.GONE
            }
        }
    }

    private fun speakOut(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor?.stop()
        serviceScope.cancel()
        speechRecognizer?.destroy()
        tts?.shutdown()
        if (::overlayView.isInitialized) {
            windowManager.removeView(overlayView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
