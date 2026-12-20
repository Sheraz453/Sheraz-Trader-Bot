package com.sheraz.traderbot

import android.app.*
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.view.*
import android.widget.*
import java.util.Locale

class RobotService : Service(), TextToSpeech.OnInitListener {
    private lateinit var windowManager: WindowManager
    private lateinit var panel: LinearLayout
    private lateinit var signalText: TextView
    private lateinit var tts: TextToSpeech
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var robotOn = true
    private var voiceOn = true
    private var lastSignal = ""

    override fun onBind(intent: Intent?) = null
    override fun onInit(status: Int) { tts.language = Locale("ur", "PK") }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel("robot", "Robot", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        startForeground(1, Notification.Builder(this, "robot")
            .setContentTitle("SHERAZ TRADER BOT chal raha hai")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build())
        tts = TextToSpeech(this, this)
        showPanel()
        startScreenCapture(intent)
        return START_STICKY
    }

    private fun showPanel() {
        windowManager = getSystemService(WindowManager::class.java)
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1B1736"))
            setPadding(24, 24, 24, 24)
        }
        signalText = TextView(this).apply {
            text = "WAIT"; textSize = 26f; setTextColor(Color.WHITE)
        }
        val btnRobot = Button(this).apply { text = "Robot ON/OFF" }
        val btnVoice = Button(this).apply { text = "Voice ON/OFF" }
        val btnStop = Button(this).apply { text = "Band Karo" }
        btnRobot.setOnClickListener { robotOn = !robotOn; signalText.text = if (robotOn) "WAIT" else "OFF" }
        btnVoice.setOnClickListener { voiceOn = !voiceOn }
        btnStop.setOnClickListener { stopSelf() }
        panel.addView(signalText); panel.addView(btnRobot)
        panel.addView(btnVoice); panel.addView(btnStop)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 20; y = 120 }
        windowManager.addView(panel, params)
    }

    private fun startScreenCapture(intent: Intent?) {
        val resultCode = intent?.getIntExtra("resultCode", 0) ?: return
        val data: Intent = intent.getParcelableExtra("data") ?: return
        val manager = getSystemService(MediaProjectionManager::class.java)
        projection = manager.getMediaProjection(resultCode, data)
        reader = ImageReader.newInstance(720, 1280, PixelFormat.RGBA_8888, 2)
        projection?.createVirtualDisplay("robot", 720, 1280, 320,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, null)
        Handler(Looper.getMainLooper()).postDelayed(object : Runnable {
            override fun run() {
                if (robotOn) analyzeCandle()
                Handler(Looper.getMainLooper()).postDelayed(this, 3000)
            }
        }, 3000)
    }

    private fun analyzeCandle() {
        val image = reader?.acquireLatestImage() ?: return
        val plane = image.planes[0]
        val buffer = plane.buffer
        val bitmap = Bitmap.createBitmap(
            plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(buffer)
        image.close()
        var green = 0; var red = 0
        val startX = (bitmap.width * 0.72).toInt()
        for (x in startX until bitmap.width step 4) {
            for (y in 100 until bitmap.height - 200 step 4) {
                val p = bitmap.getPixel(x, y)
                val r = Color.red(p); val g = Color.green(p)
                if (g > 120 && g > r + 30) green++
                if (r > 120 && r > g + 30) red++
            }
        }
        val signal = when {
            green > red * 1.4 -> "UP"
            red > green * 1.4 -> "DOWN"
            else -> "WAIT"
        }
        signalText.text = signal
        if (voiceOn && signal != lastSignal && signal != "WAIT") {
            tts.speak("$signal ki trade lagao", TextToSpeech.QUEUE_FLUSH, null, "signal")
        }
        lastSignal = signal
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::panel.isInitialized) windowManager.removeView(panel)
        projection?.stop(); tts.shutdown()
    }
}
