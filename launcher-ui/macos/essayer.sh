#!/bin/sh
# Ouvre « Rise of Isles.app » sur un Mac jetable et vérifie qu'elle tient. Une capture montre la fenêtre.
#   launcher-ui/macos/essayer.sh <Rise of Isles.app> <dossier des captures>
set -eu
[ $# -eq 2 ] || { echo "usage : essayer.sh <application> <dossier>" >&2; exit 1; }
mkdir -p "$2"
journal="$HOME/Library/Logs/rise-of-isles-launcher.log"

open "$1"
# La fenêtre naît pendant les premières secondes : c'est là que macOS arrête un programme fautif.
sleep 25
screencapture -x "$2/ouverture.png" || echo "pas de capture"
cat "$journal"
java="$(pgrep -f 'Resources/launcher.jar')" || { echo "raté : la fenêtre s'est fermée toute seule" >&2; exit 1; }
[ -d "$HOME/Library/Application Support/waterline" ] || { echo "raté : pas de dossier du jeu" >&2; exit 1; }
echo "ok : la fenêtre est restée ouverte"
kill "$java"
