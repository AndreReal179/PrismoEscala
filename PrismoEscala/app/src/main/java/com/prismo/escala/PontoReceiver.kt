package com.prismo.escala

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Botão "Bati o ponto" da notificação: guarda o horário para o app importar. */
class PontoReceiver : BroadcastReceiver() {
    companion object {
        const val PREFS = "pontos"
        private val NOMES = mapOf("entrada" to "Entrada", "iv" to "Intervalo", "volta" to "Volta do intervalo", "saida" to "Saída")

        @Synchronized
        fun registrar(ctx: Context, tipo: String, dia: String) {
            val agora = Date()
            val hora = SimpleDateFormat("HH:mm", Locale.US).format(agora)
            val d = dia.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(agora) }
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val arr = try { JSONArray(p.getString("lista", "[]")) } catch (e: Exception) { JSONArray() }
            arr.put(JSONObject().put("d", d).put("tipo", tipo).put("hora", hora))
            p.edit().putString("lista", arr.toString()).apply()
            Toast.makeText(ctx, "Ponto registrado: ${NOMES[tipo] ?: tipo} às $hora", Toast.LENGTH_LONG).show()
        }

        @Synchronized
        fun lerELimpar(ctx: Context): String {
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val s = p.getString("lista", "[]") ?: "[]"
            p.edit().putString("lista", "[]").apply()
            return s
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        registrar(ctx, intent.getStringExtra("tipo") ?: "entrada", intent.getStringExtra("dia") ?: "")
        val id = intent.getIntExtra("notif", 0)
        if (id != 0) ctx.getSystemService(NotificationManager::class.java).cancel(id)
    }
}
