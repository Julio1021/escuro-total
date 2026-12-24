package com.meuapp.escurototal

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Executa comandos do sistema com a autorização do Shizuku. */
object Ponte {
    const val PACOTE = "moe.shizuku.privileged.api"
    private val fila = Executors.newSingleThreadExecutor()

    fun fundo(bloco: () -> Unit) {
        fila.execute { try { bloco() } catch (e: Throwable) { Log.w("EscuroTotal", e) } }
    }

    fun instalado(c: Context) = try {
        c.packageManager.getPackageInfo(PACOTE, 0); true
    } catch (e: PackageManager.NameNotFoundException) { false }

    fun rodando() = try { Shizuku.pingBinder() } catch (e: Throwable) { false }

    fun autorizado() = try {
        rodando() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) { false }

    /** Devolve se o comando terminou sem erro. Nunca chamar na linha principal. */
    fun rodar(vararg comando: String): Boolean {
        if (!autorizado()) return false
        return try {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", comando.joinToString(" ") + " >/dev/null 2>&1"), null, null) as ShizukuRemoteProcess
            val fim = p.waitForTimeout(8, TimeUnit.SECONDS)
            val ok = fim && p.exitValue() == 0
            p.destroy()
            if (!ok) Log.w("EscuroTotal", "falhou: ${comando.joinToString(" ")}")
            ok
        } catch (e: Throwable) {
            Log.w("EscuroTotal", e); false
        }
    }

    /** Com o Shizuku autorizado, as permissões do próprio app são liberadas de uma vez. */
    fun liberarPermissoes(c: Context) {
        val eu = c.packageName
        if (!Controle.podeSeguro(c)) rodar("pm grant $eu android.permission.WRITE_SECURE_SETTINGS")
        if (!Controle.podeSobrepor(c)) rodar("appops set $eu SYSTEM_ALERT_WINDOW allow")
        if (!Controle.podeBrilho(c)) rodar("appops set $eu WRITE_SETTINGS allow")
        if (!Controle.semRestricaoBateria(c)) rodar("cmd deviceidle whitelist +$eu")
        Controle.avisar()
    }
}
