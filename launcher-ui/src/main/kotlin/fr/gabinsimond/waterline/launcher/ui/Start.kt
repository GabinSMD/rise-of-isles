package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.state.Tint
import fr.gabinsimond.waterline.launcher.update.LauncherUpdate
import fr.gabinsimond.waterline.launcher.update.Newer
import java.net.URLClassLoader
import java.net.http.HttpClient
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.jar.JarFile
import kotlin.concurrent.thread

/*
 * Ce qui s'ouvre avant la fenêtre : la dernière version du launcher, si ce n'est pas celle-ci.
 *
 * Elle est chargée dans ce même programme, sans en démarrer un autre : le micro sous macOS, le nom et
 * l'icône sous Windows tiennent à lui. Rien de Compose ni de JavaFX ne doit donc être touché ici : leur
 * code natif ne se charge qu'une fois, et c'est la version choisie qui en a besoin.
 */

/** La version déjà chargée, pour ne jamais la recharger, même si le jar se trompe sur son propre numéro. */
private const val LOADED = "waterline.launcher.charge"

private const val ANSWER_MILLIS = 5_000L
private const val SPLASH_AFTER_MILLIS = 800L
private const val STALLED_MILLIS = 20_000L

internal fun updateDirectory(): Path = gameDirectory().resolve("launcher/version")

/** `null` quand c'est l'application installée qui tourne, et non une version posée à côté. */
internal fun loadedVersion(): LauncherVersion? = System.getProperty(LOADED)?.let { LauncherVersion.parse(it) }

fun main(args: Array<String>) {
    val manifest = packUrlOrNull() ?: return main()
    val update = LauncherUpdate(
        updateDirectory(), maxOf(loadedVersion() ?: LauncherVersion.CURRENT, LauncherVersion.CURRENT),
        downloader = Downloader(
            HttpClient.newBuilder().connectTimeout(Duration.ofMillis(ANSWER_MILLIS))
                .followRedirects(HttpClient.Redirect.NORMAL).build()))

    // D'abord la version déjà posée : c'est elle, la plus récente, qui sait le mieux chercher la suivante.
    val splash = Splash(Tint.read(gameDirectory()))
    val next = update.installed() ?: fetch(update, manifest, splash)
    val start = next?.let { load(update, it) }
    splash.closeBehindNextWindow()
    if (start != null) start(args) else main()
}

/** Le serveur muet, la connexion coupée ou « Plus tard » : on ouvre ce que l'on a. */
private fun fetch(update: LauncherUpdate, manifest: String, splash: Splash): Newer? = try {
    val asked = System.nanoTime()
    val search = inBackground("launcher-version") { update.offered(manifest) }
    var answer = search.await(SPLASH_AFTER_MILLIS) { true }
    if (answer == null) {
        splash.show("On cherche la dernière version")
        answer = search.await(Long.MAX_VALUE) { !splash.later && millisSince(asked) < ANSWER_MILLIS }
    }
    val newer = answer?.value
    newer?.also {
        splash.show("Mise à jour ${it.version}")
        var received = 0L
        var moved = System.nanoTime()
        val download = inBackground("launcher-telechargement") {
            update.install(it) { bytes -> received = bytes; moved = System.nanoTime() }
        }
        val done = download.await(Long.MAX_VALUE) {
            splash.progress(received, it.size)
            !splash.later && millisSince(moved) < STALLED_MILLIS
        }
        if (done == null) return null
    }
} catch (e: ExecutionException) {
    System.err.println("mise à jour du launcher remise à plus tard : ${e.cause}")
    null
}

/** La porte d'entrée de cette version, ou `null` si ce Java ne sait pas l'ouvrir. */
private fun load(update: LauncherUpdate, newer: Newer): ((Array<String>) -> Unit)? = try {
    update.trying(newer)
    val name = JarFile(newer.jar.toFile()).use { it.manifest.mainAttributes.getValue("Main-Class") }
    val loader = URLClassLoader(arrayOf(newer.jar.toUri().toURL()), ClassLoader.getPlatformClassLoader())
    val entry = Class.forName(name, true, loader).getMethod("main", Array<String>::class.java)
    useLoader(loader)
    System.setProperty(LOADED, newer.version.toString())
    println("launcher ${newer.version} ouvert par ${LauncherVersion.CURRENT}")
    ({ args -> entry.invoke(null, args) })
} catch (e: Exception) {
    System.err.println("launcher ${newer.version} impossible à ouvrir : $e")
    null
} catch (e: LinkageError) {
    System.err.println("launcher ${newer.version} impossible à ouvrir : $e")
    null
}

private class Found<T>(val value: T)

private fun <T> inBackground(name: String, work: () -> T): FutureTask<Found<T>> =
    FutureTask { Found(work()) }.also { thread(isDaemon = true, name = name) { it.run() } }

/** `null` au bout de [limit], ou dès que [goOn] répond non : le travail est alors abandonné. */
private fun <T> FutureTask<Found<T>>.await(limit: Long, goOn: () -> Boolean): Found<T>? {
    val begun = System.nanoTime()
    while (goOn()) {
        try {
            return get(100, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            if (millisSince(begun) >= limit) return null
        }
    }
    cancel(true)
    return null
}

private fun millisSince(nanos: Long) = (System.nanoTime() - nanos) / 1_000_000
