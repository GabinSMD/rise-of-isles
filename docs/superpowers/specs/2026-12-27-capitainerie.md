# Capitainerie : le lien entre le jeu, le site, le launcher et Discord

**Date** : 2026-12-27
**Statut** : contrat d'échange `v1`. Le code est dans `capitainerie/` et `mc.link`
**Vient de** : Gabin, le 27/12/2026 : « Discord, site, launcher et jeu doivent donner l'impression
d'un seul outil », puis « créer mod et plugins pour mettre en place tout notre écosystème, un panel »

## L'idée

Un petit service, la **capitainerie**, que tous les outils consultent. Le serveur Minecraft lui
raconte ce qui se passe ; elle le garde et le redit au site, au launcher, à Discord et au panel.

```
             rapport toutes les 10 s                lecture publique
  Jeu  ───────────────────────────►  Capitainerie  ◄──────────────── Site, launcher
       ◄───────────────────────────       │        ◄───────────────► Discord (signé)
             ordres du panel              └────────◄──────────────── Panel (rôles Discord)
```

## Les règles qui comptent

- **Le jeu fait foi** pour les capitaines, équipages, îles, contrats et réputation. La capitainerie
  n'en garde qu'une copie et ne les modifie jamais.
- **C'est toujours le jeu qui appelle.** Le serveur n'ouvre aucun port : il peut rester derrière
  Tailscale. Les ordres du panel reviennent dans la réponse au rapport.
- **Sans capitainerie, on joue quand même.** Une panne n'arrête ni ne ralentit le jeu : l'appel se
  fait hors du fil du serveur, et les événements attendent (500 au plus).
- **Pas de console à distance.** Le panel n'envoie que les ordres d'une liste fermée. Une clé volée
  ne donne pas les pleins pouvoirs sur le serveur.
- **Un champ inconnu s'ignore, un champ absent n'est pas zéro.** Le lecteur affiche « pas encore »,
  il n'invente pas. Ajouter un champ ne change donc pas la version ; en retirer un, si.

## Où ça tourne

Un Worker Cloudflare et sa base D1, dans l'offre gratuite. Elle permet 100 000 lignes
écrites par jour, partagées avec les autres projets du compte ; le jeu en écrit environ 10 000, plus
les fiches qui changent. Aucun serveur loué. Adresse prévue : `capitainerie.gabin-simond.fr`.
Le site reste un Worker à part : mettre l'un en ligne ne met pas l'autre en ligne.

## Les clés

| Clé | Qui la tient | Ce qu'elle permet |
|---|---|---|
| `CLE_JEU` | le serveur Minecraft | envoyer les rapports, créer un code de liaison |
| `DISCORD_JETON` | la capitainerie | parler au nom du bot Discord |
| `CLE_PANEL` | Gabin | ouvrir le panel si Discord est en panne : la clé de secours |

Trois secrets du Worker, jamais dans le dépôt. Envoyées en `Authorization: Bearer …`. Le panel
échange la sienne contre un cookie de 12 heures.
La connexion avec Discord n'ajoute aucun secret (PKCE). Côté jeu, la clé est dans
`config/waterline-common.toml` (`capitainerie.adresse`, `capitainerie.cle`), un fichier que Forge
n'envoie pas aux joueurs. Sans adresse ni clé, la liaison est éteinte.

## Lire (site, launcher, Discord)

Public, sans clé, lisible depuis n'importe quel site. Gardé 10 secondes en cache : ne pas
interroger plus souvent.

| Adresse | Rend |
|---|---|
| `GET /v1/etat` | serveur ouvert ou non, nombre de joueurs, annonce, maintenance |
| `GET /v1/capitaines/{uuid ou pseudo}` | la fiche d'un joueur, sans sa part `prive` |
| `GET /v1/skins/{empreinte}` | l'image d'un skin ; l'empreinte est le champ `skin` d'une fiche |
| `GET /v1/equipages` | `{ "equipages": […] }`, avec le nombre de membres |
| `GET /v1/equipages/{id}` | un équipage ; `membres` y devient la liste de leurs fiches, et `iles` ses îles |
| `GET /v1/iles` | `{ "iles": […] }`, avec qui les tient |
| `GET /v1/marins` | `{ "saison", "marins": […] }` : les 20 plus expérimentés de la saison en cours |
| `GET /v1/journal?apres={n}` | `{ "evenements": [ { "n", "quand", "genre", "texte", "joueur", "equipage", "rendezvous" } ] }` : les 50 derniers, du plus récent au plus ancien, ou ceux d'après `n` dans l'ordre |

```jsonc
// GET /v1/etat
{ "ouvert": true,              // un rapport reçu depuis moins de 45 s, et pas de maintenance
  "joueurs": 3, "max": 20,
  "navires": 4,                // chargés en ce moment ; null serveur fermé
  "version": "0.5.0",          // du mod, à comparer avec celle du launcher
  "vuLe": 1798402292000,       // dernier rapport, en ms ; null si jamais
  "maintenance": false,
  "annonce": { "texte": "Blocus ce soir, 21 h", "quand": 1798402000000 } }  // ou null
```

Les noms des joueurs connectés ne sont pas publics : seul le panel les voit. Une erreur est toujours
`{ "erreur": "une phrase en français" }` avec le code HTTP qui convient.

## Raconter (jeu)

`POST /v1/jeu/rapport`, toutes les 10 secondes. `serveur` est toujours là, le reste seulement quand
il a changé.

```jsonc
{ "serveur": { "version": "0.5.0", "max": 20, "tps": 20.0, "navires": 4,
               "joueurs": [ { "uuid": "…", "nom": "Morvan" } ] },
  // Fiches ajoutées ou remplacées, une par une.
  "capitaines": [ { "uuid": "…", "nom": "Morvan", "contratsHonores": 7,
                    "contrat": { "titre": "…", "genre": "courrier", "vers": "Fort-Galet",
                                 "livre": 2, "quantite": 5 },   // null sans contrat
                    "equipage": "tenaces", "role": "capitaine", "renom": 120, "pavillon": "marchand",
                    // Le rang de saison. `suivant` est null pour une Légende ; `passees` : les saisons finies.
                    "rang": { "saison": 2, "titre": "Gabier", "experience": 320, "suivant": 650,
                              "passees": [ { "saison": 1, "titre": "Légende", "roi": true } ] },
                    "renommee": "Corsaire", "skin": "cd3792df…", // l'empreinte de son image chez Mojang, absente sans skin
                    "exploits": [ { "id": "navire", "titre": "Navires coulés", "nombre": 3 } ],
                    // Rendu au joueur seul, par /v1/moi. Temps et route avancent par pas de dix minutes.
                    "prive": { "minutes": 130, "route": 12400, "navires": 2, "perdus": 1,
                               "reputation": { "points": 24, "actes": [ { "titre": "…", "points": 10, "quand": 1798402292000 } ] },
                               "familiers": [ { "nom": "Filou", "espece": "singe" } ] } } ],
  // Listes entières : ce qui n'y est plus a disparu.
  "equipages": [ { "id": "tenaces", "nom": "Les Tenaces", "pavillon": "marchand", "renom": 340,
                   "chef": "uuid", "membres": 4 } ],
  // `equipage` est null si l'île est libre, `conteste` est vrai pendant un blocus ou une bataille.
  "iles": [ { "id": "cendres", "nom": "Anse aux Cendres", "equipage": "tenaces", "x": 120, "z": -340,
              "conteste": false } ],
  "evenements": [ { "id": "uuid", "quand": 1798402292000, "genre": "contrat-honore",
                    "texte": "Morvan a honoré un contrat pour Fort-Galet.",
                    "joueur": "uuid", "equipage": null,
                    "rendezvous": 1798480800000 } ],   // facultatif : l'heure où venir, en ms
  // La modération. Jamais public : le panel et le salon privé de l'équipe seulement.
  "dossier": [ { "id": "uuid", "quand": 1798402292000, "genre": "muet", "joueur": "uuid", "nom": "Rival",
                 "par": "Morvan", "raison": "insultes",
                 "fin": 1798405892000,     // muet seulement ; absent, c'est pour toujours
                 "lieu": "overworld 120 64 -340" } ],   // signalement seulement
  // Ce que l'équipe a fait en jeu : le registre du panel. `signalement` : celui que « regler » ferme.
  "actions": [ { "id": "uuid", "quand": 1798402292000, "genre": "muet", "par": "Morvan", "joueur": "Rival",
                 "duree": "1h", "raison": "insultes" } ],    // `texte` pour les autres genres
  "resultats": [ { "ordre": 12, "reussi": true, "message": "Annonce faite." } ] }
```

Réponse : `{ "ordres": [ { "id": 12, "genre": "annonce", "texte": "…", "par": "Morvan" } ], "complet": false }`.

- **Un événement compte une fois**, grâce à son `id`. Après une coupure, le jeu renvoie sans risque.
- **Un ordre est redonné jusqu'à son résultat.** Le jeu retient ceux qu'il a déjà exécutés et
  renvoie le résultat sans recommencer.
- **`complet: true`** demande de tout renvoyer : base neuve, ou premier rapport.
- Le `texte` d'un événement est rédigé par le jeu. Site, launcher et Discord l'affichent tel quel :
  c'est ce qui leur donne la même voix.

### L'état de la machine

`POST /v1/jeu/machine`, toutes les cinq minutes, avec `CLE_JEU`. C'est la vigie qui l'envoie, pas le jeu : elle parle
encore quand il est tombé. Heures en ms, tailles en octets, tout champ peut être null.

```jsonc
{ "sauvegarde": { "reussie": 1798402292000, "erreur": null },
  "ailleurs": null,            // pas de copie sur une autre machine
  "disque": { "libre": 50000000000, "total": 100000000000 },
  "relance": { "quand": 1798402292000, "raison": "le jeu ne répondait plus" } }
```

### Pour ajouter quelque chose depuis le mod

```java
HarbourLink.tell("ile-prise", "Anse aux Cendres prise par Les Tenaces.", null, "tenaces");
HarbourLink.tell("bataille", "Bataille pour Les Salines…", null, "tenaces", heure);   // avec rendez-vous
HarbourLink.crews(server -> listeDEquipages);   // une fois, au démarrage
HarbourLink.isles(server -> listeDIles);
HarbourLink.sailors(server -> joueursConnusMemeAbsents);
HarbourLink.captains((server, uuid, fiche) -> fiche.addProperty("renom", 120));
```

La liaison appelle ces fonctions sur le fil du serveur, compare, et n'envoie que ce qui change.
Genres d'événements déjà pris : `contrat-honore`, `equipage-fonde`, `naufrage`, `ile-prise`,
`ile-perdue`, `blocus`, `bataille`, `loi`, `couronne`, `saison`, `legende`. Pas encore envoyés : le renom et le pavillon,
qui n'existent pas en jeu.

## Les ordres du panel

| Genre | Champs | Oublié après |
|---|---|---|
| `annonce` | `texte` | 10 min |
| `expulser` | `joueur`, `raison` | 10 min |
| `bannir`, `gracier` | `joueur`, `raison` | 7 jours |
| `avertir` | `joueur`, `raison` obligatoire | 7 jours |
| `muet` | `joueur`, `duree` (`30m`, `2h`, `7j`, `toujours`), `raison` | 7 jours |
| `parole` | `joueur` | 7 jours |
| `inviter`, `retirer` (liste blanche) | `joueur` | 7 jours |
| `sauvegarder` | | 10 min |
| `regler` | `joueur`, `signalement` | 7 jours |

Une annonce s'affiche aussi sur le site et dans le launcher, jusqu'à ce qu'on la retire. La
maintenance prévient les outils que le serveur est fermé ; elle n'expulse personne. Chaque action du
panel est notée dans un registre.

Une annonce se supprime d'un bloc (`supprimer-annonce`, `n`) : le launcher et `/v1/etat` ne la montrent plus, le jeu ne la dira
pas si elle attendait encore, et son message quitte Discord, au rapport suivant si Discord est en panne. Sa ligne reste dans
`evenements`, vidée : elle empêche un rapport renvoyé de la ramener. `retirer-annonce` la cache sans la supprimer.

## La veille

Chaque minute, la capitainerie regarde si quelque chose cloche et l'écrit dans `#moderation`. Chaque souci est dit une
fois, puis sa fin.

| Alerte | Quand | Fin |
|---|---|---|
| Le serveur ne répond plus | 5 min sans rapport, hors maintenance | un rapport |
| Le serveur rame | sous 16 tours par seconde pendant 5 min | 18 ou plus pendant 5 min |
| Plus de sauvegarde | aucune réussie depuis 6 h | une réussie |
| Plus de copie hors de la machine | aucune réussie depuis 50 h, si elle est réglée | une réussie |
| Le disque est presque plein | moins de 10 % libres | plus de 12 % |
| Serveur relancé tout seul | à chaque fois | |

Une panne notifie le propriétaire du Discord, et lui seul. Ni les fins ni les relances ne notifient. **Passer en
maintenance avant un arrêt voulu** : l'alerte se tait. Si Cloudflare tombe, personne n'alerte.

## La modération

| Pour | En jeu | Au panel |
|---|---|---|
| Signaler, ouvert à tous | `/signaler <joueur> <raison>` | la liste des signalements, avec « Réglé » |
| Avertir | `/avertir <joueur> <raison>` | oui |
| Rendre muet | `/muet <joueur> <durée> [raison]`, `/parole <joueur>` | oui |
| Voir le passé d'un joueur | `/dossier <joueur>` | en cherchant son pseudo |
| Savoir qui a cassé ou volé | [GriefLogger](https://modrinth.com/mod/grieflogger) | non |

- **Le jeu fait foi.** Commandes et ordres du panel passent par le même code (`mc.moderation`) et laissent la même
  ligne au dossier : `signaler`, `avertir`, `muet`, `parole`, `expulser`, `bannir`, `gracier`.
- **Un muet** perd le chat, `/msg`, `/me`, les panneaux, et le vocal si Plasmo Voice est là. Il garde `/signaler`.
- **Un absent** lit son avertissement à son retour. Un silence tient après un redémarrage.
- **L'équipe** voit chaque ligne en jeu, et dans `#moderation` sur Discord, caché aux joueurs. Un modérateur
  signalé n'est pas prévenu en jeu, mais il peut lire son dossier.
- **Un `/ban` ou un `/kick` tapé en jeu n'entre pas au dossier** : seuls ceux du panel y sont.

Mods libres essayés : AdminCraft (`/me` contourne le silence, un modérateur non opérateur n'est pas prévenu des
signalements, garde les adresses IP), PrismProtect (sait annuler des dégâts, mais peu suivi), GriefLogger, retenu
pour le journal des blocs et des coffres, y compris à bord.

## Un seul compte : Discord

« Se connecter avec Discord » ouvre le site, le launcher et le panel. Même parcours qu'Arctic (MIT) : code
d'autorisation et PKCE. Seul le droit `identify` est demandé, et le jeton d'accès de Discord n'est pas gardé.

1. L'outil envoie le navigateur sur `GET /entrer?pour=panel`, `site` ou `launcher`.
2. Discord le ramène sur `GET /retour`, qui ouvre la session et rend la main à l'outil.

| Outil | Session | Durée |
|---|---|---|
| Panel | cookie `__Host-panel`, `SameSite=Strict` | 12 h |
| Site | cookie `__Host-compte`, lu par `/v1/moi` seulement pour l'adresse `SITE` | 90 jours |
| Launcher | `Authorization: Bearer …` | 90 jours |

Le launcher écoute sur `127.0.0.1` (RFC 8252) et part avec `port` et `defi`, l'empreinte SHA-256 en
base64url d'un secret à lui. Il reçoit `?billet=…`, valable une minute, et l'échange une fois :
`POST /v1/billet` `{ "billet", "secret" }` rend `{ "jeton" }`. Un échec revient en `souci=` :
`annule`, `perdu`, `panne`, `absent`, `role`, `double`.

| Adresse | Rend |
|---|---|
| `GET /v1/moi` | `{ "nom", "capitaine", "couleur" }` ; `capitaine` est null sans Minecraft relié, `couleur` tant qu'aucune n'est choisie |
| `GET /v1/moi/carnet` | `{ "place", "marins", "nouvelles" }` : sa place dans la saison et les derniers événements à son nom |
| `POST /v1/moi/couleur` `{ "couleur" }` | launcher seulement : `goudron`, `bordeaux`, `rhum` ou `vert` ; le site et le panel la prennent |
| `POST /v1/moi` `{ "code" }` | relie le Minecraft de ce code, puis comme `GET` |
| `POST /v1/moi/passe` | launcher seulement : `{ "passe" }`, valable deux heures et une fois, ou null si déjà relié |
| `POST /v1/moi/partie` | launcher seulement : de quoi jouer, voir « Le compte maison » |
| `DELETE /v1/moi` | ferme la session |

**Relier Minecraft.** Le compte Discord suffit partout, sauf pour entrer sur le serveur : il faut alors un
compte Minecraft vérifié par Microsoft.

Avec le launcher, rien à taper. Au moment de jouer, il demande un laissez-passer et l'écrit dans `waterline-passe`,
dans le dossier du jeu : l'adresse du serveur, puis le laissez-passer. Le mod l'efface et l'envoie à ce serveur-là,
à aucun autre. Le serveur, qui a vérifié le compte Minecraft, le présente : `POST /v1/jeu/passe`
`{ "uuid", "nom", "passe" }` rend `{ "compte" }`, le nom du compte Discord relié.

Sans le launcher, `/lier` donne un code de 8 lettres, valable 10 minutes et une
seule fois (`POST /v1/jeu/lien`). Le joueur le donne au site, au launcher ou au bot.

## Le compte maison

**Étapes 1 et 2 sur 3 : le service, le launcher et le mod.** Ils préparent la preuve d'achat, mais personne ne joue
encore avec un compte maison : le serveur (étape 3) demande toujours à Mojang. Voir la spec du launcher.

Le jeu et le serveur interrogent la capitainerie à la place de Mojang, pour les seuls joueurs dont **Mojang a
confirmé l'achat**. L'identifiant Minecraft reste le même : inventaires, équipages, îles et sanctions aussi.

1. Le launcher demande `POST /v1/moi/partie`. Joueur jamais vérifié : il reçoit `{ "preuve" }`, valable deux heures.
2. Le jeu, ouvert par le lanceur officiel, appelle `joinServer` chez Mojang avec, comme identifiant de serveur, les 40
   premiers caractères du SHA-256 (en hexadécimal) de la preuve. Il envoie ensuite `POST /v1/preuve`
   `{ "preuve", "nom" }`. La capitainerie demande elle-même à Mojang qui s'est annoncé, et rend `{ "nom" }`.
3. Dès lors, `POST /v1/moi/partie` rend `{ "partie": { "jeton", "uuid", "nom" } }`. Le jeton vaut 24 heures, c'est
   l'`accessToken` du jeu.

- **Un code `/lier` ne suffit pas.** Seul le compte Discord qui a fait la preuve joue avec ce Minecraft.
- **Une partie à la fois.** En ouvrir une ferme la précédente. Quitter le launcher ou délier Minecraft la ferme aussi.
- **Pseudo et skin restent ceux de Mojang**, relus au lancement, une fois par heure au plus. Le skin garde la signature
  de Mojang, qu'authlib-injector accepte : ni image à héberger, ni clé à garder.
- **Mojang en panne** : qui est déjà vérifié joue quand même. **Capitainerie en panne** : personne n'entre.
- **Un banni** reste arrêté par le serveur Minecraft, qui fait foi : son identifiant n'a pas changé.
- **Pour revenir à Mojang**, retirer authlib-injector suffit. Rien n'est à convertir.

| Adresse, sous `/yggdrasil` | Rend |
|---|---|
| `GET /` | la fiche du service, que lit authlib-injector |
| `POST /sessionserver/session/minecraft/join` | 204 si le jeton est bon ; le joueur a 30 secondes pour entrer |
| `GET /sessionserver/session/minecraft/hasJoined` | le joueur et son skin signé, ou 204 |
| `GET /sessionserver/session/minecraft/profile/{uuid}` | un joueur vérifié, ou 204 |
| `POST /api/profiles/minecraft` | les identifiants des pseudos vérifiés, 100 au plus |

À savoir pour la suite :

- **Étape 2** : le mod ne lit la preuve que dans le fichier écrit par le launcher, jamais dans un message d'un serveur.
  Faire annoncer *sa* preuve par le jeu d'un autre donnerait le compte de celui-ci.
- **Étape 3** : `/whitelist add` et « inviter » ne trouveront pas un joueur jamais vérifié.
- **Une preuve n'expire pas.** Un compte Minecraft revendu reste à l'ancien Discord jusqu'à ce que le nouveau
  propriétaire fasse la sienne.

## L'espace du joueur

`/compte` sur le site, l'écran du compte dans le launcher : mêmes chiffres, même personnage en trois dimensions.

| Public, comme en jeu | Pour le joueur seul (`prive`) |
|---|---|
| Rang, nom de réputation, contrats, exploits | Temps en jeu, route à la voile, navires, naufrages, points et actes de réputation, familiers |

- **Le jeu compte** (`core.tally`, `mc.tally`), depuis la version qui apporte ces champs : rien n'est repris d'avant.
- **La route est celle du navire** sous les pieds du joueur, pas ses pas sur le pont.
- **Mettre en ligne la capitainerie avant le mod** : l'ancienne rendrait `prive` public.
- Le personnage est dessiné sans bibliothèque (`site/public/personnage.js`), comme dans le launcher. [skinview3d](https://github.com/bs-community/skinview3d)
  (MIT) fait plus, mais charge three.js pour une seule image.
- Le skin passe par la capitainerie : le navigateur du joueur n'appelle pas Mojang. Le jeu donne son empreinte à la connexion :
  Mojang refuse (403) qu'un Worker demande un profil, mais sert l'image. Sans skin, un matelot de chez nous (`img/matelot.png`).

## L'équipe

Les rôles Discord **Admin** et **Modérateur** font foi. Le propriétaire du Discord est toujours admin, et
le bot lui donne le rôle. Il ne donne jamais ces rôles à personne d'autre.

| Rang | Au panel |
|---|---|
| Modérateur | annoncer, avertir, rendre muet, régler un signalement, expulser, bannir, gracier, inviter, désinviter |
| Admin | tout, dont la maintenance, la sauvegarde et le branchement de Discord |

- **Un rôle retiré ne vaut plus rien après une minute**, au panel comme dans la réponse au jeu.
- **Double authentification obligatoire**, lue à chaque connexion. L'éteindre ensuite ne se voit qu'à la
  connexion suivante, au plus tard 12 heures après pour le panel.
- **Un nouveau membre de l'équipe se connecte une fois** : c'est là que son rang est lu.
- **Le bot ne donne jamais ces rôles.** Qui peut gérer les rôles sur Discord peut donc nommer l'équipe :
  réserver ce droit aux admins.
- **Discord en panne** : l'équipe attend, la clé de secours ouvre. Le registre dit qui a donné chaque ordre.

La réponse au rapport du jeu porte `"equipe": [ { "uuid", "rang" } ]` : les membres reliés et protégés, `rang`
valant `admin` ou `moderateur`. Champ absent : Discord n'est pas branché, le jeu ne change rien.

## Discord

Le bot, « La Gazette », vit dans la capitainerie : même base, même mise en ligne, aucun programme à
laisser allumé. Discord appelle `POST /discord` et signe chaque appel ; la capitainerie écrit dans les
salons après chaque rapport du jeu. **Une panne de Discord ne touche pas le jeu** : les nouvelles
attendent et partent au retour.

| Où | Quoi |
|---|---|
| `#embarquer` | Le bouton pour relier son compte |
| `#annonces` | Les annonces du panel et tout événement qui porte un `rendezvous`, avec « J'en suis » |
| `#gazette` | Les autres événements, sauf `contrat-honore`, trop fréquent |
| `#moderation` | Caché aux joueurs : signalements, sanctions et pannes. Créé au branchement |
| Commandes | `/lier`, `/delier`, `/serveur`, `/capitaine`, `/equipage`, `/iles` |
| Rôles | **Marin** : compte relié. **Capitaine** : chef d'équipage. **Roi des mers** : chef de l'équipage couronné en dernier |

- **Aucun rôle que le bot distribue ne donne de droit.** Un rôle du même nom qui en donnerait n'est jamais
  distribué. Les rôles de l'équipe sont à part, voir plus haut.
- **Aucun joueur n'est notifié**, seulement le propriétaire en cas de panne (« La veille »). Un nom d'équipage ne peut ni mentionner, ni mettre un lien.
- **« J'en suis » est ouvert à tous**, relié ou non ; relié, on compte pour son équipage. L'inscription
  n'engage à rien et le jeu ne la lit pas encore.
- **Un genre inconnu s'affiche quand même**, sous un titre général : le mod peut en ajouter seul.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Démarrer ou arrêter la machine | Le jeu appelle, donc un serveur éteint n'entend rien. `systemd` et la vigie (`infra/serveur/`) le relancent |
| Régler la conquête depuis le panel | Les règles ne sont pas tranchées |
| « Voir la carte » et « Choisir son poste » depuis Discord | Le site n'est pas en ligne, le jeu n'a pas de postes |
| Un salon par équipage | À voir quand il y aura des équipages |
| Le pavillon sur Discord | Il n'existe pas en jeu |
