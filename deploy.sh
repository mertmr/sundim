#!/bin/sh
set -eu
cd "$(dirname "$0")"
TV_HOST="${1:?Usage: ./deploy.sh TV_IP}"
TV_ADDRESS="$TV_HOST:5555"
[ -f build/SunDim.apk ] || { echo "build/SunDim.apk is missing; run ./build.sh first" >&2; exit 1; }
adb connect "$TV_ADDRESS"
adb -s "$TV_ADDRESS" install -r --no-incremental build/SunDim.apk
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.WRITE_SECURE_SETTINGS
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.POST_NOTIFICATIONS
adb -s "$TV_ADDRESS" shell am start -n local.tv.backlight/.MainActivity
