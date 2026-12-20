param(
    [string]$OutDir = ".\systemui_dump"
)

$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

Write-Host "[1/4] Checking connected device..."
adb wait-for-device
adb shell getprop ro.build.display.id
adb shell getprop ro.build.version.release
adb shell getprop ro.product.model

Write-Host "[2/4] Capturing power & AOD state..."
adb shell dumpsys power | Select-String -Pattern "mWakefulness|Display Power|mDoze" | Out-File "$OutDir\dumpsys_power.txt"
adb shell settings get secure doze_always_on | Out-File "$OutDir\doze_always_on.txt"
adb shell cmd overlay list | Out-File "$OutDir\overlays.txt"

Write-Host "[3/4] Pulling SystemUI.apk..."
$rawPath = (adb shell pm path com.android.systemui | Select-Object -First 1) -replace "^package:", ""
$sysUiPath = $rawPath.Trim()
Write-Host "SystemUI path: $sysUiPath"
adb pull $sysUiPath "$OutDir\SystemUI.apk"

Write-Host "[4/4] Done! Open $OutDir\SystemUI.apk in jadx-gui and confirm:"
Write-Host "  - com.android.systemui.statusbar.StatusBarStateControllerImpl (addCallback, setIsDozing, setDozeAmount)"
Write-Host "  - com.android.systemui.shade.NotificationShadeWindowView (onAttachedToWindow)"
Write-Host "  - com.android.systemui.keyguard.ui.view.KeyguardRootView"
Write-Host "  - com.android.systemui.doze.util.BurnInHelperKt (getBurnInOffset)"
