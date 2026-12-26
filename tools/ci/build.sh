#!/usr/bin/env bash
# Builds every Carbon core jar. Logs and jars land in ./ci-result.
set -u
ROOT="$PWD"
OUT="$ROOT/ci-result"
mkdir -p "$OUT"

run() { # name, java_home, dir, command...
  local name="$1" jh="$2" dir="$3"; shift 3
  if (cd "$dir" && JAVA_HOME="$jh" "$@") >"$OUT/$name.log" 2>&1; then
    echo "$name ok" >>"$OUT/status.txt"
  else
    echo "$name FAILED" >>"$OUT/status.txt"
  fi
}

jar_of() { ls "$1"/build/libs/*.jar 2>/dev/null | grep -vE 'sources|dev' | head -1; }

run f263 "$JAVA_HOME_25_X64" ports/26.3-fabric gradle build --no-daemon --console=plain
j=$(jar_of ports/26.3-fabric); [ -n "$j" ] && cp "$j" "$OUT/glide-26.3-fabric.jar"

# ForgeGradle 2.1 only runs on Gradle 2.14 + Java 8
if [ -d ports/1.8.9-forge ]; then
  curl -fsSL -o /tmp/g214.zip https://services.gradle.org/distributions/gradle-2.14-bin.zip
  unzip -q /tmp/g214.zip -d /tmp
  run f189setup "$JAVA_HOME_8_X64" ports/1.8.9-forge /tmp/gradle-2.14/bin/gradle setupDecompWorkspace --no-daemon --stacktrace
  run f189 "$JAVA_HOME_8_X64" ports/1.8.9-forge /tmp/gradle-2.14/bin/gradle build --no-daemon --stacktrace
  j=$(jar_of ports/1.8.9-forge); [ -n "$j" ] && cp "$j" "$OUT/glide-1.8.9-forge.jar"
fi

# Method signatures for the classes named in tools/ci/api-*.txt (no game code is copied)
api() { # list file, output, java_home, marker class, search root, path filter
  local list="$1" out="$2" jh="$3" marker="$4" root="$5" filter="$6"
  [ -f "$list" ] || return 0
  local cp="" f
  while read -r f; do
    unzip -l "$f" 2>/dev/null | grep -q " $marker\$" && cp="$f" && break
  done < <(find "$root" -name '*.jar' -size +3M 2>/dev/null | grep -E "$filter")
  find "$root" -name '*.jar' -size +3M 2>/dev/null >"$out.jars"
  [ -n "$cp" ] || { echo "no jar with $marker" >"$out"; return 0; }
  echo "$cp" >"$out.used"
  unzip -l "$cp" | awk '{print $4}' | grep -E '^(net/minecraft|com/mojang/blaze3d|com/mojang/renderpearl/api)/.*\.class$' | grep -v '\$' >"$out.classes"
  grep -v '^#' "$list" | while read -r c; do
    [ -n "$c" ] && "$jh/bin/javap" -p -cp "$cp" "$c" 2>&1 </dev/null
  done >"$out"
}
api tools/ci/api-263.txt "$OUT/api-263.txt" "$JAVA_HOME_25_X64" net/minecraft/client/gui/GuiGraphicsExtractor.class "$HOME/.gradle/caches/fabric-loom" '.'
api tools/ci/api-189.txt "$OUT/api-189.txt" "$JAVA_HOME_8_X64" net/minecraft/client/gui/GuiMainMenu.class "$HOME/.gradle/caches/minecraft" 'forgeSrc-.*1\.8\.9\.jar$'

# keep logs small
for f in "$OUT"/*.log; do tail -c 200000 "$f" >"$f.t" && mv "$f.t" "$f"; done
cat "$OUT/status.txt"
