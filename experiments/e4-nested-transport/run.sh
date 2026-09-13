#!/usr/bin/env bash
# E4 verification: does the *packaged* nested transport actually load?
#
# Run from this directory after `./gradlew build`. Deliberately uses only the mod jar on the
# classpath, so nothing can come from a development class path by accident.
set -eu

JAR=$(ls -t ../../build/libs/controllergtnh-v*.jar | grep -vE "sources|dev" | head -1)
echo "using $(basename "$JAR")"
javac -nowarn -cp "$JAR" -d out SmokeTest.java
java -cp "out:$JAR" SmokeTest
