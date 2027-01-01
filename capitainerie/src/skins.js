import { Refus, json, octets } from './outils.js';

const IMAGE = /^[0-9a-f]{20,80}$/;

/**
 * GET /v1/skins/{empreinte} : une image de skin. Son empreinte est le champ `skin` d'une fiche : le jeu la donne, car
 * Mojang refuse (403) qu'un Worker lui demande un profil. L'image passe par ici pour que le navigateur d'un visiteur ne
 * parle qu'à nous. Aucune autre machine que celle des images, et une empreinte désigne toujours la même.
 */
export async function skin(empreinte, entetes) {
  if (!IMAGE.test(empreinte)) throw new Refus(404, 'Pas de skin.');
  try {
    const r = await fetch(`https://textures.minecraft.net/texture/${empreinte}`, { signal: AbortSignal.timeout(5000) });
    if (!r.ok) throw new Error(`image ${r.status}`);
    return new Response(await octets(r, 100_000), { headers: { ...entetes, 'content-type': 'image/png',
      'x-content-type-options': 'nosniff', 'cache-control': 'public, max-age=86400' } });
  } catch (e) {
    console.error('skin', e);
    return json({ erreur: 'Pas de skin.' }, 404, { ...entetes, 'cache-control': 'public, max-age=60' });
  }
}
