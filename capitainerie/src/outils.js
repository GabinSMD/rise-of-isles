export const JOUR = 86_400_000;

/** Une erreur que l'appelant doit lire : un code HTTP et une phrase. */
export class Refus extends Error {
  constructor(code, phrase) { super(phrase); this.code = code; }
}

export const json = (corps, code = 200, entetes = {}) => new Response(JSON.stringify(corps), {
  status: code,
  headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store',
    'x-content-type-options': 'nosniff', ...entetes },
});

/** Les octets d'une requête, bornés. La taille annoncée peut mentir : on compte ce qui arrive. */
export async function octets(requete, max) {
  const morceaux = [];
  let taille = 0;
  for await (const morceau of requete.body ?? []) {
    taille += morceau.length;
    if (taille > max) throw new Refus(413, 'Message trop long.');
    morceaux.push(morceau);
  }
  return new Uint8Array(await new Blob(morceaux).arrayBuffer());
}

export async function lireJson(requete, max = 16_384) {
  if (!(requete.headers.get('content-type') ?? '').startsWith('application/json')) {
    throw new Refus(415, 'Il faut du JSON.');
  }
  const recus = await octets(requete, max);
  try { return JSON.parse(new TextDecoder().decode(recus)); } catch { throw new Refus(400, 'JSON illisible.'); }
}

export async function corps(requete, max) {
  const lu = await lireJson(requete, max);
  if (lu === null || typeof lu !== 'object' || Array.isArray(lu)) throw new Refus(400, 'Il faut un objet JSON.');
  return lu;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const NOM = /^[A-Za-z0-9_]{1,16}$/;

export const estUuid = v => typeof v === 'string' && UUID.test(v);
export const estNom = v => typeof v === 'string' && NOM.test(v);
export const nombre = v => (typeof v === 'number' && Number.isFinite(v) ? v : null);

/** Une ligne de texte propre, ou null. Les caractères de contrôle et les codes couleur § sautent. */
export function texte(v, max) {
  if (typeof v !== 'string') return null;
  const propre = v.replace(/§./g, '').replace(/[\p{Cc}\p{Cf}]+/gu, ' ').trim();
  return propre ? [...propre].slice(0, max).join('') : null;
}

/** Les couleurs des écrans, comme `Tint` en jeu et dans le launcher : à changer ensemble. */
const COULEURS = ['goudron', 'bordeaux', 'rhum', 'vert'];
export const laCouleur = (base, compte) => base.prepare('SELECT couleur FROM couleurs WHERE compte = ?').bind(compte).first()
  .then(l => l?.couleur ?? null);
export async function teindre(base, compte, { couleur }) {
  if (!COULEURS.includes(couleur)) throw new Refus(400, 'Couleur inconnue.');
  await base.prepare('INSERT INTO couleurs VALUES (?1, ?2) ON CONFLICT (compte) DO UPDATE SET couleur = ?2').bind(compte, couleur).run();
  return { couleur };
}

export const hexa = octets => [...new Uint8Array(octets)].map(o => o.toString(16).padStart(2, '0')).join('');
export const empreinte = async v => hexa(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(v)));

/** Le défi PKCE d'un secret : son empreinte en base64url. */
export async function defier(secret) {
  const o = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(secret)));
  return btoa(String.fromCharCode(...o)).replaceAll('+', '-').replaceAll('/', '_').replace('=', '');
}
export const estDefi = v => typeof v === 'string' && /^[\w-]{43}$/.test(v);

export const lireCookie = (requete, nom) => (requete.headers.get('cookie') ?? '').split('; ')
  .find(c => c.startsWith(`${nom}=`))?.slice(nom.length + 1) || null;
export const poserCookie = (nom, valeur, duree, site) =>
  `${nom}=${valeur}; Path=/; HttpOnly; Secure; SameSite=${site}; Max-Age=${duree / 1000}`;

/** Compare deux textes sans dire, par le temps passé, où ils diffèrent. */
export async function pareil(a, b) {
  const [x, y] = await Promise.all([empreinte(a), empreinte(b)]);
  let ecart = 0;
  for (let i = 0; i < x.length; i++) ecart |= x.charCodeAt(i) ^ y.charCodeAt(i);
  return ecart === 0;
}

export function porteur(requete) {
  const [, jeton] = /^Bearer (\S+)$/.exec(requete.headers.get('authorization') ?? '') ?? [];
  return jeton ?? null;
}

/** Exige une clé de service. Une clé qui n'est pas posée n'ouvre rien. */
export async function exiger(requete, cle) {
  const donnee = porteur(requete);
  if (!cle || !donnee || !(await pareil(donnee, cle))) throw new Refus(401, 'Clé refusée.');
}

export async function lire(base, cle) {
  const ligne = await base.prepare('SELECT valeur, quand FROM etat WHERE cle = ?').bind(cle).first();
  return ligne ? { valeur: JSON.parse(ligne.valeur), quand: ligne.quand } : null;
}

export const ecrire = (base, cle, valeur, quand) => base.prepare(
  'INSERT INTO etat VALUES (?1, ?2, ?3) ON CONFLICT (cle) DO UPDATE SET valeur = ?2, quand = ?3')
  .bind(cle, JSON.stringify(valeur), quand);
