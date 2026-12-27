# Première inondation validée en jeu — 9 août 2026

Relevés pris au RCON sur le serveur de test, sans joueur connecté, sur une coque
d'essai produite par `/naval testhull` (171 blocs, deux cales de 3×3×3 séparées
par une cloison).

## Ce qui est prouvé

| Étape | Attendu | Mesuré |
|---|---|---|
| Assemblage → balayage | 2 compartiments de 27 m³ | 2 compartiments, 27 m³ chacun |
| Brèche sous la flottaison | le compartiment percé se remplit | 0 → 2,1 → 5,8 → 11,0 m³ |
| Cloison étanche | le compartiment voisin reste sec | 0,0 m³ (0 %) tout du long |
| Équilibre hydrostatique | le remplissage s'arrête au niveau de la mer | plateau à 11,0 m³ (39 %) |
| Perte de poussée | la poussée décroît avec l'eau embarquée | 225 630 N → 166 770 N (−26 %) |
| Migration du centre de carène | il s'écarte du compartiment noyé | 1,12 m de déport transversal |
| Sauvegarde de l'eau | l'eau survit à un redémarrage | 7,1 m³ retrouvés au chargement |

La chaîne complète `naval-core` → VS2 fonctionne donc de bout en bout : géométrie,
classification, compartimentage, inondation, hydrostatique.

## Ce qui reste à voir en présence d'un joueur

**La gîte.** Elle est restée à 0,0° pendant tous les relevés, et c'est normal : la
coque d'essai repose sur le fond. Les forces sont bien appliquées — 3 points de
poussée, bras de levier non nul — mais un navire posé ne peut pas s'incliner. Il
faut une coque flottant librement en eau libre pour observer la gîte, l'assiette
et le naufrage.

À noter : Valkyrien Skies seul n'apporte aucune flottabilité. La poussée du mod
est la seule chose qui soulève la coque, ce qui rend ce test d'autant plus
significatif — mais il exige une coque assez légère pour que 225 kN la portent.

## Deux pièges rencontrés, pour mémoire

**`getShipObjectWorld` rend le monde de navires du serveur, pas de la dimension.**
Sans filtre, chaque navire était traité une fois par dimension à chaque tick. Les
passages Nether et End n'échantillonnaient aucune eau aux mêmes coordonnées, donc
ils effaçaient le plan d'eau que le passage Overworld venait de poser. Le dernier
passage gagne, et c'est toujours le mauvais. Le symptôme était parfaitement muet :
ni exception, ni ligne de journal, juste un navire qui ne reçoit aucune force.
Corrigé par comparaison de `ship.getChunkClaimDimension()` avec la dimension du
niveau qui tique.

**Un navire aux chunks froids a une emprise dégénérée.** Sans joueur à proximité,
`getWorldAABB` rend une boîte plate et `physTick` n'est pas appelé. Le balayeur
décline proprement plutôt que de produire une géométrie fausse, et tout repart au
réveil. C'est le comportement voulu, mais il rend les tests sans joueur trompeurs
si on l'ignore.
