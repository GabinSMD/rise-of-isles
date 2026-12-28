/** Branche le bot sur le serveur Discord de Gabin. On peut recommencer : rien n'est créé deux fois. */
import { Refus, ecrire } from '../outils.js';
import { discord } from './api.js';
import { OR, ROUGE, VERT, accueil } from './cartes.js';
import { reglages } from './suivi.js';

const nom = { type: 3, name: 'nom', description: 'Pseudo Minecraft. Sans rien : toi', max_length: 16 };
const COMMANDES = [
  { name: 'lier', description: 'Relier ton compte Minecraft',
    options: [{ type: 3, name: 'code', description: 'Le code reçu en tapant /lier en jeu', required: true, max_length: 20 }] },
  { name: 'delier', description: 'Détacher ton compte Minecraft' },
  { name: 'serveur', description: 'Le serveur est-il ouvert ?' },
  { name: 'capitaine', description: "La fiche d'un joueur", options: [nom] },
  { name: 'equipage', description: "Les membres et les îles d'un équipage",
    options: [{ type: 3, name: 'nom', description: 'Sans rien : le tien', autocomplete: true, max_length: 64 }] },
  { name: 'iles', description: 'Qui tient quoi, et qui mène' },
];

const ROLES = {
  marin: { name: 'Marin', color: VERT },
  capitaine: { name: 'Capitaine', color: OR, hoist: true },
  roi: { name: 'Roi des mers', color: 0xf2d488, hoist: true },
};
/** Ceux de l'équipe : le bot les crée et les lit, il ne les donne jamais. */
const EQUIPE = {
  admin: { name: 'Admin', color: ROUGE, hoist: true },
  moderateur: { name: 'Modérateur', color: 0x4f8fd0, hoist: true },
};
const SALONS = {
  embarquer: { name: 'embarquer', topic: 'Relier son compte Minecraft' },
  annonces: { name: 'annonces', topic: 'Les rendez-vous' },
  gazette: { name: 'gazette', topic: 'Ce qui se passe en mer, écrit par le jeu' },
  moderation: { name: 'moderation', topic: 'Signalements et sanctions, pour l’équipe' },
};

// Voir, écrire, intégrer, joindre des images ; créer les salons et donner les rôles.
const VOIR = 1n << 10n, ECRIRE = 1n << 11n, LIENS = 1n << 14n, IMAGES = 1n << 15n;
const DROITS = VOIR | ECRIRE | LIENS | IMAGES | 1n << 4n | 1n << 28n;

const cache = (salon, tous) => salon.permission_overwrites?.some(p => p.id === tous && BigInt(p.deny ?? 0) & VOIR);

async function avatar(env, origine) {
  if ((await discord(env, 'GET', '/users/@me')).avatar) return;
  const octets = new Uint8Array(await (await env.ASSETS.fetch(`${origine}/discord/gazette.png`)).arrayBuffer());
  let binaire = '';
  for (const o of octets) binaire += String.fromCharCode(o);
  await discord(env, 'PATCH', '/users/@me', { avatar: `data:image/png;base64,${btoa(binaire)}` });
}

export async function installer(env, origine, maintenant) {
  if (!env.DISCORD_JETON) throw new Refus(409, "Il manque le jeton du bot (DISCORD_JETON).");
  const base = env.BASE, ancien = (await reglages(base)).discord ?? {};
  const app = await discord(env, 'GET', '/applications/@me');
  const reglage = { ...ancien, origine, application: app.id, cle: app.verify_key };
  // La clé d'abord : Discord éprouve l'adresse au moment où on la lui donne.
  await ecrire(base, 'discord', reglage, maintenant).run();
  await discord(env, 'PATCH', '/applications/@me', { interactions_endpoint_url: `${origine}/discord` });

  const serveurs = await discord(env, 'GET', '/users/@me/guilds');
  const chez = serveurs.find(s => s.id === ancien.serveur) ?? (serveurs.length === 1 ? serveurs[0] : null);
  if (!chez && serveurs.length) throw new Refus(409, 'Le bot est sur plusieurs serveurs Discord. Garde-le sur un seul.');
  if (!chez) {
    return { invitation: `https://discord.com/oauth2/authorize?client_id=${app.id}&scope=bot+applications.commands&permissions=${DROITS}` };
  }
  const guilde = `/guilds/${chez.id}`;
  await discord(env, 'PUT', `/applications/${app.id}${guilde}/commands`, COMMANDES);

  const [la, salons] = [await discord(env, 'GET', `${guilde}/roles`), await discord(env, 'GET', `${guilde}/channels`)];
  const memes = ancien.serveur === chez.id;
  Object.assign(reglage, { serveur: chez.id, nom: chez.name, roles: {}, salons: {} });
  for (const [cle, modele] of Object.entries(ROLES)) {
    // Un rôle du même nom qui donne des droits n'est pas le nôtre : tout le monde l'aurait.
    const deja = la.find(r => memes && r.id === ancien.roles?.[cle])
      ?? la.find(r => r.name === modele.name && r.permissions === '0' && !r.managed);
    reglage.roles[cle] = (deja ?? await discord(env, 'POST', `${guilde}/roles`, { ...modele, permissions: '0' })).id;
  }
  reglage.proprietaire = (await discord(env, 'GET', guilde)).owner_id;
  reglage.equipe = {};
  for (const [cle, modele] of Object.entries(EQUIPE)) {
    const deja = la.find(r => memes && r.id === ancien.equipe?.[cle]) ?? la.find(r => r.name === modele.name && !r.managed);
    reglage.equipe[cle] = (deja ?? await discord(env, 'POST', `${guilde}/roles`, { ...modele, permissions: '0' })).id;
  }
  let categorie = salons.find(s => s.type === 4 && s.name === 'Rise of Isles')?.id;
  for (const [cle, modele] of Object.entries(SALONS)) {
    const deja = salons.find(s => memes && s.id === ancien.salons?.[cle])
      // Un salon du même nom que tous peuvent lire n'est pas celui de l'équipe.
      ?? salons.find(s => s.type === 0 && s.name === modele.name && (cle !== 'moderation' || cache(s, chez.id)));
    if (deja) { reglage.salons[cle] = deja.id; continue; }
    categorie ??= (await discord(env, 'POST', `${guilde}/channels`, { type: 4, name: 'Rise of Isles' })).id;
    const salon = await discord(env, 'POST', `${guilde}/channels`, { ...modele, type: 0, parent_id: categorie,
      // Tout le monde lit, seul le bot écrit ; l'équipe a son salon, que les autres ne voient pas.
      // L'identifiant du bot est celui de l'application.
      permission_overwrites: [...(cle === 'moderation'
        ? [{ id: chez.id, type: 0, allow: '0', deny: String(VOIR) },
          ...Object.values(reglage.equipe).map(id => ({ id, type: 0, allow: String(VOIR | ECRIRE), deny: '0' }))]
        : [{ id: chez.id, type: 0, allow: '0', deny: String(ECRIRE) }]),
        { id: app.id, type: 1, allow: String(VOIR | ECRIRE | LIENS | IMAGES), deny: '0' }] });
    reglage.salons[cle] = salon.id;
    if (cle === 'embarquer') await discord(env, 'POST', `/channels/${salon.id}/messages`, accueil(origine));
  }
  await avatar(env, origine);
  await base.batch([
    ecrire(base, 'discord', reglage, maintenant),
    // La gazette commence aujourd'hui : elle ne redit pas tout le journal.
    base.prepare(`INSERT OR IGNORE INTO etat
      SELECT 'gazette', json_object('n', COALESCE(MAX(n), 0), 'souci', NULL), ? FROM evenements`).bind(maintenant),
    // Rôles peut-être recréés : on les redonne à tous.
    base.prepare('UPDATE discord SET roles = NULL, a_revoir = ?').bind(maintenant),
  ]);
  // Discord ne laisse pas un bot déclarer l'adresse de retour : c'est à faire une fois à la main.
  const adresse = `${origine}/retour`;
  return { branche: chez.name, ...(!app.redirect_uris?.includes(adresse) && { retour: adresse,
    portail: `https://discord.com/developers/applications/${app.id}/oauth2` }) };
}
