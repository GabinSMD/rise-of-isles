# L'équilibre des navires

**Date** : 2026-12-29 · **Version** : 0.51.0

## Ce qu'on obtient

- Un petit navire est vif, un grand est lent et solide. **La masse seule décide** : les navires des joueurs suivent la
  même règle que ceux du chantier.
- Une cale pleine de caisses ralentit de 10 à 20 %, et ne coule plus personne.
- Une cale touchée se remplit peu à peu, si éventrée soit-elle : on a le temps de réparer, de pomper ou de fuir.
- Aucune commande de plus.

## Ce qui n'allait pas

Mesuré en jeu, à la version 0.40.0 :

- Le trois-mâts allait plus vite que le cotre et le brick, et virait mieux : il avait plus de voiles et un plus grand
  gouvernail, et rien d'autre ne comptait.
- Une caisse pesait 1,5 tonne. Les cales pleines envoyaient **les cinq navires** par le fond.
- Au neuvième bloc arraché dans une cale, elle cessait d'en être une : trop ouverte, elle comptait comme dehors. Sa
  flottabilité disparaissait d'un coup. Une seule bordée coulait quatre navires sur cinq, en 10 à 60 secondes.
- Un navire chargé, à flot mais aux cales sous la flottaison, était déclaré naufragé.

## Les règles

| Règle | Où |
|---|---|
| Vitesse de pointe : 5,8 m/s à 124 t, 1,6 fois moins pour dix fois plus lourd. Les voiles y mènent, elles ne la dépassent pas | `HullSpeed.top` |
| Giration barre à la butée : 16 °/s à 124 t, 2,5 fois moins pour dix fois plus lourd. Rien à l'arrêt | `HullSpeed.turn` |
| Une caisse pèse 200 kg. La cargaison ne coûte jamais plus de 20 % de l'allure ; l'eau, elle, coûte tout son poids | `HullSpeed.laden` |
| Une cale ne se remplit jamais en moins de 100 secondes | `FloodConfig.fillSeconds` |
| Les pompes du bord marchent seules et vident une grande cale en 400 secondes, une petite plus vite : elles tiennent deux ou trois trous dans une grande cale, pas une cale criblée | `FloodConfig.drainSeconds` |
| Au tiers de la cale, l'eau noie ces pompes tant qu'un trou reste ouvert ; rebouché, elles repartent. Pas dans une cale de moins de 100 m³, que remplirait une seule bordée | `FloodModel.PUMPS_DROWN` |
| Dans une petite cale encore ouverte, un matelot à la pompe ne retient qu'un quart de l'eau ; rebouchée, il la vide à plein | `FloodModel.stroke` |
| La houle entre par un trou de boulet ouvert jusqu'à 1,5 bloc au-dessus de l'eau. Pas par une écoutille | `FloodModel`, `Breach.torn` |
| Un bloc arraché par un coup est une voie d'eau, jamais une porte. Le mod les note déjà pour le charpentier | `VoxelClassifier`, `Scars` |
| Naufrage : les cales sous l'eau d'un mètre si elles sont à moitié noyées, de cinq sinon | `Shipwrecks.sunk` |

## Mesuré en jeu

Brise de côté, sans personne pour réparer. « Pirate » : trois pièces toutes les 15 secondes. « Grosse bordée » : dix pièces,
deux gargousses, une seule fois. Entre parenthèses, la version 0.40.0.

| Navire | Tonnes | Vitesse à vide, blocs/s | Cale pleine | Virage, °/s | Sous le feu du pirate | Une grosse bordée |
|---|---|---|---|---|---|---|
| Yole | 73 | 6,5 | 5,7 | 19 | 4 min 10 | à flot |
| Pinasse | 122 | 5,7 (5,8) | 4,8 (coule) | 14 (12) | 3 min 20 (1 min 35) | à flot (21 s) |
| Sloop | 485 | 4,5 | 3,7 | 11 | 5 min 25 | à flot |
| Cotre | 552 | 4,3 (4,0) | 3,5 (coule) | 7 (7) | 3 min 50 (10 s) | à flot (11 s) |
| Pirate | 664 | 4,1 (3,8) | 3,6 (coule) | 6 (7) | 5 min 55 (5 min 20) | à flot (à flot) |
| Corvette | 713 | 4,0 | 3,3 | 7 | 4 min 05 | à flot |
| Brick | 760 | 3,9 (3,3) | 3,3 (coule) | 5,5 (8) | 4 min 50 (30 s) | à flot (10 s) |
| Trois-mâts | 1019 | 3,9 (5,0) | 3,3 (coule) | 6 (13) | 5 min 25 (plus de 7 min) | à flot (1 min) |
| Frégate | 1257 | 3,7 | 3,0 | 7 | plus de 7 min | à flot |
| Galion | 2659 | 3,2 | 2,8 | 6,5 | plus de 7 min | à flot |

Sous dix pièces toutes les 15 secondes : de 2 min 25 à 4 min 30. Le galion, lui, tient plus de 7 minutes, les trois quarts
de ses cales noyés. Un essai par case : le hasard des coups y compte pour une bonne minute.

Face au vrai pirate, un cotre à l'ancre qui rend coup pour coup était encore à flot au bout de dix minutes : le
pirate, troué lui aussi, ne le touchait presque plus. S'il ne répond pas, il coule en huit minutes : le pirate tourne autour
de lui et manque plus souvent qu'au banc.

## Le pirate

Il ouvrait le feu à 33 blocs puis tournait à 56, d'où un boulet à une gargousse ne perce plus : il ne touchait qu'au
début. La même mesure donne la même chose sans le vent (0.39.0) et avec (0.41.0). `Pilot.chase` vise désormais un peu plus
près et ralentit autour d'une proie arrêtée : il tient 41 blocs. Ses canonniers, comme ceux des joueurs, visent toute la
longueur de la coque et non plus toujours son milieu.

Avec une vue de 16 tronçons, il apparaissait à 181 blocs, où Valkyrien Skies le figeait. Il apparaît à 92 au plus.

## Réglages

`serverconfig/waterline-navires.toml`, dans le dossier du monde, serveur arrêté : `vitesse`, `virage`,
`ralentissementDesCaisses`, `voiesDEau`, `secondesPourRemplirUneCale`,
`secondesPourViderUneCale`.

## Dessiner un nouveau navire

Il n'y a ni vitesse ni gouvernail à régler par plan. Il faut assez de toile pour atteindre l'allure de la coque, des
cloisons étanches (trois cales au moins pour un moyen ou un grand) et du franc-bord.
