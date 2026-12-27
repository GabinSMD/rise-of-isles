import { capitaine } from './public.js';
import { JOUR, Refus, empreinte, hexa, porteur } from './outils.js';

/** Échange un code contre son joueur. Le code sert une fois : la suppression le rend. */
async function consommer(base, code, maintenant) {
  const propre = typeof code === 'string' ? code.toUpperCase().replace(/[^A-Z0-9]/g, '') : '';
  const ligne = await base.prepare('DELETE FROM liens WHERE code = ? AND limite > ? RETURNING uuid')
    .bind(propre, maintenant).first();
  if (!ligne) throw new Refus(404, 'Code inconnu ou périmé. Retape /lier en jeu.');
  return ligne.uuid;
}

export async function relier(base, { code }, maintenant) {
  const uuid = await consommer(base, code, maintenant);
  const jeton = hexa(crypto.getRandomValues(new Uint8Array(32)));
  await base.prepare('INSERT INTO jetons VALUES (?, ?, ?)')
    .bind(await empreinte(jeton), uuid, maintenant + 90 * JOUR).run();
  return { jeton, capitaine: await capitaine(base, uuid) };
}

export async function moi(base, requete, maintenant) {
  const jeton = porteur(requete);
  const ligne = jeton && await base.prepare('SELECT uuid FROM jetons WHERE empreinte = ? AND limite > ?')
    .bind(await empreinte(jeton), maintenant).first();
  if (!ligne) throw new Refus(401, 'Compte à relier : tape /lier en jeu.');
  return capitaine(base, ligne.uuid);
}

export async function oublier(base, requete) {
  const jeton = porteur(requete);
  if (jeton) await base.prepare('DELETE FROM jetons WHERE empreinte = ?').bind(await empreinte(jeton)).run();
  return { fait: true };
}

const COMPTE = /^\d{15,20}$/;

export async function relierDiscord(base, { code, discord }, maintenant) {
  if (!COMPTE.test(discord ?? '')) throw new Refus(400, 'Compte Discord inconnu.');
  const uuid = await consommer(base, code, maintenant);
  // Un compte de chaque côté : relier à nouveau remplace, et l'ancien compte perd ses rôles.
  await base.batch([
    base.prepare('UPDATE discord SET uuid = NULL, a_revoir = ? WHERE uuid = ? AND compte <> ?')
      .bind(maintenant, uuid, discord),
    base.prepare(`INSERT INTO discord (compte, uuid, a_revoir) VALUES (?1, ?2, ?3)
      ON CONFLICT (compte) DO UPDATE SET uuid = ?2, roles = NULL, a_revoir = ?3`).bind(discord, uuid, maintenant),
  ]);
  return { capitaine: await capitaine(base, uuid) };
}

export const delierDiscord = (base, compte, maintenant) => base.prepare(
  'UPDATE discord SET uuid = NULL, a_revoir = ? WHERE compte = ?').bind(maintenant, compte).run();

export async function parDiscord(base, compte) {
  const ligne = await base.prepare('SELECT uuid FROM discord WHERE compte = ? AND uuid IS NOT NULL').bind(compte).first();
  if (!ligne) throw new Refus(404, "Ce compte Discord n'est pas relié.");
  return capitaine(base, ligne.uuid);
}
