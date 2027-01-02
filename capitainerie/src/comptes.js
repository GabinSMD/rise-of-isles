import { COOKIES, consommerJeton, fermer, ouvrir, session } from './connexion.js';
import { capitaine, carnet, ficheEntiere, inscrire } from './public.js';
import { Refus, corps, estNom, estUuid, laCouleur, lireCookie, porteur, poserCookie, teindre } from './outils.js';

/** Échange un code contre son joueur. Le code sert une fois : la suppression le rend. */
async function consommer(base, code, maintenant) {
  const propre = typeof code === 'string' ? code.toUpperCase().replace(/[^A-Z0-9]/g, '') : '';
  const ligne = await base.prepare('DELETE FROM liens WHERE code = ? AND limite > ? RETURNING uuid')
    .bind(propre, maintenant).first();
  if (!ligne) throw new Refus(404, 'Code inconnu ou périmé. Retapez /lier en jeu.');
  return ligne.uuid;
}

const COMPTE = /^\d{15,20}$/;

export async function relierDiscord(base, { code, discord }, maintenant) {
  if (!COMPTE.test(discord ?? '')) throw new Refus(400, 'Compte Discord inconnu.');
  const uuid = await consommer(base, code, maintenant);
  await base.batch(attacher(base, uuid, discord, maintenant));
  return { capitaine: await capitaine(base, uuid) };
}

/** Un compte de chaque côté : relier à nouveau remplace, et l'ancien compte perd ses rôles. Les parties ouvertes des
 * deux se ferment pour de bon : relier plus tard ne doit pas rouvrir un ancien jeton. */
export const attacher = (base, uuid, discord, maintenant) => [
  base.prepare(`DELETE FROM sessions WHERE usage = 'partie'
    AND (compte = ? OR compte IN (SELECT compte FROM discord WHERE uuid = ?))`).bind(discord, uuid),
  base.prepare('UPDATE discord SET uuid = NULL, a_revoir = ? WHERE uuid = ? AND compte <> ?')
    .bind(maintenant, uuid, discord),
  base.prepare(`INSERT INTO discord (compte, uuid, a_revoir) VALUES (?1, ?2, ?3)
    ON CONFLICT (compte) DO UPDATE SET uuid = ?2, roles = NULL, a_revoir = ?3`).bind(discord, uuid, maintenant),
];

/** POST /v1/moi/passe : le launcher le confie au jeu, qui relie Minecraft sans que personne ne recopie un code. */
export async function passe(requete, base, maintenant) {
  const compte = await session(base, porteur(requete), 'launcher', maintenant);
  if (!compte) throw new Refus(401, 'Connectez-vous avec Discord.');
  // Déjà relié : jouer avec un autre compte Minecraft ne doit rien changer tout seul.
  if (await relie(base, compte.compte)) return { passe: null };
  await base.prepare("DELETE FROM sessions WHERE compte = ? AND usage = 'passe'").bind(compte.compte).run();
  return { passe: await ouvrir(base, compte.compte, 'passe', maintenant) };
}

/** POST /v1/jeu/passe : le serveur présente le laissez-passer d'un joueur dont il a vérifié le compte Minecraft. */
export async function relierParPasse(base, { uuid, nom, passe: jeton }, maintenant) {
  if (!estUuid(uuid) || !estNom(nom)) throw new Refus(400, 'Joueur inconnu.');
  const recu = typeof jeton === 'string' ? await consommerJeton(base, jeton, 'passe', maintenant) : null;
  if (!recu) throw new Refus(404, 'Laissez-passer inconnu ou périmé.');
  await inscrire(base, uuid, nom, maintenant).run();
  await base.batch(attacher(base, uuid, recu.compte, maintenant));
  const { nom: compte } = await base.prepare('SELECT nom FROM comptes WHERE compte = ?').bind(recu.compte).first();
  return { compte };
}

export const delierDiscord = (base, compte, maintenant) => base.batch([
  base.prepare("DELETE FROM sessions WHERE compte = ? AND usage IN ('partie', 'preuve')").bind(compte),
  base.prepare('UPDATE discord SET uuid = NULL, a_revoir = ? WHERE compte = ?').bind(maintenant, compte),
]);

export async function parDiscord(base, compte, lire = capitaine) {
  const ligne = await base.prepare('SELECT uuid FROM discord WHERE compte = ? AND uuid IS NOT NULL').bind(compte).first();
  if (!ligne) throw new Refus(404, "Ce compte Discord n'est pas relié.");
  return lire(base, ligne.uuid);
}

/** Sa fiche entière, part privée comprise : à ne rendre qu'à lui. */
export const relie = (base, compte) => parDiscord(base, compte, ficheEntiere).catch(e => {
  if (e instanceof Refus && e.code === 404) return null;
  throw e;
});

/** Ce que le site et le launcher montrent d'un compte. */
const fiche = async (base, c) => ({ nom: c.nom, capitaine: await relie(base, c.compte),
  couleur: await laCouleur(base, c.compte) });

/** POST /v1/moi/couleur : le launcher dit la couleur choisie chez lui ou en jeu. Le site et le panel la prennent. */
export async function couleur(requete, base, maintenant) {
  const compte = await session(base, porteur(requete), 'launcher', maintenant);
  if (!compte) throw new Refus(401, 'Connectez-vous avec Discord.');
  return teindre(base, compte.compte, await corps(requete));
}

/** GET /v1/moi/carnet : ce que sa page ajoute à sa fiche. */
export async function monCarnet(requete, base, maintenant) {
  const porte = porteur(requete);
  const compte = await session(base, porte ?? lireCookie(requete, COOKIES.site), porte ? 'launcher' : 'site', maintenant);
  if (!compte) throw new Refus(401, 'Connectez-vous avec Discord.');
  const c = await relie(base, compte.compte);
  return c ? carnet(base, c) : { marins: null, place: null, nouvelles: [] };
}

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
  if (!compte) throw new Refus(401, 'Connectez-vous avec Discord.');
  if (requete.method === 'POST') await relierDiscord(base, { code: (await corps(requete)).code, discord: compte.compte }, maintenant);
  return [await fiche(base, compte)];
}
