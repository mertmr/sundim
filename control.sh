#!/bin/sh
# Drives the app over ADB without opening the TV UI.
# Examples:
#   ./control.sh TV_IP status
#   ./control.sh TV_IP dump
#   ./control.sh TV_IP configure --ei dayLevel 60 --ei nightLevel 25 --ei dayStart 480 --ei nightStart 1260 --ei lateStart 1380
#   ./control.sh TV_IP solar --ei latitude 40.99 --ef longitude 29.03
#   ./control.sh TV_IP night --ez enabled true --ei contrast 40 --ei gamma 1 --ei colorTemperature 4
#   ./control.sh TV_IP reapply
#   ./control.sh TV_IP disable
set -eu
cd "$(dirname "$0")"
TV_HOST="${1:?Usage: ./control.sh TV_IP <status|dump|enable|disable|reapply|configure|solar|night> [am extras...]}"
COMMAND="${2:?Missing command, e.g. status}"
shift 2
TV_ADDRESS="$TV_HOST:5555"
adb connect "$TV_ADDRESS" >/dev/null 2>&1 || true
adb -s "$TV_ADDRESS" shell am broadcast -n local.tv.backlight/.ControlReceiver --es command "$COMMAND" "$@"
