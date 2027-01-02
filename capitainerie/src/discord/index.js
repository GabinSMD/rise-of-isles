/** Ce que Discord nous envoie : une commande tapée, un bouton pressé, un code donné. */
import { delierDiscord, parDiscord, relierDiscord } from '../comptes.js';
import { Refus, json, octets } from '../outils.js';
import { capitaine, equipage, equipages, etat, iles } from '../public.js';
import * as cartes from './cartes.js';
import { presents, reglages, suivre } from './suivi.js';

const PING = 1, COMMANDE = 2, BOUTON = 3, SAISIE = 4, FENETRE = 5;
const PONG = 1, REPONDRE = 4, REMPLACER = 7, PROPOSER = 8, OUVRIR = 9;

const depuisHexa = v => (/^([0-9a-f]{2})+$/i.test(v ?? '') ? Uint8Array.from(v.match(/../g), o => parseInt(o, 16)) : null);

/** Discord signe tout ce qu'il envoie, et vérifie que nous refusons ce qui ne l'est pas. */
async function signee(requete, corps, cle) {
  const signature = depuisHexa(requete.headers.get('x-signature-ed25519')), publique = depuisHexa(cle);
  const quand = new TextEncoder().encode(requete.headers.get('x-signature-timestamp') ?? '');
  if (signature?.length !== 64 || publique?.length !== 32) return false;
  const signe = new Uint8Array(quand.length + corps.length);
  signe.set(quand);
  signe.set(corps, quand.length);
  const k = await crypto.subtle.importKey('raw', publique, { name: 'Ed25519' }, false, ['verify']);
  return crypto.subtle.verify({ name: 'Ed25519' }, k, signature, signe);
}

const plat = v => v.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '');

async function relier(base, code, compte, maintenant) {
  const { capitaine: c } = await relierDiscord(base, { code, discord: compte }, maintenant);
  return cartes.mot(`## Bienvenue à bord, ${cartes.brut(c.nom)}\nVotre rang arrive dans quelques secondes.`, cartes.VERT);
}

async function fiche(base, compte) {
  try { return await parDiscord(base, compte); } catch (e) {
    if (e instanceof Refus) throw new Refus(404, 'Votre compte n’est pas relié. En jeu, tapez /lier, puis donnez le code ici avec la même commande.');
    throw e;
  }
}

const COMMANDES = {
  lier: ({ base, option, compte, maintenant }) => relier(base, option, compte, maintenant),
  async delier({ base, compte, maintenant }) {
    await delierDiscord(base, compte, maintenant);
    return cartes.mot('Compte détaché.', cartes.VERT);
  },
  serveur: async ({ base, maintenant }) => cartes.serveur(await etat(base, maintenant)),
  capitaine: async ({ base, option, compte }) => cartes.capitaine(
    option ? await capitaine(base, option.trim()) : await fiche(base, compte)),
  async equipage({ base, option, compte }) {
    let id;
    if (option) {
      const tous = await equipages(base);
      id = (tous.find(e => e.id === option) ?? tous.find(e => plat(e.nom) === plat(option)))?.id;
    } else {
      id = (await fiche(base, compte)).equipage;
      if (!id) throw new Refus(404, "Vous n'avez pas encore d'équipage.");
    }
    return cartes.equipage(await equipage(base, id));
  },
  iles: async ({ base }) => cartes.iles(await iles(base), await equipages(base)),
};

/** « J'en suis » : un second appui se désinscrit. La carte se redessine avec le compte à jour. */
async function inscrire(base, origine, n, compte, maintenant) {
  const e = await base.prepare('SELECT n, genre, texte, rendezvous FROM evenements WHERE n = ? AND effacer = 0').bind(n).first();
  if (!e) throw new Refus(404, "Ce rendez-vous n'existe plus.");
  if (e.rendezvous > maintenant) {
    const parti = await base.prepare('DELETE FROM presences WHERE evenement = ? AND compte = ? RETURNING 1')
      .bind(n, compte).first();
    if (!parti) await base.prepare('INSERT OR IGNORE INTO presences VALUES (?, ?)').bind(n, compte).run();
  }
  return cartes.nouvelle(origine, e, await presents(base, n), maintenant);
}

const FENETRE_LIER = { custom_id: 'lier', title: 'Relier mon compte', components: [{ type: 18, label: 'Votre code',
  description: 'En jeu, tapez /lier', component: { type: 4, custom_id: 'code', style: 1, min_length: 8, max_length: 20 } }] };

async function repondre(base, i, reglage, maintenant) {
  const compte = (i.member?.user ?? i.user)?.id, { data = {} } = i;
  const option = data.options?.[0]?.value ?? '';
  if (i.type === SAISIE) {
    const cherche = plat(option);
    const choix = data.name === 'equipage'
      ? (await equipages(base)).filter(e => plat(e.nom).includes(cherche)) : [];
    return { type: PROPOSER, data: { choices: choix.slice(0, 25).map(e => ({ name: e.nom, value: e.id })) } };
  }
  if (i.type === COMMANDE && Object.hasOwn(COMMANDES, data.name)) {
    return { type: REPONDRE, data: await COMMANDES[data.name]({ base, option, compte, maintenant }) };
  }
  if (i.type === BOUTON && data.custom_id === 'lier') return { type: OUVRIR, data: FENETRE_LIER };
  if (i.type === BOUTON && /^suis:\d+$/.test(data.custom_id)) {
    return { type: REMPLACER,
      data: await inscrire(base, reglage.origine, Number(data.custom_id.slice(5)), compte, maintenant) };
  }
  if (i.type === FENETRE && data.custom_id === 'lier') {
    return { type: REPONDRE, data: await relier(base, data.components?.[0]?.component?.value, compte, maintenant) };
  }
  throw new Refus(404, 'Commande inconnue.');
}

export async function interaction(requete, env, ctx, maintenant) {
  const corps = await octets(requete, 100_000);
  const reglage = (await reglages(env.BASE)).discord;
  if (!(await signee(requete, corps, reglage?.cle))) throw new Refus(401, 'Signature refusée.');
  const i = JSON.parse(new TextDecoder().decode(corps));
  if (i.type === PING) return json({ type: PONG });
  try {
    // Le bot ne sert que le serveur de Gabin, où que quelqu'un l'invite.
    if (!reglage.serveur || i.guild_id !== reglage.serveur) throw new Refus(403, 'Je ne sers que Rise of Isles.');
    const reponse = await repondre(env.BASE, i, reglage, maintenant);
    // Un compte relié ou détaché : ses rôles changent tout de suite, même serveur Minecraft éteint.
    if (['lier', 'delier'].includes(i.data?.name ?? i.data?.custom_id)) ctx.waitUntil(suivre(env, maintenant));
    return json(reponse);
  } catch (e) {
    if (!(e instanceof Refus)) console.error(e);
    // Discord n'affiche que les réponses 200 : le refus est une phrase, lue par le seul intéressé.
    return json({ type: REPONDRE,
      data: cartes.mot(e instanceof Refus ? e.message : 'La capitainerie a un souci. Réessayez dans un instant.') });
  }
}
