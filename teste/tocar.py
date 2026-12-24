"""Toca no primeiro elemento da tela cujo texto contém o pedido."""
import re, subprocess, sys
def sh(c): return subprocess.run(["adb", "shell", c], capture_output=True, text=True).stdout
alvo = sys.argv[1].lower()
for tentativa in range(int(sys.argv[2]) if len(sys.argv) > 2 else 5):
    sh("uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml")
    for n in re.findall(r"<node [^>]*>", x):
        t = (re.search(r' text="([^"]*)"', n).group(1) + "|" + re.search(r'content-desc="([^"]*)"', n).group(1)).lower()
        if alvo in t:
            a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
            if d > b: sh(f"input tap {(a+c)//2} {(b+d)//2}"); print("OK toque:", alvo); sys.exit()
    sh("input swipe 500 1300 500 700 300")
print("FALHA toque:", alvo)
