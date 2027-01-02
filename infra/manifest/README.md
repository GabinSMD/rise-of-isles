# Manifeste du launcher

Ce répertoire contient le contrat entre le serveur et le launcher : la liste des mods, leurs
versions, leurs empreintes et l'adresse du serveur.

| Fichier | Rôle | Dans git |
|---|---|---|
| `manifest.json` | Le modèle, avec des adresses d'exemple | oui |
| `secrets/manifest/manifest.json` | Le manifeste publié, avec les vraies adresses | **non** |
| `secrets/manifest/manifest.json.sig` | Sa signature ed25519 détachée | **non** |
| `launcher/src/main/resources/manifest-key.pub` | Clé publique, **embarquée dans le binaire** | oui |
| `secrets/manifest-key.priv` | Clé privée de signature | **non, jamais** |

## Publier une nouvelle version du pack

L'ordre compte : **estampiller puis signer**, jamais l'inverse. Signer d'abord produirait une
signature portant sur un manifeste périmé, et tous les launcheurs refuseraient de l'installer.

**1. Incrémenter `pack.version`** dans `secrets/manifest/manifest.json`, et reporter les
versions des mods dans le modèle. C'est un entier strictement croissant
qui décrit la configuration, pas la version de Waterline : changer un argument JVM l'incrémente
aussi. Mettre à jour `pack.notes`, que le joueur voit.

**2. Constituer le lot.** Les empreintes doivent décrire les fichiers que le launcher ira
réellement chercher — on part donc des sources canoniques, jamais d'une copie posée à la main.

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :forge:build

rm -rf /tmp/wl-stage && mkdir -p /tmp/wl-stage
cp forge/build/libs/waterline-forge-*.jar /tmp/wl-stage/
curl -sL -o /tmp/wl-stage/valkyrienskies-120-2.4.11.jar \
  "https://cdn.modrinth.com/data/V5ujR2yw/versions/pOkdwuUh/valkyrienskies-120-2.4.11.jar"
curl -sL -o /tmp/wl-stage/kotlinforforge-4.12.0-all.jar \
  "https://cdn.modrinth.com/data/ordsPcFz/versions/Zsh14XeQ/kotlinforforge-4.12.0-all.jar"
```

**3. Estampiller, puis signer.**

```bash
./gradlew :launcher:manifestTool --args="stamp secrets/manifest/manifest.json /tmp/wl-stage"
./gradlew :launcher:manifestTool --args="sign secrets/manifest/manifest.json ./secrets/manifest-key.priv secrets/manifest/manifest.json.sig"
```

**4. Prouver avant de publier.**

```bash
./gradlew :launcher:test --tests '*PublishedManifestTest*'
```

Ce test attrape les deux fautes classiques : un manifeste non estampillé — empreintes à zéro,
le launcher retéléchargerait tout à chaque lancement en silence — et un manifeste modifié après
signature, que tous les launcheurs refuseraient.

**5. Publier.**

```bash
scp /tmp/wl-stage/waterline-forge-*.jar \
    secrets/manifest/manifest.json secrets/manifest/manifest.json.sig \
    root@SERVEUR:/opt/waterline-files/
ssh root@SERVEUR 'chown -R minecraft:minecraft /opt/waterline-files'
```

Seul le jar Waterline est publié. Valkyrien Skies et Kotlin for Forge restent servis par
Modrinth : ne pas les redistribuer nous évite d'avoir à satisfaire la LGPL de VS2.

## Relier la fenêtre aux autres outils

Facultatif. Tant que ce champ manque, la fenêtre n'appelle rien et n'a que l'onglet « Jouer ».

```json
"links": {
  "harbour": "https://capitainerie.gabin-simond.fr",
  "pages": [{ "title": "Équipage", "url": "https://riseofisles.gabin-simond.fr/equipage" }]
}
```

- `harbour` : la capitainerie. La fenêtre en lit l'état du serveur, l'annonce et le journal.
- `pages` : des pages du site, une par onglet, affichées telles quelles. La fenêtre ajoute
  `dans=launcher` à l'adresse, pour que la page retire son en-tête. Un lien vers un autre site
  s'ouvre dans le navigateur.

**N'y mettre qu'une adresse déjà en ligne**, en `https`. Ajouter un onglet ne demande pas de nouveau
launcher : il suffit d'incrémenter `pack.version` et de signer.

## Publier une nouvelle version du launcher

Le launcher cherche la dernière version à chaque ouverture, la télécharge et s'ouvre avec. Il suffit de
l'annoncer dans le même manifeste, sous la même signature :

```json
"launcher": {
  "version": "0.9.0",
  "files": {
    "macos-x64": { "url": "https://pack.example.org/files/launcher-0.9.0-macos-x64.jar", "sha256": "…", "size": 0 },
    "windows-x64": { "url": "https://pack.example.org/files/launcher-0.9.0-windows-x64.jar", "sha256": "…", "size": 0 }
  }
}
```

1. Incrémenter `LauncherVersion.CURRENT`, puis construire chaque cible **avec l'adresse du pack** :
   `./gradlew :launcher-ui:jarUnique -Pcible=macos-x64 -PpackUrl=…`. Sans elle, la version posée ne saurait plus
   chercher la suivante.
2. Ranger les jars dans le lot sous le nom que donne leur `url`, puis estampiller, signer et publier, les jars avant le
   manifeste. `stamp` inscrit empreintes et tailles ; sans jar dans le lot, il garde celles d'avant. Inutile
   d'incrémenter `pack.version` si le pack ne change pas.
3. Garder ce bloc dans les packs suivants : sans lui, plus personne n'est mis à jour.

**Ne change pas ainsi** : l'application elle-même (`lancer.swift`, l'icône, le Java embarqué sous Windows). Il
faut alors réinstaller. Ni l'application ni l'installeur ne sont modifiés sur la machine du joueur : la nouvelle
version est posée dans le dossier du jeu, sous `launcher/version`. Une version qui ne s'ouvre pas deux fois de suite
est écartée, et l'application d'origine prend le relais jusqu'à la suivante. On ne revient pas à un numéro plus
petit : pour retirer une version, publier l'ancien code sous un numéro plus grand.

## Passer le serveur aux comptes maison

**Pas avant l'étape 3** (« Le compte maison », dans la spec de la capitainerie) : tant que le serveur interroge
Mojang, un joueur envoyé avec un compte maison est refusé.

Le même jour que le serveur, `"houseAccounts": true` dans `server`, avec `links.harbour` présent, et
`requiresLauncher` à la première version du launcher qui connaît ce champ : une plus ancienne l'ignore, et son
joueur serait refusé. Retirer le champ suffit à revenir en arrière.

## Comment les fichiers sont servis

En HTTPS, depuis `/opt/waterline-files`, à une adresse ouverte à la seule équipe de test.

## Relever les URL Modrinth d'une nouvelle version

Attention : Forge et Fabric publient le **même nom de fichier**. Se fier au nom donnerait une
chance sur deux d'installer la mauvaise version — il faut filtrer sur le chargeur.

```bash
curl -s "https://api.modrinth.com/v2/project/valkyrien-skies/version" | python3 -c "
import sys,json
for v in json.load(sys.stdin):
    if v['version_number'] == '1.20.1-forge-2.4.11':
        print(v['files'][0]['url'])"
```

## Si la clé privée est perdue ou divulguée

**Perdue** : produire une nouvelle paire, resigner, et réémettre tous les launcheurs déployés —
ils embarquent l'ancienne clé publique et refuseront le nouveau manifeste.

**Divulguée** : même chose, en urgence. Quiconque la détient peut faire installer n'importe quel
binaire aux joueurs.

```bash
./gradlew :launcher:manifestTool --args="keygen ./secrets"
cp secrets/manifest-key.pub launcher/src/main/resources/manifest-key.pub
```

La clé publique vit **dans les ressources du launcher**, pas à côté du manifeste : une clé
qu'on irait chercher dans un fichier voisin serait remplaçable par un attaquant, qui
substituerait alors clé et manifeste ensemble et la signature ne protégerait plus rien.
