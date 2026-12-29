# La vigie

Ce qui garde le serveur Minecraft en vie : sauvegardes, redémarrage seul, alertes, mesure de la charge. Tout tourne
sur la machine du serveur, sans rien ouvrir vers l'extérieur.

| Quand | Quoi |
|---|---|
| Chaque heure, à 20 | Une sauvegarde complète : monde, mods, réglages, bases des mods. Le jeu continue |
| Chaque jour | Une copie sur une autre machine, si `AILLEURS` est réglé |
| Chaque semaine | Un quart du dépôt relu, pour trouver un disque qui s'abîme |
| Chaque minute | Le jeu répond-il ? Trois silences de suite, il est relancé, trois fois en six heures au plus |
| Après un plantage | `systemd` relance en 15 s. Cinq départs en une demi-heure : il s'arrête, et l'alerte part |
| Toutes les 5 minutes | L'état de la machine part à la capitainerie, qui alerte dans `#moderation` |

Sont gardées : 24 sauvegardes horaires, 7 journalières, 8 hebdomadaires, et toutes celles qui ont un nom.

## Poser

```bash
sudo ./installer.sh              # peut se relancer, ne coupe pas le jeu
sudo ./installer.sh --retirer    # enlève tout, sauf les sauvegardes, la clé et les réglages
```

Il faut Debian 12 ou plus récent, et un service `waterline-server`. **Copier `/etc/waterline-vigie.cle` ailleurs**
aussitôt : sans cette clé, aucune sauvegarde ne se relit.

L'installateur ferme aussi RCON aux autres machines. Minecraft l'ouvre sur toutes les interfaces et n'a pas de réglage
pour lui seul : c'est une règle `nftables`, dans une table à part.

## S'en servir

```bash
vigie verifier                             # tout est-il en place ?
vigie sauver --garder avant-0.20.0         # avant une mise à jour ; jamais effacée
vigie liste
vigie restaurer latest /root/rendu         # ou un numéro ; --ailleurs lit la copie de l'autre machine
```

`restaurer` n'écrit que dans un dossier neuf. Pour revenir en arrière : arrêter le service, mettre l'ancien dossier de
côté, déplacer le dossier rendu à sa place, redémarrer.

**Pour arrêter le jeu : `systemctl stop waterline-server`.** Un `/stop` en jeu ou par RCON le relance. Après cinq
départs en une demi-heure, `systemctl reset-failed waterline-server` avant de le redémarrer.

## La copie ailleurs

Dans `/etc/waterline-vigie.conf`, n'importe quel dépôt que [restic](https://restic.net) sait ouvrir : Cloudflare R2, une
autre machine en SFTP, un disque monté. Rien ne part au-delà de `PLAFOND_GO`, pour ne pas sortir d'une offre gratuite.
Tout est chiffré avant de partir.

## Mesurer un essai à plusieurs

```bash
vigie mesurer --minutes 90 --nom essai-amis
```

Toutes les 5 secondes : joueurs, navires, durée d'un tour de jeu, processeur, mémoire, réseau. À la fin, un tableau par
nombre de joueurs et, s'il y a assez de paliers, une estimation du maximum. Un tour doit tenir en 50 ms.

Pour qu'elle serve à choisir une machine : faire entrer les joueurs un par un, deux minutes par palier, puis prendre
la mer, puis se battre. Noter les heures. Les navires sont comptés par la capitainerie, il faut donc y être relié.

Pour savoir **ce qui** ralentit, ajouter le temps de l'essai le mod [spark](https://modrinth.com/mod/spark/version/1.10.53-forge)
(GPL 3.0, serveur seulement) : `/spark profiler start`, puis `/spark profiler stop`. Il envoie son rapport sur le site
de spark ; `--save-to-file` le garde sur la machine.

## Pourquoi pas un outil tout fait

[restic](https://github.com/restic/restic) (BSD) fait le vrai travail. Autour, deux projets MIT font la partie Minecraft,
[minecraft-backup](https://github.com/nicolaschan/minecraft-backup) et
[docker-mc-backup](https://github.com/itzg/docker-mc-backup) : ni l'un ni l'autre ne copie proprement une base SQLite
ouverte ni ne tient un plafond, et le second suppose Docker. Pour les alertes, Uptime Kuma demanderait une machine de
plus ; la capitainerie reçoit déjà un signe de vie toutes les dix secondes.
