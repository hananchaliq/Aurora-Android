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


def tap_back_topbar():
    # SubScreenTopBar back circle is always top-left (~9% W, 8.5% H)
    adb(f"shell input tap {int(W * 0.09)} {int(H * 0.085)}")
    time.sleep(1.8)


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

adb("shell monkey -p com.aurora.music -c android.intent.category.LAUNCHER 1")
time.sleep(9)

# 20. Pustaka (classic v1.4.0 Liquid Glass Dock!)
adb(f"shell input tap {int(W * 0.625)} {dock_y}")
time.sleep(2.5)
screencap("20_pustaka.png")

# 21. Custom Playlist Builder Modal (+ Buat Playlist)
if tap_text(["Buat Playlist"], max_y=int(H * 0.25)):
    time.sleep(2.0)
    hide_keyboard()
    screencap("21_buat_playlist_modal.png")
    # Tap text field and create playlist "VibeMalam"
    adb(f"shell input tap {int(W * 0.45)} {int(H * 0.48)}")
    time.sleep(0.8)
    adb("shell input text VibeMalam")
    time.sleep(0.8)
    hide_keyboard()
    if tap_text(["Buat", "Simpan"], exact=True, min_y=int(H * 0.35)):
        time.sleep(2.2)
        screencap("21b_pustaka_playlist_baru.png")
    else:
        adb("shell input keyevent 4")
        time.sleep(1.2)

# 22. Kamu / Profil (Sync V2 + Shortcuts + classic v1.4.0 Liquid Glass Dock)
adb(f"shell input tap {int(W * 0.875)} {dock_y}")
time.sleep(2.5)
screencap("22_kamu_profil_sync.png")

# 23. Statistik & Recap
if tap_text(["Statistik dan recap", "Statistik"]):
    time.sleep(2.0)
    screencap("23_statistik_recap.png")
    tap_back_topbar()

# 24. Ekualiser & AudioFX
if tap_text(["Ekualiser"]):
    time.sleep(2.0)
    screencap("24_ekualiser_audiofx.png")
    tap_back_topbar()

# 25. Liquid Glass Settings (classic v1.4.0 preset: Refraksi 13, Chromatic 6, Bevel 20%, Pop 1.06x, Jelly 0.70!)
if tap_text(["Liquid Glass Settings"]):
    time.sleep(2.0)
    # Toggle "Tampilkan Lensa Terus (Preview)" ON so user sees exact classic v1.4.0 loupe live!
    found = find_node(["Tampilkan Lensa Terus"])
    if found:
        adb(f"shell input tap {int(W * 0.86)} {found[1][1]}")
        time.sleep(2.0)
    screencap("25_liquid_glass_settings_v140.png")
    tap_back_topbar()
    # Jump to Beranda to show classic v1.4.0 Liquid Glass Loupe over colorful shelves!
    adb(f"shell input tap {int(W * 0.125)} {dock_y}")
    time.sleep(2.5)
    screencap("25b_beranda_liquid_loupe_v140.png")
    # Go back to Kamu and turn Tampilkan Lensa Terus OFF
    adb(f"shell input tap {int(W * 0.875)} {dock_y}")
    time.sleep(2.0)
    if tap_text(["Liquid Glass Settings"]):
        time.sleep(1.5)
        found2 = find_node(["Tampilkan Lensa Terus"])
        if found2:
            adb(f"shell input tap {int(W * 0.86)} {found2[1][1]}")
            time.sleep(1.0)
        tap_back_topbar()

# 26 & 27. Pengaturan Lengkap (Dynamic Island + Refraksi 13 • RGB 6 + Batas Cache Storage)
if tap_text(["Pengaturan lengkap"]):
    time.sleep(2.2)
    screencap("26_pengaturan_dynamic_island.png")
    adb(f"shell input swipe {W // 2} {int(H * 0.78)} {W // 2} {int(H * 0.25)} 350")
    time.sleep(1.8)
    screencap("27_pengaturan_storage_cache.png")
