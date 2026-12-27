# Launcher L2 — l'installation réelle

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Produire une installation Minecraft complète et jouable — jar, bibliothèques, natives, assets, Forge, mods, JRE — pilotée en ligne de commande, sans une ligne d'interface graphique.

**Architecture:** L1 a livré la logique qui décide ; L2 lui branche des octets. Le partage reste le même : tout ce qui se calcule descend dans des fonctions pures prouvées sous JUnit, et une couche mince fait les entrées-sorties, testée contre un serveur HTTP local du JDK. Le cœur intellectuel est la **fusion des profils** : le profil Forge déclare `inheritsFrom: 1.20.1` et il faut le combiner au profil vanilla — concaténer les bibliothèques, filtrer par règles de système, aplatir les arguments, remplacer la classe principale.

**Tech Stack:** Kotlin 1.9.22, Gradle 8.1.1, JDK 17, kotlinx.serialization, `java.net.http.HttpClient`, `com.sun.net.httpserver.HttpServer` pour les tests. Aucune dépendance nouvelle.

## Global Constraints

- Reprend les contraintes de L1 : Gradle 8.1.1, `JAVA_HOME=/usr/local/opt/openjdk@17`, package `fr.gabinsimond.waterline.launcher`
- **Aucun import d'interface graphique**, Compose compris (spec §4 bis). L2 se pilote en ligne de commande, et c'est ce qui garde le pari sur Compose peu coûteux à perdre
- **Aucun accès réseau dans les tests.** La couche réseau se teste contre `com.sun.net.httpserver.HttpServer`, fourni par le JDK
- Versions figées : Minecraft **1.20.1**, Forge **1.20.1-47.4.2**, assets index **5**
- Toute écriture est **atomique** : fichier temporaire, vérification d'empreinte, puis bascule
- Mojang publie des empreintes **SHA-1** pour ses propres fichiers ; le manifeste Waterline utilise SHA-256. Les deux coexistent, chacun sur son domaine
- Identifiants en anglais ; commentaires et commits en français

---

## Ce que l'installeur Forge fournit, et ce qu'il ne fournit pas

Vérifié en l'exécutant réellement, `java -jar forge-1.20.1-47.4.2-installer.jar --installClient <dir>` :

| Fourni | Absent |
|---|---|
| `versions/1.20.1/1.20.1.jar` — le jar client vanilla | Le profil vanilla `1.20.1.json` |
| `libraries/` — les 29 bibliothèques de Forge et les artefacts rustinés | Les 88 bibliothèques vanilla et les natives |
| `versions/1.20.1-forge-47.4.2/…json` — profil avec `inheritsFrom` | `assets/` — l'index et ses ~2 500 objets |

L'installeur exige un `launcher_profiles.json` présent dans le répertoire cible, même vide.
Sans lui il s'arrête. C'est le piège classique de l'installation sans interface.

---

## File Structure

| Fichier | Responsabilité | Pur |
|---|---|---|
| `launcher/…/mojang/MavenCoordinate.kt` | `groupe:artefact:version[:classifieur]` → chemin | ✅ |
| `launcher/…/mojang/Rules.kt` | Évaluation des règles `allow`/`disallow` par système | ✅ |
| `launcher/…/mojang/VersionProfile.kt` | Modèle du profil, aplatissement des arguments | ✅ |
| `launcher/…/mojang/ProfileMerger.kt` | Fusion `inheritsFrom` — le cœur | ✅ |
| `launcher/…/mojang/AssetIndex.kt` | Modèle de l'index et chemin des objets | ✅ |
| `launcher/…/net/Downloader.kt` | Téléchargement vérifié et atomique | réseau |
| `launcher/…/install/MojangInstaller.kt` | Profil, jar, bibliothèques, natives, assets | réseau |
| `launcher/…/install/ForgeInstaller.kt` | Pose de Forge par l'installeur officiel | réseau |
| `launcher/…/install/JavaRuntimeLocator.kt` | Détection d'un JRE 17 | ✅ |
| `launcher/…/install/InstallCli.kt` | Enchaîne tout et rend un `.minecraft` jouable | — |

---

### Task 1: `MavenCoordinate` — coordonnées vers chemin

Toutes les bibliothèques sont désignées par une coordonnée Maven et rangées selon un chemin
qui s'en déduit. La conversion est purement syntaxique, et elle est fausse dans les launcheurs
maison une fois sur deux à cause du classifieur.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/mojang/MavenCoordinate.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/mojang/MavenCoordinateTest.kt`

**Interfaces:**
- Produces: `object MavenCoordinate { fun toPath(coordinate: String): String }`

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows

class MavenCoordinateTest {

    @Test
    fun `converts a plain coordinate`() {
        assertEquals(
            "com/mojang/logging/1.1.1/logging-1.1.1.jar",
            MavenCoordinate.toPath("com.mojang:logging:1.1.1"))
    }

    @Test
    fun `converts the forge coordinate`() {
        assertEquals(
            "net/minecraftforge/forge/1.20.1-47.4.2/forge-1.20.1-47.4.2.jar",
            MavenCoordinate.toPath("net.minecraftforge:forge:1.20.1-47.4.2"))
    }

    @Test
    fun `appends the classifier before the extension`() {
        assertEquals(
            "org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1-natives-macos.jar",
            MavenCoordinate.toPath("org.lwjgl:lwjgl:3.3.1:natives-macos"))
    }

    @Test
    fun `honours an explicit extension`() {
        assertEquals(
            "net/minecraftforge/forge/1.20.1-47.4.2/forge-1.20.1-47.4.2-universal.zip",
            MavenCoordinate.toPath("net.minecraftforge:forge:1.20.1-47.4.2:universal@zip"))
    }

    @Test
    fun `rejects a coordinate that is not a coordinate`() {
        for (bad in listOf("", "a", "a:b", "a:b:c:d:e")) {
            assertThrows(IllegalArgumentException::class.java) { MavenCoordinate.toPath(bad) }
        }
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*MavenCoordinateTest*'`
Expected: FAIL — `MavenCoordinate` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

/**
 * Coordonnée Maven vers chemin de dépôt.
 *
 * Purement syntaxique, et pourtant la source d'erreur la plus banale d'un launcher maison : le
 * classifieur s'insère **avant** l'extension, pas après, et l'extension elle-même peut être
 * imposée par un suffixe `@zip`. Se tromper produit un fichier téléchargé au mauvais endroit,
 * donc un classpath incomplet, donc un plantage au démarrage sans rapport apparent.
 */
object MavenCoordinate {

    fun toPath(coordinate: String): String {
        val (body, extension) = coordinate.split('@', limit = 2)
            .let { it[0] to (it.getOrNull(1) ?: "jar") }

        val parts = body.split(':')
        require(parts.size in 3..4) { "coordonnée Maven invalide : « $coordinate »" }
        require(parts.all { it.isNotBlank() }) { "coordonnée Maven incomplète : « $coordinate »" }

        val (group, artifact, version) = parts
        val classifier = parts.getOrNull(3)?.let { "-$it" } ?: ""

        return "${group.replace('.', '/')}/$artifact/$version/$artifact-$version$classifier.$extension"
    }
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*MavenCoordinateTest*'`
Expected: PASS — 5 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): coordonnées Maven vers chemin de dépôt"
```

---

### Task 2: `Rules` — les règles de système

Mojang livre un seul profil pour tous les systèmes et distingue par des règles. Les évaluer de
travers installe les natives de Windows sur un Mac.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/mojang/Rules.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/mojang/RulesTest.kt`

**Interfaces:**
- Produces:
  - `enum class Os { WINDOWS, MACOS, LINUX }`
  - `data class Platform(os: Os, arch: String)` avec `companion object { fun current(): Platform }`
  - `@Serializable data class Rule(action: String, os: OsRule? = null, features: Map<String, Boolean>? = null)`
  - `@Serializable data class OsRule(name: String? = null, arch: String? = null, version: String? = null)`
  - `fun List<Rule>?.allows(platform: Platform): Boolean` — absence de règle vaut autorisation

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class RulesTest {

    private val mac = Platform(Os.MACOS, "aarch64")
    private val windows = Platform(Os.WINDOWS, "x86_64")
    private val linux = Platform(Os.LINUX, "x86_64")

    @Test
    fun `no rule at all means allowed`() {
        assertTrue(null.allows(mac))
        assertTrue(emptyList<Rule>().allows(mac))
    }

    @Test
    fun `an allow rule for macos excludes the others`() {
        val rules = listOf(Rule("allow", OsRule(name = "osx")))
        assertTrue(rules.allows(mac))
        assertFalse(rules.allows(windows))
        assertFalse(rules.allows(linux))
    }

    @Test
    fun `a disallow rule removes only its target`() {
        val rules = listOf(Rule("allow"), Rule("disallow", OsRule(name = "osx")))
        assertFalse(rules.allows(mac))
        assertTrue(rules.allows(windows))
    }

    @Test
    fun `an architecture rule discriminates`() {
        val rules = listOf(Rule("allow", OsRule(arch = "x86")))
        assertFalse(rules.allows(windows))
        assertTrue(rules.allows(Platform(Os.WINDOWS, "x86")))
    }

    @Test
    fun `the last matching rule wins`() {
        val rules = listOf(Rule("allow"), Rule("disallow"), Rule("allow"))
        assertTrue(rules.allows(mac))
    }

    @Test
    fun `a feature rule is never satisfied since we support no feature`() {
        val rules = listOf(Rule("allow", features = mapOf("is_demo_user" to true)))
        assertFalse(rules.allows(mac),
            "aucune fonctionnalité optionnelle n'est activée : démo, écran partagé, résolution")
    }

    @Test
    fun `mojang os names map to our enum`() {
        assertEquals(Os.MACOS, Os.fromMojang("osx"))
        assertEquals(Os.WINDOWS, Os.fromMojang("windows"))
        assertEquals(Os.LINUX, Os.fromMojang("linux"))
    }

    @Test
    fun `the current platform is one we support`() {
        val platform = Platform.current()
        assertTrue(platform.os in Os.entries)
        assertTrue(platform.arch.isNotBlank())
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*RulesTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.Serializable

enum class Os {
    WINDOWS, MACOS, LINUX;

    companion object {
        fun fromMojang(name: String): Os? = when (name) {
            "windows" -> WINDOWS
            "osx" -> MACOS
            "linux" -> LINUX
            else -> null
        }

        fun current(): Os {
            val name = System.getProperty("os.name").lowercase()
            return when {
                name.contains("win") -> WINDOWS
                name.contains("mac") || name.contains("darwin") -> MACOS
                else -> LINUX
            }
        }
    }
}

data class Platform(val os: Os, val arch: String) {
    companion object {
        fun current(): Platform = Platform(Os.current(), System.getProperty("os.arch"))
    }
}

@Serializable
data class OsRule(
    val name: String? = null,
    val arch: String? = null,
    val version: String? = null,
)

@Serializable
data class Rule(
    val action: String,
    val os: OsRule? = null,
    val features: Map<String, Boolean>? = null,
)

/**
 * Décide si une bibliothèque ou un argument s'applique à cette machine.
 *
 * Mojang publie un profil unique pour tous les systèmes et distingue par ces règles. Les
 * évaluer de travers installe les natives de Windows sur un Mac — panne spectaculaire et
 * pourtant discrète, puisque le téléchargement, lui, réussit.
 *
 * Deux points comptent. **La dernière règle qui correspond l'emporte**, ce qui permet le motif
 * courant « tout autoriser, puis interdire macOS ». Et **une règle portant sur une
 * fonctionnalité n'est jamais satisfaite** : mode démo, écran partagé, résolution personnalisée
 * sont hors périmètre, donc les arguments qui en dépendent ne doivent pas entrer dans la ligne
 * de commande.
 */
fun List<Rule>?.allows(platform: Platform): Boolean {
    if (this.isNullOrEmpty()) {
        return true
    }
    var allowed = false
    for (rule in this) {
        if (!rule.matches(platform)) {
            continue
        }
        allowed = rule.action == "allow"
    }
    return allowed
}

private fun Rule.matches(platform: Platform): Boolean {
    if (features != null && features.isNotEmpty()) {
        return false
    }
    val target = os ?: return true
    target.name?.let { if (Os.fromMojang(it) != platform.os) return false }
    target.arch?.let { if (it != platform.arch) return false }
    target.version?.let {
        if (!Regex(it).containsMatchIn(System.getProperty("os.version") ?: "")) return false
    }
    return true
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*RulesTest*'`
Expected: PASS — 8 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): évaluation des règles de système de Mojang"
```

---

### Task 3: `VersionProfile` — modèle et aplatissement des arguments

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/mojang/VersionProfile.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/mojang/VersionProfileTest.kt`

**Interfaces:**
- Consumes: `Rules`, `MavenCoordinate`
- Produces:
  - `@Serializable data class VersionProfile(id, inheritsFrom, mainClass, assetIndex, downloads, libraries, arguments)`
  - `@Serializable data class Library(name, downloads, rules, natives)`
  - `object VersionProfileReader { fun read(bytes: ByteArray): VersionProfile }`
  - `fun VersionProfile.flattenJvmArgs(platform: Platform): List<String>` et `flattenGameArgs`
  - `fun VersionProfile.librariesFor(platform: Platform): List<Library>`

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class VersionProfileTest {

    private val mac = Platform(Os.MACOS, "aarch64")
    private val windows = Platform(Os.WINDOWS, "x86_64")

    private val json = """
        {
          "id": "1.20.1",
          "mainClass": "net.minecraft.client.main.Main",
          "assetIndex": { "id": "5", "url": "https://x/5.json", "sha1": "aa", "size": 10,
                          "totalSize": 100 },
          "downloads": { "client": { "url": "https://x/client.jar", "sha1": "bb", "size": 20 } },
          "libraries": [
            { "name": "com.mojang:logging:1.1.1",
              "downloads": { "artifact": { "path": "com/mojang/logging/1.1.1/logging-1.1.1.jar",
                                           "url": "https://x/logging.jar", "sha1": "cc", "size": 5 } } },
            { "name": "ca.weblite:java-objc-bridge:1.1",
              "rules": [ { "action": "allow", "os": { "name": "osx" } } ],
              "downloads": { "artifact": { "path": "ca/weblite/x.jar", "url": "https://x/objc.jar",
                                           "sha1": "dd", "size": 6 } } }
          ],
          "arguments": {
            "jvm": [ "-Dfoo=bar",
                     { "rules": [ { "action": "allow", "os": { "name": "osx" } } ],
                       "value": ["-XstartOnFirstThread"] } ],
            "game": [ "--username", "${'$'}{auth_player_name}",
                      { "rules": [ { "action": "allow", "features": { "is_demo_user": true } } ],
                        "value": "--demo" } ]
          }
        }
    """.trimIndent().toByteArray()

    @Test
    fun `reads the essentials`() {
        val p = VersionProfileReader.read(json)
        assertEquals("1.20.1", p.id)
        assertEquals("net.minecraft.client.main.Main", p.mainClass)
        assertEquals("5", p.assetIndex!!.id)
        assertEquals("https://x/client.jar", p.downloads!!.client!!.url)
        assertEquals(2, p.libraries.size)
    }

    @Test
    fun `filters libraries by platform`() {
        val p = VersionProfileReader.read(json)
        assertEquals(2, p.librariesFor(mac).size)
        assertEquals(1, p.librariesFor(windows).size, "le pont objc est propre à macOS")
    }

    @Test
    fun `flattens plain and conditional jvm arguments`() {
        val p = VersionProfileReader.read(json)
        assertEquals(listOf("-Dfoo=bar", "-XstartOnFirstThread"), p.flattenJvmArgs(mac))
        assertEquals(listOf("-Dfoo=bar"), p.flattenJvmArgs(windows))
    }

    @Test
    fun `drops arguments gated behind a feature we do not support`() {
        val p = VersionProfileReader.read(json)
        val args = p.flattenGameArgs(mac)
        assertEquals(listOf("--username", "\${auth_player_name}"), args)
        assertFalse(args.contains("--demo"), "le mode démo n'est pas du périmètre")
    }

    @Test
    fun `a profile without arguments flattens to nothing`() {
        val bare = """{ "id": "x", "mainClass": "M", "libraries": [] }""".toByteArray()
        val p = VersionProfileReader.read(bare)
        assertTrue(p.flattenJvmArgs(mac).isEmpty())
        assertTrue(p.flattenGameArgs(mac).isEmpty())
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*VersionProfileTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class Download(
    val url: String,
    val sha1: String = "",
    val size: Long = 0,
    val path: String = "",
)

@Serializable
data class LibraryDownloads(
    val artifact: Download? = null,
    val classifiers: Map<String, Download> = emptyMap(),
)

@Serializable
data class Library(
    val name: String,
    val downloads: LibraryDownloads? = null,
    val rules: List<Rule>? = null,
    val natives: Map<String, String> = emptyMap(),
)

@Serializable
data class AssetIndexRef(
    val id: String,
    val url: String,
    val sha1: String = "",
    val size: Long = 0,
    val totalSize: Long = 0,
)

@Serializable
data class ClientDownloads(val client: Download? = null)

/**
 * Profil de version Mojang ou Forge.
 *
 * Les arguments ne sont pas une simple liste de chaînes : chaque entrée est soit une chaîne,
 * soit un objet `{ rules, value }` où `value` est une chaîne ou un tableau. C'est cette forme
 * hybride que [flattenJvmArgs] aplatit, en écartant au passage tout ce qui dépend d'une
 * fonctionnalité que nous n'activons pas.
 */
@Serializable
data class VersionProfile(
    val id: String,
    val inheritsFrom: String? = null,
    val mainClass: String,
    val assetIndex: AssetIndexRef? = null,
    val assets: String? = null,
    val downloads: ClientDownloads? = null,
    val libraries: List<Library> = emptyList(),
    val arguments: JsonObject? = null,
)

object VersionProfileReader {

    private val json = Json { ignoreUnknownKeys = true }

    fun read(bytes: ByteArray): VersionProfile =
        json.decodeFromString(VersionProfile.serializer(), String(bytes, Charsets.UTF_8))

    internal val codec = json
}

fun VersionProfile.librariesFor(platform: Platform): List<Library> =
    libraries.filter { it.rules.allows(platform) }

fun VersionProfile.flattenJvmArgs(platform: Platform): List<String> =
    flattenArgs("jvm", platform)

fun VersionProfile.flattenGameArgs(platform: Platform): List<String> =
    flattenArgs("game", platform)

private fun VersionProfile.flattenArgs(key: String, platform: Platform): List<String> {
    val array = arguments?.get(key) as? JsonArray ?: return emptyList()
    val out = mutableListOf<String>()
    for (element in array) {
        when (element) {
            is JsonPrimitive -> out += element.content
            is JsonObject -> {
                val rules = element["rules"]?.let {
                    VersionProfileReader.codec.decodeFromJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(Rule.serializer()), it)
                }
                if (rules.allows(platform)) {
                    out += element["value"].asStrings()
                }
            }
            else -> Unit
        }
    }
    return out
}

private fun JsonElement?.asStrings(): List<String> = when (this) {
    null -> emptyList()
    is JsonPrimitive -> listOf(content)
    is JsonArray -> map { it.jsonPrimitive.content }
    else -> emptyList()
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*VersionProfileTest*'`
Expected: PASS — 5 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): profil de version Mojang et aplatissement des arguments"
```

---

### Task 4: `ProfileMerger` — la fusion `inheritsFrom`

Le cœur de L2. Forge ne publie pas un profil complet : il déclare `inheritsFrom: 1.20.1` et ne
décrit que ses différences. Fusionner de travers donne un classpath incomplet et un plantage au
démarrage sans rapport apparent avec la cause.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/mojang/ProfileMerger.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/mojang/ProfileMergerTest.kt`

**Interfaces:**
- Consumes: `VersionProfile`
- Produces: `object ProfileMerger { fun merge(parent: VersionProfile, child: VersionProfile): VersionProfile }`

**Règles de fusion, à respecter exactement :** l'identité et la classe principale viennent de
l'enfant ; les bibliothèques de l'enfant passent **avant** celles du parent, car Forge remplace
des classes vanilla et doit gagner sur le classpath ; l'index d'assets et les téléchargements
viennent du parent si l'enfant n'en déclare pas ; les arguments sont concaténés, parent d'abord.

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue

class ProfileMergerTest {

    private val platform = Platform(Os.LINUX, "x86_64")

    private fun read(json: String) = VersionProfileReader.read(json.trimIndent().toByteArray())

    private val parent = read("""
        {
          "id": "1.20.1",
          "mainClass": "net.minecraft.client.main.Main",
          "assetIndex": { "id": "5", "url": "https://x/5.json", "sha1": "aa", "size": 1,
                          "totalSize": 2 },
          "downloads": { "client": { "url": "https://x/client.jar", "sha1": "bb", "size": 3 } },
          "libraries": [ { "name": "vanilla:lib:1" } ],
          "arguments": { "jvm": ["-Dvanilla=1"], "game": ["--username", "x"] }
        }
    """)

    private val child = read("""
        {
          "id": "1.20.1-forge-47.4.2",
          "inheritsFrom": "1.20.1",
          "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
          "libraries": [ { "name": "forge:lib:1" } ],
          "arguments": { "jvm": ["-Dforge=1"], "game": ["--launchTarget", "forgeclient"] }
        }
    """)

    @Test
    fun `identity and main class come from the child`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals("1.20.1-forge-47.4.2", merged.id)
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", merged.mainClass)
    }

    @Test
    fun `forge libraries come first so they win on the classpath`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals(listOf("forge:lib:1", "vanilla:lib:1"), merged.libraries.map { it.name })
    }

    @Test
    fun `the asset index and client download are inherited`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals("5", merged.assetIndex!!.id)
        assertEquals("https://x/client.jar", merged.downloads!!.client!!.url)
    }

    @Test
    fun `arguments are concatenated with the parent first`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals(listOf("-Dvanilla=1", "-Dforge=1"), merged.flattenJvmArgs(platform))
        assertEquals(
            listOf("--username", "x", "--launchTarget", "forgeclient"),
            merged.flattenGameArgs(platform))
    }

    @Test
    fun `the merged profile no longer inherits`() {
        assertNull(ProfileMerger.merge(parent, child).inheritsFrom)
    }

    @Test
    fun `a child that declares its own asset index keeps it`() {
        val own = read("""
            { "id": "c", "inheritsFrom": "1.20.1", "mainClass": "M",
              "assetIndex": { "id": "9", "url": "https://y/9.json", "sha1": "zz", "size": 1,
                              "totalSize": 2 } }
        """)
        assertEquals("9", ProfileMerger.merge(parent, own).assetIndex!!.id)
    }

    @Test
    fun `merging is enough to launch - nothing essential stays null`() {
        val merged = ProfileMerger.merge(parent, child)
        assertTrue(merged.libraries.isNotEmpty())
        assertTrue(merged.mainClass.isNotBlank())
        assertTrue(merged.assetIndex != null && merged.downloads?.client != null)
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*ProfileMergerTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Combine un profil enfant à son parent, selon `inheritsFrom`.
 *
 * Forge ne publie pas un profil complet : il déclare hériter de `1.20.1` et ne décrit que ses
 * différences — sa classe principale, ses bibliothèques, ses arguments. Sans fusion, il manque
 * le jar client, l'index d'assets et les 88 bibliothèques vanilla.
 *
 * **L'ordre des bibliothèques n'est pas cosmétique.** Forge remplace des classes de Minecraft ;
 * si les bibliothèques vanilla passaient devant sur le classpath, la JVM chargerait les
 * originales et le jeu planterait à l'initialisation, sans rien qui désigne la cause. Les
 * bibliothèques de l'enfant passent donc en premier.
 */
object ProfileMerger {

    fun merge(parent: VersionProfile, child: VersionProfile): VersionProfile =
        child.copy(
            inheritsFrom = null,
            assetIndex = child.assetIndex ?: parent.assetIndex,
            assets = child.assets ?: parent.assets,
            downloads = child.downloads ?: parent.downloads,
            libraries = child.libraries + parent.libraries,
            arguments = mergeArguments(parent.arguments, child.arguments),
        )

    /** Concaténation parent puis enfant, clé par clé. */
    private fun mergeArguments(parent: JsonObject?, child: JsonObject?): JsonObject? {
        if (parent == null) return child
        if (child == null) return parent

        val keys = parent.keys + child.keys
        return JsonObject(keys.associateWith { key ->
            JsonArray(
                (parent[key] as? JsonArray ?: JsonArray(emptyList())) +
                    (child[key] as? JsonArray ?: JsonArray(emptyList())))
        })
    }
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*ProfileMergerTest*'`
Expected: PASS — 7 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): fusion des profils Forge et vanilla par inheritsFrom"
```

---

### Task 5: `AssetIndex` — l'index des ressources

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/mojang/AssetIndex.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/mojang/AssetIndexTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class AssetObject(hash: String, size: Long)`
  - `@Serializable data class AssetIndex(objects: Map<String, AssetObject>)`
  - `fun AssetObject.relativePath(): String` — `<deux premiers caractères>/<hash>`
  - `fun AssetObject.url(): String`
  - `object AssetIndexReader { fun read(bytes: ByteArray): AssetIndex }`

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class AssetIndexTest {

    private val json = """
        { "objects": {
            "icons/icon_16x16.png": { "hash": "bdf48ef6b5d0d23bbb02e17d04865216179f510a", "size": 3665 },
            "minecraft/sounds/ambient/cave/cave1.ogg": { "hash": "ab", "size": 10 }
        } }
    """.trimIndent().toByteArray()

    @Test
    fun `reads every object`() {
        val index = AssetIndexReader.read(json)
        assertEquals(2, index.objects.size)
        assertEquals(3665L, index.objects["icons/icon_16x16.png"]!!.size)
    }

    @Test
    fun `the path is the first two characters then the full hash`() {
        val obj = AssetIndexReader.read(json).objects["icons/icon_16x16.png"]!!
        assertEquals("bd/bdf48ef6b5d0d23bbb02e17d04865216179f510a", obj.relativePath())
    }

    @Test
    fun `the url is built on the resources host`() {
        val obj = AssetIndexReader.read(json).objects["icons/icon_16x16.png"]!!
        assertEquals(
            "https://resources.download.minecraft.net/bd/bdf48ef6b5d0d23bbb02e17d04865216179f510a",
            obj.url())
    }

    @Test
    fun `rejects a hash too short to split`() {
        assertThrows(IllegalArgumentException::class.java) { AssetObject("a", 1).relativePath() }
    }

    @Test
    fun `an empty index is legal`() {
        assertTrue(AssetIndexReader.read("""{ "objects": {} }""".toByteArray()).objects.isEmpty())
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*AssetIndexTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AssetObject(val hash: String, val size: Long)

@Serializable
data class AssetIndex(val objects: Map<String, AssetObject> = emptyMap())

/**
 * Chemin d'un objet dans `assets/objects`.
 *
 * Mojang range ses ressources par empreinte, réparties dans 256 sous-répertoires nommés d'après
 * les deux premiers caractères. Le nom logique — `icons/icon_16x16.png` — ne sert qu'à l'index :
 * sur le disque, seul le hachage compte.
 */
fun AssetObject.relativePath(): String {
    require(hash.length >= 2) { "empreinte d'objet trop courte : « $hash »" }
    return "${hash.take(2)}/$hash"
}

fun AssetObject.url(): String = "https://resources.download.minecraft.net/${relativePath()}"

object AssetIndexReader {
    private val json = Json { ignoreUnknownKeys = true }
    fun read(bytes: ByteArray): AssetIndex =
        json.decodeFromString(AssetIndex.serializer(), String(bytes, Charsets.UTF_8))
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*AssetIndexTest*'`
Expected: PASS — 5 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): index des ressources et chemin des objets"
```

---

### Task 6: `Downloader` — télécharger, vérifier, basculer

Premier code réseau du projet. Il est testé contre un serveur HTTP local du JDK, sans dépendance
ni accès à internet.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/net/Downloader.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/net/DownloaderTest.kt`

**Interfaces:**
- Produces:
  - `class Downloader(client: HttpClient = HttpClient.newHttpClient())`
  - `fun fetch(url: String): ByteArray`
  - `fun download(url: String, target: Path, expectedSha1: String? = null, expectedSha256: String? = null)`
  - `class DownloadException(message: String) : Exception(message)`
  - Un fichier déjà présent et conforme n'est pas retéléchargé

- [x] **Step 1: Écrire les tests qui échouent**

```kotlin
package fr.gabinsimond.waterline.launcher.net

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class DownloaderTest {

    private lateinit var server: HttpServer
    private lateinit var base: String
    private var hits = 0

    private val payload = "contenu du fichier".toByteArray()

    private fun sha1(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    @BeforeEach
    fun start() {
        hits = 0
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ok") { ex ->
            hits++
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/missing") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `fetches bytes`() {
        assertArrayEquals(payload, Downloader().fetch("$base/ok"))
    }

    @Test
    fun `downloads to a file`(@TempDir dir: Path) {
        val target = dir.resolve("a").resolve("b.bin")
        Downloader().download("$base/ok", target)
        assertArrayEquals(payload, Files.readAllBytes(target))
    }

    @Test
    fun `verifies the sha1 when given`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        Downloader().download("$base/ok", target, expectedSha1 = sha1(payload))
        assertTrue(Files.exists(target))
    }

    @Test
    fun `refuses a file whose digest is wrong and leaves nothing behind`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        assertThrows(DownloadException::class.java) {
            Downloader().download("$base/ok", target, expectedSha1 = "0".repeat(40))
        }
        assertTrue(Files.notExists(target), "aucun fichier à moitié écrit ne doit subsister")
    }

    @Test
    fun `reports a http error`(@TempDir dir: Path) {
        val e = assertThrows(DownloadException::class.java) {
            Downloader().download("$base/missing", dir.resolve("x.bin"))
        }
        assertTrue(e.message!!.contains("404"))
    }

    @Test
    fun `does not refetch a file already conforming`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        val downloader = Downloader()
        downloader.download("$base/ok", target, expectedSha1 = sha1(payload))
        downloader.download("$base/ok", target, expectedSha1 = sha1(payload))
        assertEquals(1, hits, "le second appel doit se contenter du fichier présent")
    }

    @Test
    fun `refetches a file present but corrupt`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        Files.createDirectories(dir)
        Files.write(target, "abîmé".toByteArray())

        Downloader().download("$base/ok", target, expectedSha1 = sha1(payload))

        assertArrayEquals(payload, Files.readAllBytes(target))
        assertEquals(1, hits)
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*DownloaderTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.net

import fr.gabinsimond.waterline.launcher.verify.Digest
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration

class DownloadException(message: String) : Exception(message)

/**
 * Téléchargement vérifié et atomique.
 *
 * Deux propriétés portent tout le reste. **Rien n'atterrit à sa place définitive avant d'avoir
 * été vérifié** : on écrit à côté, on contrôle l'empreinte, puis on bascule. Une coupure au
 * mauvais moment laisse donc l'état précédent intact plutôt qu'un fichier tronqué qui porte le
 * bon nom — panne qui se manifesterait bien plus tard, au démarrage du jeu, sans rien qui
 * désigne la cause.
 *
 * **Et un fichier déjà conforme n'est pas retéléchargé.** Sur une installation de 500 Mo
 * d'assets, c'est la différence entre un lancement instantané et dix minutes d'attente à chaque
 * fois.
 *
 * Mojang publie du SHA-1 pour ses fichiers, le manifeste Waterline du SHA-256 : les deux sont
 * acceptés, chacun sur son domaine.
 */
class Downloader(
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build(),
) {

    fun fetch(url: String): ByteArray {
        val response = try {
            client.send(request(url), HttpResponse.BodyHandlers.ofByteArray())
        } catch (e: Exception) {
            throw DownloadException("échec de $url : ${e.message}")
        }
        if (response.statusCode() !in 200..299) {
            throw DownloadException("$url a répondu ${response.statusCode()}")
        }
        return response.body()
    }

    fun download(
        url: String,
        target: Path,
        expectedSha1: String? = null,
        expectedSha256: String? = null,
    ) {
        if (conforms(target, expectedSha1, expectedSha256)) {
            return
        }

        val bytes = fetch(url)
        check(bytes, url, expectedSha1, expectedSha256)

        target.parent?.let { Files.createDirectories(it) }
        val temp = Files.createTempFile(target.parent, ".dl-", ".part")
        try {
            Files.write(temp, bytes)
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            Files.deleteIfExists(temp)
            throw DownloadException("écriture impossible dans $target : ${e.message}")
        }
    }

    private fun conforms(target: Path, sha1: String?, sha256: String?): Boolean {
        if (!Files.isRegularFile(target)) {
            return false
        }
        val bytes = Files.readAllBytes(target)
        return try {
            check(bytes, target.toString(), sha1, sha256)
            true
        } catch (e: DownloadException) {
            false
        }
    }

    private fun check(bytes: ByteArray, source: String, sha1: String?, sha256: String?) {
        sha1?.let {
            val actual = MessageDigest.getInstance("SHA-1").digest(bytes)
                .joinToString("") { b -> "%02x".format(b) }
            if (!actual.equals(it, ignoreCase = true)) {
                throw DownloadException("empreinte SHA-1 inattendue pour $source")
            }
        }
        sha256?.let {
            if (!Digest.sha256(bytes).equals(it, ignoreCase = true)) {
                throw DownloadException("empreinte SHA-256 inattendue pour $source")
            }
        }
    }

    private fun request(url: String) = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMinutes(10))
        .GET()
        .build()
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*DownloaderTest*'`
Expected: PASS — 7 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): téléchargement vérifié, atomique et paresseux"
```

---

### Task 7: `MojangInstaller` — jar, bibliothèques, natives, assets

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/install/MojangInstaller.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/install/MojangInstallerTest.kt`

**Interfaces:**
- Consumes: `Downloader`, `VersionProfile`, `AssetIndex`, `Rules`
- Produces:
  - `class MojangInstaller(root: Path, downloader: Downloader, platform: Platform)`
  - `fun resolveProfileUrl(versionId: String): String` et `fun readProfile(url: String): VersionProfile`
  - `fun installClient(profile: VersionProfile)`
  - `fun installLibraries(profile: VersionProfile): List<Path>` — rend le classpath
  - `fun installNatives(profile: VersionProfile): Path`
  - `fun installAssets(profile: VersionProfile, onProgress: (Int, Int) -> Unit = { _, _ -> })`
  - `const val VERSION_MANIFEST = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"`

- [x] **Step 1: Écrire les tests qui échouent**

Les tests servent un faux manifeste, un faux profil et un faux index depuis un `HttpServer`
local, avec des URL pointant vers ce serveur. Reprendre le squelette `HttpServer` de la tâche 6.

```kotlin
package fr.gabinsimond.waterline.launcher.install

import com.sun.net.httpserver.HttpServer
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class MojangInstallerTest {

    private lateinit var server: HttpServer
    private lateinit var base: String

    private val clientJar = "faux jar client".toByteArray()
    private val libJar = "fausse bibliotheque".toByteArray()
    private val assetBytes = "faux asset".toByteArray()

    private fun sha1(b: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private fun serve(path: String, body: ByteArray) {
        server.createContext(path) { ex ->
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
    }

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        base = "http://127.0.0.1:${server.address.port}"

        serve("/client.jar", clientJar)
        serve("/lib.jar", libJar)
        serve("/asset", assetBytes)
        serve("/index.json", """
            { "objects": { "icons/a.png": { "hash": "${sha1(assetBytes)}", "size": ${assetBytes.size} } } }
        """.trimIndent().toByteArray())
        serve("/profile.json", """
            {
              "id": "1.20.1",
              "mainClass": "net.minecraft.client.main.Main",
              "assetIndex": { "id": "5", "url": "$base/index.json", "sha1": "", "size": 1,
                              "totalSize": 1 },
              "downloads": { "client": { "url": "$base/client.jar", "sha1": "${sha1(clientJar)}",
                                         "size": ${clientJar.size} } },
              "libraries": [
                { "name": "a.b:c:1",
                  "downloads": { "artifact": { "path": "a/b/c/1/c-1.jar", "url": "$base/lib.jar",
                                               "sha1": "${sha1(libJar)}", "size": ${libJar.size} } } },
                { "name": "d.e:f:1",
                  "rules": [ { "action": "allow", "os": { "name": "windows" } } ],
                  "downloads": { "artifact": { "path": "d/e/f/1/f-1.jar", "url": "$base/lib.jar",
                                               "sha1": "${sha1(libJar)}", "size": ${libJar.size} } } }
              ]
            }
        """.trimIndent().toByteArray())
    }

    @AfterEach
    fun stop() = server.stop(0)

    private fun installer(root: Path) =
        MojangInstaller(root, Downloader(), Platform(Os.MACOS, "aarch64"))

    @Test
    fun `installs the client jar under its version`(@TempDir root: Path) {
        val installer = installer(root)
        val profile = installer.readProfile("$base/profile.json")
        installer.installClient(profile)
        assertTrue(Files.isRegularFile(root.resolve("versions/1.20.1/1.20.1.jar")))
    }

    @Test
    fun `installs only the libraries allowed on this platform`(@TempDir root: Path) {
        val installer = installer(root)
        val classpath = installer.installLibraries(installer.readProfile("$base/profile.json"))

        assertEquals(1, classpath.size, "la bibliothèque Windows ne doit pas être posée")
        assertTrue(Files.isRegularFile(root.resolve("libraries/a/b/c/1/c-1.jar")))
        assertTrue(Files.notExists(root.resolve("libraries/d/e/f/1/f-1.jar")))
    }

    @Test
    fun `installs assets by hash and reports progress`(@TempDir root: Path) {
        val installer = installer(root)
        var seen = 0
        installer.installAssets(installer.readProfile("$base/profile.json")) { done, _ -> seen = done }

        val hash = sha1(assetBytes)
        assertTrue(Files.isRegularFile(
            root.resolve("assets/objects/${hash.take(2)}/$hash")))
        assertTrue(Files.isRegularFile(root.resolve("assets/indexes/5.json")))
        assertEquals(1, seen)
    }

    @Test
    fun `a second install downloads nothing more`(@TempDir root: Path) {
        val installer = installer(root)
        val profile = installer.readProfile("$base/profile.json")
        installer.installClient(profile)
        val before = Files.getLastModifiedTime(root.resolve("versions/1.20.1/1.20.1.jar"))
        installer.installClient(profile)
        assertEquals(before, Files.getLastModifiedTime(root.resolve("versions/1.20.1/1.20.1.jar")))
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*MojangInstallerTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.mojang.AssetIndexReader
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.mojang.VersionProfile
import fr.gabinsimond.waterline.launcher.mojang.VersionProfileReader
import fr.gabinsimond.waterline.launcher.mojang.librariesFor
import fr.gabinsimond.waterline.launcher.mojang.relativePath
import fr.gabinsimond.waterline.launcher.mojang.url
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pose tout ce que Mojang fournit : le profil, le jar client, les bibliothèques, les natives et
 * les assets.
 *
 * L'installeur de Forge ne s'occupe d'aucun de ces éléments sauf le jar client — c'est vérifié,
 * pas supposé. Sans cette classe, il manquerait 88 bibliothèques et environ 500 Mo de
 * ressources, et le jeu s'arrêterait au premier écran.
 */
class MojangInstaller(
    private val root: Path,
    private val downloader: Downloader,
    private val platform: Platform,
) {

    companion object {
        const val VERSION_MANIFEST =
            "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Résout l'URL du profil d'une version depuis le manifeste public de Mojang. */
    fun resolveProfileUrl(versionId: String): String {
        val manifest = json.parseToJsonElement(String(downloader.fetch(VERSION_MANIFEST)))
        val entry = manifest.jsonObject["versions"]!!.jsonArray
            .firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.content == versionId }
            ?: throw DownloadException("version $versionId absente du manifeste Mojang")
        return entry.jsonObject["url"]!!.jsonPrimitive.content
    }

    fun readProfile(url: String): VersionProfile =
        VersionProfileReader.read(downloader.fetch(url))

    fun installClient(profile: VersionProfile) {
        val client = profile.downloads?.client ?: return
        downloader.download(
            client.url,
            root.resolve("versions/${profile.id}/${profile.id}.jar"),
            expectedSha1 = client.sha1.ifBlank { null })
    }

    /** Pose les bibliothèques autorisées ici et rend le classpath, dans l'ordre du profil. */
    fun installLibraries(profile: VersionProfile): List<Path> =
        profile.librariesFor(platform).mapNotNull { library ->
            val artifact = library.downloads?.artifact ?: return@mapNotNull null
            val target = root.resolve("libraries").resolve(artifact.path)
            downloader.download(artifact.url, target, expectedSha1 = artifact.sha1.ifBlank { null })
            target
        }

    /**
     * Pose et déballe les natives — les bibliothèques compilées propres au système, que la JVM
     * charge depuis un répertoire et non depuis le classpath.
     */
    fun installNatives(profile: VersionProfile): Path {
        val nativesDir = root.resolve("natives/${profile.id}")
        Files.createDirectories(nativesDir)

        for (library in profile.librariesFor(platform)) {
            for ((classifier, download) in library.downloads?.classifiers.orEmpty()) {
                if (!classifier.contains("natives")) {
                    continue
                }
                if (!classifier.contains(platform.os.name.lowercase().take(3))) {
                    continue
                }
                val archive = root.resolve("libraries").resolve(download.path)
                downloader.download(
                    download.url, archive, expectedSha1 = download.sha1.ifBlank { null })
                Unzip.into(archive, nativesDir)
            }
        }
        return nativesDir
    }

    fun installAssets(profile: VersionProfile, onProgress: (Int, Int) -> Unit = { _, _ -> }) {
        val ref = profile.assetIndex ?: return

        val indexFile = root.resolve("assets/indexes/${ref.id}.json")
        downloader.download(ref.url, indexFile, expectedSha1 = ref.sha1.ifBlank { null })

        val index = AssetIndexReader.read(Files.readAllBytes(indexFile))
        val total = index.objects.size
        var done = 0
        for (obj in index.objects.values) {
            downloader.download(
                obj.url(),
                root.resolve("assets/objects").resolve(obj.relativePath()),
                expectedSha1 = obj.hash)
            done++
            onProgress(done, total)
        }
    }
}
```

Et l'utilitaire de déballage, `launcher/…/install/Unzip.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.install

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream

/**
 * Déballe une archive dans un répertoire.
 *
 * Les entrées sont contrôlées avant écriture : une archive dont une entrée s'appelle
 * `../../.bashrc` écrirait hors du répertoire cible. C'est la même faille que celle du nom de
 * fichier du manifeste, sous un autre déguisement, et elle porte un nom — « zip slip ».
 */
object Unzip {

    fun into(archive: Path, targetDir: Path) {
        Files.createDirectories(targetDir)
        val root = targetDir.toAbsolutePath().normalize()

        ZipInputStream(Files.newInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || entry.name.startsWith("META-INF/")) {
                    continue
                }
                val destination = root.resolve(entry.name).normalize()
                require(destination.startsWith(root)) {
                    "entrée d'archive hors du répertoire cible : « ${entry.name} »"
                }
                destination.parent?.let { Files.createDirectories(it) }
                Files.copy(zip, destination, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*MojangInstallerTest*'`
Expected: PASS — 4 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): pose du jar client, des bibliothèques, des natives et des assets"
```

---

### Task 8: `ForgeInstaller` — déléguer à l'installeur officiel

Reproduire ce que fait l'installeur de Forge depuis 1.17 — jarsplitter, binarypatcher,
ForgeAutoRenamingTool — représenterait des semaines et casserait à chaque version. On l'exécute.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/install/ForgeInstaller.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/install/ForgeInstallerTest.kt`

**Interfaces:**
- Produces:
  - `class ForgeInstaller(root: Path, downloader: Downloader)`
  - `fun installerUrl(minecraft: String, forge: String): String`
  - `fun ensureLauncherProfiles()` — écrit le `launcher_profiles.json` minimal exigé
  - `fun install(minecraft: String, forge: String, javaBin: Path): Path` — rend le chemin du profil Forge
  - `fun isInstalled(minecraft: String, forge: String): Boolean`

- [x] **Step 1: Écrire les tests qui échouent**

Le test ne lance pas le vrai installeur — c'est un téléchargement de 6 Mo suivi de plusieurs
minutes de rustinage. Il prouve ce qui est prouvable sans lui : l'URL, le fichier exigé, et la
détection d'une installation déjà faite.

```kotlin
package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class ForgeInstallerTest {

    private fun installer(root: Path) = ForgeInstaller(root, Downloader())

    @Test
    fun `builds the official installer url`() {
        assertEquals(
            "https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.2/" +
                "forge-1.20.1-47.4.2-installer.jar",
            installer(Path.of(".")).installerUrl("1.20.1", "47.4.2"))
    }

    @Test
    fun `writes the launcher profiles file the installer demands`(@TempDir root: Path) {
        installer(root).ensureLauncherProfiles()
        val file = root.resolve("launcher_profiles.json")
        assertTrue(Files.isRegularFile(file), "sans ce fichier l'installeur s'arrête")
        assertTrue(Files.readString(file).contains("profiles"))
    }

    @Test
    fun `does not overwrite an existing launcher profiles file`(@TempDir root: Path) {
        val file = root.resolve("launcher_profiles.json")
        Files.writeString(file, """{"profiles":{"mien":{}}}""")
        installer(root).ensureLauncherProfiles()
        assertTrue(Files.readString(file).contains("mien"))
    }

    @Test
    fun `detects an installation already in place`(@TempDir root: Path) {
        val forge = installer(root)
        assertFalse(forge.isInstalled("1.20.1", "47.4.2"))

        val profile = root.resolve("versions/1.20.1-forge-47.4.2/1.20.1-forge-47.4.2.json")
        Files.createDirectories(profile.parent)
        Files.writeString(profile, "{}")

        assertTrue(forge.isInstalled("1.20.1", "47.4.2"),
            "réinstaller Forge coûte plusieurs minutes, il faut savoir s'en dispenser")
    }
}
```

- [x] **Step 2: Vérifier l'échec**

Run: `./gradlew :launcher:test --tests '*ForgeInstallerTest*'`
Expected: FAIL

- [x] **Step 3: Écrire l'implémentation**

```kotlin
package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Pose Forge en exécutant son installeur officiel, sans interface.
 *
 * Depuis 1.17, installer Forge ne consiste plus à déposer des fichiers : l'installeur exécute
 * une chaîne de processeurs — jarsplitter, binarypatcher, ForgeAutoRenamingTool — qui rustine
 * le jar vanilla classe par classe. Reproduire cela demanderait des semaines et casserait à
 * chaque version de Forge. On délègue, et on ne garde que l'orchestration.
 *
 * Le piège de l'installation sans interface tient en une ligne : **l'installeur exige un
 * `launcher_profiles.json` dans le répertoire cible**, même vide, et s'arrête sinon.
 */
class ForgeInstaller(
    private val root: Path,
    private val downloader: Downloader,
) {

    fun installerUrl(minecraft: String, forge: String): String {
        val version = "$minecraft-$forge"
        return "https://maven.minecraftforge.net/net/minecraftforge/forge/$version/" +
            "forge-$version-installer.jar"
    }

    fun profilePath(minecraft: String, forge: String): Path {
        val id = "$minecraft-forge-$forge"
        return root.resolve("versions/$id/$id.json")
    }

    fun isInstalled(minecraft: String, forge: String): Boolean =
        Files.isRegularFile(profilePath(minecraft, forge))

    /** L'installeur refuse de travailler sans ce fichier ; on ne l'écrase jamais s'il existe. */
    fun ensureLauncherProfiles() {
        val file = root.resolve("launcher_profiles.json")
        if (Files.exists(file)) {
            return
        }
        Files.createDirectories(root)
        Files.writeString(
            file,
            """{"profiles":{},"selectedProfile":"","clientToken":"",""" +
                """"authenticationDatabase":{},"launcherVersion":{"name":"","format":21}}""")
    }

    fun install(minecraft: String, forge: String, javaBin: Path): Path {
        if (isInstalled(minecraft, forge)) {
            return profilePath(minecraft, forge)
        }
        ensureLauncherProfiles()

        val installer = root.resolve("installers/forge-$minecraft-$forge-installer.jar")
        downloader.download(installerUrl(minecraft, forge), installer)

        val process = ProcessBuilder(
            javaBin.toString(), "-jar", installer.toString(),
            "--installClient", root.toString())
            .directory(root.toFile())
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(20, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            throw DownloadException("l'installeur Forge n'a pas rendu la main en 20 minutes")
        }
        if (process.exitValue() != 0) {
            throw DownloadException(
                "l'installeur Forge a échoué (code ${process.exitValue()}) :\n" +
                    output.lines().takeLast(20).joinToString("\n"))
        }
        if (!isInstalled(minecraft, forge)) {
            throw DownloadException(
                "l'installeur Forge s'est terminé sans écrire ${profilePath(minecraft, forge)}")
        }
        return profilePath(minecraft, forge)
    }
}
```

- [x] **Step 4: Vérifier le succès**

Run: `./gradlew :launcher:test --tests '*ForgeInstallerTest*'`
Expected: PASS — 4 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): pose de Forge par son installeur officiel, sans interface"
```

---

### Task 9: `InstallCli` — l'installation complète en ligne de commande

Le livrable de L2 : une commande qui produit une installation jouable, et qui prouve que L1 et
L2 s'assemblent.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/install/InstallCli.kt`
- Modify: `launcher/build.gradle`
- Modify: `infra/manifest/README.md`

**Interfaces:**
- Consumes: tout L1 et tout L2
- Produces: `object InstallCli { fun main(args: Array<String>) }` — `install <manifest-url> <répertoire>`

- [x] **Step 1: Écrire la commande**

```kotlin
package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.mojang.ProfileMerger
import fr.gabinsimond.waterline.launcher.mojang.VersionProfileReader
import fr.gabinsimond.waterline.launcher.mojang.librariesFor
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.plan.Action
import fr.gabinsimond.waterline.launcher.plan.Planner
import fr.gabinsimond.waterline.launcher.plan.hasWork
import fr.gabinsimond.waterline.launcher.state.InstallState
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Installe le pack Waterline dans un répertoire, en ligne de commande.
 *
 * C'est le livrable de L2, et c'est aussi l'assurance décrite au §4 bis de la spec : tant que
 * cette commande produit une installation jouable, remplacer l'interface du launcher ne coûte
 * jamais le squelette.
 */
object InstallCli {

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size != 2) {
            println("usage : install <url-du-manifeste> <répertoire>")
            return
        }
        val manifestUrl = args[0]
        val root = Paths.get(args[1]).toAbsolutePath()
        val downloader = Downloader()
        val platform = Platform.current()

        say("Manifeste", manifestUrl)
        val manifestBytes = downloader.fetch(manifestUrl)
        val signature = downloader.fetch("$manifestUrl.sig")
        val publicKey = Files.readAllBytes(Paths.get("infra/manifest/manifest-key.pub"))
        if (!ManifestSignature.verify(manifestBytes, signature, publicKey)) {
            error("Le manifeste n'est pas authentique. Installation refusée.")
        }
        val manifest = ManifestReader.read(manifestBytes)

        val required = LauncherVersion.parse(manifest.requiresLauncher)
        if (!LauncherVersion.CURRENT.satisfies(required)) {
            error("Ce pack exige un launcher $required, celui-ci est ${LauncherVersion.CURRENT}.")
        }
        say("Pack", "version ${manifest.pack.version} — ${manifest.pack.notes}")

        val java = JavaRuntimeLocator.locate(manifest.java.major)
        say("Java", java.toString())

        val mojang = MojangInstaller(root, downloader, platform)
        val vanilla = mojang.readProfile(mojang.resolveProfileUrl(manifest.minecraft.version))
        say("Client", manifest.minecraft.version)
        mojang.installClient(vanilla)
        mojang.installLibraries(vanilla)
        mojang.installNatives(vanilla)
        say("Ressources", "téléchargement, cela peut prendre plusieurs minutes")
        mojang.installAssets(vanilla) { done, total ->
            if (done % 250 == 0 || done == total) say("Ressources", "$done / $total")
        }

        say("Forge", manifest.minecraft.forge)
        val forgeProfilePath = ForgeInstaller(root, downloader)
            .install(manifest.minecraft.version, manifest.minecraft.forge, java)
        val merged = ProfileMerger.merge(
            vanilla, VersionProfileReader.read(Files.readAllBytes(forgeProfilePath)))
        say("Profil", "${merged.id} — ${merged.librariesFor(platform).size} bibliothèques")

        val modsDir = root.resolve("mods")
        val statePath = root.resolve("waterline-state.json")
        val state = InstallState.read(statePath)
        val actions = Planner.plan(manifest, Digest.inventory(modsDir), state)

        if (!actions.hasWork()) {
            say("Mods", "déjà conformes")
        } else {
            for (action in actions) {
                when (action) {
                    is Action.Download, is Action.Replace -> {
                        val mod = when (action) {
                            is Action.Download -> action.mod
                            is Action.Replace -> action.mod
                            else -> continue
                        }
                        say("Mods", "téléchargement de ${mod.file}")
                        downloader.download(
                            mod.url, modsDir.resolve(mod.file), expectedSha256 = mod.sha256)
                    }
                    is Action.Remove -> {
                        say("Mods", "retrait de ${action.file}")
                        Files.deleteIfExists(modsDir.resolve(action.file))
                    }
                    is Action.Keep, is Action.Leave -> Unit
                }
            }
        }
        InstallState.write(
            statePath,
            InstallState(manifest.pack.version, manifest.mods.map { it.file }.toSet()))

        say("Terminé", "installation prête dans $root")
        say("Serveur", "${manifest.server.host}:${manifest.server.port}")
    }

    private fun say(step: String, message: String) = println("[%-11s] %s".format(step, message))

    private fun error(message: String): Nothing {
        System.err.println(message)
        kotlin.system.exitProcess(1)
    }
}
```

Et le localisateur de JRE, `launcher/…/install/JavaRuntimeLocator.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.install

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Trouve un JRE utilisable pour lancer le jeu.
 *
 * En L2 on se contente de celui qui exécute ce programme, ce qui suffit puisqu'il est déjà en
 * 17. Poser un JRE quand la machine n'en a pas est le travail de L3, où le launcher ne peut
 * plus supposer qu'un développeur a préparé le terrain.
 */
object JavaRuntimeLocator {

    fun locate(requiredMajor: Int): Path {
        val current = Runtime.version().feature()
        if (current != requiredMajor) {
            throw IllegalStateException(
                "Java $requiredMajor est requis, ce programme tourne sous $current")
        }
        val binary = if (System.getProperty("os.name").lowercase().contains("win")) {
            "java.exe"
        } else {
            "java"
        }
        val path = Paths.get(System.getProperty("java.home"), "bin", binary)
        if (!Files.isExecutable(path)) {
            throw IllegalStateException("aucun exécutable Java trouvé à $path")
        }
        return path
    }
}
```

- [x] **Step 2: Déclarer la tâche Gradle**

Ajouter à `launcher/build.gradle` :

```groovy
tasks.register('install', JavaExec) {
    group = 'waterline'
    description = "Installe le pack dans un répertoire : install <url-manifeste> <répertoire>"
    classpath = sourceSets.main.runtimeClasspath
    mainClass = 'fr.gabinsimond.waterline.launcher.install.InstallCli'
    workingDir = rootProject.projectDir
}
```

- [x] **Step 3: Vérifier que le module compile et que la suite reste verte**

Run: `./gradlew :launcher:cleanTest :launcher:test`
Expected: PASS — l'ensemble du module, L1 compris

- [x] **Step 4: Installer pour de vrai**

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :launcher:install --args="https://pack.example.org/files/manifest.json /tmp/wl-client"
```

Expected : l'installation se déroule jusqu'au bout et affiche l'adresse du serveur. Compter
environ 500 Mo de ressources au premier passage. Vérifier ensuite :

```bash
ls /tmp/wl-client/versions/          # 1.20.1 et 1.20.1-forge-47.4.2
ls /tmp/wl-client/mods/              # les trois jars
du -sh /tmp/wl-client/assets         # quelques centaines de Mo
cat /tmp/wl-client/waterline-state.json
```

- [x] **Step 5: Vérifier que la seconde installation ne fait rien**

Relancer la même commande.
Expected : « Mods : déjà conformes », aucun téléchargement, retour en quelques secondes. C'est
la propriété qui rend le lancement quotidien supportable.

- [x] **Step 6: Documenter et commiter**

Ajouter à `infra/manifest/README.md` une section « Installer un client en ligne de commande »
avec la commande de l'étape 4.

```bash
git add launcher infra
git commit -m "feat(launcher): installation complète du pack en ligne de commande"
```

---

## Amendements apportés à l'exécution

Plan exécuté intégralement — 126 tests verts, et une installation réelle de 625 Mo d'assets,
138 Mo de bibliothèques, Forge et les trois mods, produite depuis le manifeste publié.

**Trois défauts, tous muets, tous révélés par l'exécution réelle plutôt que par les tests.**

**1. Les natives ne se déclarent plus par `classifiers` (tâche 7).** Depuis 1.19, Mojang les
publie comme des bibliothèques ordinaires dont le *nom* porte un classifieur `natives-*`. Le
profil 1.20.1 ne contient **aucun** bloc `classifiers` — vérifié. Le code cherchait la structure
disparue, ne trouvait rien, et n'en disait rien : le répertoire `natives/` restait vide et la
panne n'aurait éclaté qu'au premier lancement, sans rien qui désigne la cause.

**2. Les règles de Mojang ne séparent pas les deux architectures de macOS.**
`natives-macos` et `natives-macos-arm64` portent **exactement les mêmes règles** — `os.name =
osx`, sans mention d'architecture. Les retenir toutes deux déballerait les binaires Intel
par-dessus les ARM. `Platform.nativesClassifier()` tranche donc d'après l'architecture, et
`RealProfilesTest` verrouille le comportement sur le vrai profil.

**3. Les binaires doivent être déballés à plat.** Les jars de LWJGL les rangent sous
`macos/x64/org/lwjgl/`, avec des `.sha1` et des `.git` à côté. Or la JVM ne fouille pas :
`-Djava.library.path` désigne un répertoire et elle y cherche les fichiers directement.
Reproduire l'arborescence donnait un répertoire bien rempli où LWJGL ne trouvait rien.
`Unzip.nativesInto` extrait à plat et jette les métadonnées.

**4. L'hôte des ressources était codé en dur (tâche 7).** Le test des assets partait donc sur
internet, ce que les contraintes du plan interdisent. Il est désormais injectable.

**Détail de mesure** : le profil fusionné annonce 87 bibliothèques sur ce Mac, pas 117 — les
117 sont le total avant filtrage par système.

---

## Ce que ce plan ne couvre pas

| Plan | Contenu | Prérequis |
|---|---|---|
| **L3 — Le launcher** | Chaîne d'authentification Microsoft, lancement effectif du jeu, interface Compose, auto-mise à jour, `jpackage` et matrice GitHub Actions | L1 et L2 |

Deux limites assumées ici, toutes deux levées en L3 : le JRE est celui qui exécute la commande
plutôt qu'un JRE posé par nous, et l'installation produite se lance à la main puisque
construire la ligne de commande sans jeton d'authentification ne mène nulle part. Le reste —
profil fusionné, classpath, natives, assets, mods — est complet.
