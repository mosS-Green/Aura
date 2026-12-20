#!/usr/bin/env bash
set -euo pipefail

# Pulls SystemUI APK from a connected Android 16 / AxionOS device,
# checks AOD resource availability, dumps power/display state,
# and optionally decompiles with jadx to verify exact hook signatures.

OUT_DIR="${1:-./systemui_dump}"
mkdir -p "$OUT_DIR"

echo "[1/5] Checking connected device..."
adb wait-for-device
adb shell getprop ro.build.display.id
adb shell getprop ro.build.version.release
adb shell getprop ro.product.model

echo "[2/5] Checking dumpsys power & AOD config..."
adb shell dumpsys power | grep -E "mWakefulness|Display Power|mDoze" > "$OUT_DIR/dumpsys_power.txt" || true
adb shell settings get secure doze_always_on > "$OUT_DIR/doze_always_on.txt" || true
adb shell cmd overlay list > "$OUT_DIR/overlays.txt" || true

echo "[3/5] Locating SystemUI APK..."
SYSUI_PATH=$(adb shell pm path com.android.systemui | head -n 1 | tr -d '\r' | sed 's/^package://')
echo "SystemUI path: $SYSUI_PATH"
adb pull "$SYSUI_PATH" "$OUT_DIR/SystemUI.apk"

echo "[4/5] Checking candidate hook classes..."
if command -v jadx >/dev/null 2>&1; then
  echo "Decompiling with jadx into $OUT_DIR/jadx ..."
  jadx -d "$OUT_DIR/jadx" --no-res --deobf "$OUT_DIR/SystemUI.apk" >/dev/null 2>&1 || true
  echo "Searching candidate classes:"
  find "$OUT_DIR/jadx/sources" -type f \( \
    -name "StatusBarStateControllerImpl.java" -o \
    -name "NotificationShadeWindowView.java" -o \
    -name "KeyguardRootView.java" -o \
    -name "BurnInHelper*.java" \
  \) || true
else
  echo "jadx not installed. Install jadx or inspect $OUT_DIR/SystemUI.apk with jadx-gui."
fi

echo "[5/5] Done. Outputs saved under: $OUT_DIR"
