#!/system/bin/sh
# KernelSU / Magisk install script for the optional Aura AOD RRO overlay.
SKIPUNZIP=0

ui_print "- Aura AOD Doze Availability Overlay"
ui_print "- Checking existing config_dozeAlwaysOnDisplayAvailable..."

AOD_FLAG=$(cmd overlay list 2>/dev/null | grep -i aura || true)
if [ -n "$AOD_FLAG" ]; then
  ui_print "- Existing Aura overlay state: $AOD_FLAG"
fi

ui_print "- NOTE: Only use this module if Aura AOD Diagnostics reports:"
ui_print "    config_dozeAlwaysOnDisplayAvailable = false"
ui_print "- To disable in emergency, use KernelSU Safe Mode."
ui_print "- To build the RRO APK, see ksu-overlay/README.md."

set_perm_recursive "$MODPATH" 0 0 0755 0644
