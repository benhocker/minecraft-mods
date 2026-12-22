#!/bin/sh
# Build every mod in mods/ (Tallman, Vein Miner, The Mimic, Hollow Reef, Merrydeep, Don't Wake It), add the third-party mods in
# tools/modrinth-mods.txt (LambDynamicLights), and install them into the Minecraft launcher
# on this computer (macOS or Linux).
# First run also installs Fabric Loader (adds a "fabric-loader-<version>" launcher profile)
# and Fabric API. Re-run after every change.
#
# Override the Minecraft folder with MINECRAFT_DIR=/path/to/.minecraft if yours is elsewhere.
#
# Turn installed mods on or off without building (restart the game afterwards):
#   tools/install.sh --list
#   tools/install.sh --disable tallman [more...]
#   tools/install.sh --enable tallman [more...]
# The choice is kept in <game folder>/config/minecraft-mods.conf and survives reinstalls.
# Every mod of ours can also be switched off inside the game, without a restart: /tallman disable, and so on.
set -eu
cd "$(dirname "$0")/.."

# How sure are we that a folder is a launcher's game folder? 2: the game has been downloaded
# there; 1: the launcher has at least run there; 0: neither.
score() {
	for jar in "$1"/versions/*/*.jar; do
		case "$jar" in */fabric-loader-*) ;; *) [ -f "$jar" ] && { echo 2; return; } ;; esac
	done
	if [ -f "$1/launcher_profiles.json" ] || [ -f "$1/launcher_accounts.json" ] || [ -f "$1/launcher_accounts_microsoft_store.json" ]; then
		echo 1
	else
		echo 0
	fi
}

# Pick the game folder: MINECRAFT_DIR if set; otherwise the best of the usual places, where
# Snap (~/snap/<app>/<revision>/.minecraft, e.g. mc-installer) and Flatpak keep their own copies.
pick_minecraft_dir() {
	case "$(uname -s)" in
		Darwin) echo "$HOME/Library/Application Support/minecraft"; return ;;
		Linux) ;;
		*) echo "Unsupported system: $(uname -s)" >&2; exit 1 ;;
	esac
	best=""
	best_score=-1
	# newest Snap revisions first (ls -t), then "current", then Flatpak, then the plain folder
	for dir in $(ls -td "$HOME"/snap/*/*/.minecraft 2>/dev/null) "$HOME"/snap/*/current/.minecraft "$HOME"/.var/app/*/.minecraft "$HOME/.minecraft"; do
		[ -d "$dir" ] || continue
		s=$(score "$dir")
		if [ "$s" -gt "$best_score" ]; then
			best="$dir"
			best_score=$s
		fi
	done
	echo "${best:-$HOME/.minecraft}"
}

if [ -n "${MINECRAFT_DIR:-}" ]; then
	MC="$MINECRAFT_DIR"
else
	MC="$(pick_minecraft_dir)"
fi
echo "Minecraft folder: $MC"

if [ ! -d "$MC" ]; then
	echo "No Minecraft folder at $MC yet (the launcher hasn't been started here); creating it."
	echo "If your launcher keeps its files elsewhere (Prism, MultiMC...), re-run with MINECRAFT_DIR=/that/folder."
	mkdir -p "$MC"
fi

need_python() {
	command -v python3 >/dev/null 2>&1 && return
	echo "python3 is needed to turn mods on and off. Ubuntu: sudo apt install python3" >&2
	exit 1
}
case "${1:-}" in
	--list) need_python; exec python3 tools/modtoggle.py "$MC" list ;;
	--enable|--disable)
		need_python
		cmd=${1#--}
		shift
		exec python3 tools/modtoggle.py "$MC" "$cmd" "$@" ;;
	"") ;;
	*) echo "Unknown option: $1 (use --list, --enable NAME or --disable NAME)" >&2; exit 2 ;;
esac

# Find a JDK 25+: JAVA_HOME if set, then Homebrew's openjdk@25 on a Mac, then java on the PATH.
if [ -z "${JAVA_HOME:-}" ]; then
	for candidate in /opt/homebrew/opt/openjdk@25 /usr/local/opt/openjdk@25 /usr/lib/jvm/java-25-openjdk-amd64 /usr/lib/jvm/java-25-openjdk-arm64; do
		if [ -x "$candidate/bin/javac" ]; then
			JAVA_HOME="$candidate"
			break
		fi
	done
fi
if [ -n "${JAVA_HOME:-}" ]; then
	JAVA="$JAVA_HOME/bin/java"
	export JAVA_HOME
else
	JAVA="$(command -v java || true)"
fi
if [ -z "$JAVA" ] || [ ! -x "$JAVA" ] || ! command -v "$(dirname "$JAVA")/javac" >/dev/null 2>&1; then
	echo "A JDK 25 is needed to build. Install one:" >&2
	echo "  macOS:  brew install openjdk@25" >&2
	echo "  Ubuntu: sudo apt install openjdk-25-jdk" >&2
	exit 1
fi
JAVA_MAJOR=$("$JAVA" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -n 1)
if [ "${JAVA_MAJOR:-0}" -lt 25 ]; then
	echo "Found Java $JAVA_MAJOR at $JAVA, but this needs 25 or newer. Set JAVA_HOME to a JDK 25." >&2
	exit 1
fi

MC_VERSION=$(sed -n 's/^minecraft_version=//p' gradle.properties)
LOADER=$(sed -n 's/^loader_version=//p' gradle.properties)
FABRIC_API=$(sed -n 's/^fabric_api_version=//p' gradle.properties)
INSTALLER=2.0.1
CACHE="${XDG_CACHE_HOME:-$HOME/.cache}/minecraft-mods-install"

# curl on macOS, curl or wget on Linux (fresh Ubuntu desktops often only have wget).
download() {
	if command -v curl >/dev/null 2>&1; then
		curl -fsSL -o "$1" "$2"
	elif command -v wget >/dev/null 2>&1; then
		wget -q -O "$1" "$2"
	else
		echo "Need curl or wget to download Fabric. Ubuntu: sudo apt install curl" >&2
		exit 1
	fi
}

./gradlew build --console=plain -q

mkdir -p "$CACHE" "$MC/mods"

# Mods that are off are kept as .jar.disabled. Put them back for the install, then switch
# them off again at the end from config/minecraft-mods.conf.
HAVE_PYTHON=0
command -v python3 >/dev/null 2>&1 && HAVE_PYTHON=1
if [ "$HAVE_PYTHON" = 1 ]; then
	python3 tools/modtoggle.py "$MC" unhide
fi

# The Fabric installer adds its profile to launcher_profiles.json and stops if that file is missing,
# which it is until the launcher has run once. Start one the launcher can read and fill in.
PROFILES="$MC/launcher_profiles.json"
if [ ! -s "$PROFILES" ]; then
	printf '%s\n' '{"profiles": {}, "settings": {}, "version": 3}' > "$PROFILES"
fi

FABRIC_VERSION="fabric-loader-$LOADER-$MC_VERSION"
if [ ! -d "$MC/versions/$FABRIC_VERSION" ] || ! grep -q "\"$FABRIC_VERSION\"" "$PROFILES"; then
	# A running launcher rewrites launcher_profiles.json when it quits, which wipes the profile
	# we're about to add. So it has to be closed for this step.
	if pgrep -fi "minecraft-launcher|Minecraft Launcher|mc-installer" >/dev/null 2>&1; then
		echo "The Minecraft launcher is open. Close it (quit it fully), then run this again:" >&2
		echo "it rewrites its profile list when it quits, and would drop the Fabric profile." >&2
		exit 1
	fi
	echo "Installing Fabric Loader $LOADER for $MC_VERSION"
	download "$CACHE/fabric-installer.jar" \
		"https://maven.fabricmc.net/net/fabricmc/fabric-installer/$INSTALLER/fabric-installer-$INSTALLER.jar"
	"$JAVA" -jar "$CACHE/fabric-installer.jar" client \
		-dir "$MC" -mcversion "$MC_VERSION" -loader "$LOADER"
fi

API_JAR="fabric-api-$FABRIC_API.jar"
if [ ! -f "$MC/mods/$API_JAR" ]; then
	echo "Installing Fabric API $FABRIC_API"
	rm -f "$MC/mods"/fabric-api-*.jar
	download "$MC/mods/$API_JAR" \
		"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/$FABRIC_API/$API_JAR"
fi

# Third-party mods listed in tools/modrinth-mods.txt (e.g. LambDynamicLights), from Modrinth.
if command -v python3 >/dev/null 2>&1; then
	python3 tools/modrinth.py "$MC/mods" "$MC_VERSION" tools/modrinth-mods.txt ||
		echo "Warning: some Modrinth mods weren't installed (see above). The rest of the install carried on." >&2
else
	echo "Warning: python3 not found, so Modrinth mods (tools/modrinth-mods.txt) were skipped." >&2
	echo "  Ubuntu: sudo apt install python3" >&2
fi

for mod in mods/*/; do
	name=$(basename "$mod")
	rm -f "$MC/mods/$name"-*.jar "$MC/mods/$name"-*.jar.disabled
	for jar in "$mod"build/libs/"$name"-*.jar; do
		case "$jar" in *-sources.jar) continue ;; esac
		cp "$jar" "$MC/mods/"
	done
done
if [ "$HAVE_PYTHON" = 1 ]; then
	python3 tools/modtoggle.py "$MC" list
else
	echo "Installed into $MC/mods:"
	ls "$MC/mods"
fi
if grep -q "\"$FABRIC_VERSION\"" "$PROFILES"; then
	echo "Fabric is set up in $PROFILES."
	echo "Open the launcher, go to Installations, and play \"fabric-loader-$MC_VERSION\" (tick \"Modded\" if the list hides it)."
else
	echo "Warning: no Fabric profile in $PROFILES. Is this the folder your launcher uses?" >&2
fi
