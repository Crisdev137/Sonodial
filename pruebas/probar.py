"""Abre la app en un Android virtual, la usa como una persona y guarda capturas."""
import os, re, subprocess, sys, time

PKG = "com.sonodial.player"
OUT = "capturas"
os.makedirs(OUT, exist_ok=True)
fails = []


def adb(*a, raw=False, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120)
    return r.stdout if raw else (r.stdout + r.stderr).decode("utf8", "replace")


def sh(c):
    return adb("shell", c)


def shot(name):
    open(f"{OUT}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p", raw=True))


def nodes():
    for _ in range(4):
        sh("uiautomator dump /sdcard/u.xml")
        x = sh("cat /sdcard/u.xml")
        if "<hierarchy" in x:
            break
        time.sleep(1)
    out = []
    for m in re.finditer(r'<node [^>]*>', x):
        n = m[0]
        g = lambda k: re.search(k + r'="([^"]*)"', n)[1]
        b = list(map(int, re.findall(r"\d+", g("bounds"))))
        out.append((g("text"), g("content-desc"), b))
    return out


def find(t, last=False):
    r = [b for (x, d, b) in nodes() if t in (x, d) and b[3] > b[1] and b[1] < H]
    return (r[-1] if last else r[0]) if r else None


def tap(t, wait=1.5, last=False):
    b = find(t, last)
    if not b:
        check(f"existe el boton '{t}'", False)
        return
    sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}")
    time.sleep(wait)


def check(name, good, extra=""):
    print(("OK    " if good else "FALLA ") + name, extra)
    if not good:
        fails.append(name)


def state():
    s = sh("dumpsys media_session")
    i = s.find(PKG)
    m = re.search(r"state=PlaybackState \{state=(?:\w+\()?(\d)", s[i:])
    t = re.search(r"description=([^\n]*)", s[i:])
    return (m[1] if m else None), (t[1] if t else "")


W, H = map(int, re.search(r"(\d+)x(\d+)", sh("wm size"))[0].split("x"))
sh("settings put system system_locales es-MX")
print(adb("install", "-r", sys.argv[1]))
sh(f"cmd locale set-app-locales {PKG} --locales es-MX")
adb("logcat", "-c")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
shot("01-permiso")
sdk = int(sh("getprop ro.build.version.sdk"))
perm = "READ_MEDIA_AUDIO" if sdk >= 33 else "READ_EXTERNAL_STORAGE"
sh(f"pm grant {PKG} android.permission.{perm}")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5)
shot("02-inicio")
home = [n[0] for n in nodes()]
check("encuentra la musica sola", "Ceniza Dulce" in home, str(home)[:300])
check("oculta los audios cortos", "Clip Corto" not in home)
tap("Biblioteca"); tap("Todas las canciones", 2); tap("Vidrio Negro", 4)
st = state(); check("suena", st[0] == "3", str(st)); shot("03-sonando")
sh("svc power stayon true"); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("04-notificacion"); sh("cmd statusbar collapse"); time.sleep(1)
# abrir el reproductor tocando el mini
tap("Vidrio Negro", 2, last=True); shot("05-reproductor")
txt = [n[0] for n in nodes()]; check("calidad Hi-Res del FLAC de 24 bits", "Hi-Res" in txt, str(txt)[:300])
b = find("Me gusta")
if b: sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(1)
check("me gusta", find("Te gusta. Mantén presionado para quitarlo") is not None)
tap("Siguiente", 2, last=True); st2 = state(); check("siguiente", st2[1] != st[1] and st2[0] == "3", str(st2)); shot("06-siguiente")
tap("Pausar", 1.5, last=True); check("pausa", state()[0] == "2", str(state()))
tap("Reproducir", 1.5, last=True); check("sigue", state()[0] == "3", str(state()))
now = state()[1]; tap("Aleatorio", 1.5, last=True); check("aleatorio no corta la cancion", state()[1] == now and state()[0] == "3", str(state()))
b = find("Volumen")
if b:
    def vol():
        return int(re.search(r"volume is (\d+)", sh("media volume --stream 3 --get"))[1])
    top = int(re.search(r"\.\.(\d+)\]", sh("media volume --stream 3 --get"))[1])
    y = (b[1]+b[3])//2; r = (b[3]-b[1])/4; v0 = vol()
    sh(f"input swipe {b[0]+(b[2]-b[0])*9//10} {y} {b[0]+(b[2]-b[0])*7//10} {y} 300"); time.sleep(.8)
    check("tocar la linea no cambia el volumen", vol() == v0, f"{v0} -> {vol()}")
    x = int(b[0] + r + (b[2]-b[0]-2*r) * v0 / top)
    sh(f"input swipe {x} {y} {b[0]+(b[2]-b[0])*8//10} {y} 500"); time.sleep(.8)
    check("arrastrar el circulo cambia el volumen del celular", vol() > v0, f"{v0} -> {vol()} de {top}")
    shot("07-volumen")
# media bajada y suelta: debe cerrarse siguiendo el dedo
sh(f"input swipe {W//2} {H//4} {W//2} {H*9//10} 600 & sleep 0.45; screencap -p /sdcard/m.png; wait"); adb("pull", "/sdcard/m.png", f"{OUT}/08-cerrando.png"); time.sleep(1.5)
shot("09-cerrado"); check("se cierra al bajar", find("Biblioteca") is not None and find("Volumen") is None)
b = find("Siguiente"); sh(f"input swipe {W//2} {(b[1]+b[3])//2 if b else H*85//100} {W//2} {H//5} 350"); time.sleep(1.5)
check("se abre al subir", find("Volumen") is not None); shot("10-abierto")
sh("input keyevent 4"); time.sleep(1.5); check("atras cierra el reproductor", find("Volumen") is None)
print([n for n in nodes() if n[0] or n[1]])
tap("Biblioteca", 1.5, last=True); shot("11-biblioteca")
tap("Todas las canciones", 2); shot("12-canciones"); tap("Tierra Roja", 3); tap("Tierra Roja", 2, last=True); shot("13-portada-clara")
sh("input keyevent 4"); time.sleep(1); tap("Sin Portada", 3); tap("Sin Portada", 2, last=True); shot("14-sin-portada"); sh("input keyevent 4"); time.sleep(1)
sh("input keyevent 4"); time.sleep(1); check("atras vuelve a Biblioteca", find("Todas las canciones") is not None)
tap("Tus me gusta", 1.5, last=True); shot("15-me-gusta"); check("la cancion esta en me gusta", find("Vidrio Negro") is not None); sh("input keyevent 4"); time.sleep(1)
tap("Buscar", 2, last=True); check("el teclado se abre solo", "mInputShown=true" in sh("dumpsys input_method"))
sh("input text kilometro"); time.sleep(1.5); shot("16-buscar"); check("busca sin acentos", find("Kilómetro Cero") is not None)
# en segundo plano y con la pantalla apagada
sh("input keyevent 3"); time.sleep(1); sh("input keyevent 223"); time.sleep(12)
check("suena con la pantalla apagada", state()[0] == "3", str(state())); sh("input keyevent 224"); time.sleep(1.5); shot("17-bloqueo"); sh("wm dismiss-keyguard"); time.sleep(1)
# musica nueva con la app abierta
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2); sh("input keyevent 4"); time.sleep(1); sh("input keyevent 4"); time.sleep(1)
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(1); tap("Inicio", 1, last=True)
adb("push", "musica/99.mp3", "/sdcard/Music/99.mp3"); sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/99.mp3"); time.sleep(8)
check("agrega sola la musica nueva", find("Recien Llegada") is not None); shot("18-nueva")
print(sh(f"dumpsys gfxinfo {PKG} | head -24")); print(sh(f"dumpsys meminfo {PKG} | grep -i 'TOTAL'"))
log = adb("logcat", "-d"); open(f"{OUT}/log.txt", "w").write(log)
crash = "FATAL EXCEPTION" in log and PKG in log[log.find("FATAL EXCEPTION"):log.find("FATAL EXCEPTION")+400]
check("no se cierra sola", not crash, log[log.find("FATAL EXCEPTION"):][:2500] if crash else "")
print("FALLAS:", fails)
sys.exit(1 if fails else 0)
