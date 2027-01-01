import { Refus, estUuid, json, octets } from './outils.js';

const PROFIL = 'https://sessionserver.mojang.com/session/minecraft/profile/';
const HEURE = 3600;

/** L'adresse de son image chez Mojang, ou null : il garde l'apparence de base. */
async function adresse(uuid) {
  const r = await fetch(PROFIL + uuid.replaceAll('-', ''), { signal: AbortSignal.timeout(5000) });
  if (r.status === 204 || r.status === 404) return null;
  if (!r.ok) throw new Error(`profil ${r.status}`);
  const valeur = (await r.json()).properties?.find(p => p.name === 'textures')?.value;
  const url = valeur && JSON.parse(atob(valeur)).textures?.SKIN?.url;
  // Mojang annonce encore ses images en http. Aucune autre machine que la sienne.
  const [, image] = /^https?:\/\/textures\.minecraft\.net\/texture\/([0-9a-f]{20,80})$/.exec(url ?? '') ?? [];
  return image ? `https://textures.minecraft.net/texture/${image}` : null;
}

/**
 * GET /v1/skins/{uuid} : l'image d'un joueur connu du serveur. Elle passe par ici pour que le navigateur d'un visiteur
 * ne parle qu'à nous. Un échec se retient aussi, un peu : on ne harcèle pas Mojang.
 */
export async function skin(base, uuid, entetes) {
  if (!estUuid(uuid) || !(await base.prepare('SELECT 1 FROM capitaines WHERE uuid = ?').bind(uuid).first())) {
    throw new Refus(404, "Ce capitaine n'a pas encore pris la mer.");
  }
  const sans = duree => json({ erreur: 'Pas de skin.' }, 404, { ...entetes, 'cache-control': `public, max-age=${duree}` });
  try {
    const url = await adresse(uuid);
    if (!url) return sans(HEURE);
    const r = await fetch(url, { signal: AbortSignal.timeout(5000) });
    if (!r.ok) throw new Error(`image ${r.status}`);
    return new Response(await octets(r, 100_000), { headers: { ...entetes, 'content-type': 'image/png',
      'x-content-type-options': 'nosniff', 'cache-control': `public, max-age=${HEURE}` } });
  } catch (e) {
    console.error('skin', e);
    return sans(60);
  }
}
