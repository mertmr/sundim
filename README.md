# SunDim

**TV backlight that follows the sun.**

SunDim adjusts a compatible Android TV’s panel backlight at local sunrise and sunset, or on a fixed day/night schedule. It runs on the TV itself, including while a Fire TV or another HDMI device supplies the picture.

- Calculates sunrise and sunset daily, offline.
- Editable coordinates, times, and day/night brightness levels.
- No phone, hub, cloud account, internet permission, or ongoing ADB connection.
- Reapplies the schedule when the TV wakes or its picture mode changes.
- Starts after TV boot and app updates; stopping restores the saved original settings.

## Compatibility

Tested on a **Vestel MB185 Android 14** TV, including HDMI playback. This is a firmware-specific backlight controller, not a universal Android brightness app. Other models or future firmware may expose different controls.

HDR and Dolby Vision setting paths are prepared, but playback transitions in those modes have not been verified. Boot recovery is implemented; a full TV reboot test has not been performed. Android force-stop prevents automatic restarts until the app is opened again.

## Install

The signed APK is in [releases/SunDim.apk](releases/SunDim.apk). Android debugging and ADB are needed once for installation and the settings permission.

```sh
adb connect TV_IP:5555
adb -s TV_IP:5555 install -r releases/SunDim.apk
adb -s TV_IP:5555 shell pm grant local.tv.backlight android.permission.WRITE_SECURE_SETTINGS
adb -s TV_IP:5555 shell pm grant local.tv.backlight android.permission.POST_NOTIFICATIONS
adb -s TV_IP:5555 shell am start -n local.tv.backlight/.MainActivity
```

Replace `TV_IP` with the TV’s address and accept its debugging prompt. In SunDim, enter your location coordinates, select **Use local sunrise and sunset**, choose brightness levels, and save. Select **Start schedule**. The initial coordinates are an Istanbul city-center example; change them for your location. Default levels are 60% daytime and 25% nighttime.

Use **Stop schedule and restore original settings** before uninstalling. Allow about three seconds for restoration. Uninstalling while running leaves the last applied manual settings in place.

## Build and develop

Requires a JDK supporting Java 8 compilation, Android SDK platform 34, build tools 36.0.0, and ADB for deployment. No Gradle or external libraries are required.

```sh
./test.sh
./build.sh
./deploy.sh TV_IP
```

`ANDROID_SDK_ROOT` defaults to `$HOME/Library/Android/sdk`; override it for another SDK location. Source lives in `src/`, resources in `res/`, and tests in `tests/`.

Create your own signing key with alias `backlight` and set `TV_SIGNING_KEYSTORE` and `TV_SIGNING_PASSWORD` before building. Alternatively, store those exported variables in `.signing/signing.env`, which the build script loads locally. Signing material is excluded from Git. A differently signed build cannot update the published APK in place: stop and uninstall it first.

The Android package ID stays `local.tv.backlight` so updates signed with the original key preserve existing installations and preferences.

## Implementation

Vestel’s service reads `picture_backlight` and remembered per-mode backlight levels. SunDim backs up the relevant settings, selects manual backlight mode, and supplies the scheduled level. Contrast, black-level brightness, gamma, and unrelated picture settings are left alone. Stop restores original values and deletes keys that were originally absent.

Sunrise/sunset calculations use Meeus solar equations and a standard 0.833° horizon correction; see [NOAA’s calculation details](https://gml.noaa.gov/grad/solcalc/calcdetails.html). Events are calculated for the local calendar date and displayed in the TV’s timezone. The TV’s clock and saved coordinates must be correct. Checks run every 30 seconds while awake, with daily solar results cached. Standby uses no wake lock.

Tests cover clock boundaries, overnight schedules, invalid inputs, solar event boundaries, date changes, seasonal daylight, and polar day/night. Live TV tests verified dimming, day/night levels, restoration, and service restart after an APK update. No vendor APKs or proprietary vendor code are included.
