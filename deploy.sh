#!/bin/sh
# Usage: ./deploy.sh [TV_IP[:PORT]]   (without an address the TV is found over mDNS)
set -eu
cd "$(dirname "$0")"
. ./tv-target.sh
[ -f build/SunDim.apk ] || { echo "build/SunDim.apk is missing; run ./build.sh first" >&2; exit 1; }
resolve_tv "${1:-}"
adb -s "$TV_ADDRESS" install -r --no-incremental build/SunDim.apk
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.WRITE_SECURE_SETTINGS
adb -s "$TV_ADDRESS" shell pm grant local.tv.backlight android.permission.POST_NOTIFICATIONS
adb -s "$TV_ADDRESS" shell am start -n local.tv.backlight/.MainActivity
