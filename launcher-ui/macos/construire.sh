#!/bin/sh
# Construit « Rise of Isles.app » à partir du jar unique. À lancer sur un Mac.
#   ./gradlew :launcher-ui:jarUnique -Pcible=macos-x64
#   launcher-ui/macos/construire.sh launcher-ui/build/libs/rise-of-isles-launcher-macos-x64.jar <dossier>
set -eu
[ $# -eq 2 ] || { echo "usage : construire.sh <jar> <dossier>" >&2; exit 1; }
ici="$(cd "$(dirname "$0")" && pwd)"
app="$2/Rise of Isles.app"
[ ! -e "$app" ] || { echo "$app existe déjà" >&2; exit 1; }

mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
cp "$ici/Info.plist" "$app/Contents/"
cp "$1" "$app/Contents/Resources/launcher.jar"
case "$1" in *arm64*) puce=arm64 ;; *) puce=x86_64 ;; esac
swiftc -O -target "$puce-apple-macosx12.0" "$ici/lancer.swift" -o "$app/Contents/MacOS/lancer"

tampon="$(mktemp -d)"
trap 'rm -rf "$tampon"' EXIT
icones="$tampon/icone.iconset"
mkdir "$icones"
for taille in 16 32 128 256 512; do
    sips -z $taille $taille "$ici/../src/main/resources/img/icone.png" \
        --out "$icones/icon_${taille}x${taille}.png" >/dev/null
done
iconutil -c icns "$icones" -o "$app/Contents/Resources/icone.icns"

# Signature locale : macOS retient l'accord donné pour le micro, mais le redemande à chaque version.
codesign --force -s - "$app"
echo "$app"
