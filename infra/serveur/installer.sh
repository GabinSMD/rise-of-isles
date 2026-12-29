#!/usr/bin/env bash
# Pose la vigie sur la machine du serveur. Peut se relancer : les réglages, la clé et les sauvegardes restent.
# Ne coupe pas le jeu. `installer.sh --retirer` enlève tout, sauf les sauvegardes, la clé et les réglages.
set -euo pipefail
cd "$(dirname "$0")"
unites=(waterline-vigie.timer waterline-sauvegarde.timer waterline-rcon.service)

[ "$(id -u)" = 0 ] || { echo "À lancer en root."; exit 1; }

if [ "${1:-}" = --retirer ]; then
  systemctl disable --now "${unites[@]}" 2>/dev/null || true
  rm -f /etc/systemd/system/waterline-{vigie,sauvegarde}.{service,timer} /etc/systemd/system/waterline-rcon.service \
    /etc/systemd/system/waterline-server.service.d/relance.conf /etc/waterline-rcon.nft /usr/local/sbin/vigie
  systemctl daemon-reload
  echo "Vigie retirée. Restent les sauvegardes, /etc/waterline-vigie.cle et /etc/waterline-vigie.conf."
  exit 0
fi

python3 -c 'import sys; sys.exit(sys.version_info < (3, 11))' || { echo "Il faut Python 3.11 ou plus."; exit 1; }
manquants=()
for outil in restic nft; do command -v "$outil" >/dev/null || manquants+=("${outil/nft/nftables}"); done
if [ ${#manquants[@]} -gt 0 ]; then
  apt-get update -qq
  DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends "${manquants[@]}"
fi

install -m 755 vigie.py /usr/local/sbin/vigie
[ -e /etc/waterline-vigie.conf ] || install -m 600 vigie.conf /etc/waterline-vigie.conf
if [ ! -e /etc/waterline-vigie.cle ]; then
  (umask 077; python3 -c 'import secrets; print(secrets.token_hex(32))' > /etc/waterline-vigie.cle)
  echo "NOUVELLE CLÉ dans /etc/waterline-vigie.cle : la garder aussi ailleurs. Sans elle, aucune sauvegarde ne se relit."
fi

reglage() { sed -n "s/^$1=//p" /etc/waterline-vigie.conf | tail -1; }
racine=$(reglage RACINE); depot=$(reglage DEPOT)
port=$(sed -n 's/^rcon\.port=\([0-9]\+\).*/\1/p' "$racine/server.properties")
install -d -m 700 "$depot"
[ -e "$depot/config" ] || restic -r "$depot" --password-file /etc/waterline-vigie.cle init

cat > /etc/waterline-rcon.nft <<NFT
# Une table à part : aucune autre règle de la machine n'est touchée.
table inet waterline_rcon
delete table inet waterline_rcon
table inet waterline_rcon {
  chain entree {
    type filter hook input priority filter - 10; policy accept;
    iifname != "lo" tcp dport ${port:-25575} drop
  }
}
NFT

install -m 644 systemd/*.service systemd/*.timer /etc/systemd/system/
install -d /etc/systemd/system/waterline-server.service.d
install -m 644 systemd/relance.conf /etc/systemd/system/waterline-server.service.d/
systemctl daemon-reload
systemctl enable --quiet "${unites[@]}"
systemctl restart "${unites[@]}"
echo
vigie verifier
echo
echo "La sortie sur mémoire pleine s'applique au prochain redémarrage du jeu. Le reste est actif."
