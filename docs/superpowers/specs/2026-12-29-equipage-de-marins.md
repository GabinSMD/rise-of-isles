# Des marins à engager

**Date** : 2026-12-29 · **Version** : 0.33.0
**Demande** : quand on est seul, recruter des PNJ dans son équipage, chacun avec un rôle et un vrai comportement.

## Règles

- On engage à la taverne des ports et de l'île de départ : on choisit un métier, on voit qui se présente, on paie une prime.
- Quatre marins au plus pour un joueur seul, et cinq métiers : il faut choisir. Chaque compagnon connecté de l'équipage prend la place de l'un d'eux.
- Solde : 2 doublons par marin toutes les 20 minutes passées en mer. Sans solde, ils ne partent pas, mais ne touchent plus à rien.
- Ils servent à bord du navire dont leur capitaine a pris la barre en dernier. S'il s'éloigne, ils mettent en panne et l'attendent.
- Un marin tué est perdu. Un navire coulé ou pris ne les perd pas : ils regagnent la terre et reviennent au prochain navire.

| Métier | Prime | Ce qu'il fait |
|---|---|---|
| Timonier | 25 | Trace la route jusqu'à un port, une île ou le but du contrat, évite les terres, mouille à l'arrivée. Lâche la barre dès qu'un joueur la prend |
| Gabier | 15 | Hisse et affale, affale seul par tempête, recoud les voiles (une laine par cran) |
| Canonnier | 30 | Charge avec les gargousses et les boulets des coffres, tire quand l'ennemi passe par le travers |
| Charpentier | 20 | Rebouche ce que le combat a arraché (une planche par bloc), du plus bas au plus haut, puis pompe |
| Sabreur | 25 | Défend le pont, saute à l'abordage avec son capitaine |

- Consigne de tir par défaut : les pirates, et qui vient de nous toucher. Jamais un joueur en premier, sauf « feu à volonté ». Jamais depuis un port ou une rade.
- Une victoire de l'équipage compte pour le capitaine : prime, butin, rang de saison.
- Ils ne comptent ni pour prendre une île ni pour la défendre.

## Donner des ordres

- Un clic droit sur un marin, ou la touche O n'importe où à bord : la fenêtre de dialogue des habitants.
- `/ordres cap braise`, `/ordres voiles aucune`, `/ordres feu cessez`… font la même chose.
- L'écran de l'équipage montre ses marins, ce que fait chacun, et permet de les débarquer.

## Choix techniques

- Un marin se tient sur une place invisible (`Perch`) dans le chantier du navire, où le pont est toujours droit et immobile. C'est elle qui marche, par un chemin cherché dans les blocs du navire (`core.crew.DeckWalk`). Le roulis ne le fait pas tomber.
- La route est calculée d'avance sur la carte des fonds (`core.sea.Route`), puis tenue par le pilote des pirates (`core.sea.Pilot`), avec le tirant d'eau du navire.
- Sans erre, un gouvernail ne tourne rien : le timonier fait alors éviter le navire au cabestan (`RigAttachment.warp`).
- Les blocs arrachés par un boulet ou une explosion sont notés (`Scars`). Ce qu'un joueur casse lui-même n'est jamais rebâti.
- Rien n'est sauvegardé avec le monde sauf le registre (`waterline_marins.dat`) : les corps renaissent quand le navire est en vue.
- Réglages : `serverconfig/waterline-marins.toml`. Protocole 15 : client et serveur se mettent à jour ensemble.

## Projets regardés

Easter-Pirates (MIT) n'a que des équipages ennemis. Villager Recruits, Small Ships et VS2 Ship Systems sont « tous droits réservés ». Rien à adapter.

## Essai

`scripts/essai_monde.py <jar> <dossier> --joueur --marins`, un serveur et un vrai client.
