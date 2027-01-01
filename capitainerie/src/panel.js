import { parDiscord } from './comptes.js';
import { COOKIES, fermer, session } from './connexion.js';
import { RefusDiscord } from './discord/api.js';
import { rangActuel } from './discord/equipe.js';
import { installer } from './discord/installer.js';
import { reglages, suivre } from './discord/suivi.js';
import { etat, journal, publique, SILENCE } from './public.js';
import { JOUR, Refus, corps, ecrire, estNom, hexa, json, laCouleur, lire, lireCookie, nombre, pareil, poserCookie, teindre, texte } from './outils.js';

const COOKIE = COOKIES.panel;
const DUREE = 12 * 3_600_000;
/** Comme en jeu : 30m, 2h, 7j ou toujours. */
const DUREE_MUET = /^([1-9]\d{0,3}[mhj]|toujours)$/;
const COURT = 600_000, LONG = 7 * JOUR;

/** La liste fermée des ordres. Un genre absent d'ici ne part jamais vers le jeu. */
const ORDRES = {
  annonce: { delai: COURT, texte: true },
  expulser: { delai: COURT, joueur: true, raison: true },
  bannir: { delai: LONG, joueur: true, raison: true },
  gracier: { delai: LONG, joueur: true },
  avertir: { delai: LONG, joueur: true, raison: true, motif: true },
  muet: { delai: LONG, joueur: true, raison: true, duree: true },
  parole: { delai: LONG, joueur: true },
  inviter: { delai: LONG, joueur: true },
  retirer: { delai: LONG, joueur: true },
  sauvegarder: { delai: COURT, admin: true },
};
const reserver = qui => { if (qui.rang !== 'admin') throw new Refus(403, 'Réservé aux admins.'); };

async function signature(cle, limite) {
  const octets = v => new TextEncoder().encode(v);
  const secret = await crypto.subtle.importKey('raw', octets(cle), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return hexa(await crypto.subtle.sign('HMAC', secret, octets(`panel ${limite}`)));
}

const cookie = (valeur, duree) => poserCookie(COOKIE, valeur, duree, 'Strict');

/** Qui est au panel : la clé de secours, ou un membre de l'équipe entré avec Discord. */
async function identite(requete, env, maintenant) {
  const jeton = lireCookie(requete, COOKIE), cle = env.CLE_PANEL;
  const [, limite, signe] = /^(\d+)\.([0-9a-f]{64})$/.exec(jeton ?? '') ?? [];
  if (limite) {
    if (!cle || Number(limite) <= maintenant || !(await pareil(signe, await signature(cle, limite)))) return null;
    return { nom: null, rang: 'admin' };
  }
  const s = await session(env.BASE, jeton, 'panel', maintenant);
  // Le rôle se vérifie à chaque demande, une minute de retard au plus : le retirer suffit à fermer la porte.
  const rang = s?.protege ? await rangActuel(env, s.compte, maintenant) : null;
  return rang && { compte: s.compte, nom: s.nom, rang };
}

const LIGNE = 'n, quand, genre, nom, par, raison, fin, lieu, regle, regle_le';

async function tout(env, qui, maintenant) {
  const base = env.BASE;
  const [e, serveur, machine, equipages, iles, evenements, ordres, bot, signalements, annonces] = await Promise.all([
    etat(base, maintenant), lire(base, 'serveur'), lire(base, 'machine'), lire(base, 'equipages'), lire(base, 'iles'),
    journal(base, null),
    base.prepare('SELECT * FROM ordres ORDER BY id DESC LIMIT 30').all(),
    reglages(base),
    base.prepare(`SELECT ${LIGNE} FROM dossier WHERE genre = 'signaler' AND regle_le IS NULL ORDER BY n DESC LIMIT 50`).all(),
    base.prepare("SELECT n, quand, texte, rendezvous FROM evenements WHERE genre = 'annonce' AND effacer = 0 ORDER BY n DESC LIMIT 20").all(),
  ]);
  const vivant = !!serveur && maintenant - serveur.quand < SILENCE;
  return {
    ...e, maintenant, vivant,
    moi: { nom: qui.nom, rang: qui.rang, jeu: qui.compte ? await pseudo(base, qui.compte) : null,
      couleur: qui.compte ? await laCouleur(base, qui.compte) : null },
    presents: vivant ? serveur.valeur.joueurs : [],
    tps: vivant ? serveur.valeur.tps : null,
    machine: machine?.valeur ?? null,
    discord: { jeton: !!env.DISCORD_JETON, serveur: bot.discord?.nom ?? null, souci: bot.gazette?.souci ?? null },
    equipages: equipages?.valeur ?? [], iles: iles?.valeur ?? [], journal: evenements,
    signalements: signalements.results, annonces: annonces.results,
    ordres: ordres.results.map(o => ({ ...o, details: JSON.parse(o.details),
      etat: o.etat === 'attente' && o.limite <= maintenant ? 'oublie' : o.etat })),
  };
}

const pseudo = (base, compte) => parDiscord(base, compte).then(c => c.nom, e => {
  if (e instanceof Refus) return null;
  throw e;
});

/** Note au registre une action que la capitainerie fait elle-même, sans le jeu. */
const noter = (base, qui, genre, details, maintenant) => base.prepare(
  "INSERT INTO ordres (genre, details, quand, limite, etat, fini, par) VALUES (?1, ?2, ?3, ?3, 'fait', ?3, ?4)")
  .bind(genre, JSON.stringify(details), maintenant, qui.nom);

async function ordonner(base, qui, demande, maintenant) {
  const { genre } = demande;
  if (genre === 'maintenance') {
    reserver(qui);
    const actif = demande.actif === true;
    await base.batch([ecrire(base, 'maintenance', actif, maintenant), noter(base, qui, genre, { actif }, maintenant)]);
    return { fait: true };
  }
  if (genre === 'retirer-annonce') {
    await base.batch([ecrire(base, 'annonce', null, maintenant), noter(base, qui, genre, {}, maintenant)]);
    return { fait: true };
  }
  if (genre === 'supprimer-annonce') {
    const a = await base.prepare(`UPDATE evenements SET effacer = 1 WHERE n = ? AND genre = 'annonce' AND effacer = 0
      RETURNING quand, texte`).bind(nombre(demande.n)).first();
    if (!a) throw new Refus(409, 'Cette annonce est déjà supprimée.');
    await base.batch([
      base.prepare("UPDATE etat SET valeur = 'null', quand = ?1 WHERE cle = 'annonce' AND quand = ?2 AND valeur = ?3")
        .bind(maintenant, a.quand, JSON.stringify(a.texte)),
      // Pas encore dite en jeu : elle ne le sera pas.
      base.prepare(`UPDATE ordres SET limite = ?1 WHERE genre = 'annonce' AND etat = 'attente' AND quand = ?2 AND limite > ?1
        AND details ->> 'texte' = ?3`).bind(maintenant, a.quand, a.texte),
      noter(base, qui, genre, { texte: a.texte }, maintenant)]);
    return { fait: true };
  }
  if (genre === 'regler') {
    const { results: [clos] } = await base.prepare(`UPDATE dossier SET regle = ?, regle_le = ?
      WHERE n = ? AND genre = 'signaler' AND regle_le IS NULL RETURNING nom, id`)
      .bind(qui.nom ?? 'Clé de secours', maintenant, nombre(demande.n)).all();
    if (!clos) throw new Refus(409, "Ce signalement est déjà réglé.");
    // Le jeu tient la même liste : il le ferme aussi.
    await base.prepare("INSERT INTO ordres (genre, details, quand, limite, etat, par) VALUES (?, ?, ?, ?, 'attente', ?)")
      .bind(genre, JSON.stringify({ joueur: clos.nom, signalement: clos.id }), maintenant, maintenant + LONG, qui.nom).run();
    return { fait: true };
  }
  const modele = Object.hasOwn(ORDRES, genre) ? ORDRES[genre] : null;
  if (!modele) throw new Refus(400, 'Ordre inconnu.');
  if (modele.admin) reserver(qui);
  const details = {};
  if (modele.joueur) {
    if (!estNom(demande.joueur)) throw new Refus(400, 'Un pseudo Minecraft fait 1 à 16 lettres, chiffres ou _.');
    details.joueur = demande.joueur;
  }
  if (modele.raison) details.raison = texte(demande.raison, 200) ?? '';
  if (modele.motif && !details.raison) throw new Refus(400, 'Il faut une raison : le joueur la lira.');
  if (modele.duree) {
    if (typeof demande.duree !== 'string' || !DUREE_MUET.test(demande.duree)) throw new Refus(400, 'Durée inconnue.');
    details.duree = demande.duree;
  }
  if (modele.texte) {
    details.texte = texte(demande.texte, 200);
    if (!details.texte) throw new Refus(400, "L'annonce est vide.");
  }
  const rendezvous = genre === 'annonce' ? nombre(demande.rendezvous) : null;
  if (rendezvous !== null && !(rendezvous > maintenant && rendezvous < maintenant + 90 * JOUR)) {
    throw new Refus(400, 'Le rendez-vous est à venir, dans les 90 jours.');
  }
  const lot = [base.prepare(
    "INSERT INTO ordres (genre, details, quand, limite, etat, par) VALUES (?, ?, ?, ?, 'attente', ?) RETURNING id")
    .bind(genre, JSON.stringify(details), maintenant, maintenant + modele.delai, qui.nom)];
  if (genre === 'annonce') {
    lot.push(ecrire(base, 'annonce', details.texte, maintenant),
      base.prepare('INSERT INTO evenements (id, quand, genre, texte, rendezvous) VALUES (?, ?, ?, ?, ?)')
        .bind(crypto.randomUUID(), maintenant, genre, details.texte, rendezvous));
  }
  return { id: (await base.batch(lot))[0].results[0].id };
}

export async function panel(requete, env, ctx, chemin, maintenant) {
  const adresse = `${requete.method} ${chemin.join('/')}`;
  // Le cookie est SameSite=Strict ; l'origine est une seconde serrure contre une page piégée.
  if (requete.method !== 'GET' && requete.headers.get('origin') !== new URL(requete.url).origin) {
    throw new Refus(403, 'Origine refusée.');
  }
  if (adresse === 'POST session') {
    const { cle } = await corps(requete);
    if (!env.CLE_PANEL || typeof cle !== 'string' || !(await pareil(cle, env.CLE_PANEL))) {
      throw new Refus(401, "Ce n'est pas la bonne clé.");
    }
    const limite = maintenant + DUREE;
    return json({ fait: true }, 200,
      { 'set-cookie': cookie(`${limite}.${await signature(env.CLE_PANEL, limite)}`, DUREE) });
  }
  if (adresse === 'DELETE session') {
    const jeton = lireCookie(requete, COOKIE);
    if (jeton) await fermer(env.BASE, jeton);
    return json({ fait: true }, 200, { 'set-cookie': cookie('', 0) });
  }

  const qui = await identite(requete, env, maintenant);
  if (!qui) throw new Refus(401, 'Connectez-vous.');
  if (adresse === 'GET tout') return json(await tout(env, qui, maintenant));
  if (adresse === 'POST ordres') {
    const reponse = json(await ordonner(env.BASE, qui, await corps(requete), maintenant));
    ctx.waitUntil(suivre(env, maintenant)); // une annonce part sur Discord même serveur éteint
    return reponse;
  }
  if (adresse === 'POST couleur') {
    if (!qui.compte) throw new Refus(409, 'La clé de secours n’a pas de compte où garder une couleur.');
    return json(await teindre(env.BASE, qui.compte, await corps(requete)));
  }
  if (adresse === 'POST discord') {
    reserver(qui);
    try {
      return json(await installer(env, new URL(requete.url).origin, maintenant));
    } catch (e) { throw e instanceof RefusDiscord ? new Refus(502, e.message) : e; }
  }
  if (adresse === 'GET mesures') {
    const { results } = await env.BASE.prepare('SELECT * FROM mesures WHERE minute > ? ORDER BY minute')
      .bind(Math.floor(maintenant / 60_000) - 1440).all();
    return json(results);
  }
  if (adresse === 'GET capitaines') {
    const debut = new URL(requete.url).searchParams.get('nom') ?? '';
    if (debut && !estNom(debut)) return json([]);
    // Le _ d'un pseudo est un joker de LIKE : on compare par bornes, ce qui suit aussi l'index.
    const { results } = await env.BASE.prepare(
      'SELECT fiche, quand FROM capitaines WHERE nom >= ?1 AND nom < ?2 ORDER BY nom LIMIT 50')
      .bind(debut, `${debut}\u{10FFFF}`).all();
    return json(results.map(l => ({ ...publique(JSON.parse(l.fiche)), quand: l.quand })));
  }
  if (adresse === 'GET dossier') {
    const nom = new URL(requete.url).searchParams.get('nom') ?? '';
    if (nom && !estNom(nom)) return json([]);
    const { results } = await (nom
      ? env.BASE.prepare(`SELECT ${LIGNE} FROM dossier WHERE nom = ? ORDER BY n DESC LIMIT 50`).bind(nom)
      : env.BASE.prepare(`SELECT ${LIGNE} FROM dossier ORDER BY n DESC LIMIT 50`)).all();
    return json(results);
  }
  throw new Refus(404, 'Adresse inconnue.');
}
