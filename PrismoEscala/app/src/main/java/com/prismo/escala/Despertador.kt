package com.prismo.escala

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import org.json.JSONArray

/** Alarmes no estilo despertador (AlarmManager.setAlarmClock): tocam mesmo com o celular em repouso. */
object Despertador {
    private const val PREFS = "despertador"
    const val ID_ADIADO = 900_001
    const val ID_TESTE = 900_002

    private fun intent(ctx: Context, id: Int, extras: Bundle? = null): Intent =
        Intent(ctx, DespertadorReceiver::class.java).apply {
            action = "com.prismo.escala.DESPERTAR.$id"
            if (extras != null) putExtras(extras)
            putExtra("id", id)
        }

    fun extras(titulo: String, texto: String, tipo: String, adiar: Int) = Bundle().apply {
        putString("titulo", titulo); putString("texto", texto); putString("tipo", tipo); putInt("adiar", adiar)
    }

    fun programar(ctx: Context, id: Int, t: Long, extras: Bundle) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, id, intent(ctx, id, extras),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val mostrar = PendingIntent.getActivity(ctx, 7001,
            Intent(ctx, MainActivity::class.java).putExtra("aba", "ajustes"), PendingIntent.FLAG_IMMUTABLE)
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t, mostrar), pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        }
    }

    private fun cancelar(ctx: Context, id: Int) {
        val pi = PendingIntent.getBroadcast(ctx, id, intent(ctx, id),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        ctx.getSystemService(AlarmManager::class.java).cancel(pi); pi.cancel()
    }

    @Synchronized
    fun agendar(ctx: Context, json: String) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString("ids", "")!!.split(",").mapNotNull { it.toIntOrNull() }.forEach { cancelar(ctx, it) }
        val agora = System.currentTimeMillis()
        val arr = try { JSONArray(json) } catch (e: Exception) { JSONArray() }
        val ids = mutableListOf<Int>()
        for (i in 0 until minOf(arr.length(), 100)) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optLong("t"); if (t <= agora) continue
            val id = o.optInt("id")
            programar(ctx, id, t, extras(o.optString("titulo"), o.optString("texto"), o.optString("tipo"), o.optInt("adiar", 5)))
            ids.add(id)
        }
        p.edit().putString("lista", json).putString("ids", ids.joinToString(",")).apply()
    }

    fun reagendar(ctx: Context) {
        val json = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lista", null) ?: return
        agendar(ctx, json)
    }

    fun adiar(ctx: Context, extras: Bundle, minutos: Int): Long {
        val t = System.currentTimeMillis() + minutos * 60_000L
        programar(ctx, ID_ADIADO, t, Bundle(extras).apply { putBoolean("adiado", true) })
        return t
    }

    fun testar(ctx: Context, adiar: Int) {
        programar(ctx, ID_TESTE, System.currentTimeMillis() + 5_000L,
            extras("Teste de alarme ⏰", "É assim que o Prismo Escala vai te acordar.", "teste", adiar))
    }

    // Som escolhido pelo usuário (vazio = padrão de alarme do celular)
    fun somUri(ctx: Context): String = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("som", "") ?: ""
    fun salvarSom(ctx: Context, uri: String) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("som", uri).apply()
}
