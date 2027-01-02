import { Refus, estNom, estUuid } from './outils.js';

const SESSIONS = 'https://sessionserver.mojang.com/session/minecraft';

export const sansTirets = uuid => uuid.replaceAll('-', '');
export const avecTirets = id => String(id).replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5');

/** Un profil Mojang, ou null s'il n'y en a pas. Une panne est un refus passager, jamais un « non ». */
async function demander(chemin) {
  let r, lu;
  try {
    r = await fetch(SESSIONS + chemin, { signal: AbortSignal.timeout(10_000) });
    lu = r.status === 200 ? await r.json() : null;
  } catch (e) { console.error('mojang', e); }
  if (r?.status === 204) return null;
  const uuid = avecTirets(lu?.id);
  if (!estUuid(uuid) || !estNom(lu.name)) {
    console.error('mojang', chemin.split('?')[0], r?.status);
    throw new Refus(503, 'Mojang ne répond pas. Réessayez dans un instant.');
  }
  const skin = lu.properties?.find(p => p.name === 'textures' && p.signature);
  return { uuid, nom: lu.name, textures: skin?.value ?? null, signature: skin?.signature ?? null };
}

/** Le joueur que Mojang vient de voir entrer sur ce « serveur ». Il faut avoir acheté le jeu pour y arriver. */
export const aRejoint = (nom, serveur) => demander(`/hasJoined?${new URLSearchParams({ username: nom, serverId: serveur })}`);
export const profil = uuid => demander(`/profile/${sansTirets(uuid)}?unsigned=false`);
