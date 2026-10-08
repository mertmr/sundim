#!/bin/sh
# Creates the local signing key used by build.sh. Keep .signing/ private and backed up:
# a differently signed build cannot update an installed SunDim in place.
set -eu
cd "$(dirname "$0")"
: "${ANDROID_SDK_ROOT:=$HOME/Library/Android/sdk}"
: "${TV_BUILD_TOOLS_VERSION:=36.0.0}"
KEYTOOL="keytool"
if [ -f .signing/backlight.jks ]; then
    echo ".signing/backlight.jks already exists; refusing to overwrite." >&2
    exit 1
fi
mkdir -p .signing
chmod 700 .signing
PASSWORD="${TV_SIGNING_PASSWORD:-$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)}"
"$KEYTOOL" -genkeypair -v -keystore .signing/backlight.jks -alias backlight \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PASSWORD" -keypass "$PASSWORD" \
    -dname "CN=SunDim, OU=local.tv.backlight, O=SunDim, C=TR"
umask 077
printf 'export TV_SIGNING_KEYSTORE=%s\nexport TV_SIGNING_PASSWORD=%s\n' ".signing/backlight.jks" "$PASSWORD" > .signing/signing.env
chmod 600 .signing/signing.env .signing/backlight.jks
echo "Created .signing/backlight.jks and .signing/signing.env. Back both up privately."
