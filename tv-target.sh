# Sourced by deploy.sh and control.sh. Sets TV_ADDRESS from an explicit
# HOST or HOST:PORT argument, or discovers the TV over mDNS when none is given.
#
# Discovery only accepts a device whose firmware exposes picture_backlight,
# so another adb device on the network (a streaming stick, a phone) is never
# picked by accident. With more than one match, pass the address explicitly.
resolve_tv() {
    case "${1:-}" in
        "")
            matches=""
            for candidate in $(adb mdns services 2>/dev/null | awk '$2 ~ /^_adb\._tcp/ { print $3 }' | sort -u); do
                adb connect "$candidate" >/dev/null 2>&1 || continue
                value=$(adb -s "$candidate" shell settings get global picture_backlight 2>/dev/null | tr -d '\r')
                case "$value" in ""|null) continue ;; esac
                matches="$matches $candidate"
            done
            set -- $matches
            if [ $# -eq 0 ]; then
                echo "No compatible TV found over mDNS (adb mdns services). Enable network debugging on the TV or pass its IP." >&2
                exit 1
            fi
            if [ $# -gt 1 ]; then
                echo "Several compatible TVs found over mDNS:$matches. Pass one explicitly." >&2
                exit 1
            fi
            TV_ADDRESS="$1"
            echo "Found TV over mDNS at $TV_ADDRESS" >&2 ;;
        *:*) TV_ADDRESS="$1" ;;
        *) TV_ADDRESS="$1:5555" ;;
    esac
    adb connect "$TV_ADDRESS" >/dev/null 2>&1 || true
}
