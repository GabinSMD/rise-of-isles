import { texte } from '../outils.js';

const API = 'https://discord.com/api/v10';

/** Un refus de Discord. `passager` : réessayer plus tard a un sens, même jeton changé (401). */
export class RefusDiscord extends Error {
  constructor(code, phrase) {
    super(phrase);
    this.code = code;
    this.passager = code === 0 || code === 401 || code === 429 || code >= 500;
  }
}

const AGENT = 'DiscordBot (https://capitainerie.gabin-simond.fr, 1)';

/** Appelle Discord avec le jeton du bot. */
export const discord = (env, methode, chemin, corps) => appeler(methode, chemin, {
  authorization: `Bot ${env.DISCORD_JETON}`, ...(corps && { 'content-type': 'application/json' }),
}, corps && JSON.stringify(corps));

/** Qui vient de se connecter. Son jeton d'accès sert ici une fois, et n'est gardé nulle part. */
export async function quiEst(application, code, verificateur, adresse) {
  const { access_token: jeton } = await appeler('POST', '/oauth2/token', {
    'content-type': 'application/x-www-form-urlencoded',
  }, new URLSearchParams({ client_id: application, grant_type: 'authorization_code', code, redirect_uri: adresse,
    code_verifier: verificateur }).toString());
  const u = await appeler('GET', '/users/@me', { authorization: `Bearer ${jeton}` });
  return { compte: u.id, nom: texte(u.global_name, 64) ?? texte(u.username, 64) ?? 'Marin', protege: u.mfa_enabled === true };
}

async function appeler(methode, chemin, entetes, corps) {
  let r;
  try {
    r = await fetch(API + chemin, {
      method: methode,
      headers: { 'user-agent': AGENT, ...entetes },
      body: corps,
      signal: AbortSignal.timeout(10_000),
    });
  } catch { throw new RefusDiscord(0, 'Discord ne répond pas.'); }
  const lu = r.status === 204 ? null : await r.json().catch(() => null);
  if (!r.ok) {
    console.error('discord', methode, chemin, r.status, JSON.stringify(lu));
    if (r.status === 401) throw new RefusDiscord(401, "Discord n'accepte plus notre jeton.");
    throw new RefusDiscord(r.status, `Discord a refusé (${r.status}) : ${lu?.message ?? 'sans raison'}`);
  }
  return lu;
}
