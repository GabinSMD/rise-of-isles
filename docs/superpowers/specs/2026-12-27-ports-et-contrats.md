# Ports et contrats : première tranche

**Date** : 2026-12-27
**Statut** : programmé, essai par un joueur à faire
**Suite** : [comptoir, équipages, canons, îles](2026-12-27-conquete.md)
**Vient de** : l'étape « Livrer » du plan, demandée par Gabin le 27/12/2026

## Ce qui est en jeu

- **Deux ports**, Port-Braise et Fort-Galet. Un opérateur les fonde sur le rivage de son choix.
- **Trois contrats toujours affichés** : un courrier (court, faisable en canot), une cargaison
  (lourde, par navire), une épave (à repêcher, un seul port suffit). Les trois se font seul.
- **Un contrat à la fois, sans date limite, sans pénalité.** Le tableau change quand on a livré,
  jamais quand on le rouvre.
- **Des objets réels** : lettres, caisses et doublons se portent et se perdent. Une caisse pèse
  1,5 tonne dans la cale, et le navire s'enfonce d'autant.

## Les choix qui comptent

- **Une cargaison ne se livre que posée à bord d'un navire à quai** (40 blocs, tout le long du ponton). Dans un sac, elle
  ne pèserait rien et un canot suffirait.
- **Chaque lettre et chaque caisse porte le numéro de son contrat.** C'est ce qui empêche d'être
  payé deux fois. Conséquence assumée : une caisse volée ne vaut encore rien pour le voleur.
- **Le serveur décide de tout.** L'écran affiche un texte rédigé par le serveur et lui renvoie le
  bouton pressé. `/contrat` passe par le même code.
- **Les règles sont dans `core.port`**, sans Minecraft : montants, durées, choix du fond d'une épave.
- **Le tableau des contrats suit la maquette** : bois, drap vert, parchemin. Les matelots et la
  production de l'île, présents sur la maquette, n'existent pas et ne sont donc pas affichés.

## Ce qui n'est pas là, et pourquoi

| Absent | Raison |
|---|---|
| Le contrat de filon | « Un peu de minage » n'est pas tranché par Gabin |
| L'habillage selon le pavillon | Pas tranché : un seul habillage pour tous |
| La revente d'une caisse volée | Demande le combat en mer, et une règle contre l'abus au port de départ |

## À régler en jouant

Les montants et les durées sont des estimations, calculées sur les 3 blocs par seconde mesurés dans
l'essai automatique. Ils sont tous dans `ContractBoard` et `WreckSite`.
