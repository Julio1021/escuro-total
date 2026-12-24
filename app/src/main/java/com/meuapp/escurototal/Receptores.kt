package com.meuapp.escurototal

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botões da notificação e horário automático. */
class Acoes : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext
        when (i.action) {
            DESLIGAR -> Controle.desligar(app)
            CLAREAR -> Controle.definirIntensidade(app, Controle.intensidade(app) - 10)
            ESCURECER -> Controle.definirIntensidade(app, Controle.intensidade(app) + 10)
            LIGAR_HORA -> { if (Controle.horario(app)) Controle.ligar(app); Controle.agendar(app) }
            DESLIGAR_HORA -> { if (Controle.horario(app)) Controle.desligar(app); Controle.agendar(app) }
        }
    }

    companion object {
        const val DESLIGAR = "desligar"
        const val CLAREAR = "clarear"
        const val ESCURECER = "escurecer"
        const val LIGAR_HORA = "ligar_hora"
        const val DESLIGAR_HORA = "desligar_hora"
    }
}

/** Avisos do sistema: celular ligou, app atualizado, relógio mudou. */
class Sistema : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext
        when (i.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                Controle.retomar(app)
                if (Controle.forcar(app) && !Ponte.rodando()) Avisos.pedirShizuku(app)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> Controle.retomar(app)
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                if (Controle.horario(app)) Controle.agendar(app)
        }
    }
}

object Avisos {
    fun pedirShizuku(c: Context) {
        val abrir = c.packageManager.getLaunchIntentForPackage(Ponte.PACOTE)
            ?: Intent(c, TelaPrincipal::class.java)
        val n = Notification.Builder(c, App.CANAL_AVISO)
            .setSmallIcon(R.drawable.ic_lua)
            .setColor(c.getColor(R.color.ambar))
            .setContentTitle("Inicie o Shizuku")
            .setContentText("O celular reiniciou. O escuro nos apps volta quando o Shizuku iniciar.")
            .setStyle(Notification.BigTextStyle().bigText("O celular reiniciou. O escuro nos apps volta quando o Shizuku iniciar."))
            .setContentIntent(PendingIntent.getActivity(c, 20, abrir, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(2, n)
    }

    fun limpar(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(2)
}
