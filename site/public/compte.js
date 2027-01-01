window.Compte = (() => {
'use strict';
/* Le compte Discord, tenu par la capitainerie, et son nom en haut de chaque page. Personne n'est appelé tant qu'on ne
   s'est pas connecté. La page du compte elle-même est dans espace.js. */
const $ = i => document.getElementById(i);
const SERVICE = `${new URL($('entrer').href).origin}/v1/`, CLE = 'connecte', PAGE = 'compte';
const SOUCIS = { annule: 'Connexion annulée.', absent: 'La connexion n’est pas encore ouverte.' };

const memoire = { // une navigation privée peut refuser la mémoire : on fait sans
  lire() { try { return localStorage.getItem(CLE); } catch { return null; } },
  ecrire(oui) { try { if (oui) localStorage.setItem(CLE, '1'); else localStorage.removeItem(CLE); } catch {} },
};

async function appel(methode, chemin = 'moi', corps) {
  const r = await fetch(SERVICE + chemin, { method: methode, credentials: 'include', signal: AbortSignal.timeout(10_000),
    ...(corps && { headers: { 'content-type': 'application/json' }, body: JSON.stringify(corps) }) });
  const lu = await r.json();
  if (!r.ok) throw Object.assign(new Error(lu.erreur), { code: r.status });
  return lu;
}

/** Le compte, ou null si personne n'est connecté. Une panne est une erreur. */
async function moi() {
  try {
    const lu = await appel('GET');
    memoire.ecrire(true); window.Commun.teindre(lu.couleur);
    $('entrer').textContent = lu.nom; $('entrer').href = PAGE;
    return lu;
  } catch (e) {
    if (e.code !== 401) throw e;
    memoire.ecrire(false);
    return null;
  }
}
async function sortir() { await appel('DELETE'); memoire.ecrire(false); window.Commun.teindre(null); }

// La connexion ramène toujours à l'accueil : il fait suivre, ou dit ce qui a manqué.
const souci = $('souci');
if (souci) {
  const [, genre] = /^#souci=(\w+)$/.exec(location.hash) ?? [];
  if (location.hash === '#compte') location.replace(PAGE);
  else if (genre) {
    souci.textContent = SOUCIS[genre] ?? 'La connexion n’a pas abouti. Recommencez.'; souci.hidden = false;
    history.replaceState(null, '', location.pathname);
  }
}
if (!document.body.classList.contains('espace') && memoire.lire()) moi().catch(() => {});

return { SERVICE, appel, moi, sortir };
})();
