# Un marché sur chaque île

**Date** : 2026-12-29 · **Version** : 0.45.0
**But** : que les îles des autres vaillent le voyage, pour vendre, acheter et rencontrer du monde.

## Le manque

Deux ports suffisent à une route, pas à un monde. Une île prise ne servait qu'à toucher des doublons, et personne
n'avait de raison d'aller chez un autre équipage sans vouloir la lui prendre.

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| [Markets](https://modrinth.com/mod/markets) | MIT | Étals posés au hasard par le monde, sans vente entre joueurs ni prix qui bougent |
| [Modern Shop](https://modrinth.com/mod/modern-shop) | MIT | Boutique virtuelle : on achète de partout, personne ne se déplace |
| [marketmod](https://modrinth.com/mod/marketmod) | Tous droits réservés | Code non réutilisable |
| [Belph Trade & Shops](https://www.curseforge.com/minecraft/mc-mods/belph-trade-shops) | Non précisée | Code non réutilisable |

Lu sur leurs fiches, rien essayé en jeu. Aucun ne lie un marché à une île que l'on tient, ni à une cale pleine.

## Choix

- **Un marché par île**, 100 doublons, là où l'équipage le pose. Il se démonte et se remonte sans rien repayer.
  Il lui faut un sol plat devant le comptoir, et il reste à l'écart du mât et des ports.
- **Chaque île vend deux marchandises et achète les quatre autres.** Son marchand ne rachète jamais ce qu'il vend :
  aucune boucle à faire sans naviguer.
- **Ses prix sont à elle** : un niveau de départ, une vague, l'encombrement, et une envie de 90 minutes payée 30 % de plus.
- **Tout se compare sur place** : un onglet donne les prix des autres marchés, leur cap et leur distance. `/ile marches` aussi.
- **Entre joueurs, tout est payé d'avance** : la marchandise d'un lot et l'argent d'une commande restent au marché. On
  peut donc commercer avec quelqu'un qui dort. Ce qu'on gagne se retire dans n'importe quel marché.
- **Un lot renommé dit son vrai nom** : un pavé appelé « Diamant » se voit.
- **L'équipage de l'île touche 5 %** sur les affaires des autres, 100 doublons par jour au plus, toutes îles réunies.
  Tenir dix îles ne rapporte donc pas dix fois plus.
- **Trêve à 12 blocs** : on ne s'y blesse pas entre joueurs. En mer, rien ne protège la cargaison.
- **L'île change de main, le marché reste** : la toile prend la couleur du vainqueur, qui trouve aussi la caisse. Les
  lots et l'argent des marins restent à eux.
- **Pendant une bataille, ou sans pavillon au mât, il ferme.** On y retire encore ses affaires.
- Le marchand n'achète que des caisses. Payer du blé ou du minerai ferait des fermes, pas des voyages.

Prix, trêve, part et durées se règlent dans `serverconfig/waterline-marches.toml`, serveur arrêté.

## Pour qui code

- `core.trade.IsleMarket` calcule les prix depuis la graine, l'île et l'heure. Seul l'encombrement se sauvegarde.
- Le bâtiment vient de `scripts/ports/marche.py`. Sa laine rouge, et elle seule, prend la couleur de l'équipage.
- Il se monte au tour suivant le clic. Pendant le clic, Forge prend chaque bloc pour une pose du joueur, et la garde
  des îles l'annule.

Pas couvert : des enchères, la livraison à domicile, un marché sur l'île de départ.
