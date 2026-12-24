package com.meuapp.escurototal

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.Log
import kotlin.math.roundToInt

/** Estado e regras do app. Tela, botão, notificação e horário passam todos por aqui. */
object Controle {
    private const val PROP = "debug.hwui.force_dark"
    private val principal = Handler(Looper.getMainLooper())
    private val ouvintes = LinkedHashSet<() -> Unit>()

    fun ouvir(o: () -> Unit) { ouvintes.add(o) }
    fun parar(o: () -> Unit) { ouvintes.remove(o) }
    fun avisar() { principal.post { ouvintes.toList().forEach { it() } } }

    private fun p(c: Context): SharedPreferences = c.getSharedPreferences("escuro", Context.MODE_PRIVATE)

    // ---------- preferências ----------
    fun ligado(c: Context) = p(c).getBoolean("ligado", false)
    fun intensidade(c: Context) = p(c).getInt("intensidade", 50)
    fun brilhoMinimo(c: Context) = p(c).getBoolean("brilhoMinimo", false)
    fun extra(c: Context) = p(c).getBoolean("extra", false)
    fun forcar(c: Context) = p(c).getBoolean("forcar", false)
    fun horario(c: Context) = p(c).getBoolean("horario", false)
    fun inicio(c: Context) = p(c).getInt("inicio", 20 * 60)
    fun fim(c: Context) = p(c).getInt("fim", 6 * 60)

    // ---------- permissões ----------
    fun podeSobrepor(c: Context) = Settings.canDrawOverlays(c)
    fun podeBrilho(c: Context) = Settings.System.canWrite(c)
    fun podeSeguro(c: Context) =
        c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    fun semRestricaoBateria(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    // ---------- filtro ----------
    /** Liga tudo. Devolve falso se falta a permissão de sobrepor. */
    fun ligar(c: Context): Boolean {
        if (!podeSobrepor(c)) return false
        p(c).edit().putBoolean("ligado", true).apply()
        val ok = iniciarServico(c)
        if (!ok) p(c).edit().putBoolean("ligado", false).apply()
        else {
            aplicarBrilho(c)
            aplicarExtra(c)
            if (!modoEscuro(c)) definirModoEscuro(c, true)
            Ponte.fundo { reaplicarForcar(c) }
        }
        atualizar(c)
        return ok
    }

    fun desligar(c: Context) {
        p(c).edit().putBoolean("ligado", false).apply()
        restaurarBrilho(c)
        aplicarExtra(c)
        // O serviço clareia a tela aos poucos e se encerra; se não estiver vivo, não há o que tirar.
        FiltroService.vivo?.encerrar()
        atualizar(c)
    }

    fun alternar(c: Context) = if (ligado(c)) { desligar(c); true } else ligar(c)

    private fun iniciarServico(c: Context) = try {
        c.startForegroundService(Intent(c, FiltroService::class.java)); true
    } catch (e: Exception) { Log.w("EscuroTotal", e); false }

    fun definirIntensidade(c: Context, v: Int) {
        p(c).edit().putInt("intensidade", v.coerceIn(5, 100)).apply()
        FiltroService.vivo?.aplicar(false)
        aplicarExtra(c)
        atualizar(c)
    }

    /**
     * Opacidade da camada preta. O Android bloqueia os toques nos apps de baixo quando a camada
     * passa do limite dele (normalmente 80%), por isso nunca ultrapassa esse valor.
     */
    fun opacidade(c: Context, limite: Float) = (limite * intensidade(c) / 100f).coerceIn(0f, limite)

    // ---------- brilho da tela ----------
    fun definirBrilhoMinimo(c: Context, v: Boolean) {
        p(c).edit().putBoolean("brilhoMinimo", v).apply()
        if (v) aplicarBrilho(c) else restaurarBrilho(c)
        atualizar(c)
    }

    private fun menorBrilho(): Int = try {
        val r = Resources.getSystem()
        val id = r.getIdentifier("config_screenBrightnessSettingMinimum", "integer", "android")
        (if (id != 0) r.getInteger(id) else 1).coerceIn(1, 30)
    } catch (e: Exception) { 1 }

    private fun aplicarBrilho(c: Context) {
        if (!ligado(c) || !brilhoMinimo(c) || !podeBrilho(c)) return
        val cr = c.contentResolver
        try {
            if (!p(c).contains("brilhoAntes")) {
                p(c).edit()
                    .putInt("brilhoAntes", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 100))
                    .putInt("modoAntes", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0))
                    .apply()
            }
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, menorBrilho())
        } catch (e: Exception) { Log.w("EscuroTotal", e) }
    }

    private fun restaurarBrilho(c: Context) {
        val pr = p(c)
        if (!pr.contains("brilhoAntes")) return
        try {
            val cr = c.contentResolver
            val atual = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 0)
            // Se o brilho foi mexido à mão enquanto o filtro estava ligado, vale o que a pessoa escolheu.
            if (podeBrilho(c) && atual <= menorBrilho() + 2) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, pr.getInt("brilhoAntes", 100))
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, pr.getInt("modoAntes", 0))
            }
        } catch (e: Exception) { Log.w("EscuroTotal", e) }
        pr.edit().remove("brilhoAntes").remove("modoAntes").apply()
    }

    // ---------- "Extra escuro" do próprio Android ----------
    fun extraExiste(): Boolean = try {
        val r = Resources.getSystem()
        val id = r.getIdentifier("config_reduceBrightColorsAvailable", "bool", "android")
        id != 0 && r.getBoolean(id)
    } catch (e: Exception) { false }

    fun definirExtra(c: Context, v: Boolean) {
        p(c).edit().putBoolean("extra", v).apply()
        aplicarExtra(c)
        atualizar(c)
    }

    private fun aplicarExtra(c: Context) {
        if (!extraExiste() || !podeSeguro(c)) return
        val querer = ligado(c) && extra(c)
        // Só desliga o que este app ligou: se a pessoa usa o Extra escuro por conta própria, fica como está.
        if (!querer && !p(c).getBoolean("extraNosso", false)) return
        try {
            val cr = c.contentResolver
            if (querer) Settings.Secure.putInt(cr, "reduce_bright_colors_level", (intensidade(c) * 0.75f).roundToInt())
            Settings.Secure.putInt(cr, "reduce_bright_colors_activated", if (querer) 1 else 0)
            p(c).edit().putBoolean("extraNosso", querer).apply()
        } catch (e: Exception) { Log.w("EscuroTotal", e) }
    }

    // ---------- modo escuro e forçar escuro ----------
    fun modoEscuro(c: Context) =
        c.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    fun definirModoEscuro(c: Context, v: Boolean) {
        if (Ponte.autorizado()) {
            Ponte.fundo { Ponte.rodar("cmd uimode night ${if (v) "yes" else "no"}"); depois() }
        } else {
            try {
                c.getSystemService(UiModeManager::class.java).nightMode =
                    if (v) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
            } catch (e: Exception) { Log.w("EscuroTotal", e) }
            depois()
        }
    }

    private fun depois() { principal.postDelayed({ avisar() }, 700) }

    fun forcarAtivo(): Boolean = try {
        val pr = Runtime.getRuntime().exec(arrayOf("getprop", PROP))
        val t = pr.inputStream.bufferedReader().readText().trim()
        pr.waitFor()
        t == "true" || t == "1"
    } catch (e: Exception) { false }

    /** Chamar fora da linha principal. */
    fun definirForcar(c: Context, v: Boolean): Boolean {
        val ok = Ponte.rodar("setprop $PROP $v") && forcarAtivo() == v
        if (ok) {
            p(c).edit().putBoolean("forcar", v).apply()
            if (v && !modoEscuro(c)) Ponte.rodar("cmd uimode night yes")
            // Os apps só leem a opção ao abrir: fecha os que estão parados em segundo plano.
            Ponte.rodar("am kill-all")
        }
        depois()
        return ok
    }

    fun reaplicarForcar(c: Context) {
        if (forcar(c) && Ponte.autorizado() && !forcarAtivo()) definirForcar(c, true)
        if (forcar(c) && forcarAtivo()) Avisos.limpar(c)
    }

    // ---------- horário ----------
    fun definirHorario(c: Context, ativo: Boolean, inicio: Int = inicio(c), fim: Int = fim(c)) {
        p(c).edit().putBoolean("horario", ativo).putInt("inicio", inicio).putInt("fim", fim).apply()
        if (ativo) seguirHorario(c) else agendar(c)
        atualizar(c)
    }

    /** Deixa o filtro como o horário manda agora e agenda as próximas trocas. */
    fun seguirHorario(c: Context) {
        val deve = Horario.dentro(Horario.minutoDe(System.currentTimeMillis()), inicio(c), fim(c))
        if (deve != ligado(c)) { if (deve) ligar(c) else desligar(c) }
        agendar(c)
    }

    fun agendar(c: Context) {
        marcar(c, Acoes.LIGAR_HORA, 1, inicio(c))
        marcar(c, Acoes.DESLIGAR_HORA, 2, fim(c))
    }

    private fun marcar(c: Context, acao: String, codigo: Int, minuto: Int) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, codigo, Intent(c, Acoes::class.java).setAction(acao),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        if (!horario(c) || inicio(c) == fim(c)) return
        val quando = Horario.proximo(System.currentTimeMillis(), minuto)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
    }

    /** Depois de reiniciar o celular ou atualizar o app. */
    fun retomar(c: Context) {
        if (horario(c)) seguirHorario(c)
        if (ligado(c)) ligar(c)
        atualizar(c)
    }

    private val notificar = Runnable { FiltroService.vivo?.notificar() }

    private fun atualizar(c: Context) {
        try { TileService.requestListeningState(c, ComponentName(c, Botao::class.java)) } catch (_: Exception) {}
        // Junta as mudanças seguidas (arrastar a barra) numa só notificação.
        principal.removeCallbacks(notificar)
        principal.postDelayed(notificar, 200)
        avisar()
    }
}
