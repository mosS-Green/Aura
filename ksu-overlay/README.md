# Optional KernelSU Doze AOD Overlay

Install this overlay **only** if your ROM reports `config_dozeAlwaysOnDisplayAvailable = false` inside the **Aura AOD → System → Device Readiness** screen.

On AxionOS AOSP 16 (POCO X7 Pro), AOD is normally already enabled, so you should **not** need this overlay.

## How to verify first
Run:
```bash
adb shell cmd overlay list | grep -i doze
adb logcat -s AuraAOD | grep config_dozeAlwaysOnDisplayAvailable
```

## Building a real RRO APK (only if needed)
If your ROM genuinely has `config_dozeAlwaysOnDisplayAvailable = false`, place the compiled RRO APK (`AuraDozeOverlay.apk`) setting:
```xml
<bool name="config_dozeAlwaysOnDisplayAvailable">true</bool>
```
under:
```text
system/product/overlay/AuraDozeOverlay.apk
```
targeting package `android`, zip this directory, and flash it in KernelSU.

## Safe Mode Recovery
KernelSU Safe Mode automatically disables all modules if anything ever misbehaves.
