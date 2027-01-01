/** La veille : chaque minute, dit à l'équipe sur Discord quand le serveur tombe, ralentit ou n'est plus sauvegardé. */
import { discord } from './discord/api.js';
import { alerte } from './discord/cartes.js';
import { reglages } from './discord/suivi.js';
import { ecrire, lire, nombre, texte } from './outils.js';

const MINUTE = 60_000, HEURE = 60 * MINUTE;
/** Au-delà d'un redémarrage ordinaire : celui de la nuit ne doit réveiller personne. */
const MUET = 5 * MINUTE;
const LENT = 16, REMIS = 18;
const MACHINE_MUETTE = 15 * MINUTE;

const copie = v => (v && typeof v === 'object' ? { reussie: nombre(v.reussie), erreur: texte(v.erreur, 200) } : null);

/** Ce que la machine dit d'elle-même, toutes les cinq minutes (infra/serveur/vigie.py). */
export async function machine(base, m, maintenant) {
  const libre = nombre(m.disque?.libre), total = nombre(m.disque?.total), quand = nombre(m.relance?.quand);
  await ecrire(base, 'machine', {
    sauvegarde: copie(m.sauvegarde), ailleurs: copie(m.ailleurs),
    disque: libre !== null && total > 0 ? { libre, total } : null,
    relance: quand === null ? null : { quand, raison: texte(m.relance.raison, 100) },
  }, maintenant).run();
  return { fait: true };
}

const duree = ms => (ms < 2 * HEURE ? `${Math.round(ms / MINUTE)} min` : `${Math.floor(ms / HEURE)} h`);
const chiffre = v => v.toLocaleString('fr-FR', { maximumFractionDigits: 1 });

/** Chaque souci : true, false, ou null quand on ne peut pas savoir (l'alerte garde alors son état). */
async function soucis(base, maintenant, deja) {
  const [serveur, maintenance, la] = await Promise.all(['serveur', 'maintenance', 'machine'].map(c => lire(base, c)));
  const rendu = {};
  const silence = serveur ? maintenant - serveur.quand : 0, fermee = maintenance?.valeur === true;
  const machineVue = !!la && maintenant - la.quand < MACHINE_MUETTE;
  rendu.muet = { vrai: silence > MUET ? (fermee ? null : true) : false,
    titre: 'Le serveur ne répond plus', phrase: `Silencieux depuis ${duree(silence)}.${!la ? '' : machineVue
      ? ' La machine, elle, est debout : le jeu est arrêté ou bloqué.' : ' La machine ne donne plus signe de vie non plus.'}`,
    fin: 'Le serveur est revenu' };

  const { results } = await base.prepare('SELECT tps FROM mesures WHERE minute >= ? AND tps IS NOT NULL')
    .bind(Math.floor(maintenant / MINUTE) - 5).all();
  const tps = results.map(l => l.tps), assez = tps.length >= 4 && silence < MUET;
  rendu.lent = { vrai: !assez ? null : tps.every(v => v < LENT) ? true : tps.every(v => v >= REMIS) ? false : null,
    titre: 'Le serveur rame', phrase: tps.length ? `${chiffre(Math.max(...tps))} tours par seconde au mieux depuis cinq minutes, sur 20.` : '',
    fin: 'Le serveur a retrouvé sa cadence' };
  if (!la) return rendu;

  const { sauvegarde, ailleurs, disque, relance } = la.valeur;
  const retard = (c, limite) => (c ? maintenant - (c.reussie ?? 0) > limite : null);
  const depuis = c => `${c?.reussie ? `Dernière réussie il y a ${duree(maintenant - c.reussie)}.` : 'Aucune réussie.'}${c?.erreur ? `\n${c.erreur}` : ''}`;
  // Machine éteinte : une seule alerte suffit, la première.
  rendu.sauvegarde = { vrai: machineVue || !deja.muet ? retard(sauvegarde, 6 * HEURE) : null,
    titre: 'Plus de sauvegarde', phrase: depuis(sauvegarde), fin: 'Les sauvegardes ont repris' };
  rendu.ailleurs = { vrai: machineVue || !deja.muet ? retard(ailleurs, 50 * HEURE) : null,
    titre: 'Plus de copie hors de la machine', phrase: depuis(ailleurs), fin: 'La copie hors de la machine a repris' };
  const part = disque ? disque.libre / disque.total : null;
  rendu.disque = { vrai: part === null ? null : part < 0.1 ? true : part > 0.12 ? false : null,
    titre: 'Le disque est presque plein', phrase: disque ? `${chiffre(disque.libre / 1e9)} Go libres sur ${chiffre(disque.total / 1e9)}.` : '',
    fin: 'Le disque a de nouveau de la place' };
  // Pas un état mais un fait : dit une fois, jamais « fini ».
  if (relance && relance.quand > (deja.relance ?? 0)) {
    rendu.relance = { fait: relance.quand, titre: 'Serveur relancé tout seul', phrase: relance.raison ? `Raison : ${relance.raison}.` : '' };
  }
  return rendu;
}

export async function veiller(env, maintenant) {
  const base = env.BASE;
  if (!env.DISCORD_JETON) return;
  const { discord: reglage } = await reglages(base);
  const salon = reglage?.salons?.moderation;
  if (!salon) return;
  const deja = (await lire(base, 'alertes'))?.valeur ?? {}, suite = { ...deja };
  for (const [cle, s] of Object.entries(await soucis(base, maintenant, deja))) {
    let carte = null;
    if (s.fait) carte = alerte(reglage.origine, { titre: s.titre, phrase: s.phrase });
    else if (s.vrai === true && !deja[cle]) {
      carte = alerte(reglage.origine, { titre: s.titre, phrase: s.phrase, grave: true, qui: reglage.proprietaire });
    } else if (s.vrai === false && deja[cle]) {
      carte = alerte(reglage.origine, { titre: s.fin, phrase: `Après ${duree(maintenant - deja[cle])}.`, bien: true });
    }
    if (!carte) continue;
    try {
      await discord(env, 'POST', `/channels/${salon}/messages`,
        { ...carte, nonce: `alerte-${cle}-${Math.floor(maintenant / 1000)}`, enforce_nonce: true });
    } catch (e) {
      if (e.passager !== false) break; // à redire dans une minute
    }
    if (s.fait) suite[cle] = s.fait;
    else if (s.vrai) suite[cle] = maintenant;
    else delete suite[cle];
  }
  if (JSON.stringify(suite) !== JSON.stringify(deja)) await ecrire(base, 'alertes', suite, maintenant).run();
}
