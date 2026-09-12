#!/usr/bin/env bash
# Reproduces all three measured scenarios. Run from this directory.
set -eu
javac -nowarn E7.java E7c.java
echo "########## A. no JNA on the app classpath, two versions in two child loaders ##########"
java -cp . E7 lib/jna-5.13.0.jar lib/jna-5.16.0.jar 2>&1 | grep -vE "^WARNING|restricted method|System::load"
echo
echo "########## B. the pack's JNA (app classpath) initializes first, ours is a different version ##########"
java -cp .:lib/jna-5.13.0.jar E7c lib/jna-5.13.0.jar lib/jna-5.16.0.jar 2>&1 | grep -vE "^WARNING|restricted method|System::load"
