package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.launch.DirectGame
import fr.gabinsimond.waterline.launcher.launch.tail
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.microsoft.MicrosoftAccount
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.state.Settings
import java.net.SocketException
import java.net.URI

/** Ouvrir le jeu nous-mêmes, du compte Microsoft jusqu'au serveur. */
interface DirectPlay {
    val lastName: String?

    /** La session du joueur, ou `null` s'il doit se connecter. */
    fun session(): Session?

    /** Attend que le joueur se connecte. `null` : il a renoncé. */
    fun signIn(browse: (URI) -> Unit): Session?
    fun giveUp()
    fun signOut()

    fun install(manifest: PackManifest, onStep: (String, Int, Int) -> Unit)
    fun start(manifest: PackManifest, session: Session, settings: Settings): Process
    fun lastWords(): String
}

class MicrosoftDirectPlay(private val account: MicrosoftAccount, private val game: DirectGame) : DirectPlay {

    @Volatile
    private var signIn: MicrosoftAccount.SignIn? = null

    override val lastName get() = account.lastName
    override fun session() = account.session()

    override fun signIn(browse: (URI) -> Unit): Session? {
        val mine = account.SignIn()
        signIn = mine
        return try {
            browse(mine.page)
            mine.await()
        } catch (e: SocketException) {
            if (signIn == null) null else throw e
        } finally {
            mine.close()
        }
    }

    override fun giveUp() {
        val mine = signIn
        signIn = null
        mine?.close()
    }

    override fun signOut() = account.signOut()
    override fun install(manifest: PackManifest, onStep: (String, Int, Int) -> Unit) = game.install(manifest, onStep)
    override fun start(manifest: PackManifest, session: Session, settings: Settings) = game.start(manifest, session, settings)
    override fun lastWords() = tail(game.output)
}
