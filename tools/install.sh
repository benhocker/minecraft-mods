#!/bin/sh
# Build Tallman and install it into the Minecraft launcher on this Mac.
# First run also installs Fabric Loader (adds a "fabric-loader-26.4.1" launcher profile)
# and Fabric API. Re-run after every change.
set -eu
cd "$(dirname "$0")/.."

MC="$HOME/Library/Application Support/minecraft"
MC_VERSION=$(sed -n 's/^minecraft_version=//p' gradle.properties)
LOADER=$(sed -n 's/^loader_version=//p' gradle.properties)
FABRIC_API=$(sed -n 's/^fabric_api_version=//p' gradle.properties)
INSTALLER=2.0.1
CACHE="$HOME/.cache/tallman-install"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}"

./gradlew build --console=plain -q

mkdir -p "$CACHE" "$MC/mods"

if [ ! -d "$MC/versions/fabric-loader-$LOADER-$MC_VERSION" ]; then
	echo "Installing Fabric Loader $LOADER for $MC_VERSION"
	curl -fsSL -o "$CACHE/fabric-installer.jar" \
		"https://maven.fabricmc.net/net/fabricmc/fabric-installer/$INSTALLER/fabric-installer-$INSTALLER.jar"
	"$JAVA_HOME/bin/java" -jar "$CACHE/fabric-installer.jar" client \
		-dir "$MC" -mcversion "$MC_VERSION" -loader "$LOADER"
fi

API_JAR="fabric-api-$FABRIC_API.jar"
if [ ! -f "$MC/mods/$API_JAR" ]; then
	echo "Installing Fabric API $FABRIC_API"
	rm -f "$MC/mods"/fabric-api-*.jar
	curl -fsSL -o "$MC/mods/$API_JAR" \
		"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/$FABRIC_API/$API_JAR"
fi

rm -f "$MC/mods"/tallman-*.jar
cp build/libs/tallman-*[0-9].jar "$MC/mods/"
echo "Installed: $(ls "$MC/mods" | tr '\n' ' ')"
