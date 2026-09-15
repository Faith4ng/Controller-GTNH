#!/usr/bin/env bash
#
# One command per test round: bump the patch version, format, build, test, and put the jar where
# the game will load it. Everything it does is also reachable one task at a time --
# ./gradlew bumpPatch, ./gradlew deployToTest -- when only part of it is wanted.
#
# Two Gradle invocations on purpose. The jar's name and the version GTNHGradle embeds in
# Tags.VERSION are both fixed while the build is being configured, and configuration finishes
# before any task runs, so bumping in the same invocation would build under the previous version.
# See docs/TOOLCHAIN.md 十一.
#
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

./gradlew bumpPatch "$@"
./gradlew spotlessApply build deployToTest "$@"
