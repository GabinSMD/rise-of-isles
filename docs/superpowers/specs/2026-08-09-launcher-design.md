# Waterline Launcher — conception

**Statut :** validé le 2026-08-09. Prêt pour la rédaction du plan d'implémentation.

---

## 1. Intention

Waterline exige aujourd'hui, de chaque joueur : Minecraft 1.20.1 exactement, Forge 47.4.2
exactement, Valkyrien Skies 2.4.11 et Kotlin for Forge 4.12.0 exactement, posés à la main dans
le bon dossier, plus Tailscale pour atteindre le serveur. Une seule version fausse et le jeu
refuse de démarrer, avec un message que personne ne sait lire.

Le launcher supprime cette marche. Un bouton, le jeu démarre, à jour.

Il sert deux publics dans cet ordre : **d'abord le groupe de playtest de 4 à 6 personnes**,
ensuite les inconnus qui découvriront le projet. Le socle technique est le même ; ce qui change
entre les deux est la signature des binaires et l'exposition du serveur, traités en §10 et §12.

---

## 2. Décisions cadrées

| Décision | Choix | Motif |
|---|---|---|
| Périmètre | Launcher complet, il lance le jeu lui-même | Seule façon d'obtenir « un bouton, ça joue » |
| Pile technique | **Kotlin + Compose Multiplatform**, `jpackage` | Un seul écosystème à maintenir à côté du mod — voir §4 bis |
| Réversibilité | **Le cœur ignore l'interface et reste pilotable en ligne de commande** | Le pari sur Compose doit être peu coûteux à perdre |
| Emplacement | Module `launcher` du dépôt existant | Une chaîne d'outils, un dépôt, une CI |
| Source de vérité | **Manifeste JSON servi par notre serveur** | Tu gardes la main ; marche derrière Tailscale ; s'expose le jour venu |
| Mods tiers | Téléchargés depuis **leur CDN d'origine** | Ne pas redistribuer VS2 évite d'endosser la LGPL |
| Intégrité | SHA-256 par fichier, **signature ed25519 du manifeste** | Le manifeste dira à des inconnus quels binaires exécuter |
| Authentification | **Implémentation maison**, flux *device code* | Sept appels HTTP documentés ; les branches d'erreur sont le produit, pas un détail |
| Accès réseau | **Tailscale installé séparément** par chaque joueur | Ne pas distribuer de clés du réseau privé dans une application |
| Fichiers inconnus | **Laissés tranquilles** | Effacer les mods d'un joueur sans prévenir est inacceptable |
| Mises à jour | **Atomiques** — vérifier puis basculer | Une coupure ne doit jamais laisser `mods/` à moitié écrit |
| Signature des binaires | **Non signés** en phase interne | 300 €/an que rien ne justifie pour six personnes |
| Construction | GitHub Actions, matrice à trois systèmes | `jpackage` ne se cross-compile pas |

---

## 3. Périmètre

**Dedans, v1** — installation et mise à jour conformes au manifeste, authentification
Microsoft, pose d'un JRE 17, lancement du jeu, capture du journal, action de réparation,
auto-mise à jour du launcher.

**Dehors, explicitement :**

- **Instances multiples et choix de version.** Le launcher installe *une* configuration,
  celle du manifeste. C'est ce qui le rend utilisable par quelqu'un qui ne connaît rien à
  Minecraft moddé — et quiconque veut plusieurs instances a déjà Prism.
- **Catalogue de mods optionnels.** Un joueur peut déposer ce qu'il veut dans `mods/`, le
  launcher n'y touchera pas ; mais il ne propose pas de catalogue.
- **Profils et comptes multiples.** Un compte à la fois.
- **Serveurs multiples.** Le manifeste en désigne un.
- **Gestion de Tailscale.** Le launcher détecte que le serveur ne répond pas et le dit
  clairement. Il n'installe ni ne configure rien du réseau.

---

## 4. Architecture

Un module Gradle `launcher`, indépendant de `core` et de `forge`, qui n'entre jamais dans le
jar du mod.

Le principe qui a rendu `naval-core` prouvable s'applique tel quel : **tout ce qui est
décidable sans réseau descend dans un cœur pur**, une coquille mince fait les entrées-sorties.
Un launcher est essentiellement de la réconciliation — comparer ce qui est installé à ce qui
devrait l'être — et cette logique n'a besoin ni de réseau ni d'interface pour être prouvée.

| Paquet | Responsabilité | Pur |
|---|---|---|
| `manifest` | Lecture et validation du manifeste, vérification de la signature | ✅ |
| `plan` | État du disque + manifeste → liste d'actions | ✅ |
| `verify` | Empreintes SHA-256, validation des archives | ✅ |
| `state` | Journal local des fichiers posés par le launcher | ✅ |
| `mojang` | Manifeste de versions, assets, bibliothèques, natives | réseau |
| `forge` | Pose de Forge 47.4.2 | réseau |
| `auth` | Flux *device code* Microsoft, jeton Minecraft, stockage chiffré | réseau |
| `runtime` | Détection ou pose d'un JRE 17 | réseau |
| `launch` | Construction de la ligne de commande, lancement, capture du journal | ✅ pour la construction |
| `ui` | Écrans Compose | — |

`plan` est le cœur de valeur : une fonction de deux descriptions vers une liste d'actions. Sa
pureté est ce qui rend testables, en secondes et sans réseau, les cas qui cassent les
launcheurs en production.

---

## 4 bis. Pourquoi Compose, et à quelle condition

Le choix a été rouvert après coup, et l'argument initial — « un launcher fait des choses de
JVM » — ne tient pas : assembler une ligne de commande, lire du JSON, déballer une archive et
parler HTTP n'ont aucune affinité avec la JVM. N'importe quel langage fait cela aussi bien.

Le vrai critère est la durée. Le launcher n'est pas le produit ; il doit marcher, être
présentable, puis se faire oublier pendant des mois. Sous cet angle, le coût dominant est **le
nombre d'écosystèmes à garder vivants** à côté du mod. Tauri apporterait Rust et, pour une
interface confortable, npm — dont la rotation de dépendances est la plus rapide de
l'industrie. Compose n'ajoute rien : Gradle et Kotlin sont déjà là, il n'y a pas de second
gestionnaire de paquets.

**Ce que ça coûte, honnêtement** : 60 à 70 Mo par plateforme contre 5 à 15 pour Tauri, et des
API d'intégration système plus minces qu'Electron ou Tauri. Nos besoins sont modestes — une
fenêtre, quelques dialogues, ouvrir une URL — mais un besoin poussé se sentirait.

### La condition, qui vaut plus que le choix lui-même

**Aucun code de `manifest`, `plan`, `verify`, `state`, `mojang`, `forge`, `runtime`, `auth` ou
`launch` n'importe Compose, ni quoi que ce soit d'une interface graphique.** Le cœur reste
pilotable en ligne de commande : à l'issue de L2, on installe et on lance Waterline sans une
ligne d'interface.

Cette règle n'est pas de l'hygiène, c'est une assurance. Si Compose déçoit, on remplace la peau
sans toucher au squelette, et L1 comme L2 sont préservés. Le pari n'est pas d'avoir choisi
juste, il est d'avoir rendu l'erreur peu coûteuse.

---

### Mise à jour du 27/12/2026 : la fenêtre est là

- Elle vit dans un module à part, `launcher-ui`. La condition ci-dessus est donc tenue par le
  compilateur : `launcher` ne voit pas Compose.
- **La page d'équipage n'est pas refaite.** Le champ facultatif `links.pages` du manifeste donne des
  pages du site, affichées en onglets par la vue web de JavaFX, que Compose n'a pas.
- **Le jeu s'ouvre par le lanceur Minecraft, en attendant §9.** Ouvrir une session Microsoft nous-mêmes
  demande une application enregistrée chez Microsoft. D'ici là, la fenêtre ajoute son installation au
  lanceur officiel, qui connaît déjà le compte du joueur. Un clic de plus, aucun mot de passe chez nous.
  Seule la classe `OfficialLauncher` est à remplacer ensuite.
- **L'identité visuelle** (§14) est celle du site et du jeu : bois, corde, parchemin, titres dorés en
  pixels, textes courts. Elle remplace la piste « Amirauté ».

### Mise à jour du 28/12/2026 : le jeu s'ouvre d'ici

- **Un clic mène au serveur.** `DirectGame` pose Minecraft et Forge dans `moteur/`, à côté des mods, puis
  démarre le jeu avec `--quickPlayMultiplayer`. Le jeu descend du launcher, ce qui garde le micro sur Mac.
- **La session Microsoft (§9) passe par [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth)**
  (LGPL 3.0) au lieu de notre propre chaîne. Seule la page de connexion est à nous : retour du navigateur
  sur `127.0.0.1` avec PKCE, sans code à recopier. Les refus gardent leur phrase claire.
- **Avec notre propre application**, et non les identifiants de Minecraft : son numéro se donne à la
  construction, par `-PmicrosoftClientId`. Mojang doit l'admettre ([formulaire](https://aka.ms/mce-reviewappid)).
  **Sans ce numéro, rien ne change** : `OfficialLauncher` garde la main, et le dernier clic.
- Il n'y a pas de jeu sans compte Minecraft : ni ici, ni en option.
- **L'identité visuelle** quitte le bois et le parchemin : la flotte en grand, le personnage du joueur, un
  seul bouton doré. Restent du site la nuit, la toile, l'or et la gothique.

**Mise à jour, 29/12/2026.** La fenêtre a des coins arrondis, quand le système sait rendre un coin
transparent. L'accueil porte des cartes : îles et qui les tient, prochain rendez-vous, contrat en cours, dernière
capture d'écran. Chacune vient de la capitainerie ou du dossier du joueur, et disparaît quand elle n'a rien à dire.

Reste de L3 : l'installeur Mac et Linux.

### Mise à jour du 02/01/2027 : le launcher se met à jour seul

- **Avant la fenêtre**, `Start.kt` demande le manifeste, cinq secondes au plus. Une version plus récente est téléchargée,
  vérifiée, puis ouverte à la place de celle-ci. « Plus tard », un serveur muet ou une coupure ouvrent ce qu'on a.
- **Dans le même programme**, par un chargeur de classes à part : le micro sous macOS et la fenêtre sous Windows tiennent
  au programme de départ, qui n'est jamais modifié.
- **Une seule signature**, celle du manifeste, revérifiée à chaque ouverture.
- **Écartés** : [update4j](https://github.com/update4j/update4j) et [Getdown](https://github.com/threerings/getdown), libres
  tous deux. Ils apportent leur propre format, leurs clés et leur programme de départ, pour un téléchargement vérifié que
  le launcher sait déjà faire.

### Mise à jour du 28/12/2026 : le compte maison, étape 2 sur 3

Le service existe (« Le compte maison », dans la spec de la capitainerie). Le launcher et le mod savent
maintenant s'en servir, mais **rien ne change pour les joueurs** tant que le pack ne dit pas
`server.houseAccounts`. Le vrai serveur demande encore à Mojang qui entre : un compte maison y serait refusé.

- **La preuve d'achat.** À chaque lancement, si le joueur est connecté à Discord, le launcher demande sa partie.
  Jamais vérifié, il reçoit un secret, posé dans `waterline-preuve`. Le jeu, ouvert avec le vrai compte
  Minecraft, l'efface, en annonce l'empreinte à Mojang, puis le montre à la capitainerie (`PurchaseProof`). Cela
  marche déjà avant l'étape 3, pour que chacun soit prêt le jour venu.
- **Le secret ne vient que de ce fichier**, jamais d'un serveur de jeu : un tricheur ferait sinon annoncer le
  sien par le jeu d'un autre, et jouerait avec son compte.
- **La partie.** Avec `houseAccounts`, un joueur vérifié n'ouvre plus le lanceur officiel : `DirectGame` démarre le
  jeu avec authlib-injector, qui le fait parler à la capitainerie. Il est téléchargé chez ses auteurs, empreinte
  fixée dans le code ; sa licence (AGPL) autorise explicitement cet usage.
- **Rien ne se devine.** Avec `houseAccounts`, un refus ou une capitainerie muette arrête le lancement et le dit.
  Sans, le jeu s'ouvre comme avant.

Pour revenir en arrière, retirer `houseAccounts` du manifeste.

---

## 5. Le manifeste

Contrat entre le serveur et le launcher. Servi en HTTPS, accompagné d'une signature détachée
`manifest.json.sig` (ed25519), vérifiée contre une clé publique embarquée dans le binaire.

```json
{
  "schema": 1,
  "pack": {
    "version": 7,
    "published": "2026-08-09T14:00:00Z",
    "notes": "Waterline 0.2.0 — compartiments et gîte"
  },
  "requiresLauncher": "0.3.0",
  "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
  "server": { "host": "waterline", "port": 25565, "name": "Waterline — banc d'essai" },
  "java": { "major": 17, "args": ["-Xmx4G", "-XX:+UseG1GC"] },
  "mods": [
    {
      "id": "waterline",
      "file": "waterline-forge-0.2.0.jar",
      "url": "https://waterline/files/waterline-forge-0.2.0.jar",
      "sha256": "…",
      "size": 50650
    },
    {
      "id": "valkyrienskies",
      "file": "valkyrienskies-120-2.4.11.jar",
      "url": "https://cdn.modrinth.com/data/…/valkyrienskies-120-2.4.11.jar",
      "sha256": "…",
      "size": 27752937
    },
    {
      "id": "kotlinforforge",
      "file": "kotlinforforge-4.12.0-all.jar",
      "url": "https://cdn.modrinth.com/data/…/kotlinforforge-4.12.0-all.jar",
      "sha256": "…",
      "size": 7442998
    }
  ]
}
```

**`pack.version` est un entier strictement croissant.** Il ne décrit pas la version de
Waterline mais celle de la configuration : changer un argument JVM l'incrémente aussi.

**`requiresLauncher` évite le pire scénario d'un système de mise à jour** — un launcher ancien
qui installe un pack qu'il ne sait pas gérer et produit une installation cassée. En dessous, le
launcher refuse d'installer et propose sa propre mise à jour.

**Les URL des mods tiers pointent vers leur CDN d'origine.** Décision juridique avant d'être
technique : ne pas redistribuer VS2 évite d'avoir à satisfaire la LGPL (fourniture des sources,
possibilité de relier une version modifiée). Les URL Modrinth d'une version donnée sont
immuables, et l'empreinte détecte toute substitution.

---

## 6. Le plan de réconciliation

`plan` reçoit le manifeste, l'inventaire du disque et le journal local, et rend une liste
d'actions ordonnée. Chaque action est explicite : `Télécharger`, `Remplacer`, `Supprimer`,
`Conserver`.

Trois règles gouvernent le calcul.

**Un fichier est conforme s'il a la bonne empreinte**, pas s'il a le bon nom. Un jar tronqué
par une coupure porte le bon nom et sera remplacé.

**Un fichier absent du manifeste est supprimé seulement si le journal local dit que le launcher
l'a posé.** C'est ainsi qu'une minimap ajoutée par un joueur survit aux mises à jour, alors
qu'une ancienne version de Waterline disparaît proprement.

**Un plan vide est le cas normal.** Au deuxième lancement et aux suivants, rien n'a changé, le
plan ne contient que des `Conserver` et le jeu démarre sans attendre.

L'exécution est **atomique** : téléchargement dans un dossier temporaire, vérification de
toutes les empreintes, puis bascule. Une coupure réseau au mauvais moment laisse l'installation
précédente intacte plutôt qu'un `mods/` à moitié écrit — panne qui se manifesterait autrement
par un plantage incompréhensible au démarrage du jeu.

---

## 7. Parcours

**Premier lancement.** Vérification de la version du launcher, récupération et vérification du
manifeste, authentification Microsoft par *device code* — un code à six caractères, un
navigateur qui s'ouvre —, test de joignabilité du serveur, calcul du plan, exécution,
lancement.

**Lancements suivants.** Manifeste, plan, lancement. Le jeton Microsoft est rafraîchi en
silence ; le joueur ne revoit l'authentification que si son jeton de rafraîchissement expire.

---

## 8. Erreurs traitées nommément

Un launcher médiocre affiche « une erreur est survenue ». Celui-ci dit quoi faire.

| Situation | Ce que voit le joueur |
|---|---|
| Serveur injoignable | « Le serveur n'est pas joignable. Tailscale est-il lancé et connecté ? » + bouton *Retester* |
| Manifeste mal signé | Refus net d'installer, et pourquoi. Aucun mode dégradé |
| Empreinte fausse | Un nouvel essai, puis l'URL fautive en clair |
| Disque plein | La place manquante, chiffrée |
| Version de launcher trop ancienne | Mise à jour proposée, installation bloquée |
| Le jeu plante au démarrage | Journal capturé, trente dernières lignes affichées, bouton *Copier* |
| Installation abîmée | Action *Réparer* : le plan est recalculé en ignorant le journal local |
| Compte sans profil Xbox Live | « Ce compte Microsoft n'a pas de profil Xbox Live. Créez-en un sur xbox.com, c'est gratuit. » |
| Compte ne possédant pas le jeu | La distinction compte Microsoft / licence Minecraft, expliquée en une phrase |
| Compte enfant sans consentement parental | La démarche à suivre, pas le code d'erreur XSTS |
| L'utilisateur refuse l'autorisation | Retour à l'écran de connexion, sans drame |

---

## 9. Authentification Microsoft

**Implémentation maison.** Le protocole est entièrement documenté et tient en sept appels
HTTP ; en dépendre d'une bibliothèque tierce coûterait plus qu'il ne rapporte.

### La chaîne

| # | Appel | Corps | Ce qu'on en tire |
|---|---|---|---|
| 1 | `POST login.microsoftonline.com/consumers/oauth2/v2.0/devicecode` | `client_id`, `scope=XboxLive.signin offline_access` | `user_code`, `device_code`, `verification_uri`, `interval`, `expires_in` |
| 2 | `POST login.microsoftonline.com/consumers/oauth2/v2.0/token` | `grant_type=urn:ietf:params:oauth:grant-type:device_code`, `client_id`, `device_code` | `access_token`, `refresh_token` |
| 3 | `POST user.auth.xboxlive.com/user/authenticate` | `RpsTicket: "d=<access_token>"`, `RelyingParty: http://auth.xboxlive.com` | `Token`, `DisplayClaims.xui[0].uhs` |
| 4 | `POST xsts.auth.xboxlive.com/xsts/authorize` | `UserTokens: [xbl]`, `RelyingParty: rp://api.minecraftservices.com/` | `Token` (XSTS) |
| 5 | `POST api.minecraftservices.com/authentication/login_with_xbox` | `identityToken: "XBL3.0 x=<uhs>;<xsts>"` | `access_token` Minecraft, valable 86 400 s |
| 6 | `GET api.minecraftservices.com/entitlements/mcstore` | — | possession du jeu |
| 7 | `GET api.minecraftservices.com/minecraft/profile` | — | `id` (UUID) et `name` |

L'étape 6 a une variante documentée, `entitlements/license` : si `mcstore` rend une forme
inattendue, c'est l'alternative à essayer avant de chercher ailleurs. Un compte qui ne possède
pas le jeu rend une liste d'articles vide — cas à traiter nommément, c'est la confusion
classique entre compte Microsoft et compte Minecraft.

Une huitième requête, facultative, sert l'interface :
`GET sessionserver.mojang.com/session/minecraft/profile/<UUID>` rend la peau du joueur.
Afficher son visage dans le launcher confirme d'un coup d'œil qu'on est connecté avec le bon
compte — le genre de détail qui évite un « pourquoi je n'ai pas mes affaires ». Sans
authentification, et hors du chemin critique : si elle échoue, on affiche une silhouette et on
continue.

L'étape 2 est un **sondage** : on interroge toutes les `interval` secondes tant que la réponse
est `authorization_pending`. Le `offline_access` de l'étape 1 est ce qui fait délivrer le jeton
de rafraîchissement — sans lui, le joueur se réauthentifierait à chaque lancement.

Le rafraîchissement suit le grant OAuth2 standard et n'exige que les étapes 3 à 5 ensuite : le
jeton Microsoft se renouvelle sans interaction, la chaîne Xbox se rejoue en silence.

### Pourquoi notre propre code

Ce n'est pas de la fierté d'artisan : **les branches d'erreur sont le produit**. Un launcher se
juge sur ce qu'il dit quand ça échoue, et les échecs d'authentification sont ceux que
l'utilisateur comprend le moins.

Les codes XSTS 2148916227 à 2148916262 recouvrent des situations concrètes et distinctes :
compte sans profil Xbox, compte enfant nécessitant un consentement parental, région bloquée,
compte banni. Le sondage a ses propres états — `authorization_pending`,
`authorization_declined`, `expired_token`, `bad_verification_code`. Chacun mérite une phrase
juste plutôt qu'un code d'erreur relayé.

Avec une bibliothèque, on hérite de ses messages et de ses choix de regroupement. Avec notre
code, on écrit les nôtres — et comme chaque étape est « JSON entrant → JSON sortant », toutes
ces branches se testent contre un faux serveur HTTP, sans compte réel.

Bénéfice secondaire : une dépendance de moins, et pas de LGPL supplémentaire à porter.

### Discipline de sollicitation — une exigence de correction

Les API Mojang appliquent une limite d'environ **200 requêtes par 2 minutes et par IP**,
regroupée par sous-réseau **/56 en IPv6** — plusieurs playtesters derrière la même connexion
partagent donc le budget. Notre usage nominal est d'une poignée d'appels par lancement, très
loin du seuil.

Le risque n'est pas là. La documentation précise qu'**un compte Minecraft peut être suspendu
s'il déclenche un volume élevé de requêtes erronées**, pour typiquement 24 heures. Un sondage
mal écrit ne dégrade donc pas l'expérience : il prive un joueur de son compte pour la journée.

Trois règles, non négociables :

- **Le sondage respecte `interval`**, jamais une valeur codée en dur, et s'arrête à `expires_in`.
- **`slow_down` allonge l'intervalle** au lieu de le maintenir ; un `429` est traité comme tel
  avec un recul exponentiel.
- **`authorization_declined`, `expired_token` et `bad_verification_code` arrêtent la boucle**
  net. Aucun de ces trois n'est réessayable, et réessayer est précisément ce qui fabrique le
  volume d'erreurs qui suspend un compte.

Ces règles se prouvent sous JUnit contre un faux serveur : c'est une horloge injectée et un
compteur de requêtes, pas un test de bout en bout.

### Le choix d'identifiants applicatifs — indépendant du précédent

Écrire notre propre code ne tranche pas cette question, qui se poserait à l'identique avec une
bibliothèque.

| Voie | Avantage | Réserve |
|---|---|---|
| **Identifiants officiels de Minecraft** | Fonctionne immédiatement, aucune démarche | Zone grise vis-à-vis des conditions d'utilisation |
| **Application Azure propre** | Position nette, identité applicative du projet | Enregistrement, et la documentation indique que l'accès à `api.minecraftservices.com` passe par un formulaire de validation |

**Retenu pour la phase interne : les identifiants officiels** — six joueurs sur un serveur
privé. **À rouvrir avant l'ouverture publique**, où une application propre devient la position
défendable. Le `client_id` est une constante de configuration : basculer d'une voie à l'autre
ne touche pas la conception.

---

## 10. Distribution et empaquetage

`jpackage` produit un artefact natif avec JRE 17 embarqué : `.app` sur macOS, `.msi` sur
Windows, `.deb` sur Linux. Aucun de ces outils ne se cross-compile proprement, d'où une matrice
GitHub Actions à trois systèmes, déclenchée sur étiquette de version.

Les binaires ne sont **pas signés** en phase interne. Les six playtesters font une fois le clic
droit → *Ouvrir* sur macOS, et *Informations complémentaires* → *Exécuter quand même* sur
Windows. La manipulation est documentée dans le README de la release.

**La signature devient obligatoire à l'ouverture publique** : compte développeur Apple à 99 $/an
pour la notarisation, certificat Windows entre 200 et 400 $/an. C'est une décision de la phase 5
de la feuille de route, pas d'aujourd'hui.

---

## 11. Stratégie de test

**Sous JUnit, sans réseau** — `plan`, `verify`, `state`, la lecture du manifeste et la
construction de la ligne de commande Java. Les cas couverts : installation vierge, installation
déjà conforme, mod ajouté, mod retiré, version changée, fichier corrompu, fichier étranger
déposé par le joueur, manifeste malformé, manifeste mal signé, version de launcher trop
ancienne, plan vide.

**Contre un serveur HTTP local** — la couche réseau, alimentée par de faux manifestes, y compris
tronqués, mal signés et incohérents. **Et la chaîne d'authentification entière**, puisque chaque
étape est « JSON entrant → JSON sortant » : sondage en `authorization_pending`, refus de
l'utilisateur, code expiré, compte sans profil Xbox, compte enfant, région bloquée, compte ne
possédant pas le jeu. Ce sont précisément les branches qu'on écrit soi-même pour pouvoir les
formuler correctement (§9), donc précisément celles qu'il faut prouver.

**La discipline de sollicitation se teste au même endroit**, avec une horloge injectée et un
compteur de requêtes : que `interval` soit respecté, que `slow_down` allonge l'attente, qu'un
`429` déclenche un recul exponentiel, et qu'aucune erreur terminale ne soit réessayée. C'est
peu spectaculaire et c'est ce qui empêche de faire suspendre le compte d'un joueur.

**À la main** — le parcours nominal de bout en bout avec un vrai compte, le lancement effectif
du jeu, et l'expérience de première installation sur les trois systèmes. C'est le seul reste
irréductible : aucune doublure ne dit si l'attente est supportable ni si les messages sont
compréhensibles.

---

## 12. Risques

| Risque | Traitement |
|---|---|
| **Identifiants applicatifs officiels en zone grise** | Assumé pour six joueurs sur un serveur privé ; à rouvrir avant l'ouverture publique (§9). Le basculement vers une application Azure propre est un changement de configuration |
| Le manifeste est derrière Tailscale en phase interne | Assumé : sans tailnet, pas de serveur non plus. Le message d'erreur le dit |
| Rupture d'URL chez Modrinth | L'empreinte détecte la substitution ; le manifeste est corrigé et republié |
| Mojang change son protocole d'authentification | Risque permanent de tout launcher tiers. Le module `auth` est isolé, et la chaîne étant écrite par nous, la corriger ne dépend d'aucune publication tierce |
| Compose Desktop moins répandu que l'écosystème web | Assumé, en échange d'une chaîne d'outils unique pour le mod et le launcher |
| Binaires non signés | Assumé en interne, bloquant à l'ouverture publique |

---

## 13. Découpage en plans d'implémentation

Le launcher est trop gros pour un plan unique. Trois plans successifs, chacun livrant quelque
chose de vérifiable par lui-même.

| Plan | Contenu | Vérifiable par |
|---|---|---|
| **L1 — Le cœur pur** | `manifest`, `plan`, `verify`, `state`, construction de la ligne de commande Java. Plus la publication du manifeste signé sur le serveur et l'outil qui le génère depuis le jar construit | JUnit, sans réseau ni interface. C'est là que vivent les cas tordus |
| **L2 — L'installation réelle** | `mojang`, `forge`, `runtime`, exécution atomique du plan. En sortie : une installation Minecraft complète et jouable, lancée à la main | Un `.minecraft` fonctionnel produit en ligne de commande |
| **L3 — Le launcher** | `auth`, `launch`, interface Compose, auto-mise à jour, `jpackage` et la matrice GitHub Actions | Un binaire par système, et le parcours de première installation déroulé à la main |

L1 ne dépend de rien et peut démarrer immédiatement. L2 ne dépend que de L1. L3 ne dépend que
des deux — **aucun des trois n'attend un tiers**, l'authentification étant une implémentation
maison (§9).

L'ordre place le travail prouvable en premier : L1 se vérifie entièrement sous JUnit, L2 produit
une installation qu'on lance à la main, et L3 n'ajoute que ce qui exige un écran pour être jugé.
Chaque plan livre quelque chose d'utilisable sans le suivant — après L2, on peut déjà installer
Waterline correctement en ligne de commande, ce qui suffirait au playtest si L3 tardait.

---

## 14. Ce qui n'est pas décidé

- **L'hébergement du manifeste en phase publique.** Le serveur convient au tailnet ; exposer une
  machine de la maison à internet est une décision d'infrastructure distincte.
- **La fréquence des versions.** Publier un pack à chaque commit de Waterline ou par jalon.
