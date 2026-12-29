# Des interfaces à nous

**Date** : 2026-12-29 · **Version** : 0.25.0
**Demande** : des écrans propres à Rise of Isles, sans la police de Minecraft, sans dénaturer le jeu et
sans l'air d'un MMORPG. Premier lot : la pause, le contrat et le comptoir.

## L'allure : `mc.client.dress.Look`

- Les couleurs et les deux polices du launcher et du site. Grenze Gotisch pour un titre par écran et le
  bouton qui compte, Hanken Grotesk pour tout le reste.
- Ni cadre, ni bois, ni parchemin : des cartes sombres, et le monde visible derrière.
- Ce qui reste de Minecraft : ses objets, ses cases, sa boussole, et tout posé sur sa grille de pixels, coins
  arrondis compris. Un seul bouton doré par écran.
- Moins de texte : au comptoir, « En face » ne se répète plus sur chaque ligne, il est le nom d'une colonne.
  Le meilleur des deux prix est en or.

## Une police par échelle d'interface

Le jeu dessine une police TrueType une fois, à la finesse `oversample`, puis l'étire sans la lisser. Si cette
finesse n'est pas l'échelle de l'interface, les lettres bavent. Il y a donc `text_1` à `text_8`, et de même
`strong` et `head`, choisies à chaque dessin selon l'échelle. Un signe absent (▲, ▼) vient de la police du jeu.

Le mod SmootherFont répond au même problème mais ne vise pas Forge 1.20.1 ; le jeu sait déjà le faire seul.

## Suite

Tableau des contrats, équipage, couronne, rang, carte, règles, accueil, inventaire et coffres. Jusque-là, `Dress` et
`Look` cohabitent, puis le premier disparaît.
