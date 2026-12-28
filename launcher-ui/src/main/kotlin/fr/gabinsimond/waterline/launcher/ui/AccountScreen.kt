package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.server.Member

/** Où en est le compte Discord. */
sealed interface Identity {
    /** Pas de capitainerie connue, ou pas encore de réponse : on ne montre rien. */
    data object Unknown : Identity
    data class Out(val trouble: String? = null) : Identity
    data object SigningIn : Identity
    data class In(val member: Member) : Identity
}

/** L'onglet du compte. Se connecter se fait dans le navigateur, jamais ici. */
@Composable
fun AccountScreen(identity: Identity, onSignIn: () -> Unit, onSignOut: () -> Unit, onLink: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            Title("Ton compte", 44)
            Spacer(Modifier.size(34.dp))
            when (identity) {
                Identity.Unknown -> BasicText("Un instant…", style = text(22))
                is Identity.Out -> {
                    BasicText("Avec ton compte Discord, le même que sur le site.", style = text(22))
                    Spacer(Modifier.size(24.dp))
                    Plank("Se connecter", true, Modifier.width(430.dp), onSignIn)
                    Spacer(Modifier.size(18.dp))
                    identity.trouble?.let { BasicText(it, style = text(20, Ink.Amber, bold = true)) }
                }
                Identity.SigningIn -> {
                    BasicText("Ton navigateur est ouvert. Accepte la connexion, puis reviens ici.", style = text(22))
                    Link("La page n'est pas venue ? Rouvrir", onSignIn)
                }
                is Identity.In -> {
                    BasicText("Bienvenue, ${identity.member.nom}.", style = text(24, bold = true))
                    Spacer(Modifier.size(24.dp))
                    Minecraft(identity.member, onLink)
                    Spacer(Modifier.weight(1f))
                    Link("Se déconnecter", onSignOut)
                }
            }
        }
    }
}

@Composable
private fun Minecraft(member: Member, onLink: () -> Unit) {
    val captain = member.capitaine
    Sheet(Modifier.width(560.dp)) {
        if (captain != null) {
            BasicText(captain.nom, style = text(24, Ink.Brown, bold = true))
            val crew = captain.equipageNom
            BasicText(
                if (crew == null) "Sans équipage" else "${if (captain.role == "capitaine") "Capitaine" else "Marin"}, $crew",
                style = text(20, Ink.Brown))
        } else {
            BasicText("Ton Minecraft n'est pas relié", style = text(24, Ink.Brown, bold = true))
            BasicText("Entre sur le serveur depuis ce launcher : il se relie tout seul.", style = text(20, Ink.Brown))
        }
    }
    if (captain == null) {
        Spacer(Modifier.size(12.dp))
        Link("J'ai un code /lier", onLink)
    }
}
