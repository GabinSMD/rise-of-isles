(() => {
'use strict';
/* L'espace du joueur : sa fiche, telle que le jeu la raconte, et la part que lui seul peut lire. Un champ que le jeu
   n'envoie pas encore ne s'affiche pas : on n'invente pas de zéro. */
const { $ } = window.Commun;
const { SERVICE, appel, moi, sortir } = window.Compte;
const ENTRER = $('entrer').href;

const nombre = new Intl.NumberFormat('fr'), jour = new Intl.DateTimeFormat('fr', { day: 'numeric', month: 'long' });
/** Tout ce qui vient du jeu passe par textContent : un pseudo ou un titre n'est jamais du code. */
function creer(balise, contenu, classe) {
  const e = document.createElement(balise);
  if (classe) e.className = classe;
  e.append(...[contenu].flat());
  return e;
}
const ligne = (nom, note, classe) => creer('li', [creer('span', nom), ...(note ? [creer('span', note, classe)] : [])]);
const remplir = (id, lignes) => { $(id).replaceChildren(...lignes); $(`bloc-${id}`).hidden = !lignes.length; };

function dire(titre, phrase, action, vers) {
  $('titre').textContent = titre; $('sous').textContent = phrase;
  $('action').hidden = !action;
  if (action) { $('action').textContent = action; $('action').href = vers; }
}
function remplirJauge(id, fait, total) {
  const j = $(id);
  j.setAttribute('aria-valuemin', 0); j.setAttribute('aria-valuemax', total); j.setAttribute('aria-valuenow', fait);
  j.firstElementChild.style.width = `${Math.min(100, 100 * fait / total)}%`;
}

const duree = m => (m < 60 ? `${m} min` : m < 6000 ? `${Math.floor(m / 60)} h${m % 60 ? ` ${String(m % 60).padStart(2, '0')}` : ''}` : `${nombre.format(Math.floor(m / 60))} h`);
const route = b => (b < 1000 ? `${b} m` : `${nombre.format(Math.round(b / 100) / 10)} km`);
const ordinal = n => (n === 1 ? '1er' : `${n}e`);
const points = n => (n > 0 ? `+${n}` : `${n}`.replace('-', '−'));

/** Le personnage, avec son skin. S'il ne vient pas, un matelot de chez nous tient la place. */
async function portrait({ skin, nom }) {
  const matelot = () => window.personnage('img/matelot.png', nom);
  const dessin = await (skin ? window.personnage(`${SERVICE}skins/${skin}`, nom).catch(matelot) : matelot()).catch(() => null);
  if (!dessin) return;
  $('portrait').replaceChildren(dessin);
  $('portrait').hidden = false; document.body.classList.add('avec-portrait');
}

function grade({ rang }) {
  if (!rang) return;
  const { saison, titre, experience, suivant } = rang;
  $('rang').textContent = `${titre}, saison ${saison}`;
  $('reste').textContent = suivant ? `${nombre.format(experience)} sur ${nombre.format(suivant)}` : `${nombre.format(experience)} d’expérience`;
  remplirJauge('progres', suivant ? experience : 1, suivant ?? 1);
  $('grade').hidden = false;
}

function faits({ prive = {}, contratsHonores }, { place, marins }) {
  const tous = [
    prive.minutes !== undefined && [duree(prive.minutes), 'en jeu'],
    prive.route !== undefined && [route(prive.route), 'à la voile'],
    contratsHonores !== undefined && [nombre.format(contratsHonores), contratsHonores > 1 ? 'contrats honorés' : 'contrat honoré'],
    prive.navires !== undefined && [nombre.format(prive.navires), prive.navires > 1 ? 'navires à vous' : 'navire à vous'],
    prive.perdus !== undefined && [nombre.format(prive.perdus), prive.perdus > 1 ? 'navires perdus' : 'navire perdu'],
    place && [ordinal(place), `de la saison, sur ${nombre.format(marins)}`],
  ].filter(Boolean);
  $('faits').replaceChildren(...tous.map(([n, quoi]) => creer('div', [creer('dt', quoi), creer('dd', n)])));
}

function renom({ renommee, prive }) {
  const r = prive?.reputation;
  if (!renommee || !r) return;
  $('renom').textContent = `${renommee}, ${points(r.points)}`;
  $('balance').firstElementChild.style.left = `${(r.points + 100) / 2}%`;
  $('actes').replaceChildren(...r.actes.slice(0, 4).map(a => ligne(a.titre, points(a.points), a.points < 0 && 'alerte')));
  $('bloc-renom').hidden = false;
}

async function bord(capitaine) {
  const equipage = capitaine.equipageNom;
  dire(capitaine.nom, equipage ? `${capitaine.role === 'capitaine' ? 'Capitaine' : 'Marin'}, ${equipage}` : 'Sans équipage',
    equipage ? 'Voir mon équipage' : 'Voir les équipages', equipage ? `equipage?id=${encodeURIComponent(capitaine.equipage)}` : 'equipage');
  grade(capitaine); renom(capitaine); portrait(capitaine);

  const exploits = [...(capitaine.exploits ?? [])].sort((a, b) => b.nombre - a.nombre);
  remplir('exploits', exploits.length ? exploits.map(e => ligne(e.titre, nombre.format(e.nombre)))
    : [ligne('Votre prochaine sortie en mer s’écrira ici.')]);
  const c = capitaine.contrat;
  if (c) {
    $('contrat').textContent = c.quantite > 1 ? `${c.titre}, ${c.livre} sur ${c.quantite}` : c.titre;
    remplirJauge('livraison', c.livre, c.quantite || 1);
    $('bloc-contrat').hidden = false;
  }
  remplir('familiers', (capitaine.prive?.familiers ?? []).map(f => ligne(f.nom, f.espece)));
  remplir('saisons', [...(capitaine.rang?.passees ?? [])].reverse().map(s => ligne(`Saison ${s.saison}`, s.roi ? `${s.titre}, équipage du roi` : s.titre)));

  const carnet = await appel('GET', 'moi/carnet').catch(() => ({ nouvelles: [] }));
  faits(capitaine, carnet);
  remplir('nouvelles', carnet.nouvelles.map(n => ligne(n.texte, jour.format(n.quand), 'date')));
  $('carnet').hidden = false;
}

async function montrer(compte) {
  if (!compte) {
    document.title = 'Se connecter, Rise of Isles';
    dire('Votre compte', 'Votre personnage, votre rang et tous vos exploits, avec votre compte Discord.', 'Se connecter avec Discord', ENTRER);
    return;
  }
  $('nom').textContent = compte.nom; $('reglages').hidden = false;
  $('lien').hidden = !!compte.capitaine;
  if (compte.capitaine) await bord(compte.capitaine);
  else dire(`Bienvenue, ${compte.nom}`, 'Encore une étape, et vos exploits s’afficheront ici.');
}

$('lier').addEventListener('submit', async e => {
  e.preventDefault();
  $('refus').hidden = true;
  try { await montrer(await appel('POST', 'moi', { code: $('code').value })); } catch (x) {
    $('refus').textContent = x.code ? x.message : 'Pas de réseau. Réessayez.'; $('refus').hidden = false;
  }
});
$('sortir').addEventListener('click', async () => {
  try { await sortir(); location.replace('./'); } catch { $('sortir').textContent = 'Pas de réseau. Réessayer'; }
});

moi().then(montrer).catch(() => dire('Pas de vent', 'Votre compte ne répond pas. Réessayez dans un instant.', 'Réessayer', location.href))
  .finally(() => $('contenu').removeAttribute('aria-busy'));
})();
