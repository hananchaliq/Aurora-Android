import glob
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

os.makedirs("previews", exist_ok=True)
apks = glob.glob("apk/*.apk")
assert apks, "No APK found"
apk = apks[0]


def sh(cmd, check=False):
    return subprocess.run(cmd, shell=True, capture_output=True, text=True, check=check)


def adb(args, check=False):
    return sh(f"adb {args}", check=check)


def screencap(name):
    out = os.path.join("previews", name)
    with open(out, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(f"CAPTURED {out} ({os.path.getsize(out)} bytes)", flush=True)


def dump_ui():
    adb("shell uiautomator dump /sdcard/ui.xml")
    res = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, text=True)
    try:
        return ET.fromstring(res.stdout)
    except Exception:
        return None


def parse_center(bounds_str):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2, x1, y1, x2, y2)


def tap_text(patterns, exact=False, min_y=0, max_y=9999):
    root = dump_ui()
    if root is None:
        return False
    for pat in patterns:
        p_low = pat.lower()
        for node in root.iter("node"):
            txt = (node.attrib.get("text") or "").strip()
            desc = (node.attrib.get("content-desc") or "").strip()
            matched = False
            for c in (txt, desc):
                if not c:
                    continue
                cl = c.lower()
                if exact and cl == p_low:
                    matched = True
                elif not exact and p_low in cl:
                    matched = True
            if matched:
                box = parse_center(node.attrib.get("bounds"))
                if box and min_y <= box[1] <= max_y:
                    print(f"TAP '{pat}' -> ({box[0]}, {box[1]}) [text='{txt}', desc='{desc}']", flush=True)
                    adb(f"shell input tap {box[0]} {box[1]}")
                    return True
    return False


def get_size():
    res = adb("shell wm size").stdout
    m = re.search(r"(\d+)x(\d+)", res)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


W, H = get_size()
print(f"Screen size: {W}x{H}", flush=True)

adb("shell cmd uimode night yes")
adb(f"install -r -g '{apk}'", check=True)
adb("shell appops set com.aurora.music SYSTEM_ALERT_WINDOW allow")
adb("shell pm grant com.aurora.music android.permission.POST_NOTIFICATIONS")

adb("shell monkey -p com.aurora.music -c android.intent.category.LAUNCHER 1")
time.sleep(10)

# 1. Beranda
screencap("01_beranda.png")

dock_y = int(H * 0.925)

# 2. Cari + Spotify Dual-Source
if not tap_text(["Cari"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.375)} {dock_y}")
time.sleep(3)
tap_text(["Spotify"], exact=True, max_y=int(H * 0.55))
time.sleep(2)
if tap_text(["Cari lagu", "Cari di", "Telusuri", "Search"], max_y=int(H * 0.35)):
    time.sleep(1)
    adb("shell input text 'Blinding%sLights'")
    adb("shell input keyevent 66")
    time.sleep(5)
    adb("shell input keyevent 4")
    time.sleep(1.5)
screencap("02_cari_spotify.png")

# Tap first search result to start real playback
played = False
root = dump_ui()
if root is not None:
    for node in root.iter("node"):
        txt = (node.attrib.get("text") or "").strip()
        box = parse_center(node.attrib.get("bounds"))
        if box and int(H * 0.30) <= box[1] <= int(H * 0.65) and len(txt) >= 5 and txt.lower() not in ("semua", "yt music", "spotify", "pencarian", "cari"):
            print(f"TAP TRACK '{txt}' -> ({box[0]}, {box[1]})", flush=True)
            adb(f"shell input tap {box[0]} {box[1]}")
            played = True
            break
time.sleep(5)

# 3. Pustaka (Library & Custom Playlists)
if not tap_text(["Pustaka"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.625)} {dock_y}")
time.sleep(3)
screencap("03_pustaka_playlist.png")

# 4. Kamu / Profil (Sync V2, Streak, Shortcuts)
if not tap_text(["Kamu", "Profil"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.875)} {dock_y}")
time.sleep(3)
screencap("04_kamu_profil.png")

# 5. Pengaturan (Dynamic Island Sistem + Storage Cap)
if tap_text(["Pengaturan"], max_y=int(H * 0.45)):
    time.sleep(2.5)
    screencap("05_pengaturan_di.png")
    adb(f"shell input swipe {W // 2} {int(H * 0.75)} {W // 2} {int(H * 0.28)} 350")
    time.sleep(1.5)
    screencap("05b_pengaturan_storage.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)

# 6. Full Player
if not played:
    if not tap_text(["Beranda"], exact=True, min_y=int(H * 0.78)):
        adb(f"shell input tap {int(W * 0.125)} {dock_y}")
    time.sleep(3)
    adb(f"shell input tap {int(W * 0.25)} {int(H * 0.55)}")
    time.sleep(5)

adb(f"shell input tap {int(W * 0.40)} {int(H * 0.825)}")
time.sleep(2.5)
screencap("06_player.png")

# 7. Poster 3D / Live Photo Studio
if tap_text(["Poster 3D", "Live Photo"], min_y=int(H * 0.55)):
    time.sleep(3)
    screencap("07_live_photo_studio.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)

# 8. Listen Together via deep link
adb("shell am start -a android.intent.action.VIEW -d 'aurora-sync://listen?room=AUR-DEMO' com.aurora.music")
time.sleep(3)
screencap("08_listen_together.png")

# 9. Home Screen -> Real System Dynamic Island overlay floating outside app
adb("shell input keyevent 3")
time.sleep(2.5)
screencap("09_dynamic_island_home.png")
