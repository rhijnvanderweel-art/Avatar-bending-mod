#!/usr/bin/env bash
# Runs the Koizilla's real animation code (KoizillaPoser, KoizillaRig and RigAsset from src/client) outside the game,
# through every action, and renders the frames with Blender (decision 127). Gradle cannot run here, so this is the one
# way to see the animations before the owner does: it found fists arriving two ticks late and smashes stopping ten
# blocks above the ground. Usage (the work dir in the scratchpad; the Blender venv's python is optional):
#   tools/koizilla_frames/run.sh <work dir> [<venv>/bin/python]
# Writes <work dir>/frames (positions + manifest.json) and, with Blender, <work dir>/poses.jpg; prints how far each palm
# is from the action's target at every snapshot.
set -euo pipefail
REPO="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="${1:?a work directory (in the scratchpad)}"
PY="${2:-}"
mkdir -p "$WORK/lib"
fetch() {
	# Maven Central sometimes answers 429 to this container; Google's mirror of it does not
	local path="$1" out="$2"
	[ -s "$out" ] && [ "$(stat -c %s "$out")" -gt 10000 ] && return 0
	for base in https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2; do
		if curl -sSfL -o "$out" "$base/$path" && [ "$(stat -c %s "$out")" -gt 10000 ]; then return 0; fi
	done
	echo "could not download $path" >&2
	return 1
}
fetch org/joml/joml/1.10.8/joml-1.10.8.jar "$WORK/lib/joml.jar"
fetch com/google/code/gson/gson/2.11.0/gson-2.11.0.jar "$WORK/lib/gson.jar"
CP="$WORK/lib/joml.jar:$WORK/lib/gson.jar"
rm -rf "$WORK/classes" "$WORK/frames"
javac -nowarn -d "$WORK/classes" -cp "$CP" \
	$(find "$REPO/tools/koizilla_frames/stubs" -name '*.java') \
	"$REPO/tools/koizilla_frames/PoseFrames.java" \
	"$REPO/src/client/java/com/avatarbending/client/render/model/RigAsset.java" \
	"$REPO/src/client/java/com/avatarbending/client/render/KoizillaRig.java" \
	"$REPO/src/client/java/com/avatarbending/client/render/KoizillaPoser.java" \
	"$REPO/src/main/java/com/avatarbending/config/BendingConfig.java" \
	"$REPO/src/main/java/com/avatarbending/config/ConfigTree.java"
java -Dassets="$REPO/src/main/resources/assets" -cp "$WORK/classes:$CP:$REPO/src/main/resources" koizillaframes.PoseFrames "$WORK/frames"
if [ -n "$PY" ]; then
	"$PY" "$REPO/tools/koizilla_frames/render_frames.py" "$WORK/frames" "$WORK/poses.jpg" | grep -v "^Fra:\|Saved:\|Time:" || true
fi
