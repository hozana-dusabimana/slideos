#!/usr/bin/env bash
# Waits for the phone, installs SlideOS, grants its access over adb and makes it the home screen.
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
P=rw.slideos.launcher
timeout 30 "$ADB" wait-for-device
sleep 2
"$ADB" install -r SlideOS.apk
"$ADB" shell pm grant $P android.permission.READ_CALENDAR
"$ADB" shell pm grant $P android.permission.ACCESS_COARSE_LOCATION
"$ADB" shell appops set $P WRITE_SETTINGS allow
"$ADB" shell appops set $P GET_USAGE_STATS allow
"$ADB" shell appops set $P SYSTEM_ALERT_WINDOW allow
"$ADB" shell cmd notification disallow_listener $P/$P.MediaListener
"$ADB" shell cmd notification allow_listener $P/$P.MediaListener
"$ADB" shell cmd notification allow_dnd $P
"$ADB" shell cmd package set-home-activity $P/.Main
"$ADB" shell input keyevent KEYCODE_HOME
echo "INSTALLED"
