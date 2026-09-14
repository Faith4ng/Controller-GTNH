#!/usr/bin/env bash
# E4 verification: does the *packaged* nested transport actually load?
#
# Run from this directory after `./gradlew build`. Deliberately uses only the mod jar on the
# classpath, so nothing can come from a development class path by accident.
set -eu

# Take the jar whose version matches build.gradle.kts. A glob over the directory picks whatever
# was written last, and build/libs keeps every version ever built (61 files as of 2026-09-15) --
# this script silently ran an old jar for hours because of that.
VERSION=$(sed -n 's/^version = "\(.*\)"/\1/p' ../../build.gradle.kts)
JAR="../../build/libs/controllergtnh-${VERSION}.jar"
if [ ! -f "$JAR" ]; then
    echo "missing $JAR -- run ./gradlew build first" >&2
    exit 1
fi
echo "using $(basename "$JAR")"
javac -nowarn -cp "$JAR" -d out SmokeTest.java
java -cp "out:$JAR" SmokeTest
