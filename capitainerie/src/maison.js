/**
 * Les comptes maison : la capitainerie répond au jeu à la place de Mojang, pour qui a prouvé son achat.
 * Les adresses de `yggdrasil` suivent la spécification d'authlib-injector.
 */
import { attacher, relie } from './comptes.js';
import { fermer, ouvrirSeule, session } from './connexion.js';
import { aRejoint, avecTirets, profil, sansTirets } from './mojang.js';
import { inscrire } from './public.js';
import { Refus, corps, empreinte, estNom, estUuid, json, lireJson, porteur } from './outils.js';

const HEURE = 3_600_000, TRENTE_SECONDES = 30_000;

/** Mojang ne donne un pseudo qu'à un joueur à la fois : celui qui le portait avant en a changé. */
const liberer = (base, { uuid, nom }) =>
  base.prepare('UPDATE joueurs SET nom = NULL WHERE nom = ? AND uuid <> ?').bind(nom, uuid);

/** La preuve seule dit à quel compte Discord appartient un joueur. */
const garder = (base, compte, { uuid, nom, textures, signature }, maintenant) => [
  liberer(base, { uuid, nom }),
  base.prepare(`INSERT INTO joueurs VALUES (?1, ?2, ?3, ?4, ?5, ?6) ON CONFLICT (uuid) DO UPDATE
    SET compte = ?2, nom = ?3, textures = ?4, signature = ?5, vu = ?6`)
    .bind(uuid, compte, nom, textures, signature, maintenant),
];

/** Relire pseudo et skin ne rend pas un joueur à `compte` si un autre l'a prouvé entre-temps. */
const rafraichir = (base, compte, { uuid, nom, textures, signature }, maintenant) => [
  liberer(base, { uuid, nom }),
  base.prepare('UPDATE joueurs SET nom = ?, textures = ?, signature = ?, vu = ? WHERE uuid = ? AND compte = ?')
    .bind(nom, textures, signature, maintenant, uuid, compte),
];

/** POST /v1/moi/partie : de quoi lancer le jeu, ou de quoi prouver d'abord son achat. */
export async function partie(requete, base, maintenant) {
  const launcher = porteur(requete), moi = await session(base, launcher, 'launcher', maintenant);
  if (!moi) throw new Refus(401, 'Connectez-vous avec Discord.');
  const { compte } = moi;
  let j = await base.prepare(`SELECT j.uuid, j.nom, j.vu FROM joueurs j
    JOIN discord d ON d.compte = j.compte AND d.uuid = j.uuid WHERE j.compte = ?`).bind(compte).first();
  const seul = usage => ouvrirSeule(base, launcher, compte, usage, maintenant);
  if (!j) return { preuve: await seul('preuve') };

  if (!j.nom || maintenant - j.vu >= HEURE) {
    let frais;
    try { frais = await profil(j.uuid); } catch (e) { if (!j.nom) throw e; } // Mojang en panne : on joue quand même
    if (frais === null) throw new Refus(403, "Mojang ne connaît plus ce compte Minecraft.");
    if (frais) {
      await base.batch(rafraichir(base, compte, frais, maintenant));
      j = frais;
    }
  }
  return { partie: { jeton: await seul('partie'), uuid: j.uuid, nom: j.nom } };
}

/** Ce que le jeu annonce à Mojang : une empreinte, pour que le jeton lui-même ne parte pas chez eux. */
const annonce = async preuve => (await empreinte(preuve)).slice(0, 40);

/** POST /v1/preuve : le jeu, lancé avec le vrai compte, s'est annoncé à Mojang. On le lui demande nous-mêmes. */
export async function prouver(base, { preuve, nom }, maintenant) {
  if (typeof preuve !== 'string' || !estNom(nom)) throw new Refus(400, 'Preuve incomplète.');
  const moi = await session(base, preuve, 'preuve', maintenant);
  if (!moi) throw new Refus(404, 'Preuve périmée. Relancez le jeu depuis le launcher.');
  const vu = await aRejoint(nom, await annonce(preuve));
  if (!vu) throw new Refus(403, "Mojang n'a pas confirmé ce compte Minecraft.");
  const deja = await relie(base, moi.compte);
  if (deja && deja.uuid !== vu.uuid) {
    throw new Refus(409, `Votre Discord est déjà relié à ${deja.nom}. Tapez /delier sur Discord pour en changer.`);
  }
  await base.batch([inscrire(base, vu.uuid, vu.nom, maintenant), ...garder(base, moi.compte, vu, maintenant),
    ...attacher(base, vu.uuid, moi.compte, maintenant)]);
  await fermer(base, preuve);
  return { nom: vu.nom };
}

/** Le joueur d'une session de jeu, par l'empreinte du jeton. Déliée, fermée ou périmée, elle ne vaut plus rien. */
const joueurDe = (base, marque, maintenant) => base.prepare(`SELECT j.* FROM sessions s
  JOIN joueurs j ON j.compte = s.compte JOIN discord d ON d.compte = s.compte AND d.uuid = j.uuid
  WHERE s.empreinte = ? AND s.usage = 'partie' AND s.limite > ? AND j.nom IS NOT NULL`).bind(marque, maintenant).first();

const decrire = (j, signe) => ({ id: sansTirets(j.uuid), name: j.nom, properties: j.textures
  ? [{ name: 'textures', value: j.textures, ...(signe && { signature: j.signature }) }] : [] });

const vide = () => new Response(null, { status: 204, headers: { 'cache-control': 'no-store' } });
const SERVEUR = /^-?[0-9a-f]{1,40}$/;

async function rejoindre(requete, base, maintenant) {
  const { accessToken, selectedProfile, serverId } = await corps(requete);
  const marque = typeof accessToken === 'string' ? await empreinte(accessToken) : '';
  const j = await joueurDe(base, marque, maintenant);
  if (!j || sansTirets(j.uuid) !== selectedProfile || typeof serverId !== 'string' || !SERVEUR.test(serverId)) {
    return json({ error: 'ForbiddenOperationException', errorMessage: 'Invalid token.' }, 403);
  }
  await base.prepare('INSERT OR REPLACE INTO entrees VALUES (?, ?, ?)')
    .bind(serverId, marque, maintenant + TRENTE_SECONDES).run();
  return vide();
}

async function verifier(base, q, maintenant) {
  const e = await base.prepare('SELECT empreinte FROM entrees WHERE serveur = ? AND limite > ?')
    .bind(q.get('serverId') ?? '', maintenant).first();
  const j = e && await joueurDe(base, e.empreinte, maintenant);
  return j && j.nom.toLowerCase() === q.get('username')?.toLowerCase() ? json(decrire(j, true)) : vide();
}

/** Des pseudos vers les identifiants : /ban ou /whitelist sur un absent. */
async function parNoms(requete, base) {
  const noms = await lireJson(requete);
  if (!Array.isArray(noms) || noms.length > 100) throw new Refus(400, 'Liste de pseudos attendue, 100 au plus.');
  const { results } = await base.prepare('SELECT uuid, nom FROM joueurs WHERE nom IN (SELECT value FROM json_each(?))')
    .bind(JSON.stringify(noms.filter(estNom))).all();
  return json(results.map(j => ({ id: sansTirets(j.uuid), name: j.nom })));
}

export async function yggdrasil(requete, base, chemin, maintenant) {
  const q = new URL(requete.url).searchParams, SESSION = 'sessionserver/session/minecraft';
  const adresse = `${requete.method} ${chemin.filter(Boolean).join('/')}`;
  switch (adresse) {
    // Pas de clé à nous : les skins gardent la signature de Mojang, qu'authlib-injector accepte toujours.
    case 'GET ': return json({ meta: { serverName: 'Rise of Isles', implementationName: 'capitainerie' }, skinDomains: [] });
    case `POST ${SESSION}/join`: return rejoindre(requete, base, maintenant);
    case `GET ${SESSION}/hasJoined`: return verifier(base, q, maintenant);
    case 'POST api/profiles/minecraft': return parNoms(requete, base);
  }
  const uuid = adresse.startsWith(`GET ${SESSION}/profile/`) && chemin.length === 5 ? avecTirets(chemin[4]) : null;
  if (!estUuid(uuid)) throw new Refus(404, 'Adresse inconnue.');
  const j = await base.prepare('SELECT * FROM joueurs WHERE uuid = ? AND nom IS NOT NULL').bind(uuid).first();
  return j ? json(decrire(j, q.get('unsigned') === 'false')) : vide();
}
