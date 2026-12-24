package com.meuapp.escurototal

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.StatusBarManager
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

@SuppressLint("SetTextI18n", "UseSwitchCompatOrMaterialCode")
class TelaPrincipal : Activity() {
    private val ambar = 0xFFF2B66D.toInt()
    private val texto = 0xFFE4E1DC.toInt()
    private val apagado = 0xFF9A958D.toInt()
    private val cartaoCor = 0xFF101010.toInt()

    private lateinit var lua: LuaView
    private lateinit var estado: TextView
    private lateinit var valor: TextView
    private lateinit var barra: SeekBar
    private lateinit var cartaoPermissao: View
    private lateinit var brilho: Linha
    private lateinit var extra: Linha
    private lateinit var escuro: Linha
    private lateinit var forcar: Linha
    private lateinit var horario: Linha
    private lateinit var inicio: TextView
    private lateinit var fim: TextView
    private lateinit var horas: View
    private lateinit var shizukuTexto: TextView
    private lateinit var shizukuBotao: TextView
    private lateinit var bateria: View

    private val ouvinte = { mostrar() }
    private var ligarAoVoltar = false
    private var brilhoAoVoltar = false
    private var ocupado = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        montar()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() {
        super.onResume()
        Controle.ouvir(ouvinte)
        if (ligarAoVoltar) { ligarAoVoltar = false; if (Controle.podeSobrepor(this)) Controle.ligar(applicationContext) }
        if (brilhoAoVoltar) {
            brilhoAoVoltar = false
            if (Controle.podeBrilho(this)) Controle.definirBrilhoMinimo(applicationContext, true)
        }
        // Se o sistema encerrou o filtro, volta com ele.
        if (Controle.ligado(this) && FiltroService.vivo == null) Controle.ligar(applicationContext)
        mostrar()
    }

    override fun onConfigurationChanged(n: android.content.res.Configuration) {
        super.onConfigurationChanged(n)
        mostrar()
    }

    override fun onPause() { Controle.parar(ouvinte); super.onPause() }

    // ---------- montagem ----------
    private fun montar() {
        val rolagem = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(32))
        }
        rolagem.addView(col, MATCH_PARENT, WRAP_CONTENT)

        lua = LuaView(this).apply {
            contentDescription = "Escurecer a tela"
            setOnClickListener { tocarLua() }
        }
        col.addView(lua, LinearLayout.LayoutParams(dp(188), dp(188)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        estado = rotulo("", 20f, texto, true).apply { gravity = Gravity.CENTER }
        col.addView(estado, larg(8))

        val topo = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        topo.addView(rotulo("Intensidade", 16f, texto), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        valor = rotulo("", 16f, ambar, true)
        topo.addView(valor)
        col.addView(topo, larg(24))
        barra = SeekBar(this).apply {
            min = 5; max = 100
            contentDescription = "Intensidade do filtro"
            progressTintList = ColorStateList.valueOf(ambar)
            thumbTintList = ColorStateList.valueOf(ambar)
            progressBackgroundTintList = ColorStateList.valueOf(0xFF6A6A6A.toInt())
            setPadding(dp(12), dp(14), dp(12), dp(14))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, daPessoa: Boolean) {
                    if (daPessoa) Controle.definirIntensidade(applicationContext, v)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        col.addView(barra, larg(0).apply { marginStart = -dp(8); marginEnd = -dp(8) })

        cartaoPermissao = cartao().apply {
            addView(rotulo("Falta uma permissão", 16f, texto, true))
            addView(rotulo("Para escurecer a tela, permita que o app apareça sobre os outros.", 14f, apagado), larg(4))
            addView(botao("Permitir") { pedirSobrepor() }, larg(12))
        }
        col.addView(cartaoPermissao, larg(16))

        brilho = Linha("Baixar o brilho junto", "Leva o brilho ao mínimo e devolve ao desligar") { v ->
            if (v && !Controle.podeBrilho(this)) {
                brilhoAoVoltar = true
                abrir(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } else Controle.definirBrilhoMinimo(applicationContext, v)
        }
        extra = Linha("Extra escuro do Android", "") { v ->
            if (v && !Controle.podeSeguro(this)) precisaShizuku() else Controle.definirExtra(applicationContext, v)
        }
        col.addView(grupo("Escurecer ainda mais", brilho.vista, extra.vista), larg(28))

        escuro = Linha("Modo escuro do celular", "") { v ->
            Controle.definirModoEscuro(applicationContext, v)
            lua.postDelayed({
                if (Controle.modoEscuro(this) != v && !Ponte.autorizado()) precisaShizuku()
            }, 900)
        }
        forcar = Linha("Forçar escuro nos apps brancos", "") { v ->
            if (!Ponte.autorizado()) precisaShizuku()
            else {
                ocupado = true
                Ponte.fundo {
                    val ok = Controle.definirForcar(applicationContext, v)
                    runOnUiThread {
                        ocupado = false
                        aviso(if (!ok) "O celular não aceitou essa opção"
                              else if (v) "Pronto. Se um app continuar branco, feche e abra de novo"
                              else "Desligado. Feche e abra os apps para voltar ao normal")
                        mostrar()
                    }
                }
            }
        }
        val sh = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        shizukuTexto = rotulo("", 14f, apagado)
        shizukuBotao = botao("") { tocarShizuku() }
        sh.addView(shizukuTexto)
        sh.addView(shizukuBotao, larg(12))
        col.addView(grupo("Celular e apps", escuro.vista, forcar.vista, sh), larg(28))

        horario = Linha("Ligar no horário", "") { v -> Controle.definirHorario(applicationContext, v) }
        inicio = botao("") { escolher(true) }
        fim = botao("") { escolher(false) }
        horas = LinearLayout(this).apply {
            setPadding(dp(16), 0, dp(16), dp(16))
            addView(inicio, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(fim, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        }
        col.addView(grupo("Horário automático", horario.vista, horas), larg(28))

        val atalho = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(rotulo("Ligue e desligue puxando a barra do alto da tela, sem abrir o app.", 14f, apagado))
            addView(botao("Adicionar botão") { adicionarBotao() }, larg(12))
        }
        col.addView(grupo("Botão na barra de atalhos", atalho), larg(28))

        bateria = cartao().apply {
            addView(rotulo("Evitar que o celular feche o filtro", 16f, texto, true))
            addView(rotulo("A economia de bateria pode encerrar o app sozinha.", 14f, apagado), larg(4))
            addView(botao("Liberar") {
                abrir(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }, larg(12))
        }
        col.addView(bateria, larg(28))

        setContentView(rolagem)
    }

    // ---------- estado na tela ----------
    private fun mostrar() {
        val on = Controle.ligado(this)
        val i = Controle.intensidade(this)
        lua.ligado = on
        lua.intensidade = i
        estado.text = if (on) "Tela escurecida" else "Desligado"
        valor.text = "$i%"
        if (barra.progress != i) barra.progress = i
        cartaoPermissao.visibility = se(!Controle.podeSobrepor(this))

        brilho.marcar(Controle.brilhoMinimo(this) && Controle.podeBrilho(this))
        extra.vista.visibility = se(Controle.extraExiste())
        extra.detalhe(if (Controle.podeSeguro(this)) "Escurece também a barra do alto e a tela de bloqueio"
                      else "Precisa autorizar o Shizuku uma vez")
        extra.marcar(Controle.extra(this) && Controle.podeSeguro(this))

        escuro.detalhe("Usa o tema escuro nos menus e nos apps que têm")
        escuro.marcar(Controle.modoEscuro(this))
        val ok = Ponte.autorizado()
        val rodando = Ponte.rodando()
        forcar.detalhe("Alguns apps podem ficar com cores estranhas")
        if (!ocupado) Ponte.fundo {
            val ativo = Controle.forcarAtivo()
            runOnUiThread { if (!ocupado) forcar.marcar(ativo) }
        }
        shizukuTexto.text = when {
            ok -> "Shizuku conectado. Depois de reiniciar o celular, inicie o Shizuku: o escuro nos apps volta sozinho."
            rodando -> "Autorize este app no Shizuku para forçar o escuro nos apps. As outras permissões são liberadas junto."
            Ponte.instalado(this) -> "O Shizuku está parado. Abra-o e toque em Iniciar para usar esta parte."
            else -> "Forçar o escuro nos apps depende do Shizuku, que não está instalado."
        }
        shizukuTexto.setTextColor(apagado)
        shizukuBotao.visibility = se(!ok)
        shizukuBotao.text = when {
            rodando -> "Autorizar"
            Ponte.instalado(this) -> "Abrir o Shizuku"
            else -> "Instalar o Shizuku"
        }

        val h = Controle.horario(this)
        horario.marcar(h)
        horario.detalhe(if (h) "Liga às ${Horario.texto(Controle.inicio(this))} e desliga às ${Horario.texto(Controle.fim(this))}"
                        else "Escurece e volta ao normal sozinho, todo dia")
        horas.visibility = se(h)
        inicio.text = "Liga ${Horario.texto(Controle.inicio(this))}"
        fim.text = "Desliga ${Horario.texto(Controle.fim(this))}"
        bateria.visibility = se(!Controle.semRestricaoBateria(this))
    }

    private fun se(v: Boolean) = if (v) View.VISIBLE else View.GONE

    // ---------- ações ----------
    private fun tocarLua() {
        if (!Controle.podeSobrepor(this)) pedirSobrepor()
        else if (!Controle.alternar(applicationContext)) aviso("O celular não deixou ligar o filtro agora")
    }

    private fun pedirSobrepor() {
        ligarAoVoltar = true
        abrir(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun precisaShizuku() {
        mostrar()
        if (Ponte.rodando()) tocarShizuku()
        else aviso(if (Ponte.instalado(this)) "Abra o Shizuku e toque em Iniciar primeiro" else "Instale o Shizuku primeiro")
    }

    private fun tocarShizuku() {
        if (Ponte.rodando()) {
            try {
                // Depois de negar com "não perguntar de novo", só dá para mudar dentro do Shizuku.
                if (Shizuku.shouldShowRequestPermissionRationale()) {
                    aviso("Autorize em Shizuku > Aplicativos autorizados"); abrirShizuku()
                } else Shizuku.requestPermission(7)
            } catch (e: Throwable) { aviso("Atualize o Shizuku e tente de novo") }
        } else abrirShizuku()
    }

    private fun abrirShizuku() {
        val i = packageManager.getLaunchIntentForPackage(Ponte.PACOTE)
        if (i != null) abrir(i)
        else abrir(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${Ponte.PACOTE}")))
    }

    private fun escolher(deInicio: Boolean) {
        val m = if (deInicio) Controle.inicio(this) else Controle.fim(this)
        TimePickerDialog(this, R.style.Dialogo, { _, h, min ->
            val novo = h * 60 + min
            val outro = if (deInicio) Controle.fim(this) else Controle.inicio(this)
            if (novo == outro) aviso("Os dois horários não podem ser iguais")
            else if (deInicio) Controle.definirHorario(applicationContext, true, inicio = novo)
            else Controle.definirHorario(applicationContext, true, fim = novo)
        }, m / 60, m % 60, true).show()
    }

    private fun adicionarBotao() {
        val comp = ComponentName(this, Botao::class.java)
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                comp, "Escuro Total", Icon.createWithResource(this, R.drawable.ic_lua), mainExecutor) { r ->
                if (r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) aviso("O botão já está na barra")
            }
        } else if (Ponte.autorizado()) Ponte.fundo {
            val ok = Ponte.rodar("cmd statusbar add-tile ${comp.flattenToString()}")
            runOnUiThread { aviso(if (ok) "Botão adicionado. Puxe a barra do alto para ver" else MANUAL) }
        } else aviso(MANUAL)
    }

    private fun abrir(i: Intent) {
        try { startActivity(i) } catch (e: ActivityNotFoundException) {
            // Alguns celulares não têm a tela específica: abre a página do app nas Configurações.
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            catch (_: Exception) { aviso("Não foi possível abrir essa tela") }
        }
    }

    private fun aviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    // ---------- peças ----------
    private fun rotulo(t: String, tam: Float, cor: Int, forte: Boolean = false) = TextView(this).apply {
        text = t; textSize = tam; setTextColor(cor)
        setLineSpacing(0f, 1.12f)
        if (forte) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun larg(topo: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(topo) }

    private fun forma(cor: Int, raio: Int) = GradientDrawable().apply { setColor(cor); cornerRadius = dp(raio).toFloat() }

    private fun cartao() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = forma(cartaoCor, 16)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun grupo(titulo: String, vararg vistas: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(rotulo(titulo, 14f, apagado, true).apply { isAccessibilityHeading = true })
        val caixa = LinearLayout(this@TelaPrincipal).apply {
            orientation = LinearLayout.VERTICAL
            background = forma(cartaoCor, 16)
            clipToOutline = true
            vistas.forEach { addView(it, MATCH_PARENT, WRAP_CONTENT) }
        }
        addView(caixa, larg(8))
    }

    private fun botao(t: String, acao: () -> Unit) = rotulo(t, 15f, ambar, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = RippleDrawable(ColorStateList.valueOf(0x33F2B66D), forma(0xFF241C12.toInt(), 12), null)
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(v, i)
                i.className = android.widget.Button::class.java.name
            }
        }
        setOnClickListener { acao() }
    }

    /** Linha com título, explicação e chave. A linha inteira responde ao toque. */
    private inner class Linha(titulo: String, sub: String, private val mudar: (Boolean) -> Unit) {
        private val chave = Switch(this@TelaPrincipal).apply {
            isClickable = false; isFocusable = false; background = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val estados = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(estados, intArrayOf(ambar, 0xFFB5B5B5.toInt()))
            trackTintList = ColorStateList(estados, intArrayOf(ambar, 0xFF8A8A8A.toInt()))
        }
        private val explica = rotulo(sub, 14f, apagado)
        val vista = LinearLayout(this@TelaPrincipal).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(16), dp(12), dp(12), dp(12))
            val textos = LinearLayout(this@TelaPrincipal).apply {
                orientation = LinearLayout.VERTICAL
                addView(rotulo(titulo, 16f, texto))
                addView(explica, larg(2))
            }
            addView(textos, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
            addView(chave)
            background = RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null, forma(-1, 0))
            isFocusable = true
            setOnClickListener { val novo = !chave.isChecked; chave.isChecked = novo; mudar(novo) }
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(v, i)
                    i.className = Switch::class.java.name
                    i.isCheckable = true
                    i.isChecked = chave.isChecked
                }
            }
        }
        fun marcar(v: Boolean) { if (chave.isChecked != v) chave.isChecked = v }
        fun detalhe(t: String) { if (explica.text.toString() != t) explica.text = t }
    }

    companion object {
        private const val MANUAL = "Puxe a barra do alto, toque no lápis e arraste “Escuro Total” para cima"
    }
}
