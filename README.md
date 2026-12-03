# SunDim

**TV backlight that follows the sun.**

SunDim adjusts a compatible Android TV’s panel backlight at local sunrise and sunset, or on a fixed day/night schedule. It runs on the TV itself, including while a Fire TV or another HDMI device supplies the picture.

- Calculates sunrise and sunset daily, offline.
- Editable coordinates, times, and day/night brightness levels.
- Late night begins at a third configurable time (23:00 by default, two hours after sunset in solar mode) and dims to a fixed 15% (or to the night level, if that is lower).
- Optional **night picture** profile: contrast, black level, gamma, and colour temperature are dimmed and warmed after sunset, the same way the TV’s own picture menu writes them.
- No phone, hub, cloud account, internet permission, or ongoing ADB connection.
- Switches exactly at sunrise, sunset and late night rather than on the next check, and sends the new level to the panel before the per-mode bookkeeping.
- Reapplies the schedule on wake (several times while the firmware settles), whenever the firmware rewrites picture settings (input switches, picture/HDR mode changes), within about a second of any outside change to the backlight, and on a 30-second check, so a firmware reset cannot leave the panel at the wrong level. After a wake the level is pushed to the panel again even when the setting already matches, through a one-step change held for 300 ms: the firmware ignores a write it considers unchanged, so a level missed while the panel was waking would otherwise stay wrong until the schedule was stopped and started.
- Starts after TV boot and app updates; stopping restores the saved original settings.

## Compatibility

Tested on a **Vestel MB185 Android 14** TV, including HDMI playback. This is a firmware-specific backlight controller, not a universal Android brightness app. Other models or future firmware may expose different controls.

Support is decided by probing for the firmware’s `picture_backlight` setting, so a set that is the same platform under another brand name can work. Run `./control.sh TV_IP dump` to see exactly which settings your TV exposes before trusting it.

HDR and Dolby Vision setting paths are prepared, but playback transitions in those modes have not been verified. The night picture profile is written through the same global settings the TV’s picture menu uses, but its visible effect has **not** been verified on the reference TV. Boot recovery is implemented; a full TV reboot test has not been performed. Android force-stop prevents automatic restarts until the app is opened again.

## Install

The signed APK is in [releases/SunDim.apk](releases/SunDim.apk). Android debugging and ADB are needed once for installation and the settings permission.

```sh
adb connect TV_IP:5555
adb -s TV_IP:5555 install -r releases/SunDim.apk
adb -s TV_IP:5555 shell pm grant local.tv.backlight android.permission.WRITE_SECURE_SETTINGS
adb -s TV_IP:5555 shell pm grant local.tv.backlight android.permission.POST_NOTIFICATIONS
adb -s TV_IP:5555 shell am start -n local.tv.backlight/.MainActivity
```

Replace `TV_IP` with the TV’s address and accept its debugging prompt. In SunDim, enter your location coordinates, select **Use local sunrise and sunset**, choose brightness levels, and save. Select **Start schedule**. The initial coordinates are an Istanbul city-center example; change them for your location. Default levels are 60% daytime, 25% nighttime, and a fixed 15% late night starting at 23:00 (two hours after sunset in solar mode).

Use **Stop schedule and restore original settings** before uninstalling. Allow about three seconds for restoration. Uninstalling while running leaves the last applied manual settings in place.

## Night picture (experimental)

After sunset the app can also write the picture-quality settings the TV normally exposes under its picture menu:

| Row | Global setting | Range |
| --- | --- | --- |
| Contrast | `picture_contrast` | 0–100 |
| Black level | `picture_brightness` | 0–100 |
| Gamma | `picture_gamma` | 0–4 |
| Warmth | `picture_color_temperature` | 0–4 |

Defaults match the values observed on the reference TV, so switching the feature on changes nothing until you move a value. Each value is captured just before it is first changed at night and handed back once at sunrise, when the feature is switched off, or when the schedule stops. Outside that window SunDim never writes picture settings, so changes made in the TV's own picture menu are kept. Only settings that exist on your TV are touched.

Upgrading from 1.0 to 1.1.0 while the schedule was running could delete these picture settings: 1.1.0 treated them as “originally absent” and removed them every 30 seconds. 1.1.1 fixes this. If `./control.sh dump` shows them as `null`, reset or adjust them once in the TV's picture menu. Because the visible effect is firmware-dependent and unverified here, treat ranges and results as best-effort and keep the app’s restore path intact.

## Automation over ADB

`./control.sh` wraps `am broadcast` to the app’s protected control receiver. The TV address is optional: without it, the scripts find the TV over mDNS (`adb mdns services`) when it is on the same network with network debugging on. Only a device that exposes `picture_backlight` is accepted, so a Fire TV or phone with ADB enabled is never picked by mistake.

```sh
./control.sh status             # enabled/running/desired/actual/applied/error, plus solar times
./control.sh TV_IP dump         # firmware probe: which settings exist and their values
./control.sh reapply            # push the current level to the panel again without stopping the schedule
./control.sh enable
./control.sh disable            # restore originals
./control.sh configure --ei dayLevel 60 --ei nightLevel 25 --ei dayStart 480 --ei nightStart 1260 --ei lateStart 1380
./control.sh configure --ei nightLevel 20
./control.sh configure --ez solar false   # use the fixed times instead of sunrise/sunset
./control.sh solar --ed latitude 40.99 --ed longitude 29.03
./control.sh night --ez enabled true --ei contrast 40 --ei gamma 1 --ei colorTemperature 4
```

Settings left out of `configure`, `solar` and `night` keep their stored values. Numbers may be sent as `--ei`, `--ed`, `--ef` or `--es`, and a value that can’t be parsed is rejected with an error instead of being replaced by a default.

The receiver is exported but guarded by `android.permission.DUMP`, so only the ADB shell and system apps can drive it. No network access is used or required.

## Build and develop

Requires a JDK supporting Java 8 compilation, Android SDK platform 34, build tools 36.0.0, and ADB for deployment. No Gradle or external libraries are required. The version is read from `VERSION` (name on line 1, code on line 2) and replaces the manifest’s version at build time.

```sh
./test.sh
./build.sh
./deploy.sh            # finds the TV over mDNS; or ./deploy.sh TV_IP
```

`ANDROID_SDK_ROOT` defaults to `$HOME/Library/Android/sdk`; override it for another SDK location. Source lives in `src/`, resources in `res/`, and tests in `tests/`. CI (`.github/workflows/ci.yml`) runs the unit tests and a throwaway-signed build on every push.

Create your own signing key with `./make-keystore.sh`, or set `TV_SIGNING_KEYSTORE` and `TV_SIGNING_PASSWORD` before building. Alternatively store those exported variables in `.signing/signing.env`, which the build script loads locally. Signing material is excluded from Git. A differently signed build cannot update the published APK in place: stop and uninstall it first.

The Android package ID stays `local.tv.backlight` so updates signed with the original key preserve existing installations and preferences.

## Implementation

Vestel’s service reads `picture_backlight` and remembered per-mode backlight levels. SunDim backs up the relevant settings, selects manual backlight mode, and supplies the scheduled level. Contrast, black-level brightness, gamma, and unrelated picture settings are left alone unless the night picture profile is enabled, in which case those keys join the same backup. Stop restores original values and deletes keys that were originally absent.

The decision logic (`TimeWindow`, `SunTimes`, `Schedule`, `Backup`, `PictureProfile`) is kept free of Android types and covered by plain JVM tests. `Backup` restores only keys the snapshot actually contains, so adding a key in a later release cannot make an older backup fail half way through a restore. Written levels are clamped to 5–100%, stored coordinates are clamped before use, and a corrupt preference degrades to a readable message instead of crashing the UI.

The foreground service keeps a heartbeat; the UI reports “running” only when the service has checked in recently, so a force-stopped service is no longer shown as active. Sunrise/sunset calculations use Meeus solar equations and a standard 0.833° horizon correction; see [NOAA’s calculation details](https://gml.noaa.gov/grad/solcalc/calcdetails.html). Events are calculated for the local calendar date and displayed in the TV’s timezone. The TV’s clock and saved coordinates must be correct. Checks run every 30 seconds while awake, with daily solar results cached. Standby uses no wake lock.

Vestel’s picture service only forwards `picture_backlight` to the panel when it observes a *change*: a write of the same value produces no notification, and the service also drops a value the panel hardware already reports. A standby wake or an input switch could therefore reset the panel while SunDim’s stored level still matched the schedule, and every later check was a silent no-op until the level next crossed a boundary (or the schedule was restarted). Each check now re-sends the level even when it is unchanged, stepping 1% away and back so the firmware always receives a real change. That step is not visible, and it repairs the panel within one 30-second tick.

Tests cover clock boundaries, overnight schedules, invalid inputs, countdowns, level clamping, solar event boundaries, date changes, seasonal daylight, polar day/night, backup/restore round trips, deletion of originally absent keys, and forward-compatible restore from an older backup. Live TV tests verified dimming, day/night levels, restoration, and service restart after an APK update. No vendor APKs or proprietary vendor code are included.
