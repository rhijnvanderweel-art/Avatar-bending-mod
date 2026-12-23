#!/bin/bash
# Looks at bending moves without the game (decision 139): compiles the effects engine and the looks (client/look, plain
# Java and JOML), plays the named shots (src/preview/Shots.java) and renders them with the mod's own shaders.
#   tools/look_preview/run.sh <out dir> <shot>[@night] ...        pictures land in <out dir>/<shot>.png
# Needs javac, curl once (two small libraries) and Python with numpy, Pillow and moderngl (software OpenGL is fine).
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
OUT="$1"; shift
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
LIB="${LOOK_LIB:-$OUT/lib}"
mkdir -p "$LIB"
get() { [ -s "$LIB/$1" ] || curl -sSfL -o "$LIB/$1" "https://repo1.maven.org/maven2/$2"; }
get joml.jar org/joml/joml/1.10.8/joml-1.10.8.jar
get gson.jar com/google/code/gson/gson/2.11.0/gson-2.11.0.jar
CP="$LIB/joml.jar:$LIB/gson.jar"
CLASSES="$(mktemp -d)"
trap 'find "$CLASSES" -type f -delete; find "$CLASSES" -depth -type d -empty -delete' EXIT
quiet() { "$@" 2> >(grep -v '^Picked up' >&2); }
quiet javac -nowarn -proc:none -d "$CLASSES" -cp "$CP" \
	"$ROOT"/src/main/java/com/avatarbending/anim/{AnimationDef,Easing}.java "$ROOT"/src/client/java/com/avatarbending/client/anim/Limb.java \
	$(find "$ROOT/src/client/java/com/avatarbending/client/look" -name '*.java' -not -path '*/game/*') "$HERE"/src/preview/*.java
quiet java -XX:ErrorFile="$OUT/crash.log" -Danims="$ROOT/src/main/resources/data/avatarbending/bending_animation" -cp "$CLASSES:$CP" preview.Main "$OUT" "$@"
LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe python3 "$HERE/render.py" "$OUT" "$@"
