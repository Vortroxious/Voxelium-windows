#!/bin/bash
# Builds the portable Windows test folder and zip on any OS (macOS included):
#   app jars and .bat launchers (Gradle) + Temurin's Windows x64 JRE (downloaded, SHA-256 checked).
# Output: app/build/windows-portable/Voxelium and app/build/windows-portable/Voxelium-Windows-<version>-<commit>-x64-portable.zip
set -euo pipefail
cd "$(dirname "$0")/.."

JAVA_FEATURE=25
OUT=app/build/windows-portable
APP="$OUT/Voxelium"
CACHE=build/jre-cache

./gradlew -q :app:windowsPortableApp

# The newest Temurin JRE for Windows x64 from Adoptium's API: name, checksum and link.
read -r NAME SUM LINK < <(curl -fsS "https://api.adoptium.net/v3/assets/latest/$JAVA_FEATURE/hotspot?os=windows&architecture=x64&image_type=jre&vendor=eclipse" |
  python3 -I -c 'import json,sys; p=json.load(sys.stdin)[0]["binary"]["package"]; print(p["name"], p["checksum"], p["link"])')
mkdir -p "$CACHE"
if [ ! -f "$CACHE/$NAME" ] || [ "$(shasum -a 256 "$CACHE/$NAME" | cut -d' ' -f1)" != "$SUM" ]; then
  echo "Downloading $NAME"
  curl -fL --progress-bar -o "$CACHE/$NAME.part" "$LINK"
  mv "$CACHE/$NAME.part" "$CACHE/$NAME"
fi
GOT=$(shasum -a 256 "$CACHE/$NAME" | cut -d' ' -f1)
[ "$GOT" = "$SUM" ] || { echo "Checksum mismatch for $NAME: $GOT, expected $SUM" >&2; exit 1; }
echo "Java runtime: $NAME (SHA-256 checked)"

# Unpack into runtime/ (the zip has one top folder, e.g. jdk-25.0.5.1+2-jre).
rm -rf "$APP/runtime" "$OUT/jre-unpack"
mkdir -p "$OUT/jre-unpack"
unzip -q "$CACHE/$NAME" -d "$OUT/jre-unpack"
mv "$OUT/jre-unpack"/*/ "$APP/runtime"
rm -rf "$OUT/jre-unpack"

# Checks: Java for Windows, Skiko's Windows library, the build stamp.
[ -f "$APP/runtime/bin/javaw.exe" ] || { echo "runtime/bin/javaw.exe is missing" >&2; exit 1; }
SKIKO=$(ls "$APP"/app/*skiko-awt-runtime-*.jar)
LISTING=$(unzip -l "$SKIKO")
grep -q "skiko-windows-x64.dll" <<< "$LISTING" || { echo "$SKIKO has no skiko-windows-x64.dll" >&2; exit 1; }
STAMP=$(unzip -p "$APP"/app/app*.jar io/github/voxelium/windows/build-stamp.properties)
VERSION=$(echo "$STAMP" | sed -n 's/^version=//p')
COMMIT=$(echo "$STAMP" | sed -n 's/^commit=//p')
echo "Build: $(echo "$STAMP" | tr '\n' ' ')"

ZIP="Voxelium-Windows-$VERSION-${COMMIT/+/-}-x64-portable.zip"
rm -f "$OUT"/Voxelium-Windows-*-portable.zip*
(cd "$OUT" && zip -qr -X "$ZIP" Voxelium -x '*.DS_Store' && shasum -a 256 "$ZIP" > "$ZIP.sha256")
ls -l "$OUT/$ZIP"
cat "$OUT/$ZIP.sha256"
