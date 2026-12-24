package com.meuapp.escurototal

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import rikka.shizuku.Shizuku

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Filtro ligado", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) })
        nm.createNotificationChannel(
            NotificationChannel(CANAL_AVISO, "Avisos", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) })

        // Forçar o escuro se perde quando o celular reinicia. O Shizuku acorda este app quando é
        // iniciado, então a opção volta sozinha, sem precisar abrir nada.
        Shizuku.addBinderReceivedListenerSticky {
            if (Ponte.autorizado()) Ponte.fundo { Ponte.liberarPermissoes(this); Controle.reaplicarForcar(this) }
            Controle.avisar()
        }
        Shizuku.addBinderDeadListener { Controle.avisar() }
        Shizuku.addRequestPermissionResultListener { _, _ ->
            if (Ponte.autorizado()) Ponte.fundo { Ponte.liberarPermissoes(this); Controle.reaplicarForcar(this) }
            Controle.avisar()
        }
    }

    companion object {
        const val CANAL = "filtro"
        const val CANAL_AVISO = "avisos"
    }
}
