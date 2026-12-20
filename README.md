# Aura AOD (Android + Vector / LibXposed)

Native Android implementation of the **Aura Music AOD** concept using the system's **real doze AOD** (`STATE_DOZE`, `Settings.Secure.doze_always_on`), powered by **Vector (modern LibXposed API 101/102)** scoped strictly to `com.android.systemui`.

- **No `DreamService`**, **no overlays**, **no `FLAG_KEEP_SCREEN_ON`**.
- **Never hooks `system_server`**.
- Original React concept files remain in the repository root for design reference.
- Complete Android project lives in [`android/`](android/).

---

## Architecture

1. **Vector Module (`com.aura.aod.xposed`) — inside `com.android.systemui` only**
   - Uses modern `io.github.libxposed:api:102.0.0` (`minApiVersion=101`, `targetApiVersion=102`, `staticScope=true`, `autoHotReload=true`, `exceptionMode=protective`).
   - Reads config live via Vector's daemon-backed Remote Preferences (`aura_aod_config`).
   - **Phase 1 (`MediaLifecycleController` + `DozeSettingManager`)**
     - Uses `MediaSessionManager.addOnActiveSessionsChangedListener` + `getActiveSessions(null)` and per-session `MediaController.Callback` (never SystemUI's internal media data).
     - Active = allowlisted package with state not in `NONE`, `STOPPED`, or `ERROR` (`PAUSED` counts as active).
     - Writes `Settings.Secure.doze_always_on = 1` for the current user only, backs up the original value, and restores it after a configurable debounce (default `5s`) when music stops or when the kill switch is turned off.
     - Optional pause timeout (`AlarmManager`, 0 = never) and optional experimental wake-then-sleep cycle via `PowerManager`.
     - Logs a live wakefulness probe `1.5s` after enabling `doze_always_on` while the screen is off.
   - **Phase 2 (`DozeHookController` + `AodBitmapClient`)**
     - Hooks `StatusBarStateControllerImpl` (dynamic `StateListener` proxy + fallback direct hooks on `setIsDozing` / `setDozeAmount`) and root view attachment (`NotificationShadeWindowView` / `KeyguardRootView`).
     - Hides keyguard clock & notification-icon area while dozing + music active (leaves bouncer/PIN/UDFPS untouched) and displays a static pure-black OLED `ImageView`.
     - Updates **only** on track change, playback state change, doze entry, and `ACTION_TIME_TICK` (minute tick).
     - Holds a short capped `PARTIAL_WAKE_LOCK` (`3s` timeout) per render update, always released in `finally`.
     - Reuses SystemUI's `BurnInHelperKt.getBurnInOffset` when available (falls back to low-power sinusoidal pixel shift).
     - Defensive reflection: missing hook targets log once under tag `AuraAOD` and fall back to stock AOD.
2. **Companion App & Renderer (`com.aura.aod.ui` / `render` / `provider`)**
   - Material 3 Expressive OLED-first Jetpack Compose UI (`Aura`, `Apps`, `Design`, `System` tabs + first-run `SetupScreen`).
   - Renders the exact Aura concept aesthetic statically (`#000000` canvas, 3-blob ambient palette aura, cached grain texture, vignette, thin typography, optional static `lrclib.net` lyrics snapshot, thin progress bar).
   - Security-hardened `AuraContentProvider` verifies `Binder.getCallingUid()` is strictly our own UID or `com.android.systemui` holding `MEDIA_CONTENT_CONTROL` or `STATUS_BAR_SERVICE`.
   - Respects lockscreen hide-sensitive-content (`lock_screen_allow_private_notifications`) on secure keyguards.
3. **Optional KernelSU Overlay (`ksu-overlay/`)**
   - Packaged by CI as `aura-aod-ksu-overlay.zip`. Only needed if your ROM reports `config_dozeAlwaysOnDisplayAvailable = false`.

> **Phase 3 (Deferred):** `SurfaceControlViewHost` live UI will be implemented only after Phase 1 and Phase 2 are verified on your device.

---

## Building & Signing on GitHub Actions

This repo builds with **no local Gradle** via [`.github/workflows/build.yml`](.github/workflows/build.yml).

### Required GitHub Secrets (for signed release APK)
Go to **Repository → Settings → Secrets and variables → Actions** and add:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64 string of your `.jks` / `.keystore` file (`base64 -w0 release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEY_PASSWORD` | Key password |

If these secrets are not set yet, CI still succeeds and produces `AuraAOD-debug.apk` and `AuraAOD-release-unsigned.apk` so you can test immediately.

### Artifacts Produced
- `AuraAOD-debug` (`AuraAOD-debug.apk`)
- `AuraAOD-release` (`AuraAOD-release-signed.apk` or `AuraAOD-release-unsigned.apk`)
- `AuraAOD-ksu-overlay` (`aura-aod-ksu-overlay.zip`)

---

## First-Time Device Setup (AxionOS AOSP 16 / POCO X7 Pro)

### 1. Inspect SystemUI (recommended before enabling Phase 2)
No device was connected when this project was generated, so Phase 2 uses multi-strategy AOSP hook candidates. Pull and inspect your build's `SystemUI.apk`:

```powershell
# Windows
.\tools\inspect_systemui.ps1
```
```bash
# Linux / macOS
bash tools/inspect_systemui.sh
```

Verify these targets in `jadx-gui`:
- `com.android.systemui.statusbar.StatusBarStateControllerImpl` (`addCallback`, `setIsDozing`, `setDozeAmount`)
- `com.android.systemui.shade.NotificationShadeWindowView` (or `KeyguardRootView`)
- `com.android.systemui.doze.util.BurnInHelperKt` (`getBurnInOffset`)

### 2. Enable in Vector
1. Install the APK built by GitHub Actions.
2. Open **Vector** → enable **Aura AOD** (scope is locked to `com.android.systemui`).
3. Reload SystemUI:
   ```bash
   su -c 'killall com.android.systemui'
   ```
4. Stream logs under the single tag `AuraAOD`:
   ```bash
   adb logcat -s AuraAOD
   ```

### 3. Test Phase 1 First (Stock AOD)
1. Open **Aura AOD**, verify **Vector** shows connected + `SystemUI Scope: Granted`.
2. Keep mode on **Phase 1: Stock**, toggle **Enable Aura AOD** ON.
3. Play music from an allowlisted app and turn the screen off.
4. Verify real doze AOD:
   ```bash
   adb shell dumpsys power | grep -E 'mWakefulness|Display Power'
   ```
   Expected: `mWakefulness=Dozing` and display state `DOZE` (not `Awake`).
5. Check logcat for the live probe:
   `Live probe 1.5s after doze_always_on=1 while screen off: wakefulness=...`
   If it stays `Asleep` until the next screen-off, either accept that or enable **Wake-Then-Sleep Cycle** in **System**.
6. Stop music and verify `doze_always_on` restores to `0` after the debounce window.

### 4. Test Phase 2 (Custom Aura AOD)
1. Switch mode to **Phase 2: Aura** on the **Aura** tab.
2. Lock/turn screen off while music is playing and verify the stock clock & notification icons hide and Aura's static OLED screen appears.
3. Monitor `adb logcat -s AuraAOD` for any `missing_*` hook warnings.
4. Compare 1-hour screen-off playback battery drain against baseline with Aura disabled.

### Emergency Recovery
- Toggle **Enable Aura AOD** OFF inside the app (immediately restores original `doze_always_on`).
- Disable Aura AOD in Vector and run `su -c 'killall com.android.systemui'`.
- Last resort: **KernelSU Safe Mode** disables all modules on boot.
