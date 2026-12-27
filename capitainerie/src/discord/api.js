const API = 'https://discord.com/api/v10';

/** Un refus de Discord. `passager` : réessayer plus tard a un sens, même jeton changé (401). */
export class RefusDiscord extends Error {
  constructor(code, phrase) {
    super(phrase);
    this.code = code;
    this.passager = code === 0 || code === 401 || code === 429 || code >= 500;
  }
}

/** Appelle Discord avec le jeton du bot. */
export async function discord(env, methode, chemin, corps) {
  let r;
  try {
    r = await fetch(API + chemin, {
      method: methode,
      headers: { authorization: `Bot ${env.DISCORD_JETON}`,
        'user-agent': 'DiscordBot (https://capitainerie.gabin-simond.fr, 1)',
        ...(corps && { 'content-type': 'application/json' }) },
      body: corps && JSON.stringify(corps),
      signal: AbortSignal.timeout(10_000),
    });
  } catch { throw new RefusDiscord(0, 'Discord ne répond pas.'); }
  const lu = r.status === 204 ? null : await r.json().catch(() => null);
  if (!r.ok) {
    console.error('discord', methode, chemin, r.status, JSON.stringify(lu));
    if (r.status === 401) throw new RefusDiscord(401, "Le jeton du bot n'est plus bon.");
    throw new RefusDiscord(r.status, `Discord a refusé (${r.status}) : ${lu?.message ?? 'sans raison'}`);
  }
  return lu;
}
