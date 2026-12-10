import glob
import hashlib
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

os.makedirs("previews", exist_ok=True)
apks = glob.glob("apk/*.apk")
assert apks, "No APK found"
apk = apks[0]

sha = hashlib.sha256(open(apk, "rb").read()).hexdigest()
print(f"USING_APK: {apk} | SIZE={os.path.getsize(apk)} | SHA256={sha}", flush=True)


def sh(cmd, check=False):
    return subprocess.run(cmd, shell=True, capture_output=True, text=True, check=check)


def adb(args, check=False):
    return sh(f"adb {args}", check=check)


def screencap(name):
    out = os.path.join("previews", name)
    with open(out, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(f"CAPTURED {out} ({os.path.getsize(out)} bytes)", flush=True)


def hide_keyboard():
    res = adb("shell dumpsys input_method").stdout
    if "mInputShown=true" in res:
        print("Keyboard visible -> dismissing with KEYCODE_BACK", flush=True)
        adb("shell input keyevent 4")
        time.sleep(1.2)


def dump_ui():
    adb("shell uiautomator dump /sdcard/ui.xml")
    res = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, text=True)
    try:
        return ET.fromstring(res.stdout)
    except Exception:
        return None


def parse_box(bounds_str):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2, x1, y1, x2, y2)


def find_node(patterns, exact=False, min_y=0, max_y=9999):
    root = dump_ui()
    if root is None:
        return None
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
                box = parse_box(node.attrib.get("bounds"))
                if box and min_y <= box[1] <= max_y:
                    return (node, box, txt, desc)
    return None


def tap_text(patterns, exact=False, min_y=0, max_y=9999):
    found = find_node(patterns, exact=exact, min_y=min_y, max_y=max_y)
    if found:
        _, box, txt, desc = found
        print(f"TAP '{patterns[0]}' -> ({box[0]}, {box[1]}) [text='{txt}', desc='{desc}']", flush=True)
        adb(f"shell input tap {box[0]} {box[1]}")
        return True
    print(f"MISS '{patterns}'", flush=True)
    return False


def tap_switch_near(label_pattern):
    found = find_node([label_pattern], exact=False)
    if not found:
        print(f"SWITCH LABEL MISS '{label_pattern}'", flush=True)
        return False
    _, lbox, _, _ = found
    # Tap the switch on the right side of the same row
    sw_x = int(W * 0.87)
    sw_y = lbox[1]
    print(f"TAP SWITCH near '{label_pattern}' -> ({sw_x}, {sw_y})", flush=True)
    adb(f"shell input tap {sw_x} {sw_y}")
    return True


def find_dynamic_island_center():
    out = adb("shell dumpsys window windows").stdout
    # Look for TYPE_APPLICATION_OVERLAY window owned by com.aurora.music
    blocks = out.split("Window #")
    for b in blocks:
        if "com.aurora.music" in b and ("TYPE_APPLICATION_OVERLAY" in b or "2038" in b):
            m = re.search(r"mFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
            if not m:
                m = re.search(r"Frames: containing=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
                print(f"FOUND DI OVERLAY FRAME [{x1},{y1}][{x2},{y2}] -> center ({cx},{cy})", flush=True)
                return (cx, cy)
    print("DI OVERLAY FRAME fallback -> (50% W, 2.4% H)", flush=True)
    return (W // 2, int(H * 0.024))


def get_size():
    res = adb("shell wm size").stdout
    m = re.search(r"(\d+)x(\d+)", res)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


W, H = get_size()
dock_y = int(H * 0.925)
print(f"Screen size: {W}x{H}", flush=True)

adb("shell cmd uimode night yes")
adb(f"install -r -g '{apk}'", check=True)
adb("shell appops set com.aurora.music SYSTEM_ALERT_WINDOW allow")
adb("shell pm grant com.aurora.music android.permission.POST_NOTIFICATIONS")

# Launch Aurora Music
adb("shell monkey -p com.aurora.music -c android.intent.category.LAUNCHER 1")
time.sleep(10)

# 1. Beranda Awal (Greeting + Streak 0 + Live Shelves + Classic v1.4.0 Liquid Glass Dock)
screencap("01_beranda_awal.png")

# 2. Cari + Spotify Dual-Source (single word query so zero space issues + hide keyboard!)
if not tap_text(["Cari"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.375)} {dock_y}")
time.sleep(2.5)
adb(f"shell input tap {int(W * 0.45)} {int(H * 0.09)}")
time.sleep(1.2)
adb("shell input text Starboy")
time.sleep(0.8)
adb("shell input keyevent 66")
time.sleep(4.5)
hide_keyboard()
# Tap Spotify pill
if not tap_text(["Spotify"], max_y=int(H * 0.30)):
    adb(f"shell input tap {int(W * 0.55)} {int(H * 0.215)}")
time.sleep(5.0)
hide_keyboard()
screencap("02_cari_spotify.png")

# 3. Switch to YT Music tab to show Dual-Source switching
if tap_text(["YT Music"], max_y=int(H * 0.30)):
    time.sleep(4.0)
    hide_keyboard()
    screencap("03_cari_ytmusic.png")

# Switch back to Spotify or tap first result right here to start real audio playback!
adb(f"shell input tap {int(W * 0.42)} {int(H * 0.33)}")
time.sleep(7.0)

# 4. Beranda WITH Active Mini-Player + Lit TikTok Fire Streak!
if not tap_text(["Beranda"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.125)} {dock_y}")
time.sleep(3.5)
screencap("04_beranda_playing_streak.png")

# 5. Full Player (Sampul) — tap mini player just above dock
adb(f"shell input tap {int(W * 0.42)} {int(H * 0.825)}")
time.sleep(3.0)
screencap("05_full_player_sampul.png")

# 6. Full Player (Lirik Karaoke)
if tap_text(["Lirik"], exact=True):
    time.sleep(3.5)
    screencap("06_full_player_lirik.png")
    # Tap Lirik again to toggle back to cover
    tap_text(["Sampul", "Cover", "Lirik"], exact=True)
    time.sleep(1.5)

# 7. Live Photo 3D Studio v2 (Poster 3D)
if tap_text(["Poster 3D"]):
    time.sleep(3.5)
    screencap("07_live_photo_3d_studio.png")
    adb("shell input keyevent 4")
    time.sleep(1.8)

# 8. AudioFX / Ekualiser from Full Player
if tap_text(["Efek Suara"]):
    time.sleep(2.5)
    screencap("08_audiofx_ekualiser.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)

# Close Full Player back to main tabs
adb("shell input keyevent 4")
time.sleep(1.5)

# 9 & 10. System Dynamic Island iPhone 15 Pro ON ANDROID HOME SCREEN (Compact + Expanded!)
adb("shell input keyevent 3")
time.sleep(3.0)
screencap("09_dynamic_island_compact_home.png")
di_x, di_y = find_dynamic_island_center()
adb(f"shell input tap {di_x} {di_y}")
time.sleep(1.8)
screencap("10_dynamic_island_expanded_home.png")

# Re-open Aurora Music cleanly
adb("shell monkey -p com.aurora.music -c android.intent.category.LAUNCHER 1")
time.sleep(3.0)

# 11 & 12. Pustaka + Custom Playlist Builder (+ Buat Playlist modal & created playlist!)
if not tap_text(["Pustaka"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.625)} {dock_y}")
time.sleep(2.5)
screencap("11_pustaka.png")

if tap_text(["Buat Playlist"], max_y=int(H * 0.25)):
    time.sleep(2.0)
    hide_keyboard()
    screencap("12_buat_playlist_modal.png")
    # Type playlist name and save
    if tap_text(["Nama playlist", "Misal"], max_y=int(H * 0.70)):
        time.sleep(0.8)
    adb("shell input text VibeMalam")
    time.sleep(0.8)
    hide_keyboard()
    if tap_text(["Buat", "Simpan"], exact=True, min_y=int(H * 0.35)):
        time.sleep(2.0)
        screencap("12b_pustaka_playlist_baru.png")
    else:
        adb("shell input keyevent 4")
        time.sleep(1.2)

# 13. Kamu / Profil (Lit Streak + Sync V2 + Shortcuts)
if not tap_text(["Kamu"], exact=True, min_y=int(H * 0.78)):
    adb(f"shell input tap {int(W * 0.875)} {dock_y}")
time.sleep(2.5)
screencap("13_kamu_profil_sync.png")

# 14 & 14b. Liquid Glass Settings (v1.4.0 classic defaults!) + Live Loupe Preview on Beranda!
if tap_text(["Liquid Glass Settings"]):
    time.sleep(2.2)
    tap_switch_near("Tampilkan Lensa Terus")
    time.sleep(2.0)
    screencap("14_liquid_glass_settings_v140.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)
    # Go to Beranda with classic v1.4.0 Liquid Glass Loupe visible!
    if not tap_text(["Beranda"], exact=True, min_y=int(H * 0.78)):
        adb(f"shell input tap {int(W * 0.125)} {dock_y}")
    time.sleep(2.5)
    screencap("14b_liquid_glass_loupe_v140.png")
    # Turn Tampilkan Lensa Terus back OFF cleanly
    if not tap_text(["Kamu"], exact=True, min_y=int(H * 0.78)):
        adb(f"shell input tap {int(W * 0.875)} {dock_y}")
    time.sleep(2.0)
    if tap_text(["Liquid Glass Settings"]):
        time.sleep(1.5)
        tap_switch_near("Tampilkan Lensa Terus")
        time.sleep(1.0)
        adb("shell input keyevent 4")
        time.sleep(1.5)

# 15. Pengaturan (Dynamic Island Sistem + Batas Cache Storage)
if tap_text(["Pengaturan lengkap", "Pengaturan"], max_y=int(H * 0.65)):
    time.sleep(2.2)
    screencap("15_pengaturan_dynamic_island.png")
    adb(f"shell input swipe {W // 2} {int(H * 0.78)} {W // 2} {int(H * 0.25)} 350")
    time.sleep(1.8)
    screencap("16_pengaturan_storage_cache.png")
    adb("shell input keyevent 4")
    time.sleep(1.5)

# 17. Listen Together (Dengar Bersama) via deep link
adb("shell am start -a android.intent.action.VIEW -d 'aurora-sync://listen?room=AUR-DEMO' com.aurora.music")
time.sleep(3.0)
screencap("17_listen_together.png")
