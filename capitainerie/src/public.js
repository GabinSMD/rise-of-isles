import { Refus, estNom, estUuid, lire } from './outils.js';

/** Sans rapport depuis ce délai, le serveur est tenu pour fermé : quatre rapports manqués. */
export const SILENCE = 45_000;

export async function etat(base, maintenant) {
  const { results } = await base.prepare(
    "SELECT cle, valeur, quand FROM etat WHERE cle IN ('serveur', 'annonce', 'maintenance')").all();
  const lu = Object.fromEntries(results.map(l => [l.cle, { valeur: JSON.parse(l.valeur), quand: l.quand }]));
  const s = lu.serveur, vivant = !!s && maintenant - s.quand < SILENCE;
  const maintenance = lu.maintenance?.valeur === true;
  return {
    ouvert: vivant && !maintenance,
    joueurs: vivant ? s.valeur.joueurs.length : 0,
    max: s?.valeur.max ?? null,
    navires: vivant ? s.valeur.navires : null,
    version: s?.valeur.version ?? null,
    vuLe: s?.quand ?? null,
    maintenance,
    annonce: lu.annonce?.valeur ? { texte: lu.annonce.valeur, quand: lu.annonce.quand } : null,
  };
}

export const equipages = async base => (await lire(base, 'equipages'))?.valeur ?? [];
export const iles = async base => (await lire(base, 'iles'))?.valeur ?? [];

/** Une fiche telle que tous peuvent la lire : `prive` n'est que pour son joueur, voir `relie`. */
export const publique = ({ prive, ...fiche }) => fiche;

export const capitaine = async (base, qui) => publique(await ficheEntiere(base, qui));

export async function ficheEntiere(base, qui) {
  const ligne = estUuid(qui)
    ? await base.prepare('SELECT fiche FROM capitaines WHERE uuid = ?').bind(qui).first()
    // Un pseudo peut changer de mains : le dernier vu l'emporte.
    : estNom(qui) && await base.prepare(
      'SELECT fiche FROM capitaines WHERE nom = ? ORDER BY quand DESC LIMIT 1').bind(qui).first();
  if (!ligne) throw new Refus(404, "Ce capitaine n'a pas encore pris la mer.");
  const fiche = JSON.parse(ligne.fiche);
  if (fiche.equipage) {
    fiche.equipageNom = (await equipages(base)).find(e => e.id === fiche.equipage)?.nom ?? null;
  }
  return fiche;
}

/** Un joueur tout neuf a sa fiche avant le prochain rapport. */
export const inscrire = (base, uuid, nom, maintenant) =>
  base.prepare('INSERT OR IGNORE INTO capitaines VALUES (?1, ?2, NULL, ?3, ?4)')
    .bind(uuid, nom, JSON.stringify({ uuid, nom }), maintenant);

export async function equipage(base, id) {
  const trouve = (await equipages(base)).find(e => e.id === id);
  if (!trouve) throw new Refus(404, "Cet équipage n'existe pas.");
  const { results } = await base.prepare(
    'SELECT fiche FROM capitaines WHERE equipage = ? ORDER BY nom LIMIT 200').bind(id).all();
  return { ...trouve, membres: results.map(l => publique(JSON.parse(l.fiche))),
    iles: (await iles(base)).filter(i => i.equipage === id) };
}

/** Les marins de la saison en cours, du plus expérimenté au moins. Une vieille fiche ne compte pas. */
export async function marins(base) {
  const { results } = await base.prepare(`SELECT fiche FROM capitaines
    WHERE fiche ->> '$.rang.experience' > 0
      AND fiche ->> '$.rang.saison' = (SELECT max(fiche ->> '$.rang.saison') FROM capitaines)
    ORDER BY fiche ->> '$.rang.experience' DESC, nom LIMIT 20`).all();
  const nomme = Object.fromEntries((await equipages(base)).map(e => [e.id, e.nom]));
  const lus = results.map(l => JSON.parse(l.fiche));
  return { saison: lus[0]?.rang.saison ?? null, marins: lus.map(({ uuid, nom, equipage, rang }) => ({
    uuid, nom, titre: rang.titre, experience: rang.experience, equipage: equipage ?? null,
    equipageNom: nomme[equipage] ?? null })) };
}

/** Au-delà, on ne remonte pas chercher : le journal n'a pas d'index par joueur. */
const MEMOIRE = 5000;

/** Ce que seul son compte montre : sa place dans la saison, et ce qu'on a raconté de lui. */
export async function carnet(base, { uuid, rang }) {
  const [place, nouvelles] = await base.batch([
    base.prepare(`SELECT count(*) AS marins, 1 + coalesce(sum(fiche ->> '$.rang.experience' > ?2), 0) AS place FROM capitaines
      WHERE fiche ->> '$.rang.saison' = ?1 AND fiche ->> '$.rang.experience' > 0`).bind(rang?.saison ?? -1, rang?.experience ?? 0),
    base.prepare(`SELECT quand, genre, texte FROM evenements
      WHERE joueur = ?1 AND n > (SELECT coalesce(max(n), 0) FROM evenements) - ?2 ORDER BY n DESC LIMIT 6`).bind(uuid, MEMOIRE),
  ]);
  return { ...(rang?.experience > 0 ? place.results[0] : { marins: null, place: null }), nouvelles: nouvelles.results };
}

/** Les annonces du panel n'y sont pas : `etat` les donne déjà, et elles se retirent. */
export async function journal(base, apres) {
  const colonnes = 'SELECT n, quand, genre, texte, joueur, equipage, rendezvous FROM evenements';
  const demande = apres === null
    ? base.prepare(`${colonnes} WHERE genre <> 'annonce' ORDER BY n DESC LIMIT 50`)
    : base.prepare(`${colonnes} WHERE n > ? AND genre <> 'annonce' ORDER BY n LIMIT 50`).bind(apres);
  return (await demande.all()).results;
}

/** Rend le corps d'une lecture publique, ou undefined si l'adresse n'en est pas une. */
export async function lecture(base, chemin, apres, maintenant) {
  const [genre, id, trop] = chemin;
  if (trop !== undefined) return undefined;
  if (id === undefined) {
    if (genre === 'etat') return etat(base, maintenant);
    if (genre === 'equipages') return { equipages: await equipages(base) };
    if (genre === 'iles') return { iles: await iles(base) };
    if (genre === 'marins') return marins(base);
    if (genre === 'journal') return { evenements: await journal(base, apres) };
    return undefined;
  }
  if (genre === 'capitaines') return capitaine(base, id);
  if (genre === 'equipages') return equipage(base, id);
  return undefined;
}
