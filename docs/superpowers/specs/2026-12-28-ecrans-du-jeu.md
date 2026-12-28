# Habiller les écrans de Minecraft

**Date** : 2026-12-28 · **Version** : 0.14.0
**Demande** : revoir toutes les interfaces de base du jeu (accueil, pause, inventaire…) pour qu'elles
appartiennent au même ensemble que le site, le launcher et nos écrans de port.

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| FancyMenu, Drippy Loading Screen | DSMSL | Font l'accueil et la pause, mais leur licence n'est pas libre |
| Mandala's GUI, Reimagined GUI, Colourful Containers | Tous droits réservés | Packs d'interface complets, non modifiables |
| Dark Smooth GUI | GPL 2.0 | Incompatible avec la LGPL de Waterline, et un tout autre style |
| Cumulus | LGPL 3.0 | Sert à choisir entre plusieurs accueils : un évènement de Forge suffit pour un seul |

Lu sur leurs fiches, rien essayé en jeu.

## Repeindre au lieu de redessiner : `mc.client.dress`

- **Les images de Minecraft ne peuvent pas entrer dans ce dépôt**, même recolorées. `DressedPack` est donc
  un pack de ressources sans fichier : il lit les images du jeu installé et `Dresser` les repeint.
- Le gris du jeu est toujours fait des mêmes teintes : fond, case, ombre, reflet. Chacune a sa matière. Une
  vraie couleur ne change pas. Boutons et barre d'objets, eux, viennent de `habillage.png`.
- Le cadre tient dans les cinq pixels que le jeu laisse vides : **aucune case ne bouge**.
- **Le texte change de couleur avec le fond** (`Dress.ink`), seulement dans les écrans du jeu et seulement
  si notre pack est visible : un joueur peut placer le sien par-dessus.

## Accueil, pause, inventaire

- `HarbourTitleScreen` et `AnchorScreen` héritent des écrans du jeu : les autres mods les reconnaissent.
  L'accueil d'un autre mod n'est pas remplacé.
- **Prendre la mer** cherche « Rise of Isles » dans la liste des serveurs, sinon l'unique serveur, sinon
  ouvre la liste. Aucune adresse n'est écrite dans le mod.
- Realms et les liens de retour vers Mojang disparaissent. Le signalement de joueurs reste, sous **Joueurs**.

Pas couvert : l'écran rouge de Mojang au démarrage, qu'on laisse par respect de la marque ; les cœurs et la
faim ; les fenêtres propres aux autres mods.
