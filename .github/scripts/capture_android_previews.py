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
                    print(f"TAP '{pat}' -> ({box[0]}, {box[1]})", flush=True)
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
time.sleep(9)

dock_y = int(H * 0.925)

# Go to Cari tab
if not tap_text(["Cari"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.375)} {dock_y}")
time.sleep(2.5)

# Tap Search input explicitly at top bar (45% W, 9% H) and type Blinding Lights
adb(f"shell input tap {int(W * 0.45)} {int(H * 0.09)}")
time.sleep(1.2)
adb("shell input text 'Blinding%sLights'")
adb("shell input keyevent 66")
time.sleep(5)
# Hide soft keyboard cleanly
adb("shell input keyevent 111")
time.sleep(1.5)
# Tap Spotify pill
if not tap_text(["Spotify"], max_y=int(H * 0.30)):
    adb(f"shell input tap {int(W * 0.55)} {int(H * 0.215)}")
time.sleep(5)
screencap("02_cari_spotify_results.png")

# Tap first Spotify track result (~34% H) to start playback!
adb(f"shell input tap {int(W * 0.42)} {int(H * 0.34)}")
time.sleep(7)

# Capture Beranda WITH active mini-player + lit Streak!
if not tap_text(["Beranda"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.125)} {dock_y}")
time.sleep(3)
screencap("01b_beranda_playing_streak.png")

# Tap Mini Player right above dock (~82% H) to open Full Player!
adb(f"shell input tap {int(W * 0.42)} {int(H * 0.82)}")
time.sleep(3)
screencap("06_full_player.png")

# Tap Lirik tab in Full Player if present
if tap_text(["Lirik"], exact=True, min_y=int(H * 0.50)):
    time.sleep(3)
    screencap("06b_full_player_lyrics.png")
    tap_text(["Sampul", "Cover", "Pemutar"], min_y=int(H * 0.50))
    time.sleep(1.5)

# Tap Poster 3D button in Full Player
if tap_text(["Poster 3D", "Live Photo"], min_y=int(H * 0.50)):
    time.sleep(3.5)
    screencap("07_live_photo_studio.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)

# Press HOME while song is playing -> capture REAL System Dynamic Island floating on Android Home Screen!
adb("shell input keyevent 3")
time.sleep(3)
screencap("09_dynamic_island_home.png")
# Tap the Dynamic Island pill at top center (50% W, 3.8% H) to expand it!
adb(f"shell input tap {int(W * 0.50)} {int(H * 0.038)}")
time.sleep(2)
screencap("09b_dynamic_island_expanded.png")
