# Serveur RP pirate — design

**Date** : 2026-08-08
**Statut** : design initial. Moins validé que la spec Waterline — voir §8 (questions ouvertes)
**Mise à jour** : 2026-12-25 — le but est un serveur semi-RP de type MMORPG. Réponses *proposées*
aux questions du §8 dans la [feuille de route](2026-08-08-ecosysteme-pirate-roadmap.md)
**Dépend de** : [Waterline](2026-08-08-waterline-design.md)

---

## 1. Ce que c'est, et ce que ce n'est pas

**Waterline est le moteur. Ce serveur est la destination.**

Waterline fournit les bateaux, l'eau qui monte dans la cale et les canons. Il ne sait rien
des factions, des îles ni des guerres, et **c'est délibéré** : mélanger les deux rendrait le
mod inutilisable ailleurs que sur ce serveur précis.

Ce document décrit la couche gameplay : qui sont les joueurs, ce qu'ils se disputent, et ce
qui déclenche une bataille.

### Règle d'or de ce projet

**On n'écrit que ce qui est naval.** Les factions et la revendication de territoire existent
déjà en mods matures sur Forge 1.20.1. Les réécrire coûterait des semaines pour un résultat
inférieur.

| Besoin | Solution |
|---|---|
| Factions, membres, alliances, guerres | Mod existant (§3) |
| Revendication de chunks, protection anti-grief | Mod existant (§3) |
| Carte, téléportation, permissions | Mod existant |
| **Eaux territoriales, blocus, lettre de marque, ports de commerce, primes** | **`waterline-rp`, à écrire** |

---

## 2. Le moteur du serveur : il faut quelque chose à piller

C'est le point le plus important du document, et celui que la plupart des serveurs pirates
ratent.

**Sans commerce, la piraterie n'est que du PvP.** Si aucun joueur ne transporte de
marchandise ayant de la valeur, attaquer un navire ne rapporte rien, et il ne se passe rien.
Le RP pirate s'effondre en deathmatch naval.

Il faut donc une **économie de fret** :

- Des **ports** achètent et vendent des marchandises à des prix qui varient selon le lieu
- Acheter bas ici, revendre haut là-bas est rentable
- Donc des joueurs chargent des cales et traversent la mer
- Donc il existe des proies
- Donc la piraterie a un objet, et l'escorte un métier

### La synergie avec Waterline v2

L'extension « cargo qui alourdit le navire » (spec Waterline, §9) n'est pas un détail
cosmétique : elle **est** l'équilibrage de ce serveur.

Un navire chargé est lourd, donc lent, et flotte bas — **donc ses sabords sont près de l'eau
et ses brèches seront profondes**. Un marchand plein est visiblement une proie, et il le sait.
Il peut alléger sa cale pour fuir, en jetant sa cargaison à la mer.

Cette seule mécanique produit du RP sans qu'on écrive une ligne de règle.

**Conséquence de séquencement** : le cargo massique devrait passer de « v2 optionnel » à
**prérequis du serveur RP**.

---

## 3. Socle technique à choisir

Candidats identifiés sur Forge 1.20.1, à départager au moment du plan :

| Mod | Apport | Réserve |
|---|---|---|
| **Factions Proper** | Présenté comme le seul factions complet en Forge 1.20.1 : géopolitique, claims, guerre, WarZone sans protection | API d'extension à vérifier |
| **Open Parties and Claims** | **API publique documentée** — le plus sûr pour greffer `waterline-rp` | Moins de gameplay fourni, plus à écrire |
| **WarForge Factions** | Sièges via bloc de camp : la seule façon de prendre un territoire | Modèle terrestre, à transposer en blocus naval |
| **FTB Teams + FTB Chunks** | Très matures, bien maintenus | Orientés protection anti-grief, pas guerre : ni déclaration ni conquête |

**Critère décisif : l'existence d'une API.** `waterline-rp` doit pouvoir demander « à quelle
faction appartient ce chunk ? » et « ces deux joueurs sont-ils en guerre ? ». Sans API, il
faudra du mixin fragile.

**Recommandation provisoire** : Open Parties and Claims pour son API, sauf si Factions Proper
en expose une équivalente — auquel cas il gagne, car il fournit davantage de gameplay.

---

## 4. Les factions

Quatre archétypes **proposés, non imposés**. Un joueur choisit, et peut changer — au prix
de sa réputation.

| Archétype | Ce qu'il gagne | Ce qu'il perd |
|---|---|---|
| **Couronne / Marine** | Légitimité, ports protégés, droit de déclarer hors-la-loi | Doit respecter sa propre loi |
| **Corsaire** | **Lettre de marque** : piraterie légale contre les ennemis de sa Couronne | La lettre est révocable |
| **Pirate** | Aucune règle | Aucune protection, prime sur sa tête |
| **Marchand / Compagnie** | Richesse, capacité d'affréter des escortes | Cale pleine = cible |

### Ce qui fait exister la distinction

Corsaire et pirate ne sont pas deux étiquettes cosmétiques : ils diffèrent **par la loi**.

Un corsaire qui attaque un navire sous licence de sa propre Couronne **perd sa lettre de
marque** et bascule pirate, avec une prime. C'est la seule mécanique nécessaire pour que le
choix ait du poids, et elle tient en quelques dizaines de lignes.

**Système de primes** : un pirate accumule une prime proportionnelle à ses prises. La prime
est visible, et encaissable par qui le coule. Un pirate à succès devient une cible désirable —
l'auto-équilibrage du serveur.

---

## 5. Privatiser une île

Le risque classique : une ruée sur les terres le premier jour, tout est revendiqué, plus rien
ne se dispute, le serveur meurt en deux semaines.

Trois garde-fous :

1. **La revendication coûte** — en monnaie ou en ressources, de façon croissante. On ne
   revendique pas ce qu'on ne peut pas tenir.
2. **Il faut un port** — revendiquer une île exige d'y bâtir un bloc `port`. Pas de
   revendication d'un territoire qu'on n'atteint pas par la mer.
3. **Les eaux territoriales** — une revendication d'île projette une zone maritime autour
   d'elle. Le propriétaire voit qui y entre. C'est ce qui rend une île *défendable*, et donc
   ce qui rend sa prise intéressante.

### Le blocus — la mécanique originale du serveur

**Une flotte hostile qui tient position dans les eaux territoriales d'une île pendant N
minutes coupe son port** : plus d'achat ni de vente tant que le blocus tient.

C'est de la guerre économique sans griefing. Rien n'est détruit, personne n'est déconnecté
de force, mais l'île étouffe et son propriétaire **doit sortir se battre** — ce qui produit
exactement la bataille navale rangée qu'on veut voir.

C'est aussi la transposition navale du siège de WarForge, et le cœur de ce que
`waterline-rp` ajoute.

---

## 6. Déclenchement des batailles

**La mer est libre, la terre est protégée.**

- **En mer** : PvP toujours actif. Pas de déclaration, pas de consentement, pas de zone.
  C'est un serveur pirate — la mer doit être dangereuse, sinon rien de ce qui précède ne
  fonctionne.
- **À terre** : les revendications protègent. On n'entre pas chez quelqu'un pour casser ses
  coffres.
- **Entre les deux** : le blocus (§5), qui permet d'agresser une faction sans casser ses
  blocs.

C'est le modèle le plus simple, il ne demande presque aucun code, et il place la tension là
où le mod est bon : sur l'eau.

**Alternative écartée** : un système de déclaration de guerre conditionnant tout le PvP. Ça
rend la mer sûre par défaut, ce qui vide le projet de son sens, et ça ajoute une couche
administrative que personne n'a envie de jouer.

**Question ouverte majeure** : le raid de base hors ligne. Voir §8.

---

## 7. Ce que `waterline-rp` doit écrire

Périmètre volontairement étroit :

| Élément | Description |
|---|---|
| Bloc **port** | Achat/vente de marchandises, prix variables par port ; support de la revendication d'île |
| **Eaux territoriales** | Zone maritime dérivée des chunks revendiqués ; détection d'entrée, notification au propriétaire |
| **Blocus** | Minuterie de présence hostile en eaux territoriales → port coupé |
| **Lettre de marque** | Statut corsaire, conditions de révocation, bascule vers pirate |
| **Primes** | Accumulation, affichage, encaissement |

Tout le reste — factions, membres, claims, protection, carte — vient du mod socle (§3).

---

## 8. Questions ouvertes

Ces points ne sont **pas** tranchés et attendent une décision de l'exploitant du serveur.
Ils sont listés ici plutôt qu'inventés.

1. **Raid de base hors ligne** — peut-on piller la base d'un joueur déconnecté ? C'est la
   question qui tue le plus de serveurs RP. Trois réponses possibles : jamais (protection
   totale des claims), toujours (hardcore), ou seulement pendant un créneau annoncé. Aucune
   n'est objectivement meilleure : ça dépend du public visé.
2. **Perte à la mort** — que perd-on quand son navire coule ? Tout ? La cargaison seule ? Le
   navire est-il récupérable à l'épave ? Détermine entièrement le niveau de risque toléré.
3. **Taille du serveur** — 10 joueurs entre amis ou 100 joueurs publics ? Ça change le
   dimensionnement, la modération, et si les factions doivent être structurées ou libres.
4. **Monnaie** — mod d'économie existant, ou objet physique (doublons) qui peut être volé
   dans une cale ? La seconde option est infiniment plus RP et se pille au canon.
5. **Socle factions** — dépend de la vérification d'API (§3).

---

## 9. Séquencement

Ce projet **ne peut pas démarrer avant** que Waterline soit jouable. Concevoir des règles de
faction avant d'avoir vécu une bataille navale, c'est écrire à l'aveugle.

1. Waterline v1 livré, premières vraies batailles jouées
2. Cargo massique (Waterline v2) — prérequis, §2
3. Choix du socle factions après vérification d'API
4. `waterline-rp` : port et commerce d'abord, car c'est le moteur
5. Eaux territoriales, puis blocus
6. Lettre de marque et primes
7. Ouverture du serveur

L'étape 4 mérite d'être livrée et jouée seule : **si le commerce n'est pas intéressant, rien
de ce qui suit ne le sera.**

---

## 10. Sources

- [Factions Proper](https://modrinth.com/mod/factions-proper)
- [FTB Chunks (Forge)](https://www.curseforge.com/minecraft/mc-mods/ftb-chunks-forge) ·
  [FTB Teams (Forge)](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge)
- [WarForge Factions](https://www.curseforge.com/minecraft/mc-mods/warforge-factions)
- [Easy Factions and Claims](https://modrinth.com/mod/easy-factions-claims)
