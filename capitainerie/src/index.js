/** La capitainerie. Le contrat d'échange est dans docs/superpowers/specs/2026-12-27-capitainerie.md. */
import { couleur, moi, monCarnet, passe, relierParPasse } from './comptes.js';
import { echangerBillet, entrer, revenir } from './connexion.js';
import { interaction } from './discord/index.js';
import { suivre } from './discord/suivi.js';
import { codeDeLien, rapport } from './jeu.js';
import { partie, prouver, yggdrasil } from './maison.js';
import { Refus, corps, exiger, json } from './outils.js';
import { panel } from './panel.js';
import { lecture } from './public.js';
import { skin } from './skins.js';
import { machine, veiller } from './veille.js';

const OUVERT = { 'access-control-allow-origin': '*' };
const PREALABLE = { ...OUVERT, 'access-control-allow-methods': 'GET, POST, DELETE',
  'access-control-allow-headers': 'authorization, content-type', 'access-control-max-age': '86400' };

/** Le compte voyage par cookie : ces réponses-là ne s'ouvrent qu'au site, et à lui seul. */
const duSite = env => ({ 'access-control-allow-origin': env.SITE, 'access-control-allow-credentials': 'true' });

async function v1(requete, env, ctx, chemin, maintenant) {
  const adresse = `${requete.method} ${chemin.join('/')}`;
  const base = env.BASE;
  switch (adresse) {
    case 'POST jeu/rapport': {
      await exiger(requete, env.CLE_JEU);
      const reponse = json(await rapport(base, await corps(requete, 1_000_000), maintenant));
      ctx.waitUntil(suivre(env, maintenant));
      return reponse;
    }
    case 'POST jeu/machine':
      await exiger(requete, env.CLE_JEU);
      return json(await machine(base, await corps(requete), maintenant));
    case 'POST jeu/lien':
      await exiger(requete, env.CLE_JEU);
      return json(await codeDeLien(base, await corps(requete), maintenant));
    case 'POST jeu/passe': {
      await exiger(requete, env.CLE_JEU);
      const relie = await relierParPasse(base, await corps(requete), maintenant);
      ctx.waitUntil(suivre(env, maintenant)); // son rang arrive sur Discord
      return json(relie);
    }
    case 'GET moi/carnet': return json(await monCarnet(requete, base, maintenant), 200, duSite(env));
    case 'POST moi/passe': return json(await passe(requete, base, maintenant));
    case 'POST moi/couleur': return json(await couleur(requete, base, maintenant));
    case 'POST moi/partie': return json(await partie(requete, base, maintenant));
    case 'POST preuve': {
      const prouve = await prouver(base, await corps(requete), maintenant);
      ctx.waitUntil(suivre(env, maintenant)); // son rang arrive sur Discord
      return json(prouve);
    }
    case 'POST billet': return json(await echangerBillet(base, await corps(requete), maintenant));
    case 'GET moi': case 'POST moi': case 'DELETE moi': {
      const [lu, entetes] = await moi(requete, env, maintenant);
      if (requete.method === 'POST') ctx.waitUntil(suivre(env, maintenant)); // relié : son rang arrive sur Discord
      return json(lu, 200, { ...duSite(env), ...entetes });
    }
  }
  if (requete.method !== 'GET') throw new Refus(404, 'Adresse inconnue.');

  const url = new URL(requete.url);
  const demande = chemin[0] === 'journal' ? url.searchParams.get('apres') : null;
  const apres = demande !== null && /^\d{1,15}$/.test(demande) ? Number(demande) : null;
  // La clé de cache ne garde que ce qui compte : ajouter ?x=1 ne contourne pas le cache.
  const cle = `${url.origin}${url.pathname}${apres === null ? '' : `?apres=${apres}`}`;
  const cache = globalThis.caches?.default;
  const garde = await cache?.match(cle);
  if (garde) return garde;
  const image = chemin[0] === 'skins' && chemin.length === 2;
  const lu = image ? null : await lecture(base, chemin, apres, maintenant);
  if (lu === undefined) throw new Refus(404, 'Adresse inconnue.');
  const reponse = image ? await skin(base, chemin[1], OUVERT) : json(lu, 200, { ...OUVERT, 'cache-control': 'public, max-age=10' });
  if (cache) ctx.waitUntil(cache.put(cle, reponse.clone()));
  return reponse;
}

export default {
  /** Chaque minute, même quand le jeu s'est tu : c'est justement là qu'il faut le dire. */
  async scheduled(_, env) { await veiller(env, Date.now()); },
  async fetch(requete, env, ctx) {
    const [racine, ...chemin] = new URL(requete.url).pathname.split('/').slice(1);
    const publique = racine === 'v1', ouverture = chemin[0] === 'moi' ? duSite(env) : OUVERT;
    try {
      if (publique && requete.method === 'OPTIONS') return new Response(null, { status: 204, headers: { ...PREALABLE, ...ouverture } });
      if (publique) return await v1(requete, env, ctx, chemin, Date.now());
      if (racine === 'yggdrasil') return await yggdrasil(requete, env.BASE, chemin, Date.now());
      if (racine === 'panel') return await panel(requete, env, ctx, chemin, Date.now());
      if (requete.method === 'GET' && !chemin.length && racine === 'entrer') return await entrer(requete, env);
      if (requete.method === 'GET' && !chemin.length && racine === 'retour') return await revenir(requete, env, Date.now());
      if (racine === 'discord' && !chemin.length && requete.method === 'POST') {
        return await interaction(requete, env, ctx, Date.now());
      }
      throw new Refus(404, 'Adresse inconnue.');
    } catch (e) {
      if (!(e instanceof Refus)) console.error(e);
      return json({ erreur: e instanceof Refus ? e.message : 'La capitainerie a un souci. Réessayez dans un instant.' },
        e instanceof Refus ? e.code : 500, publique ? ouverture : {});
    }
  },
};
