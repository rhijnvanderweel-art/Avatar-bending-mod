#!/usr/bin/env bash
# Development helper used by .github/workflows/inspect.yml.
# Reads one command per line from the request file and prints the answer.
#   jars                    list the Minecraft jars Loom resolved
#   findjars                list every jar under the Gradle/Loom caches that looks like Minecraft (debug)
#   version                 print version.json from the Minecraft jar
#   javap <class>           member signatures (public, protected, private) of a class
#   javapg <class> <regex>  only the members matching a regex
#   javapc <class> <regex>  constant values (static finals) matching a regex
#   src <class>             decompiled source of a class and its inner classes (Vineflower)
#   srcpkg <package/path>   decompiled source of every class directly in a package
#   ls <package/prefix>     list classes under a package path, e.g. net/minecraft/client/gui
#   grep <regex>            class files whose path matches a regex
#   fjavap <class>          member signatures of a Fabric API class
#   fgrep <regex>           Fabric API class files whose path matches a regex
#   res <path>              print a resource file from the jar
#   lsres <prefix>          list resource files under a prefix
#   assets <regex>          asset index entries (sounds, textures) matching a regex
set -u
set -f  # request lines contain regexes; never glob them
REQ="$1"
WORK="$(mktemp -d)"

mapfile -t JARS < <(find "$HOME/.gradle/caches" .gradle -type f -name '*.jar' 2>/dev/null \
	| grep -E 'minecraft-(common|clientOnly|client-only|merged|client|server|clientonly)[^/]*\.jar$' \
	| grep -v sources | xargs -r -n1 realpath | sort -u)
# Fabric API module jars (for fjavap/fgrep and decompiling Fabric classes)
mapfile -t FJARS < <(find "$HOME/.gradle/caches" .gradle -type f -name '*.jar' 2>/dev/null \
	| grep -E 'net\.fabricmc\.fabric-api|fabric-api-|fabric-[a-z-]+-v[0-9]' \
	| grep -v sources | xargs -r -n1 realpath | sort -u)
CP="$(IFS=:; echo "${JARS[*]}")"
FCP="$(IFS=:; echo "${FJARS[*]}")"

VF="$WORK/vineflower.jar"
fetch_vineflower() {
	[ -f "$VF" ] || curl -sSL -o "$VF" https://repo1.maven.org/maven2/org/vineflower/vineflower/1.11.1/vineflower-1.11.1.jar
}

jar_with() { # find the first jar containing an entry
	for j in "${JARS[@]}" "${FJARS[@]}"; do
		if unzip -l "$j" "$1" >/dev/null 2>&1; then echo "$j"; return 0; fi
	done
	return 1
}

while IFS= read -r line || [ -n "$line" ]; do
	line="${line%%#*}"
	set -- $line
	[ $# -eq 0 ] && continue
	cmd="$1"; shift
	echo "===== $cmd $* ====="
	case "$cmd" in
		jars) printf '%s\n' "${JARS[@]}" ;;
		findjars) find "$HOME/.gradle/caches" .gradle -type f -name '*.jar' 2>/dev/null | grep -iE 'minecraft|loom' | grep -v sources | head -80 ;;
		version)
			for j in "${JARS[@]}"; do unzip -p "$j" version.json 2>/dev/null && break; done ;;
		javap)
			javap -p -cp "$CP" "$1" 2>&1 ;;
		javapc) # constant values: javapc <class> <regex>
			cls="$1"; shift
			javap -p -constants -cp "$CP" "$cls" 2>&1 | grep -E "$*" ;;
		javapg)
			cls="$1"; shift
			javap -p -cp "$CP" "$cls" 2>&1 | grep -E "^[a-z].*(class|interface|enum|record) |$*" ;;
		src)
			cls="${1//./\/}"
			j="$(jar_with "$cls.class")" || { echo "not found: $cls"; continue; }
			fetch_vineflower
			rm -rf "$WORK/in" "$WORK/out"; mkdir -p "$WORK/in" "$WORK/out"
			(cd "$WORK/in" && unzip -q "$j" "$cls.class" "$cls\$*.class" 2>/dev/null; true)
			(cd "$WORK/in" && rm -f ../one.jar && zip -qr ../one.jar .)
			java -jar "$VF" -e="$CP:$FCP" "$WORK/one.jar" "$WORK/out" >/dev/null 2>&1
			(cd "$WORK/out" && unzip -qo ./*.jar 2>/dev/null; true)
			find "$WORK/out" -name '*.java' | sort | while read -r f; do echo "----- FILE ${f#$WORK/out/}"; cat "$f"; done ;;
		srcpkg)
			fetch_vineflower
			rm -rf "$WORK/in" "$WORK/out"; mkdir -p "$WORK/in" "$WORK/out"
			for j in "${JARS[@]}"; do (cd "$WORK/in" && unzip -qo "$j" "$1/*.class" 2>/dev/null; true); done
			(cd "$WORK/in" && rm -f ../one.jar && zip -qr ../one.jar .)
			java -jar "$VF" -e="$CP:$FCP" "$WORK/one.jar" "$WORK/out" >/dev/null 2>&1
			(cd "$WORK/out" && unzip -qo ./*.jar 2>/dev/null; true)
			find "$WORK/out" -name '*.java' | sort | while read -r f; do echo "----- FILE ${f#$WORK/out/}"; cat "$f"; done ;;
		ls)
			for j in "${JARS[@]}"; do unzip -Z1 "$j"; done | grep -E "^$1/[^/]*\.class$" | grep -v '\$' | sort -u ;;
		fjavap) # member signatures of a Fabric API class
			javap -p -cp "$CP:$FCP" "$1" 2>&1 ;;
		fgrep) # Fabric API class files whose path matches a regex
			for j in "${FJARS[@]}"; do unzip -Z1 "$j"; done | grep -E '\.class$' | grep -E "$1" | sort -u | head -400 ;;
		grep)
			for j in "${JARS[@]}"; do unzip -Z1 "$j"; done | grep -E '\.class$' | grep -v '\$' | grep -E "$1" | sort -u | head -400 ;;
		res)
			for j in "${JARS[@]}"; do unzip -p "$j" "$1" 2>/dev/null && break; done ;;
		lsres)
			for j in "${JARS[@]}"; do unzip -Z1 "$j"; done | grep -E "^$1" | grep -v '\.class$' | sort -u | head -600 ;;
		assets)
			if [ ! -f "$WORK/assets.json" ]; then
				url="$(curl -sS https://piston-meta.mojang.com/mc/game/version_manifest_v2.json \
					| python3 -c "import json,sys; d=json.load(sys.stdin); print([v['url'] for v in d['versions'] if v['id']=='26.3'][0])")"
				aurl="$(curl -sS "$url" | python3 -c "import json,sys; print(json.load(sys.stdin)['assetIndex']['url'])")"
				curl -sS -o "$WORK/assets.json" "$aurl"
			fi
			python3 - "$WORK/assets.json" "$1" <<'PY'
import json, re, sys
idx = json.load(open(sys.argv[1]))["objects"]
pat = re.compile(sys.argv[2])
for k in sorted(idx):
    if pat.search(k):
        print(k)
PY
			;;
		*) echo "unknown command" ;;
	esac
done < "$REQ"
