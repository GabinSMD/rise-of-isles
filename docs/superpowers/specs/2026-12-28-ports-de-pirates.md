# Des ports de pirates

**Date** : 2026-12-28
**Vient de** : Gabin, le 28/12/2026 : les structures sont « trop simple/modern pas assez a l'époque pirate
médiéval type pirate des caraïbe ». Les détails sont des choix de Claude.

Deux dessins ont précédé celui-ci. Gabin a jugé le premier « encore trop plat […] trop classique », puis a
retenu, sur deux essais, la taverne : « créer plein de batiment de ce type avec du relief ».

## Ce qu'on obtient

Deux villes de dix-huit ouvrages, de la même main et de couleurs différentes. Aucune maison n'est pareille.

- **Port-Braise, le repaire** (`repaire.py`, `sirene.py`). Pierre sombre, bois et ardoise. La taverne « La
  Sirène Noyée », une maison-tour, une cabane sur pilotis, deux maisons jumelles, une maison à passage voûté,
  une forge à grande cheminée, un chantier naval, un phare de guingois. Sur le rivage, **le Nid** : quatre
  épaves empilées sur un rocher, et le hameau qui s'y accroche.
- **Fort-Galet, la ville coloniale** (`villa.py`, `posada.py`, `fort.py`). Pierre blanche, enduits vifs et
  tuiles rouges. Une posada à patio, une douane à horloge, une église à flèche, un four en bouteille, un phare
  rayé. Sur le rivage, **un fort en étoile** de 57 blocs : tours rondes, hourds de bois, châtelet et donjon.

## Comment c'est dessiné

- **Un bâtiment est fait de plusieurs corps** (`corps.py`) : chacun a son plan, ses étages, son toit. Les
  étages avancent sur la rue, et les toits se croisent.
- **Une façade a trois plans** (`maitre.py`) : l'enduit en retrait, la charpente devant, puis volets,
  jardinières, balcons et consoles.
- **Un toit est galbé** : presque plat à l'égout, raide au faîte, creusé au milieu, avec des lucarnes.

## Les modèles

- Castillo San Felipe de Barajas (Carthagène) et El Morro (San Juan), pour le fort ; Trinidad (Cuba), pour
  Fort-Galet. La baie des naufragés et l'île de la Tortue de *Pirates des Caraïbes*, pour Port-Braise.
- Pour la manière : l'auberge médiévale de BlueNerd et Pirate Cove de Razzleberries, regardées en images.
  Rien n'en est copié.

Aucun ensemble libre de port ou de fort pirate n'existe pour Minecraft 1.20.1 sans blocs d'un autre mod. Les
navires de Valkyrien Pirates (MIT) servent encore : deux à quai, quatre en épaves dans le Nid. Le reste est
dessiné par `scripts/batir_ports.py` et le dossier `scripts/ports`.

## Les choix qui comptent

- **Le fort et le Nid sont à cheval sur le rivage** (`TownPlan.offshore`), la porte vers la ville. Leurs murs
  descendent jusqu'au fond dans leur propre pierre.
- **Les grandes pièces se placent d'abord**, les maisons ensuite : elles trouvent toujours un coin de terre.
- **La ville se range de huit façons** au plus, jusqu'à ce que chaque ouvrage ait sa place et sa rue. Les îles
  étroites en ont besoin depuis que les maisons sont plus grandes.
- **Une maison se pose au niveau de sa porte**, et n'entaille la pente qu'autour de ses murs.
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
