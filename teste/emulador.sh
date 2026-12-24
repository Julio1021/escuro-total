#!/usr/bin/env bash
# Confere no Android 12 (o mesmo do Qin 3 Ultra) o filtro, o botão, o horário e o Shizuku.
PKG=com.meuapp.escurototal
mkdir -p saida
exec > >(tee saida/registro.txt) 2>&1
shot() { sleep 1.5; adb exec-out screencap -p > "saida/$1.png"; }
ver() { if [ "$2" = "$3" ]; then echo "PASSOU $1 ($2)"; else echo "FALHOU $1: veio '$2', esperado '$3'"; fi; }
sh_() { adb shell "$@" | tr -d '\r'; }
camada() { sh_ dumpsys window windows | grep -A25 'Window #.*Escuro Total' | grep -oE 'alpha=[0-9.]+' | head -1; }
adb logcat -c
adb install -r shizuku.apk; adb install -r escuro-total.apk
sh_ cmd uimode night no
sh_ settings put system screen_brightness 120
sh_ am start -W -n $PKG/.TelaPrincipal
shot 01-primeira-vez
python3 teste/tocar.py "Escurecer a tela"; shot 02-pede-permissao
sh_ input keyevent BACK

# Shizuku iniciado e autorizado
LIB=$(sh_ pm path moe.shizuku.privileged.api | head -1 | sed 's/package://;s/base.apk//')
sh_ am start -n moe.shizuku.privileged.api/moe.shizuku.manager.MainActivity; sleep 6
sh_ "${LIB}lib/x86_64/libshizuku.so"
sleep 4
sh_ am start -n $PKG/.TelaPrincipal; sleep 2
python3 teste/tocar.py "Autorizar"; sleep 2; shot 03-dialogo-shizuku
python3 teste/tocar.py "all the time" 2 ; sleep 5
ver "permissão segura" "$(sh_ dumpsys package $PKG | grep -c 'WRITE_SECURE_SETTINGS: granted=true')" 1
ver "sobrepor" "$(sh_ appops get $PKG SYSTEM_ALERT_WINDOW | grep -c allow)" 1
ver "bateria" "$(sh_ cmd deviceidle whitelist | grep -c $PKG)" 1
shot 04-autorizado

python3 teste/tocar.py "Forçar escuro"; sleep 5
ver "forçar escuro" "$(sh_ getprop debug.hwui.force_dark)" true
ver "modo escuro" "$(sh_ cmd uimode night)" "Night mode: yes"
shot 05-forcado
sh_ am force-stop $PKG; sh_ am start -W -n $PKG/.TelaPrincipal; sleep 1
python3 teste/tocar.py "Baixar o brilho"; sleep 1
sh_ input swipe 500 500 500 1700 200; sleep 1
python3 teste/tocar.py "Escurecer a tela" 1; sleep 2
ver "camada 50%" "$(camada)" "alpha=0.4"
echo "brilho com filtro: $(sh_ settings get system screen_brightness)"
shot 06-ligado
# No máximo, o toque precisa chegar a OUTRO app (Configurações)
python3 - <<'PY'
import re,subprocess
sh=lambda c:subprocess.run(["adb","shell",c],capture_output=True,text=True).stdout
sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
m=re.search(r'content-desc="Intensidade do filtro"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
a,b,c,d=map(int,m.groups()); y=(b+d)//2; sh(f"input swipe {(a+c)//2} {y} {c-4} {y} 500")
PY
sleep 1
echo "camada no máximo: $(camada)"
# (as Configurações escondem camadas de outros apps; a tela inicial não)
sh_ input keyevent HOME; sleep 3
A1=$(sh_ dumpsys activity activities | grep -m1 -oE 'ResumedActivity.*')
shot 06b-inicio-maximo
python3 teste/tocar.py "Chrome" 1; sleep 4
A2=$(sh_ dumpsys activity activities | grep -m1 -oE 'ResumedActivity.*')
shot 06c-chrome-maximo
ver "toque chegou a outro app no máximo" "$([ "$A1" != "$A2" ] && echo sim)" sim
echo "$A1 -> $A2"
sh_ input keyevent HOME
sh_ am start -W -n $PKG/.TelaPrincipal; sleep 1
python3 teste/tocar.py "Escurecer a tela" 1; sleep 2
ver "toque atravessou e desligou" "$(camada)" ""
ver "brilho devolvido" "$(sh_ settings get system screen_brightness)" 120
shot 07-desligado
# Botão da barra
sh_ cmd statusbar add-tile $PKG/$PKG.Botao; sleep 2
sh_ cmd statusbar click-tile $PKG/$PKG.Botao; sleep 3
ver "botão ligou" "$([ -n "$(camada)" ] && echo sim)" sim
sh_ cmd statusbar expand-settings; shot 08-barra
sh_ cmd statusbar collapse; sleep 1
sh_ cmd statusbar expand-notifications; shot 09-notificacao
sh_ cmd statusbar collapse
sh_ cmd statusbar click-tile $PKG/$PKG.Botao; sleep 3
ver "botão desligou" "$(camada)" ""
# Tela: resto da rolagem e horário
sh_ am start -W -n $PKG/.TelaPrincipal; sleep 1
python3 teste/tocar.py "Ligar no horário"; sleep 2
sh_ input swipe 500 1500 500 300 300; shot 10-horario
sh_ dumpsys alarm | grep -A3 "$PKG" | head -20
# Horário: o relógio chega à hora de desligar e à de ligar
adb root; sleep 3; adb wait-for-device
sh_ settings put global auto_time 0
sh_ date 122505592026.50; sh_ am broadcast -a android.intent.action.TIME_SET >/dev/null; sleep 18
ver "horário desligou às 6h" "$(camada)" ""
sh_ date 122519592026.50; sh_ am broadcast -a android.intent.action.TIME_SET >/dev/null; sleep 18
ver "horário ligou às 20h" "$([ -n "$(camada)" ] && echo sim)" sim
# Reinício: o filtro volta conforme o horário
sh_ "dumpsys alarm | grep -c 'tag=.*$PKG'"
adb reboot; adb wait-for-device; until [ "$(sh_ getprop sys.boot_completed)" = 1 ]; do sleep 2; done; sleep 35
echo "hora do aparelho: $(sh_ date)"; echo "camada após reinício: $(camada)"
sh_ dumpsys notification --noredact | grep -E "Inicie o Shizuku" | head -1
shot 11-reiniciado
adb logcat -d | grep -E "EscuroTotal|FATAL|AndroidRuntime|$PKG.*(Exception|untrusted)" | head -60
exit 0
