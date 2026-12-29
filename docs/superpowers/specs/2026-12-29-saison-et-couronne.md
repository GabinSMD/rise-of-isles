# La fin d'une saison

**Date** : 2026-12-29
**Vient de** : la liste de ce qui manque avant d'ouvrir à de vrais joueurs, validée par Gabin. La durée (huit semaines)
vient du plan. Le déroulé de la fin est un choix de Claude, tout y est réglable.

Une saison, une couronne et des îles qui se libèrent existaient depuis la 0.7.0. La 0.21.0 en fait un rendez-vous, et
en garde la trace.

## Ce qui se passe

| Quand | Quoi |
|---|---|
| Première île prise | La saison commence |
| Sept jours, un jour et une heure avant la fin | Une annonce à tous, sur Discord aussi |
| Le dernier soir, à l'heure des batailles (21 h) | Les dernières batailles se jouent, puis le premier est couronné |
| Juste après | Les îles se libèrent. Personne ne peut en prendre pendant 24 heures |
| Le lendemain, à la même heure | La saison suivante est ouverte, à égalité pour tous |

## Les choix qui comptent

- **Une saison finit un soir**, jamais à l'heure exacte où la première île fut prise, qui peut tomber à quatre heures du
  matin.
- **La couronne attend la dernière bataille.** Pendant ce temps, on ne prend plus d'île libre.
- **Se cacher ne sauve pas une couronne.** D'ordinaire, une bataille sans défenseurs est remise d'un jour. Le dernier
  soir, elle a lieu.
- **Un blocus dont la bataille tomberait après la fin est refusé**, et la raison est dite.
- **La dernière semaine de ravitaillement se compte au couronnement** : rafler des îles vides une heure avant ne sert à rien.
- **Seule la conquête repart de zéro** : pavillons, sièges, primes et loi. Équipages, navires, doublons et bâtiments
  restent. Une île libre n'est plus protégée : c'est dit la veille, le temps de vider ses coffres.
- **Du prestige, pas des armes.** Le roi gagne une couronne devant son nom jusqu'au roi suivant, des fusées, et son nom dans la pierre.

## Ce qui reste des rois

- **La stèle**, à deux pas du tableau de chaque port. Elle se dresse au premier couronnement et porte le dernier nom.
  Un clic ouvre le palmarès.
- **Le palmarès**, dans l'écran de la couronne et avec `/couronne palmares` : saison, équipage, îles, date et marins,
  en toutes lettres. Un équipage dissous y reste.

## Se tromper

`/naval couronner` finit la saison tout de suite. `/naval decouronner` la reprend telle qu'elle était, pavillons compris,
tant que personne n'a pris d'île depuis. Une saison allée à son terme ne se reprend qu'après avoir allongé
`semainesParSaison`.

## Réglages

`serverconfig/waterline-server.toml` : `semainesParSaison`, `heuresEntreSaisons`, `heureDesBatailles`, `fuseau`.

## Ce qui existe ailleurs

Rien trouvé pour Forge 1.20.1. [EzSeasons](https://modrinth.com/plugin/ezseasons) (MIT) annonce et déclenche des remises
à zéro, mais pour Bukkit et sans vainqueur. [Factions Proper](https://modrinth.com/mod/factions-proper) interdit l'usage
commercial. Rien n'en a été repris.

## Essais

- `ConquestTest`, sans Minecraft : annonces, dernier soir, trêve, retour en arrière.
- `scripts/essai_serveur.py … --joueur --iles` : un vrai client est couronné, lit la stèle et ouvre le palmarès.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Une récompense à dépenser | Un avantage pour le vainqueur verrouillerait la saison suivante |
| Le palmarès sur le site | Les couronnes y arrivent déjà comme nouvelles ; la page viendra avec les premiers rois |
