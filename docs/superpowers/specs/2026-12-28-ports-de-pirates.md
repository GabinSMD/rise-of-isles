# Des ports de pirates

**Date** : 2026-12-28
**Vient de** : Gabin, le 28/12/2026 : les structures sont « trop simple/modern pas assez a l'époque pirate
médiéval type pirate des caraïbe ». Les détails sont des choix de Claude.

## Ce qu'on obtient

Deux villes de dix-huit ouvrages, qui ne se ressemblent plus.

- **Port-Braise, le repaire.** Maisons de bois et de torchis aux étages en surplomb, taverne « La Sirène
  Noyée » sous un mât de navire et son pavillon noir, entrepôt couvert d'une coque retournée, chantier naval
  avec un navire en charpente, phare à brasier. Sur le rivage, **le Nid** : quatre épaves empilées, des
  passerelles et des lanternes, 47 blocs de côté.
- **Fort-Galet, la ville coloniale.** Murs ocre, roses ou blancs usés par le sel, tuiles rouges, balcons,
  posada, douane, église à clocher. Sur le rivage, **un fort en étoile** de 57 blocs : murailles en talus
  dans la mer, échauguettes, canons, donjon, caserne.

## Les modèles

- Castillo San Felipe de Barajas (Carthagène) et El Morro (San Juan), pour le fort ; Trinidad (Cuba), pour
  les maisons de Fort-Galet.
- La baie des naufragés et l'île de la Tortue de *Pirates des Caraïbes*, pour l'idée du Nid et de
  Port-Braise. Rien n'en est copié.

Aucun ensemble libre de port ou de fort pirate n'existe pour Minecraft 1.20.1 sans blocs d'un autre mod. Les
navires de Valkyrien Pirates (MIT) servent encore : deux à quai, quatre en épaves dans le Nid. Le reste est
dessiné par `scripts/batir_ports.py` et le dossier `scripts/ports`.

## Les choix qui comptent

- **Le fort et le Nid sont à cheval sur le rivage** (`TownPlan.offshore`), la porte vers la ville. Leurs murs
  descendent jusqu'au fond dans leur propre pierre.
- **Les grandes pièces se placent d'abord**, les maisons ensuite : elles trouvent toujours un coin de terre.
- **Les ruelles serpentent.** Elles suivent le chemin le plus doux et contournent les buttes, au lieu de
  filer droit. Chaque porte est sur une rue, vérifié par un test.
- **Aucun nombre du relief ne change** : les îles d'un monde ouvert restent les mêmes.

## Rebâtir un monde déjà ouvert

`/naval port rebatir confirmer` démonte ce que le port avait bâti, et seulement cela, puis bâtit les nouvelles
villes. Le terrain redevient celui du générateur, sans ses arbres. Les anciens habitants s'en vont, même ceux
dont la maison n'était pas chargée ce jour-là. Un coffre non vide arrête tout avant de commencer. Il n'y a
pas de retour en arrière : sauvegarder d'abord.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Des villes sur les autres îles | Elles sont à prendre et à bâtir par les équipages |
