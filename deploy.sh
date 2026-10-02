#!/bin/sh
set -eu
cd "$(dirname "$0")"
TV_ADDRESS="${1:?Usage: ./deploy.sh TV_IP}:5555"
adb connect "$TV_ADDRESS"
adb -s "$TV_ADDRESS" install -r --no-incremental build/SunDim.apk
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.WRITE_SECURE_SETTINGS
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.POST_NOTIFICATIONS
adb -s "$TV_ADDRESS" shell am start -n local.tv.backlight/.MainActivity
