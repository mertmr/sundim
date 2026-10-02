#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build/tests
javac -d build/tests src/local/tv/backlight/TimeWindow.java src/local/tv/backlight/SunTimes.java tests/TimeWindowTest.java tests/SunTimesTest.java
java -cp build/tests TimeWindowTest
java -cp build/tests SunTimesTest
