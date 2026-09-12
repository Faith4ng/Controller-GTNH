#!/usr/bin/env bash
# Build the E2 Triton probe for BOTH runtime baselines (docs/DECISIONS.md D5).
#
#   ./build.sh          build everything available on this JDK
#   ./build.sh run      build then run --selftest (no hardware needed)
#   ./build.sh list     build then list 28DE devices
#   ./build.sh probe --seconds=15 --imu --print=state
#
# Requires JDK 22+ to build the Panama transport. The Java 8 baseline is built
# with --release 8 when the current JDK still accepts it, otherwise falls back to
# a JDK 21 found on the system (release 8 is what matters, not the compiler JDK).
set -euo pipefail
cd "$(dirname "$0")"

LIB=lib
OUT8=out/java8
OUT22=out/java22
HID4JAVA=$LIB/hid4java-0.8.0.jar
JNA=$LIB/jna-5.19.1.jar

fetch_deps() {
  mkdir -p "$LIB"
  [ -f "$HID4JAVA" ] || curl -fsSL --max-time 120 -o "$HID4JAVA" \
    https://repo1.maven.org/maven2/org/hid4java/hid4java/0.8.0/hid4java-0.8.0.jar
  [ -f "$JNA" ] || curl -fsSL --max-time 120 -o "$JNA" \
    https://repo1.maven.org/maven2/net/java/dev/jna/jna/5.19.1/jna-5.19.1.jar
}

SRC_BASE=(src/controllergtnh/probe/Triton.java
          src/controllergtnh/probe/Frame.java
          src/controllergtnh/probe/Transport.java
          src/controllergtnh/probe/Hid4JavaTransport.java
          src/controllergtnh/probe/Probe.java)
SRC_PANAMA=(src/controllergtnh/probe/panama/WindowsHidTransport.java
            src/controllergtnh/probe/panama/LinuxHidTransport.java)

fetch_deps
rm -rf out
mkdir -p "$OUT8" "$OUT22"

echo "== baseline A: --release 8 (vanilla Forge 1.7.10 target)"
# Probe reaches the Panama classes only through Class.forName, so this build never
# links them -- that is the whole point of the reflection seam.
if ! javac --release 8 -Xlint:-options -nowarn -cp "$HID4JAVA:$JNA" -d "$OUT8" "${SRC_BASE[@]}" 2>/tmp/javac8.log; then
  ALT=""
  for j in /usr/lib/jvm/java-21-openjdk-amd64 /usr/lib/jvm/java-1.21.0-openjdk-amd64; do
    [ -x "$j/bin/javac" ] && ALT="$j/bin/javac" && break
  done
  [ -n "$ALT" ] || { cat /tmp/javac8.log; exit 1; }
  echo "   current javac rejects --release 8, using $ALT"
  "$ALT" --release 8 -Xlint:-options -nowarn -cp "$HID4JAVA:$JNA" -d "$OUT8" "${SRC_BASE[@]}"
fi

echo "== baseline B: --release 22 (Panama FFM, GTNH / lwjgl3ify target)"
javac --release 22 -nowarn -cp "$OUT8:$HID4JAVA:$JNA" -d "$OUT22" "${SRC_PANAMA[@]}" \
  --module-path "" -sourcepath src

# Stage the 22+ classes under META-INF/versions/22 so the jar really is multi-release:
# a Java 8 classloader cannot see them at all, a 22+ loader prefers them over the root.
STAGE=out/stage
rm -rf "$STAGE"
mkdir -p "$STAGE/META-INF/versions/22"
cp -r "$OUT22/." "$STAGE/META-INF/versions/22/"

cat > out/manifest.txt <<'MF'
Multi-Release: true
Main-Class: controllergtnh.probe.Probe
MF
jar --create --file triton-probe.jar --manifest out/manifest.txt -C "$OUT8" . -C "$STAGE" .
echo "== built triton-probe.jar (MR-JAR: root = release 8, META-INF/versions/22 = FFM)"
unzip -l triton-probe.jar | sed -n '1,12p'

cmd="${1:-build}"; shift || true
case "$cmd" in
  build) ;;
  run)   exec java -cp "triton-probe.jar:$LIB/*" controllergtnh.probe.Probe --selftest ;;
  list)  exec java --enable-native-access=ALL-UNNAMED -cp "triton-probe.jar:$LIB/*" controllergtnh.probe.Probe --list ;;
  probe) exec java --enable-native-access=ALL-UNNAMED -cp "triton-probe.jar:$LIB/*" controllergtnh.probe.Probe "$@" ;;
  *) echo "unknown command: $cmd"; exit 64 ;;
esac
