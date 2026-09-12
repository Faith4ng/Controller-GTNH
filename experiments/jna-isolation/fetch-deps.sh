#!/usr/bin/env bash
# Two JNA versions plus the hid4java we would ship. Maven Central, no web page involved.
set -eu
mkdir -p lib
M=https://repo1.maven.org/maven2
for u in "net/java/dev/jna/jna/5.13.0/jna-5.13.0.jar" \
         "net/java/dev/jna/jna/5.16.0/jna-5.16.0.jar" \
         "org/hid4java/hid4java/0.8.0/hid4java-0.8.0.jar"; do
  f="lib/$(basename "$u")"
  [ -f "$f" ] || curl -sSfLo "$f" "$M/$u"
  echo "  $(basename "$f")  $(stat -c%s "$f") bytes"
done
