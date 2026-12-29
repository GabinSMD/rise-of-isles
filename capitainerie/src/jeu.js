import { inscrire } from './public.js';
import { Refus, ecrire, estNom, estUuid, nombre, texte } from './outils.js';

const liste = (v, max) => {
  if (v === undefined) return null;
  if (!Array.isArray(v) || v.length > max) throw new Refus(400, `Liste attendue, ${max} éléments au plus.`);
  return v.filter(x => x !== null && typeof x === 'object');
};
const identifiant = v => (typeof v === 'string' && /^[a-z0-9-]{1,64}$/.test(v) ? v : null);

function capitaine(c) {
  if (!estUuid(c.uuid) || !estNom(c.nom)) return null;
  return { ...c, equipage: identifiant(c.equipage) };
}

function evenement(e, maintenant) {
  const phrase = texte(e.texte, 300), genre = identifiant(e.genre);
  if (!identifiant(e.id) || !genre || !phrase) return null;
  return { id: e.id, quand: nombre(e.quand) ?? maintenant, genre, texte: phrase,
    joueur: estUuid(e.joueur) ? e.joueur : null, equipage: identifiant(e.equipage), rendezvous: nombre(e.rendezvous) };
}

const DOSSIER = ['signaler', 'avertir', 'muet', 'parole', 'expulser', 'bannir', 'gracier'];
function ligne(d, maintenant) {
  const par = texte(d.par, 64);
  if (!identifiant(d.id) || !DOSSIER.includes(d.genre) || !estUuid(d.joueur) || !estNom(d.nom) || !par) return null;
  return { id: d.id, quand: nombre(d.quand) ?? maintenant, genre: d.genre, joueur: d.joueur, nom: d.nom, par,
    raison: texte(d.raison, 200), fin: nombre(d.fin), lieu: texte(d.lieu, 80) };
}

/** Ce que l'équipe peut faire en jeu. Tout autre genre est ignoré. */
const ACTIONS = ['annonce', 'avertir', 'muet', 'parole', 'expulser', 'bannir', 'gracier', 'regler', 'aller', 'amener',
  'observer', 'evenement', 'meteo', 'heure', 'reglage', 'sauvegarder'];
function action(a, maintenant) {
  const par = texte(a.par, 64);
  if (!identifiant(a.id) || !ACTIONS.includes(a.genre) || !par) return null;
  const details = Object.fromEntries(Object.entries({ joueur: estNom(a.joueur) ? a.joueur : null,
    duree: texte(a.duree, 16), raison: texte(a.raison, 200), texte: texte(a.texte, 200) }).filter(([, v]) => v));
  return { id: a.id, quand: Math.min(nombre(a.quand) ?? maintenant, maintenant), genre: a.genre, par,
    details: JSON.stringify(details), dite: details.texte, signalement: identifiant(a.signalement) };
}

/** Une annonce faite en jeu s'affiche partout, comme celle du panel. Trop vieille, elle reste au registre. */
const FRAICHE = 600_000;

/**
 * Le rapport du jeu. Tout s'écrit d'un bloc : soit le rapport compte en entier, soit le jeu le
 * renvoie. Les listes passent par json_each, pour ne faire qu'une requête quelle que soit leur taille.
 */
export async function rapport(base, r, maintenant) {
  const s = r.serveur;
  if (!s || typeof s !== 'object' || !Array.isArray(s.joueurs)) throw new Refus(400, 'Il manque `serveur`.');
  const serveur = {
    version: texte(s.version, 32), max: nombre(s.max), tps: nombre(s.tps), navires: nombre(s.navires),
    joueurs: s.joueurs.filter(j => estUuid(j?.uuid) && estNom(j.nom)).map(({ uuid, nom }) => ({ uuid, nom })),
  };
  const neuf = !(await base.prepare("SELECT 1 FROM etat WHERE cle = 'serveur'").first());
  const minute = Math.floor(maintenant / 60_000);
  const lot = [
    ecrire(base, 'serveur', serveur, maintenant),
    base.prepare('INSERT OR IGNORE INTO mesures VALUES (?, ?, ?, ?)')
      .bind(minute, serveur.joueurs.length, serveur.tps, serveur.navires),
  ];

  const capitaines = liste(r.capitaines, 500)?.map(capitaine).filter(Boolean);
  if (capitaines?.length) {
    lot.push(base.prepare(`INSERT INTO capitaines
      SELECT value ->> 'uuid', value ->> 'nom', value ->> 'equipage', value, ?2 FROM json_each(?1) WHERE true
      ON CONFLICT (uuid) DO UPDATE SET nom = excluded.nom, equipage = excluded.equipage,
        fiche = excluded.fiche, quand = excluded.quand`).bind(JSON.stringify(capitaines), maintenant),
      // Leur rang a pu changer : Discord le suivra.
      base.prepare(`UPDATE discord SET a_revoir = ? WHERE uuid IN (SELECT value ->> 'uuid' FROM json_each(?))`)
        .bind(maintenant, JSON.stringify(capitaines)));
  }
  for (const cle of ['equipages', 'iles']) {
    const entiere = liste(r[cle], 1000);
    if (entiere) lot.push(ecrire(base, cle, entiere.filter(x => identifiant(x.id) && texte(x.nom, 64)), maintenant));
  }
  const evenements = liste(r.evenements, 500)?.map(e => evenement(e, maintenant)).filter(Boolean);
  if (evenements?.length) {
    lot.push(base.prepare(`INSERT OR IGNORE INTO evenements (id, quand, genre, texte, joueur, equipage, rendezvous)
      SELECT value ->> 'id', value ->> 'quand', value ->> 'genre', value ->> 'texte',
        value ->> 'joueur', value ->> 'equipage', value ->> 'rendezvous' FROM json_each(?)`).bind(JSON.stringify(evenements)));
    // Un nouveau roi : l'ancien perd son titre.
    if (evenements.some(e => e.genre === 'couronne')) {
      lot.push(base.prepare('UPDATE discord SET a_revoir = ?').bind(maintenant));
    }
  }
  const dossier = liste(r.dossier, 500)?.map(d => ligne(d, maintenant)).filter(Boolean);
  if (dossier?.length) {
    lot.push(base.prepare(`INSERT OR IGNORE INTO dossier (id, quand, genre, joueur, nom, par, raison, fin, lieu)
      SELECT value ->> 'id', value ->> 'quand', value ->> 'genre', value ->> 'joueur', value ->> 'nom', value ->> 'par',
        value ->> 'raison', value ->> 'fin', value ->> 'lieu' FROM json_each(?)`).bind(JSON.stringify(dossier)));
  }
  const actions = liste(r.actions, 500)?.map(a => action(a, maintenant)).filter(Boolean);
  if (actions?.length) {
    const lu = JSON.stringify(actions);
    lot.push(base.prepare(`INSERT OR IGNORE INTO ordres (genre, details, quand, limite, etat, fini, par, jeu)
      SELECT value ->> 'genre', value ->> 'details', value ->> 'quand', value ->> 'quand', 'fait', value ->> 'quand',
        value ->> 'par', value ->> 'id' FROM json_each(?)`).bind(lu),
    base.prepare(`UPDATE dossier SET regle = a.value ->> 'par', regle_le = a.value ->> 'quand' FROM json_each(?) a
      WHERE dossier.id = a.value ->> 'signalement' AND a.value ->> 'genre' = 'regler' AND dossier.genre = 'signaler'
        AND regle_le IS NULL`).bind(lu));
    const dite = actions.findLast(a => a.genre === 'annonce' && a.dite && maintenant - a.quand < FRAICHE);
    if (dite) {
      // Un rapport renvoyé ne ramène pas une annonce retirée entre-temps.
      lot.push(base.prepare(`INSERT INTO etat SELECT 'annonce', ?1, ?2 WHERE NOT EXISTS (SELECT 1 FROM evenements WHERE id = ?3)
          ON CONFLICT (cle) DO UPDATE SET valeur = ?1, quand = ?2`).bind(JSON.stringify(dite.dite), dite.quand, dite.id),
        base.prepare('INSERT OR IGNORE INTO evenements (id, quand, genre, texte) VALUES (?, ?, ?, ?)')
          .bind(dite.id, dite.quand, 'annonce', dite.dite));
    }
  }
  for (const { ordre, reussi, message } of liste(r.resultats, 50) ?? []) {
    if (Number.isInteger(ordre)) {
      lot.push(base.prepare(
        "UPDATE ordres SET etat = ?, message = ?, fini = ? WHERE id = ? AND etat = 'attente'")
        .bind(reussi === true ? 'fait' : 'echec', texte(message, 300), maintenant, ordre));
    }
  }
  if (minute % 60 === 0) {
    lot.push(
      base.prepare('DELETE FROM mesures WHERE minute < ?').bind(minute - 30 * 1440),
      base.prepare('DELETE FROM liens WHERE limite < ?').bind(maintenant),
      base.prepare('DELETE FROM sessions WHERE limite < ?').bind(maintenant),
      base.prepare('DELETE FROM entrees WHERE limite < ?').bind(maintenant));
  }
  lot.push(base.prepare(
    "SELECT id, genre, details, par FROM ordres WHERE etat = 'attente' AND limite > ? ORDER BY id LIMIT 20")
    .bind(maintenant));

  // L'équipe telle que Discord la voit, pour les droits en jeu. Sans double authentification, aucun droit.
  lot.push(base.prepare("SELECT 1 FROM etat WHERE cle = 'discord' AND valeur ->> 'equipe' IS NOT NULL"),
    base.prepare(`SELECT d.uuid, c.rang FROM comptes c JOIN discord d ON d.compte = c.compte
      WHERE c.rang IS NOT NULL AND c.protege = 1 AND d.uuid IS NOT NULL`));

  const [{ results: ordres }, { results: suivie }, { results: equipe }] = (await base.batch(lot)).slice(-3);
  return { ...(suivie.length && { equipe }), ordres: ordres.map(o => ({ ...JSON.parse(o.details), id: o.id, genre: o.genre,
    par: o.par ?? 'Panel' })), complet: neuf };
}

// Ni 0 ni O, ni 1 ni I ni L : le code se recopie à la main.
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';

/** Le code affiché par /lier. En redemander un annule le précédent. */
export async function codeDeLien(base, { uuid, nom }, maintenant) {
  if (!estUuid(uuid) || !estNom(nom)) throw new Refus(400, 'Joueur inconnu.');
  let code = '';
  while (code.length < 8) {
    // 248 = 31 × 8 : au-delà, certaines lettres sortiraient plus souvent.
    for (const o of crypto.getRandomValues(new Uint8Array(16))) {
      if (o < 248 && code.length < 8) code += ALPHABET[o % 31];
    }
  }
  const limite = maintenant + 600_000;
  await base.batch([
    base.prepare('DELETE FROM liens WHERE uuid = ?').bind(uuid),
    base.prepare('INSERT INTO liens VALUES (?, ?, ?)').bind(code, uuid, limite),
    inscrire(base, uuid, nom, maintenant),
  ]);
  return { code, limite };
}
