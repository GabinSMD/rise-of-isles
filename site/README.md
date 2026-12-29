# Site du serveur

Page publique qui présente l'univers et l'objectif du serveur. HTML, CSS et JavaScript simples, sans construction.

- **Voir en local** : `python3 -m http.server -d site/public 8099`, puis http://localhost:8099 (la page des équipages y est à `/equipage.html`).
- **Changer le nom** : « Rise of Isles » est provisoire. Il est écrit dans `public/index.html` (`sed -i 's/Rise of Isles/Nouveau nom/g' site/public/index.html`) et, sous forme d'adresse, dans `wrangler.jsonc`.
- **`public/navire.js`** : le navire en coupe à percer et sa physique simplifiée. **`public/page.js`** : l'accueil, l'essai, la carte de la couronne, les pavillons et les petits dessins. La carte illustre les règles proposées (alliance à cinq îles, île de départ imprenable) : la corriger si ces règles changent.
- **`public/equipage.html`** : les équipages (`/equipage`) et la page de chacun (`/equipage?id=3`), lus dans la capitainerie. Les pavillons ont les couleurs du jeu (`FlagMastBlock.Flag`) : changer les deux ensemble.
- **`public/commun.js`** : le mouvement et sa pause, les titres dorés en pixels, les pavillons, pour toutes les pages.
- **`images-3d/scene.py`** : les grandes images, calculées avec Blender (`uv pip install bpy==5.3.1`, Python 3.13), puis converties en WebP. Exemple : `python scene.py flotte flotte.png 2400 1260 56`. Compter 2 minutes par image, une à la fois (mémoire).
- **`images-3d/film.sh`** : le film d'ouverture qui boucle, monté depuis 84 images de `scene.py` (ordinateur : `flotte` en 1280 par 672, téléphone : `flotte-tel` en 540 par 960). Compter 15 minutes de calcul par film sur 4 cœurs.
- **`textures/matieres.py`** : bois, corde, tissu, parchemin et cadre, écrits dans `public/matieres/`.
- **Mise en ligne** : `npx wrangler deploy` depuis `site/`, sur une machine connectée à Cloudflare. `wrangler.jsonc` décrit un Worker de fichiers statiques et son adresse, https://riseofisles.gabin-simond.fr. Une fusion sur `main` ne met rien en ligne toute seule. Pour revenir en arrière : `npx wrangler rollback`.

## Règles de contenu

- Peu de texte : une phrase courte par idée, 20 px au moins dans les chapitres. Ce qu'une image ou un essai montre déjà ne s'écrit pas.
- Même direction que le launcher, le jeu et Discord : tissu vert, bois, corde, parchemin, titres dorés en pixels. Pas d'aplat bleu ou saumon, pas de fenêtre grise.
- La police gothique (Grenze Gotisch) ne sert qu'aux titres de deux à quatre mots. Tout le reste est en Hanken Grotesk.
- Une animation montre le jeu (navire qui tangue, pavillon qui se déroule, coup de canon) ; elle ne sert jamais de simple décoration. Entrées jouées une seule fois, bouton Pause, et rien ne bouge si le système demande moins de mouvement.
- On tutoie le joueur, comme dans les autres outils.
- Chaque chapitre qui n'est pas jouable le dit sous son titre.
- Séparer ce qui marche, ce qui est codé et ce qui est prévu, comme dans la feuille de route. Aucune date, aucun nombre de joueurs.
- Les images sont annoncées comme des images de présentation, pas comme des captures du jeu.
- Ne pas dire que ce serveur est le seul où les navires coulent : d'autres le font. Ce qui est propre à Waterline, c'est l'eau qui entre par la brèche, cale par cale.
- La page dit qu'elle n'est ni approuvée par Mojang ou Microsoft, ni associée à eux, et à qui écrire. Aucune image, texture ou police de Minecraft.
- Polices sous licence OFL (`public/fonts/`).
