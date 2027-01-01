/**
 * « Se connecter avec Discord », pour le panel, le site et le launcher. Même parcours qu'Arctic (MIT) :
 * code d'autorisation et PKCE. Discord n'exige alors aucun secret d'application : rien de plus à garder.
 */
import { quiEst } from './discord/api.js';
import { revoirRang } from './discord/equipe.js';
import { reglages } from './discord/suivi.js';
import { JOUR, Refus, defier, empreinte, estDefi, hexa, lireCookie, pareil, poserCookie } from './outils.js';

const PASSAGE = '__Host-passage';
const DIX_MINUTES = 600_000, UNE_MINUTE = 60_000, HEURE = 3_600_000;
export const COOKIES = { panel: '__Host-panel', site: '__Host-compte' };
const DUREES = { panel: JOUR / 2, site: 90 * JOUR, launcher: 90 * JOUR, billet: UNE_MINUTE, passe: 2 * HEURE,
  preuve: 2 * HEURE, partie: JOUR };

const hasard = () => hexa(crypto.getRandomValues(new Uint8Array(32)));

export async function ouvrir(base, compte, usage, maintenant, defi = null) {
  const jeton = hasard();
  await base.prepare('INSERT INTO sessions VALUES (?, ?, ?, ?, ?)')
    .bind(await empreinte(jeton), compte, usage, maintenant + DUREES[usage], defi).run();
  return jeton;
}

/**
 * Comme `ouvrir`, mais ferme d'abord celle du même usage, et seulement si le launcher est encore connecté. D'un
 * bloc : deux demandes à la fois ne laissent qu'une session, et se déconnecter entre-temps n'en laisse aucune.
 */
export async function ouvrirSeule(base, launcher, compte, usage, maintenant) {
  const jeton = hasard();
  const [, { results }] = await base.batch([
    base.prepare('DELETE FROM sessions WHERE compte = ? AND usage = ?').bind(compte, usage),
    base.prepare(`INSERT INTO sessions SELECT ?1, ?2, ?3, ?4, NULL WHERE EXISTS
      (SELECT 1 FROM sessions WHERE empreinte = ?5 AND usage = 'launcher' AND compte = ?2) RETURNING usage`)
      .bind(await empreinte(jeton), compte, usage, maintenant + DUREES[usage], await empreinte(launcher)),
  ]);
  if (!results.length) throw new Refus(401, 'Connectez-vous avec Discord.');
  return jeton;
}

/** Le compte d'une session, ou null. */
export async function session(base, jeton, usage, maintenant) {
  return jeton ? base.prepare(`SELECT c.compte, c.nom, c.rang, c.protege FROM sessions s JOIN comptes c ON c.compte = s.compte
    WHERE s.empreinte = ? AND s.usage = ? AND s.limite > ?`).bind(await empreinte(jeton), usage, maintenant).first() : null;
}

/** Ferme une session. Quitter le launcher ferme aussi la partie qu'il a ouverte. */
export async function fermer(base, jeton) {
  const marque = await empreinte(jeton);
  await base.batch([
    base.prepare(`DELETE FROM sessions WHERE usage IN ('partie', 'preuve')
      AND compte = (SELECT compte FROM sessions WHERE empreinte = ? AND usage = 'launcher')`).bind(marque),
    base.prepare('DELETE FROM sessions WHERE empreinte = ?').bind(marque),
  ]);
}

function aller(adresse, ...cookies) {
  const entetes = new Headers({ location: adresse, 'cache-control': 'no-store', 'referrer-policy': 'no-referrer' });
  for (const c of cookies) entetes.append('set-cookie', c);
  return new Response(null, { status: 302, headers: entetes });
}

/** D'où vient la demande, et où ramener le visiteur. */
function passage(pour, port, defi) {
  if (pour === 'panel' || pour === 'site') return { pour };
  // Le launcher attend sur sa propre machine (RFC 8252). `defi` lie le billet à la fenêtre qui l'a demandé.
  if (pour === 'launcher' && /^\d{4,5}$/.test(port ?? '') && port > 1023 && port < 65536 && estDefi(defi)) return { pour, port, defi };
  return null;
}

function retour(env, origine, { pour, port }, resultat) {
  if (pour === 'launcher') return `http://127.0.0.1:${port}/?${new URLSearchParams(resultat)}`;
  const suite = resultat.souci ? `souci=${resultat.souci}` : 'compte';
  return `${pour === 'site' ? env.SITE : origine}/#${suite}`;
}

export async function entrer(requete, env) {
  const url = new URL(requete.url), q = url.searchParams;
  const p = passage(q.get('pour'), q.get('port'), q.get('defi'));
  if (!p) throw new Refus(400, 'Demande de connexion incomplète.');
  const application = env.DISCORD_JETON && (await reglages(env.BASE)).discord?.application;
  if (!application) return aller(retour(env, url.origin, p, { souci: 'absent' }));
  const etat = hasard(), verificateur = hasard();
  return aller(`https://discord.com/oauth2/authorize?${new URLSearchParams({
    response_type: 'code', client_id: application, scope: 'identify', redirect_uri: `${url.origin}/retour`,
    state: etat, code_challenge: await defier(verificateur), code_challenge_method: 'S256',
    prompt: 'none', // déjà accepté : on ne redemande pas
  })}`, poserCookie(PASSAGE, [etat, verificateur, p.pour, p.port ?? '', p.defi ?? ''].join('.'), DIX_MINUTES, 'Lax'));
}

export async function revenir(requete, env, maintenant) {
  const url = new URL(requete.url), q = url.searchParams, base = env.BASE;
  const oublier = poserCookie(PASSAGE, '', 0, 'Lax');
  const [etat, verificateur, ...reste] = (lireCookie(requete, PASSAGE) ?? '').split('.');
  const p = passage(...reste);
  // Sans le cookie du départ, ce retour n'a pas été demandé par ce navigateur.
  if (!p || !(await pareil(etat, q.get('state') ?? ''))) {
    return aller(retour(env, url.origin, p ?? { pour: 'panel' }, { souci: 'perdu' }), oublier);
  }
  const finir = (resultat, ...cookies) => aller(retour(env, url.origin, p, resultat), oublier, ...cookies);
  if (!q.get('code')) return finir({ souci: q.get('error') === 'access_denied' ? 'annule' : 'perdu' });

  let moi, rang;
  try {
    const { application } = (await reglages(base)).discord ?? {};
    moi = await quiEst(application, q.get('code'), verificateur, `${url.origin}/retour`);
    await base.prepare(`INSERT INTO comptes VALUES (?1, ?2, ?3, NULL, 0)
      ON CONFLICT (compte) DO UPDATE SET nom = ?2, protege = ?3`).bind(moi.compte, moi.nom, moi.protege ? 1 : 0).run();
    rang = await revoirRang(env, moi.compte, maintenant);
  } catch (e) {
    console.error('connexion', e);
    return finir({ souci: 'panne' });
  }
  if (p.pour === 'panel' && !rang) return finir({ souci: 'role' });
  if (p.pour === 'panel' && !moi.protege) return finir({ souci: 'double' });
  if (p.pour === 'launcher') return finir({ billet: await ouvrir(base, moi.compte, 'billet', maintenant, p.defi) });
  const jeton = await ouvrir(base, moi.compte, p.pour, maintenant);
  return finir({}, poserCookie(COOKIES[p.pour], jeton, DUREES[p.pour], p.pour === 'panel' ? 'Strict' : 'Lax'));
}

/** Le compte d'un jeton qui ne sert qu'une fois, ou null : la suppression le rend. */
export const consommerJeton = async (base, jeton, usage, maintenant) => base.prepare(
  'DELETE FROM sessions WHERE empreinte = ? AND usage = ? AND limite > ? RETURNING compte, defi')
  .bind(await empreinte(jeton), usage, maintenant).first();

/** Le launcher échange son billet, passé par le navigateur, contre une session. Une seule fois. */
export async function echangerBillet(base, { billet, secret }, maintenant) {
  const perdu = () => new Refus(404, 'Connexion périmée. Recommencez.');
  if (typeof billet !== 'string' || typeof secret !== 'string') throw perdu();
  const b = await consommerJeton(base, billet, 'billet', maintenant);
  if (!b || !(await pareil(b.defi, await defier(secret)))) throw perdu();
  return { jeton: await ouvrir(base, b.compte, 'launcher', maintenant) };
}
