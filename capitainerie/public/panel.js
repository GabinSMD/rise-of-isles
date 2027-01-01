const $ = id => document.getElementById(id);

/** Un élément et ses enfants. Tout texte passe par des nœuds de texte, jamais par du HTML. */
function h(nom, props = {}, ...enfants) {
  const el = Object.assign(document.createElement(nom), props);
  el.append(...enfants.filter(e => e !== null));
  return el;
}
const vide = phrase => h('li', { className: 'vide' }, phrase);
const chiffre = (v, d = 0) => (v === null || v === undefined ? '–'
  : v.toLocaleString('fr-FR', { minimumFractionDigits: d, maximumFractionDigits: d }));

let maintenant = Date.now();
function depuis(ms) {
  const s = Math.max(0, Math.round((maintenant - ms) / 1000));
  if (s < 60) return `il y a ${s} s`;
  if (s < 3600) return `il y a ${Math.floor(s / 60)} min`;
  if (s < 86_400) return `il y a ${Math.floor(s / 3600)} h`;
  return `le ${new Date(ms).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long' })}`;
}

/* ---------- Parler au service ---------- */

async function appel(methode, chemin, corps) {
  let r;
  try {
    r = await fetch(`/panel/${chemin}`, { method: methode,
      ...(corps && { headers: { 'content-type': 'application/json' }, body: JSON.stringify(corps) }) });
  } catch { throw new Error('Pas de réseau. Je réessaie tout seul.'); }
  const lu = await r.json().catch(() => ({ erreur: `Réponse illisible (${r.status}).` }));
  if (r.status === 401 && chemin !== 'session') {
    // Première visite : la porte parle d'elle-même. Dedans, il faut dire pourquoi on se retrouve dehors.
    const dehors = !$('pont').hidden;
    montrer(false);
    throw new Error(dehors ? 'Session finie, ou rôle retiré sur Discord.' : '');
  }
  if (!r.ok) throw new Error(lu.erreur);
  return lu;
}

let effacer;
function dire(phrase, bien = false) {
  clearTimeout(effacer);
  $('alerte').textContent = phrase;
  $('alerte').className = bien ? 'bien' : '';
  $('alerte').hidden = !phrase;
  if (bien) effacer = setTimeout(() => { $('alerte').hidden = true; }, 5000);
}

async function ordonner(demande, reussite) {
  try {
    await appel('POST', 'ordres', demande);
    dire(reussite, true);
    await rafraichir();
    return true;
  } catch (e) { dire(e.message); return false; }
}

/* ---------- Dessiner ---------- */

/** Ne redessine une liste que si elle a changé : le bouton sous le doigt reste en place. */
const vus = new Map();
function lister(id, donnees, ligne, rien) {
  const cle = JSON.stringify(donnees);
  if (vus.get(id) === cle) return;
  vus.set(id, cle);
  $(id).replaceChildren(...(donnees.length ? donnees.map(ligne) : [vide(rien)]));
}
/** Une durée écrite « il y a… » vieillit sans que la liste soit redessinée. */
const age = quand => { const t = h('time', {}, depuis(quand)); t.dataset.quand = quand; return t; };
const vieillir = () => document.querySelectorAll('time[data-quand]').forEach(t => {
  t.textContent = depuis(Number(t.dataset.quand));
});

const GENRES = {
  annonce: d => `Annonce : ${d.texte}`, expulser: d => `Expulser ${d.joueur}`, bannir: d => `Bannir ${d.joueur}`,
  gracier: d => `Gracier ${d.joueur}`, inviter: d => `Inviter ${d.joueur}`, retirer: d => `Désinviter ${d.joueur}`,
  sauvegarder: () => 'Sauvegarder le monde', 'retirer-annonce': () => 'Ne plus afficher l’annonce',
  'supprimer-annonce': d => `Supprimer l’annonce : ${d.texte}`,
  avertir: d => `Avertir ${d.joueur}`, muet: d => `Rendre ${d.joueur} muet (${d.duree})`, parole: d => `Rendre la parole à ${d.joueur}`,
  regler: d => `Régler le signalement de ${d.joueur}`,
  aller: d => (d.joueur ? `Rejoindre ${d.joueur}` : `Se rendre sur ${d.texte}`), amener: d => `Amener ${d.joueur} à soi`,
  observer: d => `Observer ${d.joueur}`, evenement: d => `Lancer ${d.texte}${d.joueur ? ` près de ${d.joueur}` : ''}`,
  meteo: d => `Régler ${d.texte}`, heure: d => `Régler ${d.texte}`, reglage: d => `Régler ${d.texte}`,
  maintenance: d => (d.actif ? 'Fermer pour maintenance' : 'Rouvrir après maintenance'),
};
const SORTS = { attente: 'En route', fait: 'Fait', echec: 'Refusé', oublie: 'Jamais reçu' };

const FAITS = { signaler: 'Signalé', avertir: 'Averti', muet: 'Rendu muet', parole: 'Parole rendue',
  expulser: 'Expulsé', bannir: 'Banni', gracier: 'Gracié' };
const jour = ms => new Date(ms).toLocaleString('fr-FR', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' });
const jusqua = d => (d.genre !== 'muet' ? '' : d.fin
  ? ` jusqu’au ${jour(d.fin)}` : ' pour toujours');
const trace = d => h('small', {}, age(d.quand), ` · par ${d.par}`, d.lieu ? ` · ${d.lieu}` : '',
  d.regle ? ` · réglé par ${d.regle}` : '');

const bouton = (mot, action, joueur) => h('button', { type: 'button', className: 'bouton second petit',
  onclick: () => sevir(action, joueur) }, mot);

function dessiner(t) {
  ({ maintenant } = t);
  const { nom, rang, jeu } = t.moi;
  $('qui').textContent = !nom ? 'Clé de secours' : `${nom}, ${rang === 'admin' ? 'admin' : 'modérateur'}${jeu ? `, ${jeu} en jeu` : ''}`;
  document.body.classList.toggle('moderateur', rang !== 'admin');
  compte = !!nom;
  // Un choix en route vers le service n'est pas défait par une réponse partie avant lui.
  if (t.moi.couleur && !teinte) teindre(t.moi.couleur);
  tourner();
  const e = $('etat');
  if (t.vuLe === null) { e.className = 'etat'; e.textContent = 'Pas encore branché'; }
  else if (!t.vivant) { e.className = 'etat muet'; e.textContent = `Silencieux, vu ${depuis(t.vuLe)}`; }
  else if (t.maintenance) { e.className = 'etat'; e.textContent = 'En maintenance'; }
  else { e.className = 'etat ouvert'; e.textContent = 'Ouvert'; }

  $('chiffres').replaceChildren(...[
    ['Joueurs', t.vivant ? `${t.joueurs} sur ${t.max ?? '–'}` : '–'], ['Navires', chiffre(t.navires)],
    ['Cadence sur 20', chiffre(t.tps, 1)], ['Mod', t.version ?? '–'],
    ...(t.machine ? [['Sauvegardé', t.machine.sauvegarde?.reussie ? depuis(t.machine.sauvegarde.reussie) : 'jamais'],
      ['Disque libre', t.machine.disque ? `${chiffre(t.machine.disque.libre / 1e9)} Go` : '–']] : []),
  ].map(([nom, valeur]) => h('div', {}, h('dt', {}, nom), h('dd', {}, valeur))));
  $('maintenance').textContent = t.maintenance ? 'Rouvrir le serveur' : 'Passer en maintenance';
  $('maintenance').dataset.actif = t.maintenance ? '' : 'oui';
  const affichee = a => a.quand === t.annonce?.quand && a.texte === t.annonce.texte;
  lister('annonces', t.annonces.map(a => ({ ...a, affichee: affichee(a) })), a => h('li', {},
    h('span', {}, a.texte, h('small', {}, age(a.quand), a.rendezvous ? ` · rendez-vous le ${jour(a.rendezvous)}` : '',
      a.affichee ? ' · ' : '', a.affichee ? h('span', { className: 'affichee' }, 'Affichée') : '')),
    a.affichee ? h('button', { type: 'button', className: 'bouton second petit',
      onclick: () => ordonner({ genre: 'retirer-annonce' }, 'L’annonce n’est plus affichée.') }, 'Ne plus afficher') : null,
    h('button', { type: 'button', className: 'bouton second petit', onclick: () => supprimer(a) }, 'Supprimer')),
  'Aucune annonce.');
  const { jeton, serveur, souci } = t.discord;
  $('branche').textContent = !jeton ? 'Il manque le jeton du bot.' : !serveur ? 'Pas encore branché.'
    : souci ? `${serveur}. Dernier envoi manqué : ${souci}` : `Branché sur ${serveur}.`;
  $('brancher').disabled = !jeton;
  $('brancher').textContent = serveur ? 'Rebrancher' : 'Brancher';

  $('combien').textContent = t.signalements.length || '';
  lister('a-regler', t.signalements, d => h('li', {},
    h('span', {}, h('b', {}, d.nom), d.raison ? ` : ${d.raison}` : '', trace(d)),
    h('button', { type: 'button', className: 'bouton second petit', onclick: () => ouvrir(d.nom) }, 'Voir le dossier'),
    h('button', { type: 'button', className: 'bouton petit',
      onclick: () => ordonner({ genre: 'regler', n: d.n }, 'Signalement réglé.') }, 'Réglé')), 'Aucun signalement en attente.');
  lister('presents', t.presents, j => h('li', {}, h('b', {}, j.nom),
    bouton('Avertir', 'avertir', j.nom), bouton('Muet', 'muet', j.nom), bouton('Expulser', 'expulser', j.nom), bouton('Bannir', 'bannir', j.nom)), 'Personne en mer.');
  const nomDe = id => t.equipages.find(x => x.id === id)?.nom;
  lister('equipages', t.equipages, x => h('li', {}, h('b', {}, x.nom),
    x.membres === undefined ? null : h('span', {}, `${x.membres} à bord`)), 'Aucun équipage fondé.');
  lister('iles', t.iles.map(i => [i.nom, nomDe(i.equipage) ?? 'Libre']),
    ([nom, qui]) => h('li', {}, h('b', {}, nom), h('span', {}, qui)), 'Le jeu n’a pas encore d’îles à prendre.');
  lister('nouvelles', t.journal, x => h('li', {}, h('span', {}, x.texte), h('small', {}, age(x.quand))),
    'Rien à raconter pour l’instant.');
  lister('ordres', t.ordres, o => h('li', {},
    h('span', {}, GENRES[o.genre]?.(o.details) ?? o.genre,
      h('small', {}, age(o.quand), ` · ${o.par ?? 'Clé de secours'}${o.jeu ? ', en jeu' : ''}`,
        o.details.raison ? ` · ${o.details.raison}` : '', o.message ? ` · ${o.message}` : '')),
    h('span', { className: `sort ${o.etat}` }, SORTS[o.etat])), 'Aucun ordre donné.');
  vieillir();
}

/* ---------- Les courbes : une mesure par cadre, la même journée pour les trois ---------- */

const SVG = (nom, attributs, ...enfants) => {
  const el = document.createElementNS('http://www.w3.org/2000/svg', nom);
  for (const [k, v] of Object.entries(attributs)) el.setAttribute(k, v);
  el.append(...enfants);
  return el;
};
const L = 380, H = 150, G = 30, D = 8, HAUT = 12, BAS = 22;
const heure = minute => new Date(minute * 60_000).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });

function courbe(titre, mesures, champ, fin, plafond) {
  const debut = fin - 1440, lus = mesures.filter(m => m[champ] !== null && m.minute >= debut);
  const haut = plafond ?? Math.max(4, Math.ceil(Math.max(0, ...lus.map(m => m[champ])) / 4) * 4);
  const x = minute => G + (minute - debut) / 1440 * (L - G - D);
  const y = v => H - BAS - Math.min(v, haut) / haut * (H - BAS - HAUT);
  // Serveur éteint : le trait s'interrompt, il ne relie pas les deux bouts.
  let trace = '', avant = -9;
  for (const m of lus) {
    trace += `${m.minute - avant > 5 ? 'M' : 'L'}${x(m.minute).toFixed(1)} ${y(m[champ]).toFixed(1)}`;
    if (m.minute - avant > 5) trace += 'h.1';
    avant = m.minute;
  }
  const repere = SVG('line', { class: 'repere', y1: HAUT, y2: H - BAS, visibility: 'hidden' });
  const point = SVG('circle', { class: 'point', r: 5, visibility: 'hidden' });
  const svg = SVG('svg', { viewBox: `0 0 ${L} ${H}`, role: 'img', tabindex: 0,
    'aria-label': `${titre}, dernières 24 heures. Flèches gauche et droite pour lire.` });
  for (const v of [0, haut / 2, haut]) {
    svg.append(SVG('line', { class: 'grille', x1: G, x2: L - D, y1: y(v), y2: y(v) }),
      SVG('text', { x: G - 6, y: y(v) + 4, 'text-anchor': 'end' }, chiffre(v)));
  }
  for (const [part, ancre] of [[0, 'start'], [.5, 'middle'], [1, 'end']]) {
    const minute = debut + 1440 * part;
    svg.append(SVG('text', { x: x(minute), y: H - 5, 'text-anchor': ancre }, heure(minute)));
  }
  svg.append(SVG('path', { class: 'trait', d: trace }), repere, point);

  const bulle = h('span', { className: 'bulle' });
  let choisi = null;
  const lire = m => {
    choisi = m ?? null;
    for (const el of [repere, point]) el.setAttribute('visibility', m ? 'visible' : 'hidden');
    bulle.replaceChildren(...(m ? [h('b', {}, chiffre(m[champ], champ === 'tps' ? 1 : 0)), ` à ${heure(m.minute)}`] : []));
    if (!m) return;
    repere.setAttribute('x1', x(m.minute)); repere.setAttribute('x2', x(m.minute));
    point.setAttribute('cx', x(m.minute)); point.setAttribute('cy', y(m[champ]));
  };
  svg.onpointermove = e => {
    const b = svg.getBoundingClientRect(), minute = debut + ((e.clientX - b.left) / b.width * L - G) / (L - G - D) * 1440;
    let proche;
    for (const m of lus) if (!proche || Math.abs(m.minute - minute) < Math.abs(proche.minute - minute)) proche = m;
    lire(proche);
  };
  svg.onpointerleave = svg.onblur = () => lire(null);
  svg.onkeydown = e => {
    const pas = { ArrowLeft: -2, ArrowRight: 2 }[e.key];
    if (!pas || !lus.length) return;
    e.preventDefault();
    const i = choisi ? lus.indexOf(choisi) + pas : lus.length - 1;
    lire(lus[Math.max(0, Math.min(lus.length - 1, i))]);
  };
  return h('figure', {}, h('figcaption', {}, titre), bulle, svg);
}

const extreme = (l, champ, f) => {
  const v = l.map(m => m[champ]).filter(n => n !== null);
  return v.length ? f(...v) : null;
};
/** Le pire de chaque tranche : le plus de monde, la cadence la plus basse. */
const tranches = (mesures, pas) => [...Map.groupBy(mesures, m => Math.floor(m.minute / pas) * pas)]
  .map(([minute, l]) => ({ minute, joueurs: extreme(l, 'joueurs', Math.max),
    navires: extreme(l, 'navires', Math.max), tps: extreme(l, 'tps', Math.min) }));

function tracer(minutes) {
  const fin = Math.floor(maintenant / 60_000), mesures = tranches(minutes, 5);
  $('courbes').replaceChildren(courbe('Joueurs', mesures, 'joueurs', fin),
    courbe('Navires', mesures, 'navires', fin), courbe('Cadence sur 20', mesures, 'tps', fin, 20));
  $('heures').querySelector('div').replaceChildren(h('table', {},
    h('tr', {}, ...['Heure', 'Joueurs, au plus', 'Navires, au plus', 'Cadence, au pire'].map(t => h('th', { scope: 'col' }, t))),
    ...tranches(minutes, 60).reverse().map(m => h('tr', {}, h('td', {}, heure(m.minute)),
      h('td', {}, chiffre(m.joueurs)), h('td', {}, chiffre(m.navires)), h('td', {}, chiffre(m.tps, 1))))));
}

/* ---------- Agir ---------- */

const PHRASES = {
  expulser: ['Expulser', 'Il pourra revenir tout de suite.'], bannir: ['Bannir', 'Il ne pourra plus entrer.'],
  retirer: ['Désinviter', ''], avertir: ['Avertir', 'Il lira la raison en grand, tout de suite ou à son retour.'],
  muet: ['Rendre muet', 'Ni chat, ni messages privés, ni panneaux, ni vocal.'],
};
function sevir(genre, joueur) {
  const boite = $('confirmer'), raison = genre !== 'retirer';
  $('question').textContent = `${PHRASES[genre][0]} ${joueur} ? ${PHRASES[genre][1]}`;
  $('oui').textContent = PHRASES[genre][0];
  $('bloc-raison').hidden = !raison;
  $('raison').value = '';
  $('raison').required = genre === 'avertir';
  $('bloc-duree').hidden = genre !== 'muet';
  boite.returnValue = '';
  boite.onclose = () => {
    if (boite.returnValue === 'oui') ordonner({ genre, joueur, raison: $('raison').value,
      ...(genre === 'muet' && { duree: $('duree').value }) }, 'Ordre envoyé au serveur.');
  };
  boite.showModal();
}

function supprimer({ n, texte }) {
  const boite = $('confirmer');
  $('question').textContent = `Supprimer « ${texte} » ? Elle disparaîtra d’ici, du launcher et de Discord.`;
  $('oui').textContent = 'Supprimer';
  $('bloc-raison').hidden = $('bloc-duree').hidden = true;
  $('raison').required = false;
  boite.returnValue = '';
  boite.onclose = () => { if (boite.returnValue === 'oui') ordonner({ genre: 'supprimer-annonce', n }, 'Annonce supprimée.'); };
  boite.showModal();
}

$('annoncer').onsubmit = async e => {
  e.preventDefault();
  const quand = $('rendezvous').value;
  if (await ordonner({ genre: 'annonce', texte: $('texte').value,
    ...(quand && { rendezvous: new Date(quand).getTime() }) }, 'Annonce affichée.')) e.target.reset();
};
$('brancher').onclick = async () => {
  $('brancher').disabled = true;
  try {
    const { invitation, branche, retour, portail } = await appel('POST', 'discord', {});
    $('inviter').hidden = !invitation;
    if (invitation) $('inviter').href = invitation;
    $('a-declarer').hidden = !retour;
    if (retour) { $('retour').textContent = retour; $('portail').href = portail; }
    dire(invitation ? 'Invitez le bot, puis appuyez encore sur Brancher.' : `Discord branché sur ${branche}.`, true);
    await rafraichir();
  } catch (e) { dire(e.message); }
  $('brancher').disabled = false;
};
$('maintenance').onclick = e => {
  const actif = e.currentTarget.dataset.actif === 'oui';
  ordonner({ genre: 'maintenance', actif }, actif ? 'Le serveur s’affiche fermé.' : 'Le serveur s’affiche ouvert.');
};
$('sauvegarder').onclick = () => ordonner({ genre: 'sauvegarder' }, 'Ordre envoyé au serveur.');
$('joueur').onsubmit = e => {
  e.preventDefault();
  const genre = e.submitter.value, joueur = $('pseudo').value;
  if (Object.hasOwn(PHRASES, genre)) sevir(genre, joueur);
  else ordonner({ genre, joueur }, 'Ordre envoyé au serveur.');
};

let recherche;
$('pseudo').oninput = () => { clearTimeout(recherche); recherche = setTimeout(chercher, 250); };
async function chercher() {
  const nom = $('pseudo').value;
  try {
    const [fiches, dossier] = await Promise.all(['capitaines', 'dossier'].map(quoi => appel('GET', `${quoi}?nom=${encodeURIComponent(nom)}`)));
    if (nom !== $('pseudo').value) return;
    lister('fiches', fiches, c => h('li', {}, h('span', {}, h('b', {}, c.nom),
      h('small', {}, [c.contratsHonores === undefined ? null : `${c.contratsHonores} contrats honorés`,
        c.contrat ? `en cours : ${c.contrat.titre}` : null].filter(Boolean).join(' · ') || 'Pas encore de contrat'))),
    nom ? 'Aucun joueur connu à ce nom.' : 'Aucun joueur vu pour l’instant.');
    lister('dossier', dossier, d => h('li', {}, h('span', {}, h('b', {}, d.nom), `, ${FAITS[d.genre]}${jusqua(d)}`,
      d.raison ? ` : ${d.raison}` : '', trace(d))), nom ? 'Rien au dossier. Écrivez le pseudo en entier.' : 'Aucune sanction pour l’instant.');
  } catch (e) { dire(e.message); }
}

function ouvrir(nom) {
  location.hash = 'joueurs';
  tourner();
  $('pseudo').value = nom;
  chercher();
  $('joueur').scrollIntoView({ block: 'center' });
}

/* ---------- La couleur, gardée avec le compte Discord ---------- */

let compte = false, teinte = false;
const choix = [...$('couleurs').querySelectorAll('button')];
function teindre(couleur) {
  if (!choix.some(b => b.value === couleur)) return;
  document.documentElement.className = couleur;
  for (const b of choix) b.setAttribute('aria-pressed', b.value === couleur);
  try { localStorage.setItem('couleur', couleur); } catch { /* navigation privée */ }
}
for (const b of choix) {
  b.onclick = async () => {
    teindre(b.value);
    $('couleurs').hidePopover();
    if (!compte) return; // la clé de secours n'a pas de compte : ce navigateur s'en souvient
    teinte = true;
    try { await appel('POST', 'couleur', { couleur: b.value }); } catch (e) { dire(e.message); }
    teinte = false;
  };
}
{
  let gardee = null;
  try { gardee = localStorage.getItem('couleur'); } catch { /* navigation privée */ }
  teindre(gardee ?? 'goudron');
}

/* ---------- Les onglets, comme dans le panel du jeu ---------- */

function tourner() {
  const admin = !document.body.classList.contains('moderateur');
  const onglets = [...$('onglets').children].filter(a => admin || !a.classList.contains('admin'));
  const choisi = onglets.find(a => a.hash === location.hash) ?? onglets[0];
  for (const a of onglets) if (a === choisi) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
  for (const s of document.querySelectorAll('[data-onglet]')) s.hidden = `#${s.dataset.onglet}` !== choisi.hash;
}
addEventListener('hashchange', () => { tourner(); scrollTo(0, 0); });
tourner();

/* ---------- Entrer, veiller, sortir ---------- */

let tour, mesuresLe = 0;
function montrer(dedans) {
  $('porte').hidden = dedans; $('pont').hidden = !dedans; $('moi').hidden = $('onglets').hidden = !dedans;
  if (!dedans) { clearTimeout(tour); mesuresLe = 0; vus.clear(); }
}

let enPanne = false;
async function rafraichir() {
  clearTimeout(tour);
  try {
    dessiner(await appel('GET', 'tout'));
    if ($('pont').hidden) { montrer(true); }
    chercher(); // sans attendre : une sanction arrive au dossier avec le rapport suivant
    // La journée entière pèse 1440 lignes : toutes les cinq minutes suffisent.
    if (Date.now() - mesuresLe > 300_000) { mesuresLe = Date.now(); tracer(await appel('GET', 'mesures')); }
    if (enPanne) { enPanne = false; dire(''); }
  } catch (e) {
    if (!$('porte').hidden) { if (e.message) dire(e.message); return; }
    enPanne = true; dire(e.message);
  }
  clearTimeout(tour);
  if (!document.hidden) tour = setTimeout(rafraichir, 10_000);
}
document.addEventListener('visibilitychange', () => {
  if (!document.hidden && !$('pont').hidden) rafraichir();
});

$('cle-secours').onsubmit = async e => {
  e.preventDefault();
  try {
    await appel('POST', 'session', { cle: $('cle').value });
    $('cle').value = ''; dire('');
    await rafraichir();
  } catch (x) { dire(x.message); }
};
$('sortir').onclick = async () => { try { await appel('DELETE', 'session'); montrer(false); } catch (e) { dire(e.message); } };

const SOUCIS = {
  role: "Votre compte Discord n'a pas de rôle dans l'équipe.",
  double: 'Activez la double authentification sur Discord, puis reconnectez-vous.',
  annule: 'Connexion annulée.', perdu: "La connexion n'a pas abouti. Recommencez.",
  panne: 'Discord ne répond pas. Votre clé de secours marche toujours.',
  absent: "Discord n'est pas encore branché. Entrez avec votre clé de secours.",
};
const souci = SOUCIS[location.hash.replace('#souci=', '')];
if (location.hash) history.replaceState(null, '', '/');

rafraichir().then(() => { if (souci && !$('porte').hidden) dire(souci); });
