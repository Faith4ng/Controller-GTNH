#!/usr/bin/env bash
#
# One command per test round: bump the version, format, build, test, and put the jar where the game
# will load it. A leading `minor` raises the minor line instead of the patch line, for a round that
# settles a layout or closes out a feature; `major` is a person's call and needs -PhumanApproved as
# well (see AGENTS.md). Everything it does is also reachable one task at a time -- ./gradlew
# bumpPatch, ./gradlew bumpMinor, ./gradlew deployToTest -- when only part is wanted.
#
# Two Gradle invocations on purpose. The jar's name and the version GTNHGradle embeds in
# Tags.VERSION are both fixed while the build is being configured, and configuration finishes
# before any task runs, so bumping in the same invocation would build under the previous version.
# See docs/TOOLCHAIN.md 十一.
#
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

case "${1:-patch}" in
    patch) bump=bumpPatch ;;
    minor) bump=bumpMinor ;;
    major) bump=bumpMajor ;;
    *)
        echo "usage: handoff.sh [patch|minor|major] [gradle arguments...]" >&2
        exit 2
        ;;
esac
carry=("${@:2}")

./gradlew "$bump" "${carry[@]}"
./gradlew spotlessApply build deployToTest "${carry[@]}"
