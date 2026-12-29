# Les quêtes des habitants

**Date** : 2026-12-29 · **Version** : 0.34.0

Les habitants de l'île de départ peuvent confier des quêtes. Le mod apporte de quoi les jouer ; leur contenu reste dans le paquet privé de l'île.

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
| `fait` | Livrer un contrat, être d'un équipage, tenir une barre, tirer au canon |

Les deux dernières se passent en mer, avec un vrai navire : la quête apprend le jeu au lieu de le remplacer.

## Le fichier

`data/waterline/structures/depart/quetes.json`, dans le paquet de l'île. Un habitant y est désigné par son nom exact, un lieu par ses
coordonnées dans l'île. Une quête mal écrite est sautée et dite au journal du serveur ; les autres se jouent. Sans ce fichier, rien ne change.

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

`scripts/essai_quetes.py` joue toutes les quêtes d'un paquet avec un vrai client, mauvaises réponses comprises.
