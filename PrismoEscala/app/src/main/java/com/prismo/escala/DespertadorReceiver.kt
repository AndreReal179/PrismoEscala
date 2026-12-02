package com.prismo.escala

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DespertadorReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val i = Intent(ctx, AlarmeService::class.java).setAction(AlarmeService.TOCAR)
        intent.extras?.let { i.putExtras(it) }
        try { ctx.startForegroundService(i) } catch (e: Exception) {
            // último recurso: ao menos uma notificação
            Agendador.mostrar(ctx, intent.getIntExtra("id", 1), intent.getStringExtra("titulo") ?: "Alarme",
                intent.getStringExtra("texto") ?: "", "plantao")
        }
    }
}
