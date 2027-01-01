package fr.gabinsimond.waterline.launcher.ui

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

/** Le compte Discord. Se connecter se fait dans le navigateur, jamais ici. */
@Composable
fun AccountScreen(identity: Identity, actions: Actions) {
    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 104.dp, bottom = 40.dp)) {
        Title("Votre compte", 64)
        Spacer(Modifier.size(28.dp))
        when (identity) {
            Identity.Unknown -> BasicText("Un instant…", style = text(20))
            is Identity.Out -> {
                BasicText("Avec votre compte Discord, le même que sur le site.", style = text(20))
                Spacer(Modifier.size(24.dp))
                BigButton("Se connecter", true, Modifier.width(330.dp), actions.signIn)
                Spacer(Modifier.size(18.dp))
                identity.trouble?.let { BasicText(it, style = text(18, Ink.Coral, bold = true)) }
            }
            Identity.SigningIn -> {
                BasicText("Votre navigateur est ouvert. Acceptez la connexion, puis revenez ici.", style = text(20))
                Spacer(Modifier.size(8.dp))
                Link("La page n'est pas venue ? Rouvrir", actions.signIn)
            }
            is Identity.In -> {
                BasicText("Bienvenue, ${identity.member.nom}.", style = text(22, bold = true))
                Spacer(Modifier.size(28.dp))
                Minecraft(identity.member, actions.link)
                Spacer(Modifier.weight(1f))
                Link("Se déconnecter", actions.signOut)
            }
        }
    }
}

@Composable
private fun Minecraft(member: Member, onLink: () -> Unit) {
    val captain = member.capitaine
    if (captain != null) {
        BasicText(captain.nom, style = text(24, Ink.Glow, bold = true))
        BasicText(crewLine(captain.equipageNom, captain.role) ?: "Sans équipage", style = text(18, Ink.Mist))
    } else {
        BasicText("Votre Minecraft n'est pas relié", style = text(24, Ink.Glow, bold = true))
        BasicText("Entrez sur le serveur depuis ce launcher : il se relie tout seul.", style = text(18, Ink.Mist))
        Spacer(Modifier.size(12.dp))
        Link("J'ai un code /lier", onLink)
    }
}

internal fun crewLine(crew: String?, role: String?): String? =
    crew?.let { "${if (role == "capitaine") "Capitaine" else "Marin"}, $it" }
