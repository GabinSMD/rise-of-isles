package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.mojang.ProfileMerger
import fr.gabinsimond.waterline.launcher.mojang.VersionProfileReader
import fr.gabinsimond.waterline.launcher.mojang.librariesFor
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.plan.hasWork
import java.nio.file.Files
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
        val manifest = try {
            PackSource(manifestUrl, downloader).read()
        } catch (e: PackRefused) {
            fail(e.message!!)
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

        val pack = PackInstaller(root, downloader)
        if (!pack.plan(manifest).hasWork()) {
            say("Mods", "déjà conformes")
        }
        pack.installMods(manifest) { file, done, total -> say("Mods", "$file ($done / $total)") }

        say("Terminé", "installation prête dans $root")
        say("Serveur", "${manifest.server.host}:${manifest.server.port}")
    }

    private fun say(step: String, message: String) = println("[%-11s] %s".format(step, message))

    private fun fail(message: String): Nothing {
        System.err.println(message)
        kotlin.system.exitProcess(1)
    }
}
