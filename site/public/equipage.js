(() => {
'use strict';
/* Les équipages, tels que le jeu les raconte à la capitainerie. Sans ?id=, la course ; avec, un équipage. */
const { $, pavillon } = window.Commun;
const SERVICE = 'https://capitainerie.gabin-simond.fr/v1/';
const id = new URLSearchParams(location.search).get('id');

/* Le pavillon du jeu : les couleurs de FlagMastBlock.Flag, dans le même ordre, et le crâne du journal de bord. */
const COULEURS = ['#c0392b', '#4a86d0', '#4e9a4e', '#d9953a', '#8e57b5', '#2fa6a6', '#e8cf4a', '#2b2b33', '#f2f2f2', '#c45bb8', '#9ad04a', '#8a5a35'];
const CRANE = '...nnnnnnn... ..ntttttttn.. .ntttttttttn. .ntnntttnntn. .ntnntttnntn. .nttttnttttn. ..ntttttttn.. nn.ntntntn.nn ntnnnnnnnnntn .nttnntnnttn. ..nntttttnn.. .nttnnnnnttn. ntnn.....nntn nn.........nn'.split(' ');
const ENCRE = { n: '#1a1008', t: '#f1e8d5' };
function drapeau(equipage) {
  const n = Number(equipage), fond = n > 0 ? COULEURS[(n - 1) % COULEURS.length] : '#e6d4a8';
  return pavillon((x, y) => (equipage && ENCRE[CRANE[(y - 6) >> 1]?.[(x - 17) >> 1]]) || fond);
}

const compte = (n, un, des) => (n > 1 ? `${n} ${des}` : n ? `1 ${un}` : `Aucun${un === 'île' ? 'e' : ''} ${un}`);
/** Tout ce qui vient du jeu passe par textContent : un nom d'équipage n'est jamais du code. */
function creer(balise, contenu, classe) {
  const e = document.createElement(balise);
  if (classe) e.className = classe;
  e.append(...[contenu].flat());
  return e;
}
const ligne = (nom, note, classe) => creer('li', [creer('span', nom), ...(note ? [creer('span', note, classe)] : [])]);

async function lire(chemin) {
  const r = await fetch(SERVICE + chemin, { signal: AbortSignal.timeout(10_000) });
  if (!r.ok) throw Object.assign(new Error(chemin), { code: r.status });
  return r.json();
}
/** Du plus grand au plus petit empire. À égalité, même rang. */
function classer(equipages, iles) {
  const tenues = new Map();
  for (const { equipage } of iles) if (equipage) tenues.set(equipage, (tenues.get(equipage) ?? 0) + 1);
  const n = e => tenues.get(e.id) ?? 0;
  return equipages.map(e => ({ ...e, tenues: n(e), rang: 1 + equipages.filter(x => n(x) > n(e)).length }))
    .sort((a, b) => a.rang - b.rang || a.nom.localeCompare(b.nom, 'fr'));
}
const place = n => (n === 1 ? '1er' : `${n}e`);

function dire(titre, phrase, action, vers) {
  $('titre').textContent = titre; $('sous').textContent = phrase;
  $('action').hidden = !action;
  if (action) { $('action').textContent = action; $('action').href = vers; }
}
function hisser(equipage) {
  const { cv, flotter } = drapeau(equipage);
  $('mat').replaceChildren(cv); flotter();
}

/** Les marins de la saison. Un plus : si la capitainerie ne sait pas encore les compter, la page s'en passe. */
async function meilleurs() {
  const { saison, marins } = await lire('marins').catch(() => ({ marins: [] }));
  if (!marins.length) return;
  $('saison').textContent = saison;
  $('classement').append(...marins.slice(0, 10).map(m =>
    ligne([creer('b', m.nom), ...(m.equipageNom ? [`, ${m.equipageNom}`] : [])], m.titre)));
  $('meilleurs').hidden = $('course').hidden = false;
}

async function course() {
  meilleurs();
  const [{ equipages }, { iles }] = await Promise.all([lire('equipages'), lire('iles')]);
  if (!equipages.length) {
    hisser(null);
    dire('La mer est libre', 'Aucun équipage pour l’instant. En jeu, tapez /equipage et fondez le premier.', 'Découvrir le jeu', './#jeu');
    return;
  }
  document.body.classList.add('liste');
  dire('Les équipages', 'Qui tient le plus d’îles porte la couronne.');
  $('pause').hidden = true; // rien ne bouge dans la liste
  $('rangs').append(...classer(equipages, iles).map(e => {
    const a = creer('a', [creer('span', place(e.rang), 'rang'), drapeau(e.id).cv,
      creer('span', [creer('b', e.nom), creer('span', `${compte(e.tenues, 'île', 'îles')}, ${compte(e.membres, 'marin', 'marins')}`)])]);
    a.href = `equipage?id=${encodeURIComponent(e.id)}`;
    return creer('li', a);
  }));
  $('course').hidden = false;
}

async function fiche() {
  if (!/^[a-z0-9-]{1,64}$/.test(id)) throw Object.assign(new Error(id), { code: 404 });
  const [e, { equipages }, { iles }, { evenements }] = await Promise.all(
    [lire(`equipages/${id}`), lire('equipages'), lire('iles'), lire('journal')]);
  const chef = m => m.uuid === e.chef;
  const marins = e.membres.toSorted((a, b) => chef(b) - chef(a) || a.nom.localeCompare(b.nom, 'fr'));
  const capitaine = marins.find(chef);
  document.title = `${e.nom}, Rise of Isles`;
  hisser(e.id);
  dire(e.nom, capitaine ? `Capitaine : ${capitaine.nom}` : 'Un équipage de Rise of Isles');

  // Le renom n'existe pas encore en jeu : la réputation se lit dans les actes.
  const contrats = marins.reduce((n, m) => n + (m.contratsHonores ?? 0), 0);
  const { rang } = classer(equipages, iles).find(x => x.id === e.id) ?? {};
  const faits = [[String(e.iles.length), e.iles.length > 1 ? 'îles tenues' : 'île tenue'],
    [rang && e.iles.length ? place(rang) : '–', 'dans la course à la couronne'],
    [String(contrats), contrats > 1 ? 'contrats honorés' : 'contrat honoré']];
  $('faits').append(...faits.map(([n, quoi]) => creer('div', [creer('dt', quoi), creer('dd', n)])));

  $('marins').append(...marins.map(m => ligne(m.nom + (chef(m) ? ', capitaine' : ''), m.rang?.titre)));
  if (!marins.length) $('marins').append(ligne('Personne à bord pour l’instant.'));
  $('iles').append(...e.iles.map(i => ligne(i.nom, i.conteste && 'attaquée', 'alerte')));
  if (!e.iles.length) $('iles').append(ligne('Aucune île pour l’instant.'));

  const jour = new Intl.DateTimeFormat('fr', { day: 'numeric', month: 'long' });
  const siennes = evenements.filter(x => x.equipage === e.id).slice(0, 5);
  $('journal').append(...siennes.map(x => ligne(x.texte, jour.format(x.quand))));
  $('nouvelles').hidden = !siennes.length;
  $('fiche').hidden = false;
}

(id === null ? course() : fiche()).catch(e => {
  hisser(null);
  if (e.code === 404) dire('Perdu en mer', 'Cet équipage n’existe pas, ou plus.', 'Voir les équipages', 'equipage');
  else dire('Pas de vent', 'La capitainerie ne répond pas. Réessayez dans un instant.', 'Réessayer', location.href);
}).finally(() => $('contenu').removeAttribute('aria-busy'));
})();
