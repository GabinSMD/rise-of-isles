/** Ce que le bot fait de lui-même, après chaque rapport du jeu : la gazette et les rôles. */
import { discord } from './api.js';
import { brut, nouvelle, sanction } from './cartes.js';
import { veiller } from './equipe.js';
import { mettreAJour } from './installer.js';

/** Trop fréquent pour déranger un salon. Le site et le launcher le montrent. */
const TUS = ['contrat-honore'];

/** Les inscrits d'un rendez-vous, avec le nom de leur équipage s'ils sont reliés. */
export async function presents(base, n) {
  const { results } = await base.prepare(`SELECT p.compte, e.value ->> 'nom' AS equipage FROM presences p
    LEFT JOIN discord d ON d.compte = p.compte LEFT JOIN capitaines c ON c.uuid = d.uuid
    LEFT JOIN json_each((SELECT valeur FROM etat WHERE cle = 'equipages')) e ON e.value ->> 'id' = c.equipage
    WHERE p.evenement = ?`).bind(n).all();
  return results;
}

const DEPUIS_2015 = 1_420_070_400_000;
const lettres = m => (m.components ?? []).flatMap(c => c.components ?? []).map(c => c.content ?? '').join('\n');

/** Une annonce d'avant que son numéro soit gardé : celle du bot qui dit la même chose, la plus proche de son heure. */
async function retrouver(env, reglage, a) {
  const ecart = m => Math.abs(Number(BigInt(m.id) >> 22n) + DEPUIS_2015 - a.quand);
  const lus = await discord(env, 'GET', `/channels/${reglage.salons.annonces}/messages?limit=100`);
  return lus.filter(m => lettres(m).startsWith(`## Annonce\n${brut(a.texte)}\n`) || lettres(m) === `## Annonce\n${brut(a.texte)}`)
    .sort((x, y) => ecart(x) - ecart(y))[0]?.id;
}

async function decrocher(env, reglage, id) {
  try {
    await discord(env, 'DELETE', `/channels/${reglage.salons.annonces}/messages/${id}`);
  } catch (x) { if (x.code !== 404) throw x; } // déjà supprimée à la main
}

/** Supprimée pendant qu'elle partait : elle repart aussitôt. */
async function retenir(env, reglage, n, id) {
  const gardee = await env.BASE.prepare('UPDATE evenements SET message = ? WHERE n = ? AND effacer = 0 RETURNING n').bind(id, n).first();
  if (!gardee) await decrocher(env, reglage, id);
}

/** Les annonces supprimées au panel quittent Discord. Une panne : on recommence au rapport suivant. */
async function menage(env, reglage, curseur) {
  const { results } = await env.BASE.prepare(
    "SELECT n, quand, texte, message FROM evenements WHERE genre = 'annonce' AND effacer = 1 ORDER BY n LIMIT 5").all();
  for (const a of results) {
    try {
      const id = a.message ?? (a.n <= curseur.n ? await retrouver(env, reglage, a) : null);
      if (id) await decrocher(env, reglage, id);
    } catch (x) {
      if (x.passager !== false) return;
      await env.BASE.prepare("UPDATE etat SET valeur = json_set(valeur, '$.souci', ?) WHERE cle = 'gazette'").bind(x.message).run();
    }
    await env.BASE.batch([
      env.BASE.prepare("UPDATE evenements SET texte = '', message = NULL, rendezvous = NULL, effacer = 2 WHERE n = ?").bind(a.n),
      env.BASE.prepare('DELETE FROM presences WHERE evenement = ?').bind(a.n)]);
  }
}

async function gazette(env, reglage, curseur, maintenant) {
  const base = env.BASE;
  // Un salon accepte cinq messages d'affilée : la suite part au rapport suivant.
  const { results } = await base.prepare(
    'SELECT n, genre, texte, rendezvous FROM evenements WHERE n > ? AND effacer = 0 ORDER BY n LIMIT 5').bind(curseur.n).all();
  let { n, souci } = curseur;
  for (const e of results) {
    if (!TUS.includes(e.genre)) {
      const salon = e.genre === 'annonce' || e.rendezvous ? 'annonces' : 'gazette';
      try {
        // Le nonce évite un doublon si deux rapports se chevauchent.
        const { id } = await discord(env, 'POST', `/channels/${reglage.salons[salon]}/messages`, {
          ...nouvelle(reglage.origine, e, await presents(base, e.n), maintenant),
          nonce: `gazette-${e.n}`, enforce_nonce: true });
        if (e.genre === 'annonce' && id) await retenir(env, reglage, e.n, id);
        souci = null;
      } catch (x) {
        souci = x.message;
        // Un refus définitif (salon supprimé) ne doit pas bloquer toutes les nouvelles suivantes.
        if (x.passager !== false) break;
      }
    }
    n = e.n;
  }
  if (n !== curseur.n || souci !== curseur.souci) {
    await base.prepare(`UPDATE etat SET valeur = ?1, quand = ?2 WHERE cle = 'gazette' AND valeur ->> 'n' <= ?3`)
      .bind(JSON.stringify({ n, souci }), maintenant, n).run();
  }
}

/** Le salon de l'équipe : signalements et sanctions, une fois chacun. Une vieille ligne ne ressort pas. */
async function dossier(env, reglage, maintenant) {
  if (!reglage.salons.moderation) return;
  const { results } = await env.BASE.prepare('SELECT * FROM dossier WHERE dit = 0 AND quand > ? ORDER BY n LIMIT 5')
    .bind(maintenant - 86_400_000).all();
  for (const d of results) {
    try {
      await discord(env, 'POST', `/channels/${reglage.salons.moderation}/messages`,
        { ...sanction(reglage.origine, d), nonce: `dossier-${d.n}`, enforce_nonce: true });
    } catch (x) {
      if (x.passager !== false) return;
    }
    await env.BASE.prepare('UPDATE dossier SET dit = 1 WHERE n = ?').bind(d.n).run();
  }
}

/** Les rôles qu'un compte relié mérite. */
function merites(fiche, roi) {
  if (!fiche) return [];
  if (fiche.role !== 'capitaine') return ['marin'];
  return fiche.equipage && fiche.equipage === roi ? ['marin', 'capitaine', 'roi'] : ['marin', 'capitaine'];
}

async function roles(env, reglage) {
  const base = env.BASE;
  const { results } = await base.prepare(`SELECT d.compte, d.uuid, d.roles, d.a_revoir, c.fiche FROM discord d
    LEFT JOIN capitaines c ON c.uuid = d.uuid WHERE d.a_revoir IS NOT NULL ORDER BY d.a_revoir LIMIT 5`).all();
  if (!results.length) return;
  const roi = (await base.prepare(
    "SELECT equipage FROM evenements WHERE genre = 'couronne' ORDER BY n DESC LIMIT 1").first())?.equipage ?? null;
  for (const d of results) {
    const voulus = merites(d.fiche && JSON.parse(d.fiche), roi), portes = d.roles && JSON.parse(d.roles);
    for (const [cle, id] of Object.entries(reglage.roles)) {
      const voulu = voulus.includes(cle);
      if (portes && portes.includes(cle) === voulu) continue;
      try {
        await discord(env, voulu ? 'PUT' : 'DELETE', `/guilds/${reglage.serveur}/members/${d.compte}/roles/${id}`);
      } catch (x) {
        // Parti du serveur, ou plus haut placé que le bot : insister n'y changerait rien.
        if (x.passager !== false) return;
      }
    }
    // Un changement arrivé entre-temps a posé une autre heure : il sera revu.
    await base.prepare(d.uuid
      ? 'UPDATE discord SET roles = ?1, a_revoir = NULL WHERE compte = ?2 AND a_revoir = ?3'
      : 'DELETE FROM discord WHERE ?1 IS NOT NULL AND compte = ?2 AND a_revoir = ?3')
      .bind(JSON.stringify(voulus), d.compte, d.a_revoir).run();
  }
}

export async function reglages(base) {
  const { results } = await base.prepare("SELECT cle, valeur FROM etat WHERE cle IN ('discord', 'gazette')").all();
  return Object.fromEntries(results.map(l => [l.cle, JSON.parse(l.valeur)]));
}

/** À lancer après la réponse : une panne de Discord ne touche jamais le jeu. */
export async function suivre(env, maintenant) {
  if (!env.DISCORD_JETON) return;
  let { discord: reglage, gazette: curseur } = await reglages(env.BASE);
  if (!reglage?.serveur || !curseur) return;
  if (await mettreAJour(env, reglage, maintenant)) reglage = (await reglages(env.BASE)).discord;
  await gazette(env, reglage, curseur, maintenant);
  await menage(env, reglage, curseur);
  await dossier(env, reglage, maintenant);
  await roles(env, reglage);
  await veiller(env, maintenant);
}
