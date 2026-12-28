import { COOKIES, fermer, session } from './connexion.js';
import { capitaine } from './public.js';
import { Refus, corps, lireCookie, porteur, poserCookie } from './outils.js';

/** Échange un code contre son joueur. Le code sert une fois : la suppression le rend. */
async function consommer(base, code, maintenant) {
  const propre = typeof code === 'string' ? code.toUpperCase().replace(/[^A-Z0-9]/g, '') : '';
  const ligne = await base.prepare('DELETE FROM liens WHERE code = ? AND limite > ? RETURNING uuid')
    .bind(propre, maintenant).first();
  if (!ligne) throw new Refus(404, 'Code inconnu ou périmé. Retape /lier en jeu.');
  return ligne.uuid;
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

const relie = (base, compte) => parDiscord(base, compte).catch(e => {
  if (e instanceof Refus && e.code === 404) return null;
  throw e;
});

/** Ce que le site et le launcher montrent d'un compte. */
const fiche = async (base, c) => ({ nom: c.nom, capitaine: await relie(base, c.compte) });

/** GET, POST et DELETE /v1/moi : le compte de qui appelle, par le cookie du site ou le jeton du launcher. */
export async function moi(requete, env, maintenant) {
  const base = env.BASE, porte = porteur(requete), jeton = porte ?? lireCookie(requete, COOKIES.site);
  // Un cookie part tout seul : seul le site peut s'en servir pour changer quelque chose.
  if (!porte && requete.method !== 'GET' && requete.headers.get('origin') !== env.SITE) throw new Refus(403, 'Origine refusée.');
  if (requete.method === 'DELETE') {
    if (jeton) await fermer(base, jeton);
    return [{ fait: true }, { 'set-cookie': poserCookie(COOKIES.site, '', 0, 'Lax') }];
  }
  const compte = await session(base, jeton, porte ? 'launcher' : 'site', maintenant);
  if (!compte) throw new Refus(401, 'Connecte-toi avec Discord.');
  if (requete.method === 'POST') await relierDiscord(base, { code: (await corps(requete)).code, discord: compte.compte }, maintenant);
  return [await fiche(base, compte)];
}
