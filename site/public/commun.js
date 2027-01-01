/* Ce que toutes les pages partagent : la couleur, le mouvement et sa pause, les pavillons. */
window.Commun = (() => {
'use strict';
const $ = i => document.getElementById(i);

/* La page prend la couleur choisie en jeu : le compte la donne (compte.js), ou le launcher qui affiche la page, et retire l'en-tête que la fenêtre a déjà.
   Ce que dit le launcher est retenu le temps de la visite : les liens d'une page à l'autre n'ont pas à le redire. */
{
  const q = new URLSearchParams(location.search), racine = document.documentElement;
  let ici = q.get('dans') === 'launcher' && `dans-launcher ${/^(bordeaux|rhum|vert)$/.exec(q.get('couleur'))?.[0] ?? ''}`;
  try { if (ici) sessionStorage.setItem('ici', ici); else ici = sessionStorage.getItem('ici'); } catch {}
  if (ici) racine.className = ici;
  else try { teindre(localStorage.getItem('couleur')); } catch {}
}
/* `null` : plus de compte, la couleur de départ. */
function teindre(couleur) {
  const c = document.documentElement.classList;
  if (c.contains('dans-launcher')) return;
  const choisie = /^(bordeaux|rhum|vert)$/.exec(couleur ?? '')?.[0];
  c.remove('bordeaux', 'rhum', 'vert'); if (choisie) c.add(choisie);
  try { if (choisie) localStorage.setItem('couleur', choisie); else localStorage.removeItem('couleur'); } catch {}
}
const calme = matchMedia('(prefers-reduced-motion: reduce)');

function visible(el, f) { new IntersectionObserver(e => f(e.at(-1).isIntersecting)).observe(el); }

/* ---------- Le mouvement ----------
   Rien ne bouge si le visiteur demande moins de mouvement ou appuie sur « Pause » ; la page reste complète.
   animer : une boucle à la cadence donnée, seulement quand l'élément est à l'écran. */
const enPause = () => calme.matches || document.body.classList.contains('pause');
const reprises = [];
function animer(el, cadence, f) {
  let vu = false, tourne = false, avant = 0;
  const boucle = m => {
    if (!vu || enPause()) { tourne = false; return; }
    requestAnimationFrame(boucle);
    if (m - avant >= 1000 / cadence - 4) { avant = m; f(m / 1000); }
  };
  const lancer = () => { if (!tourne && vu && !enPause()) { tourne = true; requestAnimationFrame(boucle); } };
  visible(el, v => { vu = v; lancer(); }); reprises.push(lancer);
}
{
  const b = $('pause');
  b.hidden = calme.matches;
  b.addEventListener('click', () => {
    const p = document.body.classList.toggle('pause');
    b.textContent = p ? 'Relancer les animations' : 'Pause'; b.setAttribute('aria-pressed', p);
    reprises.forEach(r => r());
  });
  calme.addEventListener('change', () => { b.hidden = calme.matches; reprises.forEach(r => r()); });
}

/* ---------- Les pavillons ----------
   Un tissu de 60 cases sur 40 : `couleur(x, y)` en donne chaque case. Il ondule et s'éclaire selon la houle du tissu. */
const nuance = (c, k) => '#' + [1, 3, 5].map(i => Math.min(255, Math.round(parseInt(c.slice(i, i + 2), 16) * k)).toString(16).padStart(2, '0')).join('');
function pavillon(couleur) {
  const cv = document.createElement('canvas'), g = cv.getContext('2d'); cv.width = 65; cv.height = 50; cv.setAttribute('aria-hidden', 'true');
  const p = (x, y, w, h, c) => { g.fillStyle = c; g.fillRect(x, y, w, h); };
  const tissu = Array.from({ length: 60 }, (_, x) => Array.from({ length: 40 }, (_, y) => couleur(x, y)));
  function lever(t, ouvert) {
    g.clearRect(0, 0, 65, 50); p(0, 0, 4, 50, '#1a1008'); p(1, 1, 2, 48, '#c08f3c'); p(1, 1, 1, 48, '#f2d488');
    const n = Math.round(60 * ouvert);
    for (let x = 0; x < n; x++) {
      const q = x / 4 * .75 / (.4 + .6 * ouvert) - t * 4, dy = 5 + Math.round((Math.sin(q) - Math.sin(-t * 4)) * 1.6 * Math.min(1, x / 14)), k = 1 + .16 * Math.cos(q);
      p(4 + x, dy - 1, 1, 42, '#0b1712');
      for (let y = 0, y0 = 0; y < 40; y++) if (y === 39 || tissu[x][y + 1] !== tissu[x][y]) { p(4 + x, dy + y0, 1, y + 1 - y0, nuance(tissu[x][y], k)); y0 = y + 1; }
      p(4 + x, dy + 1, 1, 1, nuance('#c08f3c', k)); p(4 + x, dy + 38, 1, 1, nuance('#c08f3c', k));
    }
  }
  lever(0, 1);
  // Il se déroule à l'arrivée, puis flotte.
  const flotter = (rang = 0) => {
    let debut = 0;
    animer(cv, 14, m => { debut ||= m + rang * .12; const u = Math.min(1, Math.max(.06, (m - debut) / .7)); lever(m - debut, 1 - (1 - u) ** 3); });
  };
  return { cv, flotter };
}

return { $, teindre, calme, visible, enPause, reprises, animer, pavillon };
})();
