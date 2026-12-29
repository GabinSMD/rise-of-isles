# Le panel de l'équipe, en jeu

**Date** : 2026-12-29 · **Version** : 0.38.0
**But** : modérer et piloter le serveur sans quitter la partie ni apprendre de commandes.

## Ce qui existait déjà

Les commandes de modération (0.14.0), les droits tirés de Discord et le panel du site. En jeu, rien à cliquer.

| Projet | Licence | Pourquoi pas |
|---|---|---|
| [Admin Utilities](https://modrinth.com/mod/admin-utilities) | MIT | Pour Fabric en 1.20.1, demande un opérateur, raccourcis de créatif sans modération |
| [Another Admin Panel](https://www.curseforge.com/minecraft/mc-mods/aap-another-admin-panel) | MIT | Le plus proche, mais sans sources publiées, dans des fenêtres de coffre, avec ses propres sanctions à côté des nôtres |
| [Vanishmod](https://modrinth.com/mod/vanishmod) | tous droits réservés | Pas de reprise possible |

Lu sur leurs fiches, rien essayé. On branche donc un écran sur ce que le mod sait déjà faire.

## Qui peut quoi

Touche K, `/panel`, ou le bouton du menu pause, que seule l'équipe voit.

| Onglet | Modérateur | Admin |
|---|---|---|
| Joueurs : fiche, aller, amener, observer, avertir, muet, expulser, bannir | oui | oui |
| Signalements : fiche, aller sur place, régler | oui | oui |
| Serveur : fluidité, annonce, événements, ciel, heure, sauvegarde | non | oui |
| Réglages courants | non | oui |
| Registre | oui | oui |

- **Le serveur décide à chaque bouton** (`Staff.allowed`), d'après les droits LuckPerms des commandes équivalentes : les
  groupes déjà créés n'ont rien à recevoir. L'écran d'un modérateur ne reçoit pas non plus les chiffres du serveur.
- **Personne ne se sanctionne soi-même**, et un modérateur ne sanctionne pas l'équipe, même absente.
- **Un membre signalé** ne voit pas le signalement dans son panel, et ne peut pas le régler.

## Observer

Spectateur, retiré de la liste Tab, de `/list`, des noms proposés et du site. « Revenir » rend la place et le mode de jeu ; une
déconnexion, un arrêt du serveur ou un rang perdu aussi. L'équipe, elle, le voit toujours.

Restent des indices : `/msg` vers son pseudo répond encore, et le compte affiché dans la liste des serveurs l'inclut.

## Un seul registre

`StaffLog` garde 1 000 actions dans la sauvegarde. Celles du jeu partent à la capitainerie dans `actions`, celles du panel du
site s'y écrivent en arrivant. `/avertir`, `/muet` et `/parole` tapées comptent aussi ; `/ban` et `/kick` tapées, non.

Un signalement réglé d'un côté se ferme de l'autre. Une annonce faite en jeu s'affiche sur le site, le launcher et Discord.

**Mise en ligne** : la capitainerie d'abord (migration `0006_registre.sql`), le mod ensuite. Dans l'autre ordre, les actions
faites en jeu entre-temps manquent au registre du site, mais restent dans celui du jeu.

## Technique

- `mc.staff` : `Staff` (droits, actions, vues), `Watch` (observation), `StaffLog`, `Dial` (les huit réglages).
- Minecraft ne revoit qui voit un joueur que s'il change de tronçon : deux accès mixin à `ChunkMap` le demandent.
- Bannir, expulser et gracier sont passés de `PanelOrders` à `Moderation` : même code pour le site et le jeu.
- Essai : `essai_serveur.py --joueur --panel`, deux clients et LuckPerms.
