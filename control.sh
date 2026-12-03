#!/bin/sh
# Drives the app over ADB without opening the TV UI. TV_IP is optional: without
# it the TV is found over mDNS.
# Examples:
#   ./control.sh status
#   ./control.sh TV_IP dump
#   ./control.sh configure --ei dayLevel 60 --ei nightLevel 25 --ei dayStart 480 --ei nightStart 1260 --ei lateStart 1380
#   ./control.sh configure --ei nightLevel 20        # other settings keep their stored values
#   ./control.sh solar --ed latitude 40.99 --ed longitude 29.03
#   ./control.sh night --ez enabled true --ei contrast 40 --ei gamma 1 --ei colorTemperature 4
#   ./control.sh reapply
#   ./control.sh disable
set -eu
cd "$(dirname "$0")"
. ./tv-target.sh
USAGE="Usage: ./control.sh [TV_IP[:PORT]] <status|dump|enable|disable|reapply|configure|solar|night> [am extras...]"
# Commands never contain '.' or ':', so an address is easy to tell apart.
case "${1:?$USAGE}" in
    *.*|*:*) resolve_tv "$1"; shift ;;
    *) resolve_tv "" ;;
esac
COMMAND="${1:?$USAGE}"
shift
adb -s "$TV_ADDRESS" shell am broadcast -n local.tv.backlight/.ControlReceiver --es command "$COMMAND" "$@"
