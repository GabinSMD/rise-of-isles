# L'équilibre des navires

**Date** : 2026-12-29 · **Version** : 0.44.0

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
| La houle entre par un trou de boulet ouvert jusqu'à 1,5 bloc au-dessus de l'eau. Pas par une écoutille | `FloodModel`, `Breach.torn` |
| Un bloc arraché par un coup est une voie d'eau, jamais une porte. Le mod les note déjà pour le charpentier | `VoxelClassifier`, `Scars` |
| Naufrage : les cales sous l'eau d'un mètre si elles sont à moitié noyées, de cinq sinon | `Shipwrecks.sunk` |

## Réglages

`serverconfig/waterline-navires.toml`, dans le dossier du monde, serveur arrêté : `vitesse`, `virage`,
`ralentissementDesCaisses`, `voiesDEau`, `secondesPourRemplirUneCale`,
`secondesPourViderUneCale`.

## Dessiner un nouveau navire

Il n'y a ni vitesse ni gouvernail à régler par plan. Il faut assez de toile pour atteindre l'allure de la coque, des
cloisons étanches (trois cales au moins pour un moyen ou un grand) et du franc-bord.
