package com.prismo.escala

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tela cheia do despertador: aparece mesmo com o celular bloqueado. */
class AlarmeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var relogio: TextView
    private val fim = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { finish() }
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = 0xFF030610.toInt()
        window.navigationBarColor = 0xFF030610.toInt()

        val e = AlarmeService.ativo
        if (e == null) { finish(); return }

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28f), dp(70f), dp(28f), dp(40f))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF1D4ED8.toInt(), 0xFF0A1A45.toInt(), 0xFF030610.toInt(), 0xFF030610.toInt()))
        }
        val tipo = e.getString("tipo") ?: ""
        val emoji = when (tipo) { "acordar" -> "☀️"; "sair" -> "🚗"; "intervalo" -> "☕"; "volta" -> "💼"; else -> "⏰" }
        raiz.addView(TextView(this).apply {
            text = emoji; textSize = 58f; gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(85f).toFloat()
                colors = intArrayOf(0x5522D3EE, 0x1122D3EE, 0x0022D3EE)
            }
        }, LinearLayout.LayoutParams(dp(170f), dp(170f)))
        relogio = TextView(this).apply {
            textSize = 78f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(6f), 0, 0)
        }
        raiz.addView(relogio)
        raiz.addView(TextView(this).apply {
            text = e.getString("titulo") ?: "Alarme"
            textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(18f), 0, dp(8f))
        })
        raiz.addView(TextView(this).apply {
            text = e.getString("texto") ?: ""
            textSize = 17f; setTextColor(0xFFC9D3EE.toInt()); gravity = Gravity.CENTER
            setLineSpacing(0f, 1.2f)
        })
        raiz.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val adiar = e.getInt("adiar", 5)
        raiz.addView(botao("Adiar $adiar min", false) {
            startService(Intent(this, AlarmeService::class.java).setAction(AlarmeService.ADIAR)); finish()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62f)).apply { bottomMargin = dp(14f) })
        raiz.addView(deslizarParaParar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72f)))
        raiz.addView(TextView(this).apply {
            text = "Toca mesmo no silencioso · volume subindo"
            textSize = 12f; setTextColor(0xFF8FA6CF.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(12f), 0, 0)
        })
        setContentView(raiz)

        val filtro = IntentFilter(AlarmeService.FIM)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(fim, filtro, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(fim, filtro)
        atualizarRelogio()
    }

    /** Barra "Deslize para parar": evita desligar o alarme sem querer. */
    private fun deslizarParaParar(): View {
        val caixa = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF22D3EE.toInt(), 0xFF3B82F6.toInt(), 0xFF7C3AED.toInt())).apply { cornerRadius = dp(26f).toFloat() }
        }
        caixa.addView(TextView(this).apply {
            text = "Deslize para parar  ›››"
            textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val barra = SeekBar(this).apply {
            max = 100; progress = 0
            progressDrawable = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            thumb = GradientDrawable().apply {
                setColor(Color.WHITE); cornerRadius = dp(20f).toFloat(); setSize(dp(58f), dp(58f))
            }
            splitTrack = false
            setPadding(dp(36f), 0, dp(36f), 0)
            thumbOffset = dp(29f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (user && p >= 92) {
                        startService(Intent(this@AlarmeActivity, AlarmeService::class.java).setAction(AlarmeService.PARAR)); finish()
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { if ((s?.progress ?: 0) < 92) s?.progress = 0 }
            })
        }
        caixa.addView(barra, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return caixa
    }

    private fun botao(txt: String, principal: Boolean, acao: () -> Unit) = Button(this).apply {
        text = txt; isAllCaps = false; textSize = if (principal) 21f else 18f
        setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            cornerRadius = dp(22f).toFloat()
            if (principal) { colors = intArrayOf(0xFF2563EB.toInt(), 0xFF7C3AED.toInt()); orientation = GradientDrawable.Orientation.LEFT_RIGHT }
            else { setColor(0x22FFFFFF); setStroke(dp(1.5f), 0x55FFFFFF) }
        }
        setOnClickListener { acao() }
    }

    private fun atualizarRelogio() {
        relogio.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        handler.postDelayed({ atualizarRelogio() }, 1_000L)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* o alarme só para pelos botões */ }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(fim) } catch (e: Exception) {}
        super.onDestroy()
    }
}
