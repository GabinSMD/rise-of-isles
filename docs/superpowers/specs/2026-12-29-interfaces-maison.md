# Des interfaces à nous

**Date** : 2026-12-29 · **Version** : 0.29.0
**Demande** : des écrans propres à Rise of Isles, sans la police de Minecraft, sans dénaturer le jeu et
sans l'air d'un MMORPG. D'abord la pause, le contrat et le comptoir ; puis, l'allure approuvée, tout le reste.

## L'allure : `mc.client.dress.Look`

- Les deux polices du launcher et du site. Grenze Gotisch pour un titre par écran et le
  bouton qui compte, Hanken Grotesk pour tout le reste.
- Ni cadre, ni bois, ni parchemin : des cartes sombres, et le monde visible derrière.
- Ce qui reste de Minecraft : ses objets, ses cases, sa boussole, et tout posé sur sa grille de pixels, coins
  arrondis compris. Un seul bouton doré par écran.
- Moins de texte : au comptoir, « En face » ne se répète plus sur chaque ligne, il est le nom d'une colonne.
  Le meilleur des deux prix est en or.

## Les couleurs : `Palette` et `Tint`

Chaque joueur choisit son fond dans le menu pause : noir goudron (au départ), bordeaux, rhum ou vert profond.
Les creux, les bords et les textes discrets s'en déduisent, dans nos écrans comme dans les images du jeu
repeintes par `Dresser`, que le jeu recharge aussitôt. L'or et le crème ne changent pas. `PaletteTest` refuse un
fond sur lequel un texte se lirait mal.

Le choix est écrit dans `config/waterline-client.toml`, clé `couleur` sous `[affichage]` : `GOUDRON`,
`BORDEAUX`, `RHUM` ou `VERT`. Le jeu le lit à son démarrage. Le launcher le lit et l'écrit au même
endroit (`state.Tint`), et transmet la couleur aux pages du site qu'il affiche. La capitainerie la garde
avec le compte Discord (`/v1/moi/couleur`) : le site et le panel la prennent, et le panel peut la changer. Le dernier
choix gagne : `waterline-couleur`, à côté du jeu, retient la couleur sur laquelle les deux côtés étaient d'accord.

## Les écrans du jeu

- `MixinFont` donne `text_N` partout où une interface demande la police du jeu, autres mods compris.
  `MixinGameRenderer` l'arrête pendant que le monde se dessine : une pancarte garde ses lettres. L'option
  « Forcer la police Unicode » reste possible.
- `Dresser` remplace les gris des fenêtres par nos tons, enlève leur relief et arrondit leurs coins. Les
  boutons et la barre d'objets sont dessinés, sans image à nous.
- `Muster` remplace la liste des joueurs (Tab) : tête, équipage, nom, connexion ; dix marins par colonne, puis
  vingt au-delà de quarante. Le texte que le serveur ajoute à cette liste s'écrit en bas de la carte.
- Le chat prend le fond du joueur et s'efface vers la droite. Sa force suit toujours l'option du jeu. Il se tait
  sous les menus, où il se mêlait aux boutons, et reste visible avec un coffre ou l'inventaire.
- Les titres des écrans du jeu s'écrivent comme les nôtres, en passant par `drawCenteredString`. Les réglettes
  montrent leur valeur sous le texte, et les listes laissent voir le monde au lieu d'un mur de terre.
- Au tableau, les boutons ne sont dorés que s'il y a de quoi livrer.

## Ce qui s'écrit par-dessus le monde

`Notices` pose sur nos cartes ce que le jeu annonçait en lettres nues : la ligne au-dessus de la barre d'objets, les grands
titres, la vie des monstres. `Dresser` et `MixinToastComponent` font de même pour les bulles du coin. Rien à faire
côté serveur : `displayClientMessage`, les paquets de titre et `ServerBossEvent` suffisent, et les autres mods y passent aussi.

Un message prend une couleur du jeu (`ChatFormatting`), jamais un code à lui : `Palette.message` la change en celle de nos
cartes, à l'affichage. Or : ce qui compte. Rouge : un danger, un refus. Vert : c'est réussi. Gris : un détail.

À voir sur les captures de `essai_serveur.py <jar> --joueur --annonces`.

## Les mots

- On vouvoie le joueur partout : jeu, site, capitainerie, launcher, Discord. Les habitants parlent à leur façon.
- « En mer » plutôt que « en jeu » ou « en ligne » ; « navire », « équipage », « marin », « doublons ».
- Un vrai pluriel (« 1 pan », « 3 pans »), jamais « pan(s) ». Ni tiret long, ni numéro interne. Une phrase finit par un point.

## Une police par échelle d'interface

Le jeu dessine une police TrueType une fois, à la finesse `oversample`, puis l'étire sans la lisser. Si cette
finesse n'est pas l'échelle de l'interface, les lettres bavent. Il y a donc `text_1` à `text_8`, et de même
`strong` et `head`, choisies à chaque dessin selon l'échelle. Un signe absent (▲, ▼) vient de la police du jeu.

Le jeu compte aussi deux fois la marge gauche de chaque lettre : « les îles » devenait « lesîles ». Dans nos deux
fichiers Hanken Grotesk, cette marge est donc à zéro dans la table `hmtx` ; le dessin des lettres n'est pas touché. À
refaire si on les remplace.

Le mod SmootherFont répond au même problème mais ne vise pas Forge 1.20.1 ; le jeu sait déjà le faire seul.
