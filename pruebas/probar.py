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
    for _ in range(8):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml")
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


def swipe(up=True, wait=.8):
    a, b = (H*3//4, H*2//5) if up else (H*2//5, H*3//4)
    sh(f"input swipe {W//2} {a} {W//2} {b} 500"); time.sleep(wait)


def reach(t, n=14):
    """Baja por la pantalla hasta que se vea."""
    for _ in range(n):
        b = find(t)
        if b and b[1] > 0 and b[3] < H*82//100:
            return b
        swipe()
    return find(t)


def back(wait=1.2):
    sh("input keyevent 4"); time.sleep(wait)


def has(*names):
    seen = [x for n in nodes() for x in n[:2] if x]
    return all(any(t in x for x in seen) for t in names)


def hold(b, x, y, ms):
    sh(f"input swipe {(b[0]+b[2])//2} {(b[1]+b[3])//2} {x} {y} {ms}")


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
sh("settings put global window_animation_scale 0")
sh(f"cmd locale set-app-locales {PKG} --locales es-MX")
adb("logcat", "-c")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
shot("01-permiso")
sdk = int(sh("getprop ro.build.version.sdk"))
perm = "READ_MEDIA_AUDIO" if sdk >= 33 else "READ_EXTERNAL_STORAGE"
sh(f"pm grant {PKG} android.permission.{perm}")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5)
shot("02-inicio")
tap("Biblioteca"); tap("Todas las canciones", 2)
home = [n[0] for n in nodes()]
check("encuentra la musica sola", "Ceniza Dulce" in home, str(home)[:300])
check("oculta los audios cortos", "Clip Corto" not in home)
reach("Vidrio Negro"); tap("Vidrio Negro", 4)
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
tap("Todas las canciones", 2); shot("12-canciones"); reach("Tierra Roja"); tap("Tierra Roja", 3); tap("Tierra Roja", 2, last=True); shot("13-portada-clara")
sh("input keyevent 4"); time.sleep(1); reach("Sin Portada"); tap("Sin Portada", 3); tap("Sin Portada", 2, last=True); shot("14-sin-portada"); sh("input keyevent 4"); time.sleep(1)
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
check("agrega sola la musica nueva", reach("Recien Llegada") is not None); shot("18-nueva")

# ---- Etapa 2: lo que tenia la app web
tap("Inicio", 2, last=True)
for _ in range(6): swipe(False, .3)
shot("20-inicio"); order = []
for _ in range(12):
    for n in nodes():
        if n[0] and n[0] not in order: order.append(n[0])
    if len(order) and "Canción del día" in order: break
    swipe(); shot(f"21-inicio-{_}")
print("INICIO", order)
for t in ["Géneros", "Añadido recientemente", "Sencillos y EPs", "Álbumes", "Artistas", "Playlists", "Calidad de audio", "BPM", "Canción del día", "Hi-Res", "Nueva playlist"]:
    check("inicio muestra " + t, t in order)
b = find("Analizar BPM")
if not b:
    for _ in range(9):
        sh(f"input swipe {W//2} {H*45//100} {W//2} {H*60//100} 500"); time.sleep(.8)
        b = find("Analizar BPM")
        if b: break
if b:
    tap("Analizar BPM", 14); shot("22-bpm"); seen = set()
    for _ in range(4):
        bs = [n for n in nodes() if re.fullmatch(r"\d{2,3}", n[0])]
        seen |= {n[0] for n in bs}
        if not bs: break
        y = (bs[0][2][1] + bs[0][2][3]) // 2; sh(f"input swipe {W*8//10} {y} {W*2//10} {y} 500"); time.sleep(1)
    check("analiza el BPM del bombo a 128", "128" in seen and "87" not in seen, str(seen)); check("mosaico de 140", "140" in seen)
else: check("boton Analizar BPM", False)

tap("Biblioteca", 1.5, last=True)
tap("Álbumes", 1.5); shot("30-albumes"); check("albumes", has("Fondo Azul") and not has("Placas"))
tap("Fondo Azul", 2); shot("31-album"); check("pagina del album", has("Álbum (2024)", "Ceniza Dulce", "Mareal")); tap("Mareal", 2); shot("32-artista")
check("pagina del artista", has("Discografía", "3 canciones") or has("Discografía", "2 canciones")); back(); back(); back()
tap("Sencillos y EPs", 1.5); shot("33-sencillos"); tap("Placas", 2)
n = [x[0] for x in nodes() if x[0] in ("Sierra Baja", "Voltaje Lento")]; check("el album va en orden de pista", n[:2] == ["Sierra Baja", "Voltaje Lento"], str(n)); back(); back()
tap("Artistas", 1.5); shot("34-artistas"); back()
tap("Géneros", 1.5); shot("35-generos"); tap("Dubstep", 2); shot("36-genero"); check("genero", has("3 canciones", "Vidrio Negro")); back(); back()

# menu de cancion, playlist nueva
tap("Todas las canciones", 2); tap("Opciones de Kilómetro Cero", 1.5); shot("40-menu")
check("menu de la cancion", has("Reproducir siguiente", "Agregar a una playlist", "Editar información", "Ir al álbum", "Quitar de la biblioteca"))
tap("Agregar a una playlist", 1.2); shot("41-guardada-en"); tap("Nueva playlist", 1.5); sh("input text Ruta%sNocturna"); time.sleep(1); shot("42-nombre"); tap("Crear", 2)
tap("Opciones de Ceniza Dulce", 1.5); tap("Reproducir siguiente", 1.5)
tap("Opciones de Ceniza Dulce", 1.5); tap("Editar información", 1.5); shot("43-editar"); back(); back(1) if has("Guardar") else None
tap("Opciones de Ceniza Dulce", 1.5); tap("Información del archivo", 1.5); shot("44-info"); check("informacion del archivo", has("124", "Electro")); back()
back(); tap("Playlists", 1.5, last=True); shot("45-playlists"); check("playlist creada", has("Ruta Nocturna", "1 canción"))
tap("Ruta Nocturna", 1.5); shot("46-playlist"); back()

# playlist inteligente
tap("Nueva playlist inteligente", 2); shot("50-editor"); tap("Agregar regla", 1.5); shot("51-reglas"); tap("BPM", 1.5, last=True); shot("52-bpm")
check("cuenta canciones con BPM de 120 a 140", has("canciones cumplen")); tap("Listo", 1.2); tap("Agregar regla", 1.5); tap("Género", 1.5, last=True); tap("Dubstep", 1); shot("53-genero"); tap("Listo", 1.2); shot("54-editor")
check("dos reglas: 3 canciones", has("3 canciones cumplen")); tap("Crear", 2.5); shot("55-inteligente"); check("playlist inteligente", has("Opciones de Vidrio Negro", "Opciones de Sierra Baja") and not has("Opciones de Tierra Roja")); back(); shot("56-playlists"); back()

# reproductor: cola, letra, temporizador, agregar
tap("Todas las canciones", 2); reach("Vidrio Negro"); tap("Vidrio Negro", 3); tap("Vidrio Negro", 2, last=True); shot("60-reproductor")
if find("Cola de reproducción"):
    tap("Letra", 3); shot("61-letra"); check("letra del archivo", has("Primera línea de prueba", "Tercera"))
    tap("Cuarta línea", 1.5); pos = sh("dumpsys media_session"); i0 = pos.find(PKG); m = re.search(r"position=(\d+)", pos[i0:]); check("tocar una linea salta ahi", m and 29000 <= int(m[1]) < 36000, m and m[1]); back()
    tap("Aleatorio", 1, last=True) if False else None
    tap("Pausar", 1, last=True); tap("Cola de reproducción", 2); shot("62-cola")
    q = [x[1] for x in nodes() if x[1].startswith("Mover ")]; print("COLA", q)
    if len(q) >= 2:
        b1 = find(q[0]); b2 = find(q[1]); hold(b1, (b1[0]+b1[2])//2, (b2[1]+b2[3])//2 + 12, 1200); time.sleep(1.5)
        q2 = [x[1] for x in nodes() if x[1].startswith("Mover ")]; check("reordenar la cola", q2[:2] == [q[1], q[0]], str(q2)); shot("63-cola-movida")
        tap(q2[0].replace("Mover ", "Quitar ") + " de la cola", 1.5); q3 = [x[1] for x in nodes() if x[1].startswith("Mover ")]; check("quitar de la cola", q3[0] == q2[1], str(q3))
        tap("Siguiente", 1.5, last=True) if False else None
    back(); check("atras cierra solo la cola", find("Volumen") is not None)
    tap("Reproducir", 1, last=True)
    tap("Temporizador", 1.5); shot("64-temporizador"); tap("5 minutos", 1.2); tap("Temporizador", 1.5); check("temporizador", has("Se detiene en 4:")); tap("Desactivar temporizador", 1)
    tap("Agregar a una playlist", 1.5, last=True); shot("65-agregar"); check("hoja Guardada en", has("Guardada en", "Ruta Nocturna")); tap("Ruta Nocturna", 1); back(); back()
else: check("botones del reproductor", False)
back()

# ajustes y respaldo de la app web
tap("Inicio", 1.5, last=True)
for _ in range(9): swipe(False, .3)
tap("Ajustes", 1.5); shot("70-ajustes"); reach("Importar respaldo"); shot("71-ajustes"); tap("Importar respaldo", 4); shot("72-elegir")
if not find("respaldo.json"):
    tap("Show roots", 1.5) if find("Show roots") else (tap("Mostrar raíces", 1.5) if find("Mostrar raíces") else None)
    for t in ("Downloads", "Descargas"):
        if find(t): tap(t, 2); break
    shot("73-elegir")
if find("respaldo.json"):
    tap("respaldo.json", 3); shot("74-respaldo"); check("importa el respaldo de la web", has("Me gusta agregados: 1. Canciones en playlists: 1.")); tap("Entendido", 1.5)
else: check("elegir el respaldo", False, str([n[:2] for n in nodes()])[:500])
tap("Biblioteca", 1.5, last=True); tap("Tus me gusta", 1.5); check("me gusta del respaldo", has("Kilómetro Cero")); back()

# estaciones: dependen de internet, asi que solo se avisa
def aviso(name, good, extra=""): print(("OK    " if good else "FALLA (red) ") + name, extra)
tap("Estaciones", 10); shot("75-estaciones"); hearts = [n for n in nodes() if n[1].startswith("Agregar ") and n[1].endswith(" a favoritas")]
aviso("carga estaciones", len(hearts) > 3, str([n[1] for n in hearts][:4]))
if hearts:
    b = hearts[0][2]; sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(1); check("guarda la estacion", has("Quitar "))
    sh(f"input tap {W//3} {(b[1]+b[3])//2}"); time.sleep(9); aviso("suena la radio", state()[0] == "3", str(state())); shot("76-radio")
    b = find("Siguiente"); sh(f"input swipe {W//2} {(b[1]+b[3])//2 if b else H*85//100} {W//2} {H//5} 350"); time.sleep(2); shot("77-radio-abierta"); check("dice En vivo", has("En vivo")); back()
tap("Audius", 9); shot("78-audius"); hearts = [n for n in nodes() if n[1].startswith("Agregar ") and n[1].endswith(" a favoritas")]
aviso("carga Audius", len(hearts) > 3, str([n[1] for n in hearts][:4]))
if hearts:
    b = hearts[0][2]; sh(f"input tap {W//3} {(b[1]+b[3])//2}"); time.sleep(9); aviso("suena Audius", state()[0] == "3", str(state())); shot("79-audius-suena")
    d = None
    for _ in range(8):
        d = next((n for n in nodes() if n[1].startswith("Descargar ")), None)
        if d: break
        swipe()
    if d:
        b = d[2]; sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(45); shot("79b-descarga"); aviso("descarga de Audius", has("ya está en tu biblioteca"), d[1])
    else: print("Audius: ninguna descargable a la vista")

# cerrar la app y volver: todo sigue
sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5); tap("Biblioteca", 1.5, last=True); tap("Playlists", 1.5); shot("80-despues")
check("todo sigue al volver a abrir", has("Ruta Nocturna", "De La Web", "Playlists inteligentes"))

# ---- Etapa 3
back(); tap("Inicio", 1.5, last=True)


def ajustes():
    tap("Inicio", 1, last=True)
    for _ in range(9): swipe(False, .25)
    tap("Ajustes", 1.5)


ajustes(); shot("90-ajustes"); reach("Carpetas excluidas"); tap("Carpetas excluidas", 1.5); shot("91-carpetas"); tap("Extra", 1); tap("Guardar", 2)
check("excluye la carpeta", has("1 carpeta")); tap("Buscar repetidas", 2); check("sin repetidas al excluir la carpeta", has("No hay canciones repetidas")); back()
tap("Carpetas excluidas", 1.5); tap("Extra", 1); tap("Guardar", 2); tap("Buscar repetidas", 2); shot("92-repetidas"); check("encuentra la repetida", has("Tono De Prueba", "Quitar 1")); tap("Quitar 1", 2); check("quita la repetida", has("No hay canciones repetidas")); back()
reach("Crossfade"); tap("Crossfade", 1.2); shot("93-crossfade"); check("crossfade encendido", has("6 segundos"))
reach("Ícono de la app"); tap("Ícono de la app", 2); shot("94-icono"); tap("Coral", 1); tap("Claro", 1); shot("95-icono-coral"); tap("Aplicar", 3)
q = sh("cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + PKG) + sh(f"dumpsys package {PKG} | grep -A12 enabledComponents")
check("cambia el icono", "Icon_coral_claro" in q, q[-300:])
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)
if not has("Ícono de la app"): ajustes(); reach("Ícono de la app")
tap("Ícono de la app", 2); tap("Clásico", 1); tap("Oscuro", 1); tap("Aplicar", 3); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)
ajustes(); reach("Idioma"); tap("Idioma", 1.5); shot("96-idioma"); tap("Français", 4); shot("97-frances"); check("cambia a frances", has("Accueil", "Bibliothèque"))
reach("Langue", 8); tap("Langue", 1.5); tap("Utilise la langue du téléphone", 4, last=True); check("vuelve al idioma del celular", has("Biblioteca"))
ajustes(); reach("Last.fm"); tap("Last.fm", 2); shot("98-lastfm"); check("pasos de Last.fm", has("Shared Secret")); back(1)
if has("Shared Secret"): back()

# artista real: foto y biografia
tap("Biblioteca", 1.5, last=True); tap("Artistas", 5); shot("100-artistas"); tap("Björk", 8); shot("101-bjork"); aviso("biografia de Wikipedia", has("Wikipedia")); back(); back()

# letra: compartir y traducir
tap("Todas las canciones", 2); reach("Vidrio Negro"); tap("Vidrio Negro", 3); tap("Vidrio Negro", 2, last=True); tap("Letra", 2.5); shot("110-letra")
check("botones de la letra", has("Compartir", "Cerrar", "Traducir"))
tap("Traducir", 1.5); shot("111-idiomas"); tap("English", 12); shot("112-traduccion"); aviso("traduce la letra", has("line"))
if has("no respondió"): tap("Entendido", 1)
tap("Tercera", 1)
tap("Compartir", 1.5); [tap(x, .8) for x in [l for l in ("Primera línea de prueba", "Tercera", "Cuarta línea", "La última") if find(l)][:2]]; shot("113-elegir"); check("elige lineas", has("2 de 6 líneas")); tap("Compartir", 3); shot("114-historia")
for st in ("Claro", "Degradado suave", "Portada arriba", "Difuminado"): (None if find(st) else sh(f"input swipe {W*8//10} {H*82//100} {W*2//10} {H*82//100} 400")); tap(st, 2); shot("115-" + st.split()[0].lower())
tap("Solo la tarjeta", 2); shot("116-tarjeta"); tap("Guardar", 3); check("guarda la imagen", has("Guardada") and "png" in sh("ls /sdcard/Pictures/Sonodial")); back()
tap("Cerrar", 1.2); back()
if reach("Opciones de Vidrio Negro"):
    tap("Opciones de Vidrio Negro", 1.5); tap("Compartir en historias", 3); shot("117-cancion"); tap("Compartir", 4, last=True); shot("118-compartir"); back(); back()
reach("Opciones de Tierra Roja"); tap("Opciones de Tierra Roja", 1.5); tap("Editar información", 2); back(1); shot("119-editar")
if reach("Editar letra", 3):
    tap("Editar letra", 2); sh("input text hola%smundo"); time.sleep(1); shot("120-editar-letra"); tap("Guardar", 1.5)
if has("Cancelar"): back()

# crossfade: la siguiente entra antes de que acabe la que suena
if not find("Opciones de Todas las canciones"):
    tap("Biblioteca", 1.5, last=True); tap("Todas las canciones", 2)
for _ in range(4): swipe(False, .3)
reach("Kilómetro Cero"); tap("Kilómetro Cero", 3); tap("Kilómetro Cero", 2, last=True); b = find("Posición"); t0 = state()[1]
if b:
    y = (b[1]+b[3])//2; sh(f"input tap {b[0]+(b[2]-b[0])*78//100} {y}"); start = time.time(); seen = None
    while time.time() - start < 18:
        if state()[1] != t0: seen = time.time() - start; break
        time.sleep(.3)
    check("crossfade: entra la siguiente antes del final", seen is not None and seen < 12, f"{seen}"); time.sleep(8); check("sigue sonando despues del crossfade", state()[0] == "3", str(state())); shot("121-crossfade")
back()

# estaciones: descargas de Audius y YouTube Music
tap("Estaciones", 3, last=True); tap("Audius", 4)
if find("Descargas"): tap("Descargas", 2); shot("130-descargas"); back()
tap("YouTube Music", 15); shot("131-youtube"); hearts = [n for n in nodes() if n[1].startswith("Agregar ") and n[1].endswith(" a favoritas")]
aviso("busca en YouTube Music", len(hearts) > 3, str([n[1] for n in hearts][:3]))
if hearts:
    b = hearts[0][2]; sh(f"input tap {W//3} {(b[1]+b[3])//2}"); time.sleep(20); aviso("suena YouTube Music", state()[0] == "3", str(state())); shot("132-youtube-suena")
print(sh(f"dumpsys gfxinfo {PKG} | head -24")); print(sh(f"dumpsys meminfo {PKG} | grep -i 'TOTAL'"))
log = adb("logcat", "-d"); open(f"{OUT}/log.txt", "w").write(log)
crash = "FATAL EXCEPTION" in log and PKG in log[log.find("FATAL EXCEPTION"):log.find("FATAL EXCEPTION")+400]
check("no se cierra sola", not crash, log[log.find("FATAL EXCEPTION"):][:2500] if crash else "")
print("\n".join("REG " + l[:300] for l in log.split("\n") if " W Sonodial" in l)[:6000])
print("FALLAS:", fails)
sys.exit(1 if fails else 0)
