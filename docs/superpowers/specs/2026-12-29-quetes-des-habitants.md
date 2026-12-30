# Les quêtes des habitants

**Date** : 2026-12-29 · **Version** : 0.34.0, étendu depuis

Les habitants de l'île de départ, et ceux des deux ports, peuvent confier des quêtes. Le mod apporte de quoi les jouer ; leur contenu reste dans le paquet privé de l'île.

## Ce que vit le joueur

- Une étincelle verte au-dessus d'un habitant : il a quelque chose à dire, ou il attend quelque chose.
- On accepte, on refuse, on abandonne quand on veut. Se tromper de réponse ne coûte rien : on recommence.
- Le coin de l'écran, celui des premiers pas, dit quoi faire et de quel côté. Une seule quête y est suivie à la fois.
- `/quetes` ouvre le journal : quêtes en cours, suivre, laisser, ranger.
- La paie est en doublons, une fois par joueur, sauf pour les quêtes qui reviennent chaque jour.

## Ce qu'une étape peut demander

| `faire` | Ce qu'on fait |
| --- | --- |
| `parler` | Lire un habitant, répondre à ses questions, parfois payer |
| `apporter` | Lui remettre des objets |
| `chasser` | Abattre des bêtes, ou les attraper d'un clic droit (`attraper`) |
| `aller` | Rejoindre des lieux, à pied ou en barque |
| `fait` | Livrer un contrat, être d'un équipage, tenir une barre, tirer au canon, livrer une cargaison (`port` dit où), tenir une île |
| `affronter` | Vaincre un `monstre` : `kraken`, `serpent`, `noyes` ou `crabe` |

Les trois dernières se passent en mer, avec un vrai navire : la quête apprend le jeu au lieu de le remplacer.

## Le fichier

`data/waterline/structures/depart/quetes.json`, dans le paquet de l'île. Un habitant y est désigné par son nom exact, un lieu par ses
coordonnées dans l'île. Une quête mal écrite est sautée et dite au journal du serveur ; les autres se jouent. Sans ce fichier, rien ne change.

## Raconter une longue histoire

- **Un choix se retient.** Une réponse porte `retient: "nom=valeur"` ; une page porte `si: "nom=valeur"` et n'est dite qu'à ceux qui ont répondu cela.
- **Un monstre vient quand on arrive.** Pas de hasard : à moins de 90 blocs de l'épave, sur un navire, il monte. Battu ou en fuite, on souffle
  quarante secondes et il revient. Les noyés attendent la nuit. La victoire compte pour tous ceux qui sont à bord.
- **Une épave, une seule par monde.** Elle est choisie par le calcul, au-dessus d'un grand fond, loin des ports et des îles, puis posée quand un
  joueur approche. Ses mâts dépassent de l'eau. Elle ne contient rien à piller.
- **Un coffre par joueur.** `carte: true` donne la carte d'un coffre gardé pour lui, dont le grand crabe est toujours le gardien. Si l'île est prise
  par d'autres avant qu'il creuse, un autre coffre lui est promis ailleurs.
- **Une île tenue compte pour toujours,** même perdue depuis. Une cargaison compte pour tout l'équipage présent au port.
- `besoin: "couronne"` réserve une quête à qui a été roi ; `annonce` la fait savoir au serveur ; `@p` est le nom de qui lit.
- Le grand pavillon `pavillon-sans-nom` se donne au bout d'une quête. Aucun rang ne l'ouvre, et il n'est pas dans l'écran du rang. Décoration seulement.

## Choix techniques

- Les règles pures sont dans `core/quest`, avec leurs tests. L'état est dans `world/data/waterline_quetes.dat`.
- Le gibier n'existe que tant qu'un joueur à cette étape est à moins de 32 blocs. Il ne laisse ni objet ni expérience : on ne peut pas en faire un élevage.
  Une bête abattue compte pour tous ceux qui la chassaient à moins de 24 blocs.
- Le crabe est une nouvelle créature, en trois tailles. `scripts/peindre_crabe.py` peint sa peau.
- Le message du coin de l'écran a changé de forme : protocole 16, le serveur et le pack se mettent à jour ensemble.
- Mods de quêtes libres repérés (InteractEntity, QuestAPI, Easy NPC), d'après leur présentation : ils amènent leur propre fenêtre et leurs propres
  personnages. Les nôtres existent déjà, comme les doublons, les contrats et les navires. Rien n'en est repris.

## Commandes d'opérateur

`/quetes voir <joueur>` montre où il en est, `/quetes oublier <joueur>` le fait repartir de zéro.

## Essai

`scripts/essai_quetes.py` joue toutes les quêtes d'un paquet avec un vrai client, mauvaises réponses comprises. `CHOIX=1` prend la deuxième
réponse là où le jeu s'en souvient.
