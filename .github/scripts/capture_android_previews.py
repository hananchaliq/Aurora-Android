import glob
import hashlib
import os
import re
import subprocess
import time

os.makedirs("previews", exist_ok=True)
apks = glob.glob("apk/*.apk")
assert apks, "No APK found"
apk = apks[0]

sha = hashlib.sha256(open(apk, "rb").read()).hexdigest()
print(f"USING_APK: {apk} | SIZE={os.path.getsize(apk)} | SHA256={sha}", flush=True)


def adb(args, check=False):
    return subprocess.run(f"adb {args}", shell=True, capture_output=True, text=True, check=check)


def screencap(name):
    out = os.path.join("previews", name)
    with open(out, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(f"CAPTURED {out} ({os.path.getsize(out)} bytes)", flush=True)


def tap(xf, yf, wait=2.2):
    x, y = int(W * xf), int(H * yf)
    print(f"TAP ({x}, {y})", flush=True)
    adb(f"shell input tap {x} {y}")
    time.sleep(wait)


def hide_keyboard():
    res = adb("shell dumpsys input_method").stdout
    if "mInputShown=true" in res:
        adb("shell input keyevent 4")
        time.sleep(1.0)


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

# 1. Straight to Kamu tab
tap(0.875, 0.925, 2.2)

# 2. Statistik & Recap (50% W, 35.0% H)
tap(0.50, 0.350, 2.2)
screencap("31_statistik_recap.png")
tap(0.085, 0.085, 1.8)

# 3. Ekualiser & Tempo / Pitch (50% W, 41.0% H)
tap(0.50, 0.410, 2.2)
screencap("32_ekualiser_audiofx.png")
tap(0.085, 0.085, 1.8)

# 4. Liquid Glass Settings (50% W, 47.0% H) -> shows exact classic v1.4.0 preset!
tap(0.50, 0.470, 2.2)
# Toggle Tampilkan Lensa Terus ON (86% W, 26.2% H)
tap(0.86, 0.262, 1.8)
screencap("33_liquid_glass_settings_v140.png")
# Toggle back OFF and return
tap(0.86, 0.262, 1.0)
tap(0.085, 0.085, 1.8)

# 5. Pengaturan Lengkap (top-right gear 91% W, 8.8% H) -> Refraksi 13 • RGB 6 + Dynamic Island
tap(0.91, 0.088, 2.2)
screencap("34_pengaturan_dynamic_island.png")

# 6. Scroll down Pengaturan -> Batas Cache Offline + Batas Cache Gambar + Aurora v1.5.0
adb(f"shell input swipe {W // 2} {int(H * 0.78)} {W // 2} {int(H * 0.20)} 350")
time.sleep(1.8)
screencap("35_pengaturan_storage_cache.png")
tap(0.085, 0.085, 1.8)

# 7. Pustaka -> tap bottom-right '+' FAB (88.5% W, 83.8% H) to open Custom Playlist Builder modal!
tap(0.625, 0.925, 2.2)
tap(0.885, 0.838, 2.0)
hide_keyboard()
screencap("36_buat_playlist_modal.png")
