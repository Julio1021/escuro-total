package com.meuapp.escurototal

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Botão da barra de atalhos. */
class Botao : TileService() {
    override fun onStartListening() = mostrar()

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (!Controle.alternar(applicationContext)) {
            // Falta permissão: abre o app, que mostra o que fazer.
            val i = Intent(this, TelaPrincipal::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34)
                startActivityAndCollapse(PendingIntent.getActivity(this, 30, i, PendingIntent.FLAG_IMMUTABLE))
            else @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
        mostrar()
    }

    private fun mostrar() {
        val t = qsTile ?: return
        val on = Controle.ligado(this)
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Escuro Total"
        t.subtitle = if (on) "${Controle.intensidade(this)}%" else "Desligado"
        t.updateTile()
    }
}
