# Les habitants : une fenêtre pour leur parler, et des habits de marins

**Date** : 2026-12-29 · **Version** : 0.32.0
**Demande** : parler aux habitants dans une vraie interface plutôt que dans le chat, et voir des pirates et des
corsaires plutôt que des villageois de Minecraft.

## Parler

- Un clic droit ouvre une carte en bas de l'écran : son visage, son nom, son métier, sa phrase, nos réponses. Le monde reste visible derrière.
- Une seule réponse en or, celle pour laquelle on vient : les contrats, le comptoir, l'étal, la barque.
- Il s'arrête et nous regarde. La fenêtre se ferme si l'on s'éloigne de plus de 8 blocs ou si l'on est blessé.
- Un refus (« Rien à vendre au soleil ») se dit dans la fenêtre. Les reçus d'achat restent dans le chat.
- Même allure et même couleur choisie par le joueur que les autres écrans (`Look`, `Palette`).

## Les habits

- Quinze tenues, homme et femme, quatre visages : 120 apparences, avec tricornes, foulards, barbes et basques en relief.
- Port-Braise tient du repaire de pirates, Fort-Galet de la ville de corsaires.
- Tout est dessiné par `scripts/habiller_habitants.py`. L'ambiance vient des films et jeux de pirates ; aucun personnage, nom ni image n'en est repris.
- Le métier écrit dans le nom choisit la tenue. Dans le paquet de l'île de départ, un habitant (`gens`) peut préciser `tenue` (« corsaire ») et `femme` (vrai ou faux).
- Un habitant sans texte dit une phrase courte de son métier.

## Choix techniques

- `waterline:townsman` hérite du villageois : il garde son métier, ses horaires et son lit. Les anciens villageois du mod sont remplacés dès qu'ils sont chargés, sans commande.
- Le serveur tient la conversation (`mc.folk.Talk`) : l'écran affiche une page et renvoie le numéro choisi. Protocole 14 : client et serveur se mettent à jour ensemble.
- Regardés : Easy NPC et InteractEntity, libres (MIT), mais ce sont des éditeurs de PNJ à part, sans lien avec nos ports ni nos contrats. Aucun jeu d'apparences de pirates sous licence libre n'a été trouvé.

## Essai

`scripts/essai_habitants.py --joueur`, un serveur et un vrai client dans un monde plat.
