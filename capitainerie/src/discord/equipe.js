/** L'équipe : qui est Admin ou Modérateur, d'après ses rôles sur le Discord. */
import { Refus } from '../outils.js';
import { RefusDiscord, discord } from './api.js';
import { reglages } from './suivi.js';

/** Du plus haut au plus bas. Les mêmes noms servent de groupes LuckPerms en jeu. */
export const RANGS = ['admin', 'moderateur'];
/** Un rôle retiré ne vaut plus rien après ce délai. */
const FRAICHEUR = 60_000;

/** Relit les rôles d'un compte sur Discord et retient son rang. */
export async function revoirRang(env, compte, maintenant) {
  const reglage = (await reglages(env.BASE)).discord;
  let rang = null;
  if (env.DISCORD_JETON && reglage?.serveur && reglage.equipe) {
    let portes = [];
    try {
      portes = (await discord(env, 'GET', `/guilds/${reglage.serveur}/members/${compte}`)).roles;
    } catch (e) { if (e.code !== 404) throw e; } // 404 : parti du serveur, donc sans rôle
    rang = compte === reglage.proprietaire ? 'admin' : RANGS.find(r => portes.includes(reglage.equipe[r])) ?? null;
  }
  await env.BASE.prepare('UPDATE comptes SET rang = ?, rang_vu = ? WHERE compte = ?').bind(rang, maintenant, compte).run();
  return rang;
}

/** Le rang d'un compte, vieux d'une minute au plus. Discord muet : on refuse, la clé de secours reste. */
export async function rangActuel(env, compte, maintenant) {
  const c = await env.BASE.prepare('SELECT rang, rang_vu FROM comptes WHERE compte = ?').bind(compte).first();
  if (!c) return null;
  if (c.rang_vu > maintenant - FRAICHEUR) return c.rang;
  try { return await revoirRang(env, compte, maintenant); } catch (e) {
    if (e instanceof RefusDiscord) throw new Refus(503, 'Discord ne répond pas. Votre clé de secours marche toujours.');
    throw e;
  }
}

/** Après un rapport du jeu : l'équipe est relue même si personne n'ouvre le panel. */
export async function veiller(env, maintenant) {
  const { results } = await env.BASE.prepare(
    'SELECT compte FROM comptes WHERE rang IS NOT NULL AND rang_vu <= ? ORDER BY rang_vu LIMIT 5')
    .bind(maintenant - FRAICHEUR).all();
  for (const { compte } of results) {
    try { await revoirRang(env, compte, maintenant); } catch (e) {
      if (e instanceof RefusDiscord) return;
      throw e;
    }
  }
}
