(() => {
'use strict';
/* Le compte Discord, tenu par la capitainerie. Personne n'est appelé tant qu'on ne s'est pas connecté. */
const $ = i => document.getElementById(i);
const ADRESSE = `${new URL($('entrer').href).origin}/v1/moi`, CLE = 'connecte';
const SOUCIS = { annule: 'Connexion annulée.', absent: 'La connexion n’est pas encore ouverte.' };

const memoire = { // une navigation privée peut refuser la mémoire : on fait sans
  lire() { try { return localStorage.getItem(CLE); } catch { return null; } },
  ecrire(oui) { try { if (oui) localStorage.setItem(CLE, '1'); else localStorage.removeItem(CLE); } catch {} },
};

async function appel(methode, corps) {
  const r = await fetch(ADRESSE, { method: methode, credentials: 'include',
    ...(corps && { headers: { 'content-type': 'application/json' }, body: JSON.stringify(corps) }) });
  const lu = await r.json();
  if (!r.ok) throw Object.assign(new Error(lu.erreur), { code: r.status });
  return lu;
}

function montrer({ nom, capitaine, couleur }) {
  window.Commun.teindre(couleur);
  $('nom').textContent = `Bienvenue, ${nom}.`;
  $('entrer').textContent = nom; $('entrer').href = '#compte';
  $('capitaine').hidden = !capitaine; $('lier').hidden = !!capitaine;
  if (capitaine) {
    $('pseudo').textContent = capitaine.nom;
    $('rang').textContent = capitaine.equipageNom
      ? `${capitaine.role === 'capitaine' ? 'Capitaine' : 'Marin'}, ${capitaine.equipageNom}` : 'Sans équipage';
    $('bord').hidden = !capitaine.equipageNom;
    $('bord').href = `equipage?id=${encodeURIComponent(capitaine.equipage)}`;
    const n = capitaine.contratsHonores ?? 0;
    $('contrats').textContent = n > 1 ? `${n} contrats honorés` : n ? 'Un contrat honoré' : 'Pas encore de contrat honoré';
  }
  $('compte').hidden = false;
}
function dire(phrase) { $('souci').textContent = phrase; $('souci').hidden = !phrase; }

$('lier').addEventListener('submit', async e => {
  e.preventDefault();
  $('refus').hidden = true;
  try { montrer(await appel('POST', { code: $('code').value })); } catch (x) {
    $('refus').textContent = x.code ? x.message : 'Pas de réseau. Réessayez.'; $('refus').hidden = false;
  }
});
$('sortir').addEventListener('click', async () => {
  try { await appel('DELETE'); } catch { dire('Pas de réseau. Vous êtes encore connecté.'); return; }
  memoire.ecrire(false); window.Commun.teindre(null);
  location.replace(location.pathname);
});

const [, souci] = /^#souci=(\w+)$/.exec(location.hash) ?? [], retour = location.hash === '#compte';
if (souci) {
  dire(SOUCIS[souci] ?? 'La connexion n’a pas abouti. Recommencez.');
  history.replaceState(null, '', location.pathname);
}
if (retour || memoire.lire()) {
  appel('GET').then(moi => {
    memoire.ecrire(true); montrer(moi);
    if (retour) $('compte').scrollIntoView({ behavior: 'instant' });
  }, e => {
    if (e.code === 401) memoire.ecrire(false);
    else if (retour) dire('Votre compte ne répond pas. Rechargez la page dans un instant.');
  });
}
})();
