# Capitainerie

Le service qui relie le jeu, le site, le launcher et Discord, et le panel de Gabin. Le contrat
d'échange est dans [la spec](../docs/superpowers/specs/2026-12-27-capitainerie.md).

- **`src/`** : le Worker. `jeu.js` reçoit les rapports, `public.js` répond aux outils, `connexion.js`
  ouvre les sessions avec Discord, `comptes.js` relie Minecraft, `maison.js` tient les comptes maison, `panel.js` donne les ordres et tient le registre, `veille.js` alerte quand le serveur tombe, `discord/` est le bot. Aucune dépendance.
- **`public/`** : le panel, aux mêmes onglets et à la même allure que celui du jeu. Couleurs, coins et polices sont des copies de `site/public/style.css`. Le logo vient de `scripts/logo.py`, qui refait aussi l'icône du site et du launcher.
- **`migrations/`** : la base D1. On n'édite jamais une migration déjà appliquée, on en ajoute une.

## Essayer

```bash
cd capitainerie
npm test                       # Node 22.13 ou plus, rien à installer
printf 'CLE_JEU=jeu\nCLE_PANEL=panel\n' > .dev.vars
npm run migrate -- --local
npm run dev                    # http://localhost:8787, clé « panel »
```

Pour y brancher un serveur Minecraft, dans son `config/waterline-common.toml` :

```toml
[capitainerie]
adresse = "http://localhost:8787"
cle = "jeu"
```

## Mettre en ligne

La base existe déjà, `wrangler.jsonc` la désigne. La première fois, poser `CLE_JEU` et `CLE_PANEL`, longs et tirés au hasard
(`openssl rand -hex 32 | npx wrangler@4 secret put CLE_JEU`). Ensuite, à chaque fois :

```bash
npm run migrate -- --remote && npm run deploy
```

Toujours la migration avant le code : le nouveau code écrit dans les nouvelles tables.

Changer une clé suffit à couper celui qui l'avait. Changer `CLE_PANEL` ferme aussi les sessions ouvertes.

## Brancher Discord

1. Créer une application nommée « La Gazette » sur <https://discord.com/developers/applications>. Dans
   **Bot** : **Reset Token**, puis décocher **Public Bot** (et, dans **Installation**, choisir le lien « None »).
2. `npx wrangler@4 secret put DISCORD_JETON`, et coller le jeton.
3. Dans le panel, ouvert avec la clé de secours : **Brancher**, puis **Inviter le bot**, puis **Brancher** encore.
4. Pour la connexion : dans **OAuth2**, **Redirects**, ajouter `https://capitainerie.gabin-simond.fr/retour`
   et enregistrer. Aucun « Client Secret » à copier.
5. Donner les rôles **Admin** et **Modérateur** à l'équipe. Le propriétaire du Discord reçoit Admin tout seul. Créés sans aucun droit sur Discord même : à toi d'en
   ajouter si l'équipe doit aussi modérer les salons.

Le reste se fait seul : adresse d'appel, commandes, rôles, salons, avatar. Une version qui ajoute un
rôle ou un salon le crée elle-même, au rapport suivant du jeu. **Rebrancher** répare un salon ou un rôle supprimé. `public/discord/flotte.jpg` vient de `site/public/img/`.
