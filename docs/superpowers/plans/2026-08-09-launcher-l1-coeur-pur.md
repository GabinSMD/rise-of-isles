# Launcher L1 — le cœur pur

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Construire toute la logique du launcher qui se décide sans réseau — lecture et vérification du manifeste, réconciliation du disque, journal local, construction de la ligne de commande — entièrement prouvée par JUnit, plus l'outil qui fabrique et signe les manifestes.

**Architecture:** Un module Gradle `launcher` en Kotlin, sans aucune entrée-sortie réseau. Le cœur est `plan()` : une fonction de trois valeurs — le manifeste, l'inventaire du disque, le journal local — vers une liste d'actions ordonnée. Sa pureté est ce qui rend testables en secondes les cas qui cassent les launcheurs en production. Les modules `mojang`, `forge`, `runtime`, `auth` et `ui` viendront en L2 et L3 ; rien ici ne les anticipe.

**Tech Stack:** Kotlin 1.9.22, Gradle 8.1.1, JDK 17, kotlinx.serialization, JUnit 5. Aucune dépendance réseau.

## Global Constraints

- Gradle **8.1.1** (imposé par ForgeGradle, voir le commentaire du `build.gradle` racine) · `export JAVA_HOME=/usr/local/opt/openjdk@17` avant tout `./gradlew` sur ce Mac
- La toolchain Java se déclare **dans chaque module**, jamais dans le bloc `subprojects` racine
- Module `launcher` : **aucun import** `net.minecraft.*`, `net.minecraftforge.*`, `org.valkyrienskies.*`. Il ne dépend ni de `core` ni de `forge`, et n'entre dans aucun jar de mod
- **Aucun accès réseau ni système de fichiers réel dans les tests** sauf répertoires temporaires JUnit
- **Aucun import d'interface graphique**, Compose compris (spec §4 bis). Le cœur doit rester pilotable en ligne de commande, pour que remplacer la peau du launcher ne coûte jamais le squelette
- Package racine : `fr.gabinsimond.waterline.launcher`
- Ed25519 par le JDK (`Signature.getInstance("Ed25519")`, disponible depuis Java 15) — pas de dépendance cryptographique tierce
- Tous les identifiants de code en anglais ; commentaires et messages de commit en français

---

## File Structure

| Fichier | Responsabilité |
|---|---|
| `settings.gradle` | Déclare le module `launcher` |
| `launcher/build.gradle` | Kotlin JVM, kotlinx.serialization, JUnit 5 |
| `launcher/…/LauncherVersion.kt` | Comparaison de versions, respect de `requiresLauncher` |
| `launcher/…/manifest/PackManifest.kt` | Modèle du manifeste |
| `launcher/…/manifest/ManifestReader.kt` | Lecture stricte et validation, y compris anti-traversée de chemin |
| `launcher/…/verify/Digest.kt` | SHA-256 en flux |
| `launcher/…/verify/ManifestSignature.kt` | Vérification ed25519 |
| `launcher/…/state/InstallState.kt` | Journal des fichiers posés par le launcher |
| `launcher/…/plan/Action.kt` | Les cinq actions possibles |
| `launcher/…/plan/Planner.kt` | La réconciliation — le cœur |
| `launcher/…/launch/LaunchCommand.kt` | Construction de la ligne de commande et expurgation des secrets |
| `launcher/…/tool/ManifestTool.kt` | `keygen`, `stamp`, `sign` |

---

### Task 1: Module `launcher` et `LauncherVersion`

**Files:**
- Modify: `settings.gradle`
- Create: `launcher/build.gradle`
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/LauncherVersion.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/LauncherVersionTest.kt`

**Interfaces:**
- Consumes: rien
- Produces:
  - `data class LauncherVersion(major: Int, minor: Int, patch: Int) : Comparable<LauncherVersion>`
  - `companion object { fun parse(text: String): LauncherVersion; val CURRENT: LauncherVersion }`
  - `fun satisfies(required: LauncherVersion): Boolean` — vrai si `this >= required`

- [x] **Step 1: Déclarer le module**

`settings.gradle` — ajouter la ligne :

```groovy
include 'launcher'
```

- [x] **Step 2: Écrire le build du module**

`launcher/build.gradle` :

```groovy
plugins {
    id 'org.jetbrains.kotlin.jvm' version '1.9.22'
    id 'org.jetbrains.kotlin.plugin.serialization' version '1.9.22'
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(17) }
}

dependencies {
    implementation 'org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.2'

    testImplementation platform('org.junit:junit-bom:5.10.2')
    testImplementation 'org.junit.jupiter:junit-jupiter'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}

test {
    useJUnitPlatform()
    testLogging { events 'passed', 'failed', 'skipped' }
}
```

- [x] **Step 3: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/LauncherVersionTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class LauncherVersionTest {

    @Test
    fun `parses a three part version`() {
        val v = LauncherVersion.parse("0.3.1")
        assertEquals(0, v.major)
        assertEquals(3, v.minor)
        assertEquals(1, v.patch)
    }

    @Test
    fun `orders by major then minor then patch`() {
        assertTrue(LauncherVersion.parse("1.0.0") > LauncherVersion.parse("0.9.9"))
        assertTrue(LauncherVersion.parse("0.4.0") > LauncherVersion.parse("0.3.9"))
        assertTrue(LauncherVersion.parse("0.3.2") > LauncherVersion.parse("0.3.1"))
        assertEquals(LauncherVersion.parse("0.3.1"), LauncherVersion.parse("0.3.1"))
    }

    @Test
    fun `satisfies its own version`() {
        assertTrue(LauncherVersion.parse("0.3.0").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `a newer launcher satisfies an older requirement`() {
        assertTrue(LauncherVersion.parse("0.4.0").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `an older launcher does not satisfy a newer requirement`() {
        assertFalse(LauncherVersion.parse("0.2.9").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `rejects malformed versions`() {
        for (bad in listOf("", "1", "1.2", "1.2.3.4", "a.b.c", "1.-2.3", "1.2.x")) {
            assertThrows(IllegalArgumentException::class.java) { LauncherVersion.parse(bad) }
        }
    }
}
```

- [x] **Step 4: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test`
Expected: FAIL — `LauncherVersion` n'existe pas

- [x] **Step 5: Écrire l'implémentation**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/LauncherVersion.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher

/**
 * Version du launcher, en trois nombres.
 *
 * <p>Elle sert à une seule chose, mais elle est vitale : refuser d'installer un pack qui exige
 * un launcher plus récent. Sans ce garde-fou, un launcher ancien poserait une configuration
 * qu'il ne sait pas gérer et produirait une installation cassée que personne ne saurait
 * diagnostiquer.
 */
data class LauncherVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<LauncherVersion> {

    override fun compareTo(other: LauncherVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    /** Vrai si ce launcher est au moins aussi récent que ce qu'exige le manifeste. */
    fun satisfies(required: LauncherVersion): Boolean = this >= required

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        /** Version de ce binaire. À incrémenter en même temps que `launcher/build.gradle`. */
        val CURRENT = LauncherVersion(0, 1, 0)

        fun parse(text: String): LauncherVersion {
            val parts = text.split('.')
            require(parts.size == 3) { "version attendue sous la forme x.y.z, reçu « $text »" }
            val numbers = parts.map { part ->
                part.toIntOrNull()?.takeIf { it >= 0 }
                    ?: throw IllegalArgumentException("version invalide « $text »")
            }
            return LauncherVersion(numbers[0], numbers[1], numbers[2])
        }
    }
}
```

- [x] **Step 6: Lancer les tests**

Run: `./gradlew :launcher:test`
Expected: PASS — 6 tests

- [x] **Step 7: Commit**

```bash
git add settings.gradle launcher
git commit -m "build(launcher): module Kotlin et comparaison de versions"
```

---

### Task 2: `PackManifest` et sa lecture stricte

Le manifeste est le contrat entre le serveur et le launcher. Sa lecture est le seul endroit où des données extérieures entrent dans le programme — donc le seul endroit qui puisse être hostile.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/manifest/PackManifest.kt`
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/manifest/ManifestReader.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/manifest/ManifestReaderTest.kt`

**Interfaces:**
- Consumes: `LauncherVersion`
- Produces:
  - `data class PackManifest(schema, pack, requiresLauncher, minecraft, server, java, mods)`
  - `data class ModEntry(id: String, file: String, url: String, sha256: String, size: Long)`
  - `object ManifestReader { const val SUPPORTED_SCHEMA = 1; fun read(bytes: ByteArray): PackManifest }`
  - `class ManifestException(message: String) : Exception(message)`

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/manifest/ManifestReaderTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.manifest

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class ManifestReaderTest {

    private val HASH = "a".repeat(64)

    private fun entry(
        id: String = "waterline",
        file: String = "waterline-forge-0.2.0.jar",
        url: String = "https://waterline/files/waterline-forge-0.2.0.jar",
        sha256: String = HASH,
        size: Long = 50650,
    ) = """{ "id": "$id", "file": "$file", "url": "$url", "sha256": "$sha256", "size": $size }"""

    private fun manifestWith(entryJson: String) = """
        {
          "schema": 1,
          "pack": { "version": 7, "published": "2026-08-09T14:00:00Z", "notes": "essai" },
          "requiresLauncher": "0.1.0",
          "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
          "server": { "host": "waterline", "port": 25565, "name": "Banc d'essai" },
          "java": { "major": 17, "args": ["-Xmx4G"] },
          "mods": [ $entryJson ]
        }
    """.trimIndent().toByteArray()

    @Test
    fun `reads a well formed manifest`() {
        val m = ManifestReader.read(manifestWith(entry()))
        assertEquals(1, m.schema)
        assertEquals(7, m.pack.version)
        assertEquals("1.20.1", m.minecraft.version)
        assertEquals("47.4.2", m.minecraft.forge)
        assertEquals(25565, m.server.port)
        assertEquals(listOf("-Xmx4G"), m.java.args)
        assertEquals(1, m.mods.size)
        assertEquals("waterline", m.mods[0].id)
        assertEquals(50650L, m.mods[0].size)
    }

    @Test
    fun `tolerates unknown fields so newer packs stay readable`() {
        val json = String(manifestWith(entry())).replace(
            "\"schema\": 1", "\"schema\": 1, \"futureField\": { \"a\": 1 }")
        val m = ManifestReader.read(json.toByteArray())
        assertEquals(7, m.pack.version)
    }

    @Test
    fun `rejects an unsupported schema`() {
        val json = String(manifestWith(entry())).replace("\"schema\": 1", "\"schema\": 2")
        val e = assertThrows(ManifestException::class.java) { ManifestReader.read(json.toByteArray()) }
        assertTrue(e.message!!.contains("schéma"))
    }

    @Test
    fun `rejects malformed json`() {
        assertThrows(ManifestException::class.java) { ManifestReader.read("{ nope".toByteArray()) }
    }

    @Test
    fun `rejects a file name that escapes the mods directory`() {
        for (evil in listOf("../evil.jar", "a/b.jar", "a\\b.jar", "/etc/passwd", "")) {
            val e = assertThrows(ManifestException::class.java) {
                ManifestReader.read(manifestWith(entry(file = evil)))
            }
            assertTrue(e.message!!.contains("nom de fichier"), "message pour « $evil » : ${e.message}")
        }
    }

    @Test
    fun `rejects a non https url`() {
        val e = assertThrows(ManifestException::class.java) {
            ManifestReader.read(manifestWith(entry(url = "http://waterline/files/x.jar")))
        }
        assertTrue(e.message!!.contains("https"))
    }

    @Test
    fun `rejects a malformed digest`() {
        for (bad in listOf("", "abc", "z".repeat(64), "A".repeat(63))) {
            assertThrows(ManifestException::class.java) {
                ManifestReader.read(manifestWith(entry(sha256 = bad)))
            }
        }
    }

    @Test
    fun `accepts an upper case digest and normalises it`() {
        val m = ManifestReader.read(manifestWith(entry(sha256 = "A".repeat(64))))
        assertEquals("a".repeat(64), m.mods[0].sha256)
    }

    @Test
    fun `rejects a negative size`() {
        assertThrows(ManifestException::class.java) {
            ManifestReader.read(manifestWith(entry(size = -1)))
        }
    }

    @Test
    fun `rejects two mods claiming the same file`() {
        val two = entry(id = "a") + "," + entry(id = "b")
        val e = assertThrows(ManifestException::class.java) { ManifestReader.read(manifestWith(two)) }
        assertTrue(e.message!!.contains("deux fois"))
    }

    @Test
    fun `rejects an unparseable requiresLauncher`() {
        val json = String(manifestWith(entry())).replace("\"0.1.0\"", "\"pas-une-version\"")
        assertThrows(ManifestException::class.java) { ManifestReader.read(json.toByteArray()) }
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*ManifestReaderTest*'`
Expected: FAIL — `ManifestReader` n'existe pas

- [x] **Step 3: Écrire le modèle**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/manifest/PackManifest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.manifest

import kotlinx.serialization.Serializable

/** Contrat entre le serveur et le launcher. Voir la spec §5. */
@Serializable
data class PackManifest(
    val schema: Int,
    val pack: PackInfo,
    val requiresLauncher: String,
    val minecraft: MinecraftInfo,
    val server: ServerInfo,
    val java: JavaInfo,
    val mods: List<ModEntry>,
)

@Serializable
data class PackInfo(
    val version: Int,
    val published: String,
    val notes: String = "",
)

@Serializable
data class MinecraftInfo(
    val version: String,
    val forge: String,
)

@Serializable
data class ServerInfo(
    val host: String,
    val port: Int,
    val name: String,
)

@Serializable
data class JavaInfo(
    val major: Int,
    val args: List<String> = emptyList(),
)

/**
 * Un fichier à poser dans `mods/`.
 *
 * @param file nom de fichier nu — jamais un chemin. C'est vérifié à la lecture : un manifeste
 *             compromis pourrait autrement écrire n'importe où sur le disque.
 * @param sha256 empreinte en minuscules, normalisée à la lecture
 */
@Serializable
data class ModEntry(
    val id: String,
    val file: String,
    val url: String,
    val sha256: String,
    val size: Long,
)
```

- [x] **Step 4: Écrire la lecture**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/manifest/ManifestReader.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.manifest

import fr.gabinsimond.waterline.launcher.LauncherVersion
import kotlinx.serialization.json.Json

class ManifestException(message: String) : Exception(message)

/**
 * Lit un manifeste et refuse tout ce qui n'est pas exactement conforme.
 *
 * <p>C'est le seul endroit où des données extérieures entrent dans le launcher, donc le seul
 * qui puisse être hostile. Les champs inconnus sont tolérés — un manifeste plus récent doit
 * rester lisible, c'est {@code requiresLauncher} qui arbitre la compatibilité — mais tout
 * champ connu et mal formé fait échouer la lecture entière.
 *
 * <p>La vérification du nom de fichier n'est pas de la coquetterie : sans elle, un manifeste
 * compromis contenant {@code "file": "../../.bashrc"} ferait écrire le launcher hors de son
 * dossier.
 */
object ManifestReader {

    const val SUPPORTED_SCHEMA = 1

    private val HEX_64 = Regex("[0-9a-f]{64}")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun read(bytes: ByteArray): PackManifest {
        val raw = try {
            json.decodeFromString(PackManifest.serializer(), String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            throw ManifestException("manifeste illisible : ${e.message}")
        }

        if (raw.schema != SUPPORTED_SCHEMA) {
            throw ManifestException(
                "schéma de manifeste ${raw.schema} non pris en charge (attendu $SUPPORTED_SCHEMA)")
        }

        try {
            LauncherVersion.parse(raw.requiresLauncher)
        } catch (e: IllegalArgumentException) {
            throw ManifestException("requiresLauncher illisible : ${e.message}")
        }

        if (raw.pack.version < 0) {
            throw ManifestException("version de pack négative")
        }
        if (raw.server.port !in 1..65535) {
            throw ManifestException("port de serveur hors bornes : ${raw.server.port}")
        }

        val seen = mutableSetOf<String>()
        val mods = raw.mods.map { mod ->
            checkFileName(mod.file)
            if (!seen.add(mod.file)) {
                throw ManifestException("le fichier « ${mod.file} » est déclaré deux fois")
            }
            if (mod.id.isBlank()) {
                throw ManifestException("identifiant de mod vide")
            }
            if (!mod.url.startsWith("https://")) {
                throw ManifestException("l'URL de « ${mod.file} » doit être en https")
            }
            if (mod.size < 0) {
                throw ManifestException("taille négative pour « ${mod.file} »")
            }
            val digest = mod.sha256.lowercase()
            if (!HEX_64.matches(digest)) {
                throw ManifestException("empreinte SHA-256 invalide pour « ${mod.file} »")
            }
            mod.copy(sha256 = digest)
        }

        return raw.copy(mods = mods)
    }

    /** Un nom de fichier nu, et rien d'autre : pas de séparateur, pas de renvoi au parent. */
    private fun checkFileName(name: String) {
        val bad = name.isBlank() ||
            name.contains('/') ||
            name.contains('\\') ||
            name == "." ||
            name == ".." ||
            name.startsWith(".")
        if (bad) {
            throw ManifestException("nom de fichier refusé : « $name »")
        }
    }
}
```

- [x] **Step 5: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*ManifestReaderTest*'`
Expected: PASS — 11 tests

- [x] **Step 6: Commit**

```bash
git add launcher
git commit -m "feat(launcher): lecture stricte du manifeste, y compris anti-traversée de chemin"
```

---

### Task 3: `Digest` — l'empreinte SHA-256

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/verify/Digest.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/verify/DigestTest.kt`

**Interfaces:**
- Consumes: rien
- Produces:
  - `object Digest { fun sha256(bytes: ByteArray): String; fun sha256(path: Path): String; fun inventory(dir: Path): Map<String, String> }`
  - `inventory` rend nom de fichier → empreinte pour les fichiers ordinaires du répertoire, non récursif ; répertoire absent → carte vide

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/verify/DigestTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.verify

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class DigestTest {

    @Test
    fun `matches the known digest of the empty input`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Digest.sha256(ByteArray(0)))
    }

    @Test
    fun `matches the known digest of abc`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Digest.sha256("abc".toByteArray()))
    }

    @Test
    fun `hashes a file the same as its bytes`(@TempDir dir: Path) {
        val content = ByteArray(200_000) { (it % 251).toByte() }
        val file = dir.resolve("big.bin")
        file.writeBytes(content)
        assertEquals(Digest.sha256(content), Digest.sha256(file))
    }

    @Test
    fun `inventories a directory by file name`(@TempDir dir: Path) {
        dir.resolve("a.jar").writeBytes("aaa".toByteArray())
        dir.resolve("b.jar").writeBytes("bbb".toByteArray())

        val inventory = Digest.inventory(dir)

        assertEquals(setOf("a.jar", "b.jar"), inventory.keys)
        assertEquals(Digest.sha256("aaa".toByteArray()), inventory["a.jar"])
    }

    @Test
    fun `ignores subdirectories`(@TempDir dir: Path) {
        dir.resolve("a.jar").writeBytes("aaa".toByteArray())
        dir.resolve("sub").createDirectories()
        dir.resolve("sub").resolve("c.jar").writeBytes("ccc".toByteArray())

        assertEquals(setOf("a.jar"), Digest.inventory(dir).keys)
    }

    @Test
    fun `an absent directory inventories as empty`(@TempDir dir: Path) {
        assertTrue(Digest.inventory(dir.resolve("pas-la")).isEmpty())
    }

    @Test
    fun `produces lower case hexadecimal`() {
        assertTrue(Digest.sha256("x".toByteArray()).all { it in "0123456789abcdef" })
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*DigestTest*'`
Expected: FAIL — `Digest` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/verify/Digest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.verify

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Empreintes SHA-256.
 *
 * <p>C'est ce qui donne son sens à « conforme » dans tout le launcher : un fichier n'est pas
 * jugé sur son nom mais sur son contenu. Un jar tronqué par une coupure réseau porte le bon
 * nom et sera pourtant remplacé.
 */
object Digest {

    private const val BUFFER = 64 * 1024

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .toHex()

    /** Lit en flux : un jar de VS2 fait 27 Mo, on ne le charge pas en mémoire pour rien. */
    fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    /**
     * Empreintes des fichiers ordinaires d'un répertoire, sans descendre dans les
     * sous-répertoires. Un répertoire absent rend une carte vide : c'est le cas d'une
     * installation vierge, pas une erreur.
     */
    fun inventory(dir: Path): Map<String, String> {
        if (!Files.isDirectory(dir)) {
            return emptyMap()
        }
        Files.list(dir).use { stream ->
            return stream.filter { it.isRegularFile() }
                .toList()
                .associate { it.name to sha256(it) }
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*DigestTest*'`
Expected: PASS — 7 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): empreintes SHA-256 en flux et inventaire de répertoire"
```

---

### Task 4: `ManifestSignature` — la vérification ed25519

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/verify/ManifestSignature.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/verify/ManifestSignatureTest.kt`

**Interfaces:**
- Consumes: rien
- Produces:
  - `object ManifestSignature`
  - `fun verify(manifestBytes: ByteArray, signature: ByteArray, publicKeyDer: ByteArray): Boolean`
  - `fun sign(manifestBytes: ByteArray, privateKeyDer: ByteArray): ByteArray`
  - `fun generateKeyPair(): Pair<ByteArray, ByteArray>` — (privée PKCS#8, publique X.509)

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/verify/ManifestSignatureTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.verify

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class ManifestSignatureTest {

    private val payload = """{ "schema": 1 }""".toByteArray()

    @Test
    fun `accepts a signature it produced`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertTrue(ManifestSignature.verify(payload, sig, pub))
    }

    @Test
    fun `rejects a payload modified by a single byte`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)

        val tampered = payload.copyOf()
        tampered[tampered.lastIndex] = (tampered.last() + 1).toByte()

        assertFalse(ManifestSignature.verify(tampered, sig, pub))
    }

    @Test
    fun `rejects a signature from another key`() {
        val (priv, _) = ManifestSignature.generateKeyPair()
        val (_, otherPub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig, otherPub))
    }

    @Test
    fun `rejects a truncated signature without throwing`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig.copyOf(sig.size - 1), pub))
    }

    @Test
    fun `rejects garbage in place of a key without throwing`() {
        val (priv, _) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig, ByteArray(32) { 7 }))
    }

    @Test
    fun `rejects an empty signature`() {
        val (_, pub) = ManifestSignature.generateKeyPair()
        assertFalse(ManifestSignature.verify(payload, ByteArray(0), pub))
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*ManifestSignatureTest*'`
Expected: FAIL — `ManifestSignature` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/verify/ManifestSignature.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.verify

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

/**
 * Signature détachée du manifeste, en ed25519.
 *
 * <p>Aujourd'hui le manifeste voyage en HTTPS derrière un tailnet privé et le risque est nul.
 * Le jour où il devient public, c'est le fichier qui dit à des inconnus quels binaires
 * exécuter : il doit alors être authentifié indépendamment du transport. L'ajouter maintenant
 * coûte trente lignes ; l'ajouter après coup imposerait de migrer tous les launcheurs déjà
 * déployés.
 *
 * <p>Ed25519 est fourni par le JDK depuis Java 15 — aucune dépendance cryptographique tierce.
 *
 * <p><strong>Toute anomalie rend `false`, jamais une exception.</strong> Une signature
 * tronquée, une clé absurde ou un tableau vide sont des cas ordinaires face à un fichier
 * distant : les traiter comme des pannes ferait remonter des traces au joueur là où « ce
 * manifeste n'est pas authentique » suffit.
 */
object ManifestSignature {

    private const val ALGORITHM = "Ed25519"

    fun generateKeyPair(): Pair<ByteArray, ByteArray> {
        val pair = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair()
        return pair.private.encoded to pair.public.encoded
    }

    fun sign(manifestBytes: ByteArray, privateKeyDer: ByteArray): ByteArray {
        val key = KeyFactory.getInstance(ALGORITHM)
            .generatePrivate(PKCS8EncodedKeySpec(privateKeyDer))
        return Signature.getInstance(ALGORITHM).run {
            initSign(key)
            update(manifestBytes)
            sign()
        }
    }

    fun verify(manifestBytes: ByteArray, signature: ByteArray, publicKeyDer: ByteArray): Boolean =
        try {
            val key = KeyFactory.getInstance(ALGORITHM)
                .generatePublic(X509EncodedKeySpec(publicKeyDer))
            Signature.getInstance(ALGORITHM).run {
                initVerify(key)
                update(manifestBytes)
                verify(signature)
            }
        } catch (e: Exception) {
            false
        }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*ManifestSignatureTest*'`
Expected: PASS — 6 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): vérification ed25519 du manifeste"
```

---

### Task 5: `InstallState` — le journal local

Ce fichier répond à une seule question, et c'est celle qui décide du sort des fichiers du joueur : **est-ce le launcher qui a posé ce fichier ?**

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/state/InstallState.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/state/InstallStateTest.kt`

**Interfaces:**
- Consumes: rien
- Produces:
  - `data class InstallState(packVersion: Int = 0, files: Set<String> = emptySet())`
  - `fun owns(file: String): Boolean`
  - `companion object { fun read(path: Path): InstallState; fun write(path: Path, state: InstallState) }`
  - Fichier absent ou illisible → état vide, jamais d'exception

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/state/InstallStateTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Path
import kotlin.io.path.writeText
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class InstallStateTest {

    @Test
    fun `round trips through a file`(@TempDir dir: Path) {
        val path = dir.resolve("state.json")
        val state = InstallState(packVersion = 7, files = setOf("a.jar", "b.jar"))

        InstallState.write(path, state)

        assertEquals(state, InstallState.read(path))
    }

    @Test
    fun `an absent file reads as an empty state`(@TempDir dir: Path) {
        val state = InstallState.read(dir.resolve("jamais-ecrit.json"))
        assertEquals(0, state.packVersion)
        assertTrue(state.files.isEmpty())
    }

    @Test
    fun `a corrupt file reads as an empty state rather than throwing`(@TempDir dir: Path) {
        val path = dir.resolve("state.json")
        path.writeText("{ ceci n'est pas du json")
        assertTrue(InstallState.read(path).files.isEmpty())
    }

    @Test
    fun `knows which files it placed`() {
        val state = InstallState(files = setOf("waterline.jar"))
        assertTrue(state.owns("waterline.jar"))
        assertFalse(state.owns("minimap.jar"))
    }

    @Test
    fun `an empty state owns nothing`() {
        assertFalse(InstallState().owns("waterline.jar"))
    }

    @Test
    fun `creates missing parent directories when writing`(@TempDir dir: Path) {
        val path = dir.resolve("a").resolve("b").resolve("state.json")
        InstallState.write(path, InstallState(files = setOf("x.jar")))
        assertEquals(setOf("x.jar"), InstallState.read(path).files)
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*InstallStateTest*'`
Expected: FAIL — `InstallState` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/state/InstallState.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Ce que le launcher a posé, et lui seul.
 *
 * <p>Ce fichier répond à une unique question, et c'est elle qui décide du sort des affaires du
 * joueur : ce fichier de `mods/`, est-ce nous qui l'avons mis ? Si oui et qu'il a disparu du
 * manifeste, on le retire. Sinon on n'y touche pas — une minimap ajoutée par un joueur doit
 * survivre à toutes les mises à jour.
 *
 * <p>Un état illisible équivaut à un état vide. C'est délibéré : perdre ce journal fait
 * simplement oublier au launcher les fichiers qu'il a posés, ce qui les rend « étrangers » et
 * donc intouchables. Le pire résultat est un fichier orphelin ; l'inverse — planter, ou pire,
 * supposer qu'on possède tout — coûterait les mods du joueur.
 */
@Serializable
data class InstallState(
    val packVersion: Int = 0,
    val files: Set<String> = emptySet(),
) {

    fun owns(file: String): Boolean = file in files

    companion object {

        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

        fun read(path: Path): InstallState =
            try {
                if (Files.isRegularFile(path)) {
                    json.decodeFromString(serializer(), Files.readString(path))
                } else {
                    InstallState()
                }
            } catch (e: Exception) {
                InstallState()
            }

        fun write(path: Path, state: InstallState) {
            path.parent?.let { Files.createDirectories(it) }
            Files.writeString(path, json.encodeToString(serializer(), state))
        }
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*InstallStateTest*'`
Expected: PASS — 6 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): journal local des fichiers posés"
```

---

### Task 6: `Planner` — la réconciliation

Le cœur de valeur du launcher. Trois entrées, une liste d'actions, aucune entrée-sortie.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/plan/Action.kt`
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/plan/Planner.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/plan/PlannerTest.kt`

**Interfaces:**
- Consumes: `PackManifest`, `ModEntry`, `InstallState`
- Produces:
  - `sealed interface Action { val file: String }` avec `Download(mod)`, `Replace(mod)`, `Remove(file)`, `Keep(file)`, `Leave(file)`
  - `fun List<Action>.hasWork(): Boolean`
  - `object Planner { fun plan(manifest: PackManifest, onDisk: Map<String, String>, state: InstallState): List<Action> }`
  - Ordre déterministe : les entrées du manifeste dans leur ordre, puis les `Remove` triés, puis les `Leave` triés

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/plan/PlannerTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.JavaInfo
import fr.gabinsimond.waterline.launcher.manifest.MinecraftInfo
import fr.gabinsimond.waterline.launcher.manifest.ModEntry
import fr.gabinsimond.waterline.launcher.manifest.PackInfo
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.manifest.ServerInfo
import fr.gabinsimond.waterline.launcher.state.InstallState
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class PlannerTest {

    private fun mod(id: String, file: String, hash: String) =
        ModEntry(id, file, "https://waterline/files/$file", hash, 1)

    private fun manifest(vararg mods: ModEntry) = PackManifest(
        schema = 1,
        pack = PackInfo(7, "2026-08-09T14:00:00Z"),
        requiresLauncher = "0.1.0",
        minecraft = MinecraftInfo("1.20.1", "47.4.2"),
        server = ServerInfo("waterline", 25565, "Banc d'essai"),
        java = JavaInfo(17),
        mods = mods.toList(),
    )

    private val waterline = mod("waterline", "waterline.jar", "a".repeat(64))
    private val vs2 = mod("valkyrienskies", "vs2.jar", "b".repeat(64))

    @Test
    fun `a virgin install downloads everything`() {
        val actions = Planner.plan(manifest(waterline, vs2), emptyMap(), InstallState())

        assertEquals(listOf(Action.Download(waterline), Action.Download(vs2)), actions)
        assertTrue(actions.hasWork())
    }

    @Test
    fun `a conforming install does nothing`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "vs2.jar" to "b".repeat(64))
        val state = InstallState(7, setOf("waterline.jar", "vs2.jar"))

        val actions = Planner.plan(manifest(waterline, vs2), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Keep("vs2.jar")), actions)
        assertFalse(actions.hasWork(), "rien à faire, le jeu doit démarrer tout de suite")
    }

    @Test
    fun `a corrupt file is replaced, not kept`() {
        val onDisk = mapOf("waterline.jar" to "c".repeat(64))
        val state = InstallState(7, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Replace(waterline)), actions)
    }

    @Test
    fun `a mod added to the manifest is downloaded, the others kept`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64))
        val state = InstallState(6, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline, vs2), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Download(vs2)), actions)
    }

    @Test
    fun `a mod dropped from the manifest is removed when we placed it`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "vieux.jar" to "d".repeat(64))
        val state = InstallState(6, setOf("waterline.jar", "vieux.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Remove("vieux.jar")), actions)
    }

    @Test
    fun `a file the player added is left alone, never removed`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "minimap.jar" to "e".repeat(64))
        val state = InstallState(7, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Leave("minimap.jar")), actions)
        assertFalse(actions.hasWork(), "laisser un fichier tranquille n'est pas du travail")
    }

    @Test
    fun `a version bump downloads the new file and removes the old one`() {
        val newer = mod("waterline", "waterline-0.3.0.jar", "f".repeat(64))
        val onDisk = mapOf("waterline.jar" to "a".repeat(64))
        val state = InstallState(6, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(newer), onDisk, state)

        assertEquals(
            listOf(Action.Download(newer), Action.Remove("waterline.jar")),
            actions)
    }

    @Test
    fun `an empty manifest with nothing on disk plans nothing`() {
        assertEquals(emptyList<Action>(), Planner.plan(manifest(), emptyMap(), InstallState()))
    }

    @Test
    fun `removals and leftovers are sorted so the plan is reproducible`() {
        val onDisk = mapOf(
            "z.jar" to "1".repeat(64), "a.jar" to "2".repeat(64),
            "m.jar" to "3".repeat(64), "b.jar" to "4".repeat(64))
        val state = InstallState(6, setOf("z.jar", "a.jar"))

        val actions = Planner.plan(manifest(), onDisk, state)

        assertEquals(
            listOf(
                Action.Remove("a.jar"), Action.Remove("z.jar"),
                Action.Leave("b.jar"), Action.Leave("m.jar")),
            actions)
    }

    @Test
    fun `a file we own but that vanished from disk is not removed twice`() {
        val state = InstallState(6, setOf("disparu.jar"))
        val actions = Planner.plan(manifest(), emptyMap(), state)
        assertEquals(emptyList<Action>(), actions)
    }

    @Test
    fun `digest comparison ignores case`() {
        val onDisk = mapOf("waterline.jar" to "A".repeat(64))
        val actions = Planner.plan(manifest(waterline), onDisk, InstallState(7, setOf("waterline.jar")))
        assertEquals(listOf(Action.Keep("waterline.jar")), actions)
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*PlannerTest*'`
Expected: FAIL — `Planner` n'existe pas

- [x] **Step 3: Écrire les actions**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/plan/Action.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.ModEntry

/**
 * Ce que le launcher va faire, fichier par fichier.
 *
 * <p>Les cinq cas sont exhaustifs et nommés pour être lisibles tels quels dans l'interface :
 * « 2 à télécharger, 1 à remplacer, 3 conservés ». `Leave` mérite d'exister au même titre que
 * les autres — dire explicitement « je ne touche pas à ce fichier » vaut mieux que de le
 * passer sous silence.
 */
sealed interface Action {

    val file: String

    /** Absent du disque. */
    data class Download(val mod: ModEntry) : Action {
        override val file: String get() = mod.file
    }

    /** Présent, mais le contenu ne correspond pas. */
    data class Replace(val mod: ModEntry) : Action {
        override val file: String get() = mod.file
    }

    /** Posé par le launcher, disparu du manifeste. */
    data class Remove(override val file: String) : Action

    /** Présent et conforme. */
    data class Keep(override val file: String) : Action

    /** Étranger au launcher : on n'y touche pas. */
    data class Leave(override val file: String) : Action
}

/** Vrai si le plan modifie quoi que ce soit. Un plan sans travail lance le jeu tout de suite. */
fun List<Action>.hasWork(): Boolean =
    any { it is Action.Download || it is Action.Replace || it is Action.Remove }
```

- [x] **Step 4: Écrire le planificateur**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/plan/Planner.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.state.InstallState

/**
 * Compare ce qui est installé à ce qui devrait l'être.
 *
 * <p>C'est le cœur de valeur du launcher, et il est volontairement une fonction pure : trois
 * valeurs entrent, une liste d'actions sort. Les cas qui cassent les launcheurs en production
 * — fichier corrompu, mod retiré, mod ajouté par le joueur, montée de version — se prouvent
 * donc en millisecondes, sans réseau et sans disque.
 *
 * <p>Trois règles gouvernent le calcul.
 *
 * <p><b>Un fichier est conforme s'il a la bonne empreinte</b>, pas s'il a le bon nom.
 *
 * <p><b>Un fichier absent du manifeste n'est supprimé que si le journal dit que nous l'avons
 * posé.</b> C'est ainsi qu'une minimap ajoutée par un joueur survit aux mises à jour.
 *
 * <p><b>L'ordre est déterministe</b> : les entrées du manifeste dans leur ordre, puis les
 * suppressions triées, puis les fichiers laissés. Un plan reproductible se teste, se journalise
 * et s'affiche sans surprise.
 */
object Planner {

    fun plan(
        manifest: PackManifest,
        onDisk: Map<String, String>,
        state: InstallState,
    ): List<Action> {
        val actions = mutableListOf<Action>()
        val expected = manifest.mods.map { it.file }.toSet()

        for (mod in manifest.mods) {
            val present = onDisk[mod.file]?.lowercase()
            actions += when {
                present == null -> Action.Download(mod)
                present == mod.sha256.lowercase() -> Action.Keep(mod.file)
                else -> Action.Replace(mod)
            }
        }

        val leftovers = onDisk.keys.filterNot { it in expected }.sorted()
        actions += leftovers.filter { state.owns(it) }.map { Action.Remove(it) }
        actions += leftovers.filterNot { state.owns(it) }.map { Action.Leave(it) }

        return actions
    }
}
```

- [x] **Step 5: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*PlannerTest*'`
Expected: PASS — 11 tests

- [x] **Step 6: Commit**

```bash
git add launcher
git commit -m "feat(launcher): réconciliation du disque avec le manifeste"
```

---

### Task 7: `LaunchCommand` — la ligne de commande et l'expurgation des secrets

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/launch/LaunchCommand.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/launch/LaunchCommandTest.kt`

**Interfaces:**
- Consumes: rien
- Produces:
  - `data class LaunchProfile(mainClass: String, classpath: List<String>, jvmArgs: List<String>, gameArgs: List<String>)`
  - `object LaunchCommand`
  - `fun build(javaBin: String, profile: LaunchProfile, values: Map<String, String>, separator: String): List<String>`
  - `fun redact(argv: List<String>, secrets: Collection<String>): List<String>`
  - Un `${placeholder}` non résolu fait échouer la construction

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/launch/LaunchCommandTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.launch

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class LaunchCommandTest {

    private val profile = LaunchProfile(
        mainClass = "cpw.mods.bootstraplauncher.BootstrapLauncher",
        classpath = listOf("/libs/a.jar", "/libs/b.jar"),
        jvmArgs = listOf("-Xmx4G", "-Djava.library.path=\${natives_directory}"),
        gameArgs = listOf("--username", "\${auth_player_name}", "--accessToken", "\${auth_access_token}"),
    )

    private val values = mapOf(
        "natives_directory" to "/inst/natives",
        "auth_player_name" to "Gabin",
        "auth_access_token" to "SECRET-TOKEN",
    )

    @Test
    fun `puts java first, then jvm args, classpath, main class and game args`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")

        assertEquals("/jre/bin/java", argv[0])
        assertTrue(argv.contains("-Xmx4G"))
        assertEquals("-cp", argv[argv.indexOf("/libs/a.jar:/libs/b.jar") - 1])
        assertTrue(argv.indexOf("cpw.mods.bootstraplauncher.BootstrapLauncher") < argv.indexOf("--username"))
        assertEquals("Gabin", argv[argv.indexOf("--username") + 1])
    }

    @Test
    fun `substitutes placeholders everywhere`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")
        assertTrue(argv.contains("-Djava.library.path=/inst/natives"))
        assertTrue(argv.contains("SECRET-TOKEN"))
    }

    @Test
    fun `joins the classpath with the platform separator`() {
        val windows = LaunchCommand.build("java.exe", profile, values, ";")
        assertTrue(windows.contains("/libs/a.jar;/libs/b.jar"))
    }

    @Test
    fun `refuses to launch with an unresolved placeholder`() {
        val e = assertThrows(IllegalStateException::class.java) {
            LaunchCommand.build("/jre/bin/java", profile, values - "auth_player_name", ":")
        }
        assertTrue(e.message!!.contains("auth_player_name"))
    }

    @Test
    fun `redacts secrets from the argv shown in logs`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")
        val safe = LaunchCommand.redact(argv, listOf("SECRET-TOKEN"))

        assertFalse(safe.any { it.contains("SECRET-TOKEN") },
            "le jeton d'accès ne doit jamais atteindre un journal")
        assertTrue(safe.contains("Gabin"), "le pseudo reste lisible, il n'est pas secret")
        assertEquals(argv.size, safe.size)
    }

    @Test
    fun `redacts a secret embedded inside a larger argument`() {
        val safe = LaunchCommand.redact(listOf("--token=SECRET-TOKEN"), listOf("SECRET-TOKEN"))
        assertFalse(safe[0].contains("SECRET-TOKEN"))
        assertTrue(safe[0].startsWith("--token="))
    }

    @Test
    fun `redaction ignores blank secrets`() {
        val safe = LaunchCommand.redact(listOf("--username", "Gabin"), listOf("", "  "))
        assertEquals(listOf("--username", "Gabin"), safe)
    }

    @Test
    fun `an empty classpath omits the cp flag`() {
        val bare = profile.copy(classpath = emptyList())
        val argv = LaunchCommand.build("/jre/bin/java", bare, values, ":")
        assertFalse(argv.contains("-cp"))
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*LaunchCommandTest*'`
Expected: FAIL — `LaunchCommand` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/launch/LaunchCommand.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.launch

/**
 * Profil de lancement résolu.
 *
 * <p>Il est fourni tel quel : le remplir à partir du profil de version Mojang et de
 * l'installation Forge est le travail de L2. Ici on ne fait que le transformer en ligne de
 * commande, ce qui rend l'opération entièrement testable sans rien télécharger.
 */
data class LaunchProfile(
    val mainClass: String,
    val classpath: List<String>,
    val jvmArgs: List<String>,
    val gameArgs: List<String>,
)

/**
 * Construit la ligne de commande du jeu, et la rend présentable dans un journal.
 *
 * <p>Minecraft passe le jeton d'accès du joueur en argument de ligne de commande. Ce jeton
 * vaut son compte pendant vingt-quatre heures : il ne doit jamais atterrir dans un fichier de
 * journal, ni dans un rapport d'incident collé sur un salon de discussion. D'où
 * {@link #redact} — et le fait qu'il soit testé au même titre que le reste.
 */
object LaunchCommand {

    private val PLACEHOLDER = Regex("""\$\{([A-Za-z0-9_]+)}""")

    fun build(
        javaBin: String,
        profile: LaunchProfile,
        values: Map<String, String>,
        separator: String,
    ): List<String> {
        val argv = mutableListOf(javaBin)
        argv += profile.jvmArgs.map { it.resolve(values) }
        if (profile.classpath.isNotEmpty()) {
            argv += "-cp"
            argv += profile.classpath.joinToString(separator)
        }
        argv += profile.mainClass
        argv += profile.gameArgs.map { it.resolve(values) }
        return argv
    }

    /**
     * Remplace chaque secret par des astérisques, où qu'il apparaisse — un jeton peut être
     * collé à l'intérieur d'un argument plus large, pas seulement seul.
     */
    fun redact(argv: List<String>, secrets: Collection<String>): List<String> {
        val real = secrets.filter { it.isNotBlank() }
        if (real.isEmpty()) {
            return argv
        }
        return argv.map { arg -> real.fold(arg) { acc, secret -> acc.replace(secret, "***") } }
    }

    private fun String.resolve(values: Map<String, String>): String =
        PLACEHOLDER.replace(this) { match ->
            val key = match.groupValues[1]
            values[key]
                ?: throw IllegalStateException(
                    "valeur manquante pour le paramètre « $key » de la ligne de commande")
        }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*LaunchCommandTest*'`
Expected: PASS — 8 tests

- [x] **Step 5: Commit**

```bash
git add launcher
git commit -m "feat(launcher): ligne de commande du jeu et expurgation du jeton d'accès"
```

---

### Task 8: `ManifestTool` — fabriquer et signer un manifeste

L'outil qui tourne côté développeur, pas côté joueur. Il ferme la boucle : sans lui, il n'y a pas de manifeste à lire.

**Files:**
- Create: `launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/tool/ManifestTool.kt`
- Test: `launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/tool/ManifestToolTest.kt`
- Modify: `launcher/build.gradle`

**Interfaces:**
- Consumes: `Digest`, `ManifestSignature`, `ManifestReader`
- Produces:
  - `object ManifestTool`
  - `fun stamp(manifestJson: String, filesDir: Path): String` — remplit `sha256` et `size` de chaque mod depuis les fichiers locaux du même nom, en conservant le reste intact
  - `fun main(args: Array<String>)` — sous-commandes `keygen <dir>`, `stamp <manifest> <dir>`, `sign <manifest> <clé-privée> <sortie>`

- [x] **Step 1: Écrire les tests qui échouent**

`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/tool/ManifestToolTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.tool

import fr.gabinsimond.waterline.launcher.manifest.ManifestException
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.nio.file.Path
import kotlin.io.path.writeBytes
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class ManifestToolTest {

    private val template = """
        {
          "schema": 1,
          "pack": { "version": 7, "published": "2026-08-09T14:00:00Z", "notes": "essai" },
          "requiresLauncher": "0.1.0",
          "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
          "server": { "host": "waterline", "port": 25565, "name": "Banc d'essai" },
          "java": { "major": 17, "args": ["-Xmx4G"] },
          "mods": [
            { "id": "waterline", "file": "waterline.jar",
              "url": "https://waterline/files/waterline.jar",
              "sha256": "${"0".repeat(64)}", "size": 0 }
          ]
        }
    """.trimIndent()

    @Test
    fun `stamps the real digest and size of each file`(@TempDir dir: Path) {
        val bytes = "contenu du jar".toByteArray()
        dir.resolve("waterline.jar").writeBytes(bytes)

        val stamped = ManifestTool.stamp(template, dir)
        val manifest = ManifestReader.read(stamped.toByteArray())

        assertEquals(Digest.sha256(bytes), manifest.mods[0].sha256)
        assertEquals(bytes.size.toLong(), manifest.mods[0].size)
    }

    @Test
    fun `leaves everything else untouched`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())

        val manifest = ManifestReader.read(ManifestTool.stamp(template, dir).toByteArray())

        assertEquals(7, manifest.pack.version)
        assertEquals("47.4.2", manifest.minecraft.forge)
        assertEquals(listOf("-Xmx4G"), manifest.java.args)
        assertEquals("https://waterline/files/waterline.jar", manifest.mods[0].url)
    }

    @Test
    fun `fails loudly when a declared file is missing`(@TempDir dir: Path) {
        val e = assertThrows(ManifestException::class.java) { ManifestTool.stamp(template, dir) }
        assertTrue(e.message!!.contains("waterline.jar"))
    }

    @Test
    fun `a stamped manifest survives a sign and verify round trip`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())
        val stamped = ManifestTool.stamp(template, dir).toByteArray()

        val (priv, pub) = ManifestSignature.generateKeyPair()
        val signature = ManifestSignature.sign(stamped, priv)

        assertTrue(ManifestSignature.verify(stamped, signature, pub))
    }

    @Test
    fun `the stamped output is itself a readable manifest`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())
        ManifestReader.read(ManifestTool.stamp(template, dir).toByteArray())
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :launcher:test --tests '*ManifestToolTest*'`
Expected: FAIL — `ManifestTool` n'existe pas

- [x] **Step 3: Écrire l'outil**

`launcher/src/main/kotlin/fr/gabinsimond/waterline/launcher/tool/ManifestTool.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.tool

import fr.gabinsimond.waterline.launcher.manifest.ManifestException
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlinx.serialization.json.Json

/**
 * Outillage du développeur : fabriquer un manifeste, le signer, produire une paire de clés.
 *
 * <p>Il ne tourne jamais chez un joueur. Sa raison d'être est d'ôter à la main la seule partie
 * du manifeste qu'on ne peut pas écrire soi-même sans se tromper : les empreintes et les
 * tailles. Un manifeste dont les empreintes sont fausses produit un launcher qui retélécharge
 * tout à chaque lancement, en silence.
 */
object ManifestTool {

    private val json = Json { prettyPrint = true; encodeDefaults = true }

    /**
     * Recalcule `sha256` et `size` de chaque mod à partir du fichier de même nom trouvé dans
     * `filesDir`, et rend le manifeste réécrit. Tout le reste est conservé.
     */
    fun stamp(manifestJson: String, filesDir: Path): String {
        val manifest = ManifestReader.read(manifestJson.toByteArray())

        val stamped = manifest.mods.map { mod ->
            val path = filesDir.resolve(mod.file)
            if (!Files.isRegularFile(path)) {
                throw ManifestException("fichier introuvable pour l'empreinte : « ${mod.file} »")
            }
            mod.copy(sha256 = Digest.sha256(path), size = Files.size(path))
        }

        return json.encodeToString(PackManifest.serializer(), manifest.copy(mods = stamped))
    }

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isEmpty()) {
            usage()
            return
        }
        when (args[0]) {
            "keygen" -> {
                require(args.size == 2) { "usage : keygen <répertoire>" }
                val dir = Paths.get(args[1])
                Files.createDirectories(dir)
                val (priv, pub) = ManifestSignature.generateKeyPair()
                Files.write(dir.resolve("manifest-key.priv"), priv)
                Files.write(dir.resolve("manifest-key.pub"), pub)
                println("clés écrites dans $dir — manifest-key.priv ne quitte jamais cette machine")
            }

            "stamp" -> {
                require(args.size == 3) { "usage : stamp <manifest.json> <répertoire-des-jars>" }
                val manifest = Paths.get(args[1])
                val output = stamp(Files.readString(manifest), Paths.get(args[2]))
                Files.writeString(manifest, output)
                println("empreintes et tailles inscrites dans $manifest")
            }

            "sign" -> {
                require(args.size == 4) { "usage : sign <manifest.json> <clé-privée> <sortie.sig>" }
                val payload = Files.readAllBytes(Paths.get(args[1]))
                val key = Files.readAllBytes(Paths.get(args[2]))
                Files.write(Paths.get(args[3]), ManifestSignature.sign(payload, key))
                println("signature écrite dans ${args[3]}")
            }

            else -> usage()
        }
    }

    private fun usage() {
        println(
            """
            Usage :
              keygen <répertoire>                          produit une paire de clés ed25519
              stamp  <manifest.json> <répertoire-des-jars> inscrit empreintes et tailles
              sign   <manifest.json> <clé-privée> <sortie> signe le manifeste
            """.trimIndent())
    }
}
```

- [x] **Step 4: Rendre l'outil exécutable depuis Gradle**

Ajouter à `launcher/build.gradle` :

```groovy
tasks.register('manifestTool', JavaExec) {
    group = 'waterline'
    description = "Outil de manifeste : keygen, stamp, sign"
    classpath = sourceSets.main.runtimeClasspath
    mainClass = 'fr.gabinsimond.waterline.launcher.tool.ManifestTool'
}
```

Usage : `./gradlew :launcher:manifestTool --args="keygen ./secrets"`

- [x] **Step 5: Lancer les tests**

Run: `./gradlew :launcher:test --tests '*ManifestToolTest*'`
Expected: PASS — 5 tests

- [x] **Step 6: Vérifier l'outil de bout en bout à la main**

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :launcher:manifestTool --args="keygen /tmp/wl-keys"
ls /tmp/wl-keys   # manifest-key.priv et manifest-key.pub
```

Expected: les deux fichiers existent. **`manifest-key.priv` ne doit jamais entrer dans git** —
vérifier que le chemin choisi est hors du dépôt, ou l'ajouter à `.gitignore`.

- [x] **Step 7: Lancer toute la suite et commiter**

Run: `./gradlew :launcher:cleanTest :launcher:test`
Expected: PASS — l'ensemble du module

```bash
git add launcher
git commit -m "feat(launcher): outil de fabrication et de signature du manifeste"
```

---

### Task 9: Publier le manifeste signé sur le serveur

Sans manifeste servi quelque part, tout ce qui précède n'a rien à lire. Cette tâche ferme la
boucle et rend L2 immédiatement attaquable.

**Files:**
- Create: `infra/manifest/manifest.json` — le modèle versionné dans le dépôt
- Create: `infra/manifest/README.md` — la procédure de publication
- Modify: `.gitignore`
- Modify: `docs/serveur-de-test.md`

**Interfaces:**
- Consumes: `ManifestTool` (tâche 8)
- Produces: `https://pack.example.org/files/manifest.json` et son `.sig`

- [x] **Step 1: Interdire à la clé privée d'entrer dans git**

Ajouter à `.gitignore` :

```
secrets/
*.priv
```

- [x] **Step 2: Relever les URL canoniques des mods tiers**

Les empreintes doivent correspondre **exactement** aux fichiers que le launcher téléchargera.
On part donc des URL de Modrinth, jamais des copies posées à la main sur le serveur.

```bash
curl -s "https://api.modrinth.com/v2/project/valkyrien-skies/version" \
  | python3 -c "import sys,json;[print(v['version_number'], v['files'][0]['url']) for v in json.load(sys.stdin) if '1.20.1' in v['game_versions'] and 'forge' in v['loaders']]" | head -5

curl -s "https://api.modrinth.com/v2/project/kotlin-for-forge/version" \
  | python3 -c "import sys,json;[print(v['version_number'], v['files'][0]['url']) for v in json.load(sys.stdin) if '1.20.1' in v['game_versions'] and 'forge' in v['loaders']]" | head -5
```

Retenir la ligne `2.4.11` pour Valkyrien Skies et `4.12.0` pour Kotlin for Forge — les versions
du serveur de test, qui ne doivent pas dériver.

- [x] **Step 3: Écrire le modèle de manifeste**

`infra/manifest/manifest.json` — les `sha256` et `size` sont des valeurs bidon, la tâche 8 les
remplacera. Substituer les deux URL relevées à l'étape précédente.

```json
{
  "schema": 1,
  "pack": {
    "version": 1,
    "published": "2026-08-09T00:00:00Z",
    "notes": "Waterline 0.2.0 — compartiments, inondation et gîte"
  },
  "requiresLauncher": "0.1.0",
  "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
  "server": { "host": "waterline", "port": 25565, "name": "Waterline — banc d'essai" },
  "java": { "major": 17, "args": ["-Xmx4G", "-XX:+UseG1GC"] },
  "mods": [
    {
      "id": "waterline",
      "file": "waterline-forge-0.2.0.jar",
      "url": "https://pack.example.org/files/waterline-forge-0.2.0.jar",
      "sha256": "0000000000000000000000000000000000000000000000000000000000000000",
      "size": 0
    },
    {
      "id": "valkyrienskies",
      "file": "valkyrienskies-120-2.4.11.jar",
      "url": "<URL Modrinth relevée à l'étape 2>",
      "sha256": "0000000000000000000000000000000000000000000000000000000000000000",
      "size": 0
    },
    {
      "id": "kotlinforforge",
      "file": "kotlinforforge-4.12.0-all.jar",
      "url": "<URL Modrinth relevée à l'étape 2>",
      "sha256": "0000000000000000000000000000000000000000000000000000000000000000",
      "size": 0
    }
  ]
}
```

- [x] **Step 4: Constituer le lot et l'estampiller**

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :forge:build

mkdir -p /tmp/wl-stage
cp forge/build/libs/waterline-forge-0.2.0.jar /tmp/wl-stage/
curl -L -o /tmp/wl-stage/valkyrienskies-120-2.4.11.jar "<URL Modrinth VS2>"
curl -L -o /tmp/wl-stage/kotlinforforge-4.12.0-all.jar "<URL Modrinth KFF>"

./gradlew :launcher:manifestTool --args="stamp infra/manifest/manifest.json /tmp/wl-stage"
```

Expected: `infra/manifest/manifest.json` contient désormais les vraies empreintes et tailles.

> **Pourquoi télécharger les jars tiers plutôt qu'utiliser ceux du serveur** : l'empreinte du
> manifeste doit décrire le fichier que le launcher ira chercher chez Modrinth. Estampiller
> depuis une copie posée à la main garantirait une divergence silencieuse au premier écart.

- [x] **Step 5: Produire la paire de clés et signer**

```bash
./gradlew :launcher:manifestTool --args="keygen ./secrets"
./gradlew :launcher:manifestTool --args="sign infra/manifest/manifest.json ./secrets/manifest-key.priv infra/manifest/manifest.json.sig"
```

`./secrets/` est ignoré par git (étape 1). **`manifest-key.priv` ne doit jamais quitter cette
machine** : le perdre oblige à réémettre tous les launcheurs déployés, le divulguer permet à
quiconque de faire installer n'importe quel binaire aux joueurs.

- [x] **Step 6: Publier sur le serveur**

```bash
ssh root@SERVEUR 'mkdir -p /opt/waterline-files && chown minecraft:minecraft /opt/waterline-files'
scp forge/build/libs/waterline-forge-0.2.0.jar root@SERVEUR:/opt/waterline-files/
scp infra/manifest/manifest.json infra/manifest/manifest.json.sig root@SERVEUR:/opt/waterline-files/
ssh root@SERVEUR 'chown -R minecraft:minecraft /opt/waterline-files && ls -la /opt/waterline-files'
```

Seul le jar Waterline est publié : VS2 et Kotlin for Forge restent servis par Modrinth, ce qui
évite d'endosser leur redistribution.

- [x] **Step 7: Exposer en HTTPS**

Tailscale Serve fournit un certificat valide sans nginx ni certbot :

```bash
ssh root@SERVEUR 'tailscale serve --bg --set-path=/files /opt/waterline-files'
ssh root@SERVEUR 'tailscale serve status'
```

- [x] **Step 8: Vérifier de bout en bout**

```bash
curl -s https://pack.example.org/files/manifest.json | head -20
curl -sI https://pack.example.org/files/waterline-forge-0.2.0.jar | head -3
```

Expected: le manifeste s'affiche, le jar rend un `200` et le bon `Content-Length`.

Puis prouver que le cœur du launcher le lit vraiment — écrire
`launcher/src/test/kotlin/fr/gabinsimond/waterline/launcher/manifest/PublishedManifestTest.kt` :

```kotlin
package fr.gabinsimond.waterline.launcher.manifest

import java.nio.file.Files
import java.nio.file.Paths
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Le manifeste réellement publié doit être lisible par le lecteur réel.
 *
 * <p>Il est lu depuis le dépôt, pas depuis le réseau : ce test doit passer hors ligne. Sa
 * raison d'être est d'attraper le manifeste qu'on édite à la main et qu'on oublie
 * d'estampiller — cas où les empreintes restent à zéro et où le launcher retéléchargerait
 * tout à chaque lancement, en silence.
 */
class PublishedManifestTest {

    @Test
    fun `the published manifest is valid and stamped`() {
        val path = Paths.get("..", "infra", "manifest", "manifest.json")
        val manifest = ManifestReader.read(Files.readAllBytes(path))

        assertEquals(3, manifest.mods.size)
        assertEquals("1.20.1", manifest.minecraft.version)
        assertEquals("47.4.2", manifest.minecraft.forge)

        for (mod in manifest.mods) {
            assertTrue(mod.size > 0, "taille non estampillée pour ${mod.file}")
            assertTrue(mod.sha256 != "0".repeat(64), "empreinte non estampillée pour ${mod.file}")
        }
    }
}
```

Run: `./gradlew :launcher:test --tests '*PublishedManifestTest*'`
Expected: PASS

- [x] **Step 9: Documenter la procédure**

`infra/manifest/README.md` : reprendre les étapes 2 à 7 sous forme de marche à suivre, en
insistant sur l'ordre — estampiller **puis** signer, jamais l'inverse, sans quoi la signature
porte sur un manifeste périmé.

Ajouter à `docs/serveur-de-test.md`, sous « Exploitation », que
`https://pack.example.org/files/` sert le manifeste et le jar, et que
`tailscale serve status` en montre l'état.

- [x] **Step 10: Lancer toute la suite et commiter**

Run: `./gradlew :launcher:cleanTest :launcher:test`
Expected: PASS

```bash
git add .gitignore infra docs launcher
git commit -m "feat(infra): manifeste signé publié sur le serveur par Tailscale Serve"
```

---

## Amendements apportés à l'exécution

Plan exécuté intégralement — 65 tests verts dans le module. Quatre écarts.

**1. Le contrôle des noms de fichiers est passé d'une liste noire à une liste blanche
(tâche 2).** Le test l'a mis en défaut : en JSON, `"a\b.jar"` ne désigne pas un antislash suivi
d'un `b` mais un **retour arrière**. Le nom arrivait donc sans le moindre séparateur et
franchissait un contrôle qui ne cherchait que `/` et `\`. Une liste noire oblige à deviner tout
ce qui est dangereux et on en oublie toujours ; le motif `[A-Za-z0-9][A-Za-z0-9._+-]*` rejette
d'un seul geste séparateurs, caractères de contrôle, espaces, point initial et renvoi au parent.

**2. La tâche Gradle `manifestTool` partait du répertoire du module (tâche 8).** `infra/…`
pointait donc dans le vide. Corrigé par `workingDir = rootProject.projectDir`, pour que les
chemins soient relatifs à la racine comme on les tape.

**3. La clé publique vit dans le dépôt, et la signature est prouvée hors ligne (tâche 9).** Le
plan gardait les deux clés dans `secrets/`. Or seule la privée est secrète : la publique est
précisément ce que le launcher embarquera. La mettre dans `infra/manifest/` permet à
`PublishedManifestTest` de vérifier la signature réelle du manifeste réel, sans réseau — ce qui
attrape le manifeste modifié après signature, faute qui rendrait le pack ininstallable pour
tout le monde.

**4. Les URL Modrinth se relèvent par chargeur, pas par nom de fichier (tâche 9).** Le format
de version est `1.20.1-forge-2.4.11`, et surtout **Forge et Fabric publient le même nom de
fichier** `valkyrienskies-120-2.4.11.jar`. Se fier au nom donnerait une chance sur deux
d'installer la version Fabric. Consigné dans `infra/manifest/README.md`.

---

## Ce que ce plan ne couvre pas

| Plan | Contenu | Prérequis |
|---|---|---|
| **L2 — L'installation réelle** | Manifeste de versions Mojang, assets, bibliothèques, natives, pose de Forge, JRE 17, exécution atomique du plan | ce plan |
| **L3 — Le launcher** | Chaîne d'authentification, lancement effectif, interface Compose, auto-mise à jour, `jpackage` et matrice GitHub Actions | L1 et L2 |

Rien ici n'ouvre de connexion réseau. C'est délibéré : à l'issue de ce plan, tout ce qui décide
de quelque chose dans le launcher est prouvé, et il ne restera plus qu'à brancher des octets
dessus.
