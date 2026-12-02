package com.prismo.escala

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Toca o alarme como um despertador: som em loop no canal de alarme, vibração e tela cheia. */
class AlarmeService : Service() {
    companion object {
        const val TOCAR = "com.prismo.escala.TOCAR"
        const val PARAR = "com.prismo.escala.PARAR"
        const val ADIAR = "com.prismo.escala.ADIAR"
        const val FIM = "com.prismo.escala.ALARME_FIM"
        const val CANAL = "alarmes"
        const val NOTIF = 424242
        @Volatile var ativo: Bundle? = null
        private const val LIMITE_MS = 10 * 60_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vib: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private var volume = 0.15f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PARAR -> parar(false)
            ADIAR -> adiar()
            else -> tocar(intent?.extras ?: Bundle())
        }
        return START_NOT_STICKY
    }

    private fun tocar(extras: Bundle) {
        // se já tocava outro alarme, troca pelo novo
        pararSom()
        ativo = extras
        criarCanal()
        val n = notificacao(extras)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIF, n)
        wake = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrismoEscala:alarme").apply { acquire(LIMITE_MS + 5_000L) }
        iniciarSom()
        vibrar()
        try {
            startActivity(Intent(this, AlarmeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        } catch (e: Exception) { /* o Android mostra pela notificação em tela cheia */ }
        handler.postDelayed({ parar(true) }, LIMITE_MS)
    }

    private fun criarCanal() {
        val ch = NotificationChannel(CANAL, "Alarmes (despertador)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Despertar, hora de sair e intervalo"
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    @Suppress("DEPRECATION")
    private fun notificacao(e: Bundle): Notification {
        val tela = PendingIntent.getActivity(this, 1,
            Intent(this, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val pParar = PendingIntent.getService(this, 2, Intent(this, AlarmeService::class.java).setAction(PARAR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val pAdiar = PendingIntent.getService(this, 3, Intent(this, AlarmeService::class.java).setAction(ADIAR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val icone = Icon.createWithResource(this, R.drawable.ic_notif)
        return Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFF3B82F6.toInt())
            .setContentTitle(e.getString("titulo") ?: "Alarme")
            .setContentText(e.getString("texto") ?: "")
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(tela, true)
            .setContentIntent(tela)
            .addAction(Notification.Action.Builder(icone, "Adiar ${e.getInt("adiar", 5)} min", pAdiar).build())
            .addAction(Notification.Action.Builder(icone, "Parar", pParar).build())
            .build()
    }

    private fun iniciarSom() {
        val escolhido = Despertador.somUri(this)
        val candidatos = listOfNotNull(
            if (escolhido.isNotBlank()) Uri.parse(escolhido) else null,
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        for (uri in candidatos) {
            try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.prepare()
                volume = 0.15f
                mp.setVolume(volume, volume)
                mp.start()
                player = mp
                aumentarVolume()
                return
            } catch (e: Exception) { /* tenta o próximo */ }
        }
    }

    // volume sobe aos poucos, como nos despertadores
    private fun aumentarVolume() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                val mp = player ?: return
                volume = minOf(1f, volume + 0.07f)
                try { mp.setVolume(volume, volume) } catch (e: Exception) {}
                if (volume < 1f) handler.postDelayed(this, 1_000L)
            }
        }, 1_000L)
    }

    @Suppress("DEPRECATION")
    private fun vibrar() {
        vib = getSystemService(Vibrator::class.java)
        try {
            vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 700), 0),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        } catch (e: Exception) {}
    }

    private fun pararSom() {
        handler.removeCallbacksAndMessages(null)
        try { player?.stop() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        player = null
        try { vib?.cancel() } catch (e: Exception) {}
    }

    private fun adiar() {
        val e = ativo
        if (e != null) {
            val min = e.getInt("adiar", 5)
            val t = Despertador.adiar(this, e, min)
            val hora = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))
            Toast.makeText(this, "Alarme adiado para $hora", Toast.LENGTH_LONG).show()
        }
        parar(false)
    }

    private fun parar(perdido: Boolean) {
        val e = ativo
        pararSom()
        ativo = null
        try { wake?.let { if (it.isHeld) it.release() } } catch (ex: Exception) {}
        sendBroadcast(Intent(FIM).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (perdido && e != null) {
            Agendador.mostrar(this, 424243, "Alarme não atendido: ${e.getString("titulo") ?: ""}",
                e.getString("texto") ?: "", "plantao")
        }
    }

    override fun onDestroy() {
        pararSom()
        super.onDestroy()
    }
}
