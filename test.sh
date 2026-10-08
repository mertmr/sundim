#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build/tests
# Pure, Android-free logic only: these classes must keep compiling with a plain JDK.
javac -d build/tests \
    src/local/tv/backlight/TimeWindow.java \
    src/local/tv/backlight/SunTimes.java \
    src/local/tv/backlight/Schedule.java \
    src/local/tv/backlight/Store.java \
    src/local/tv/backlight/Backup.java \
    src/local/tv/backlight/PictureProfile.java \
    tests/TimeWindowTest.java \
    tests/SunTimesTest.java \
    tests/ScheduleTest.java \
    tests/BackupTest.java
java -cp build/tests TimeWindowTest
java -cp build/tests SunTimesTest
java -cp build/tests ScheduleTest
java -cp build/tests BackupTest
