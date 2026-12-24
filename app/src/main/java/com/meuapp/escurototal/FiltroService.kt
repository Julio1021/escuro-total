package com.meuapp.escurototal

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.input.InputManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

/** Mantém a camada preta por cima da tela enquanto o filtro está ligado. */
class FiltroService : Service() {
    private var camada: View? = null
    private var animacao: ValueAnimator? = null
    private lateinit var wm: WindowManager
    private val lp = LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
        LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    )

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.fitInsetsTypes = 0
        lp.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        lp.title = "Escuro Total"
        // O limite de toque do Android olha a opacidade da janela, não a cor do conteúdo:
        // por isso o fundo é preto cheio e a transparência fica em lp.alpha.
        lp.alpha = 0f
        vivo = this
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        startForeground(1, notificacao())
        if (!Controle.ligado(this)) { fechar(); return START_NOT_STICKY }
        if (camada == null) {
            val v = View(this)
            v.setBackgroundColor(Color.BLACK)
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            try { wm.addView(v, lp); camada = v } catch (e: Exception) {
                Log.w("EscuroTotal", e)
                Controle.desligar(this); fechar()
                return START_NOT_STICKY
            }
        }
        aplicar(true)
        return START_STICKY
    }

    fun aplicar(suave: Boolean) {
        if (camada != null && Controle.ligado(this)) irPara(Controle.opacidade(this, limite()), if (suave) 350L else 0L) {}
    }

    fun encerrar() = irPara(0f, 250L) { if (!Controle.ligado(this)) fechar() }

    private fun limite(): Float =
        if (Build.VERSION.SDK_INT >= 31)
            getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch.coerceIn(0.3f, 0.8f)
        else 0.8f

    private fun irPara(alvo: Float, tempo: Long, fim: () -> Unit) {
        animacao?.removeAllListeners()
        animacao?.cancel()
        animacao = null
        // Com as animações do celular desligadas, vai direto.
        if (tempo == 0L || !ValueAnimator.areAnimatorsEnabled()) { pintar(alvo); fim(); return }
        animacao = ValueAnimator.ofFloat(lp.alpha, alvo).apply {
            duration = tempo
            addUpdateListener { pintar(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { fim() }
            })
            start()
        }
    }

    private fun pintar(a: Float) {
        lp.alpha = a
        val v = camada ?: return
        try { wm.updateViewLayout(v, lp) } catch (e: Exception) { Log.w("EscuroTotal", e) }
    }

    private fun fechar() {
        camada?.let { try { wm.removeViewImmediate(it) } catch (_: Exception) {} }
        camada = null
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        animacao?.removeAllListeners()
        animacao?.cancel()
        camada?.let { try { wm.removeViewImmediate(it) } catch (_: Exception) {} }
        camada = null
        if (vivo === this) vivo = null
        super.onDestroy()
    }

    fun notificar() {
        if (Controle.ligado(this)) getSystemService(NotificationManager::class.java).notify(1, notificacao())
    }

    private fun notificacao(): Notification {
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, TelaPrincipal::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, App.CANAL)
            .setSmallIcon(R.drawable.ic_lua)
            .setColor(getColor(R.color.ambar))
            .setContentTitle("Tela escurecida em ${Controle.intensidade(this)}%")
            .setContentIntent(abrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(acao("Mais claro", Acoes.CLAREAR, 11))
            .addAction(acao("Mais escuro", Acoes.ESCURECER, 12))
            .addAction(acao("Desligar", Acoes.DESLIGAR, 13))
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
    }

    private fun acao(texto: String, acao: String, codigo: Int) = Notification.Action.Builder(
        Icon.createWithResource(this, R.drawable.ic_lua), texto,
        PendingIntent.getBroadcast(this, codigo, Intent(this, Acoes::class.java).setAction(acao),
            PendingIntent.FLAG_IMMUTABLE)).build()

    companion object {
        /** Serviço em execução (mesmo processo, sempre usado na linha principal). */
        var vivo: FiltroService? = null
            private set
    }
}
