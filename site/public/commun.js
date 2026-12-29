/* Ce que toutes les pages partagent : le mouvement et sa pause, les titres dorés, les pavillons. */
window.Commun = (() => {
'use strict';
const $ = i => document.getElementById(i);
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

/* ---------- Les titres dorés, dessinés en pixels comme dans le jeu et le launcher ----------
   Le texte reste dans la page (lecteurs d'écran, recherche) ; sans script, style.css le montre en doré lisse. */
let titrer;
{
  const OMBRE = [[0, 1], [1, 0], [1, 2], [2, 1], [2, 2], [1, 1], [1, 3]];
  const titres = [...document.querySelectorAll('.or')].map(el => ({ el, mot: el.textContent }));
  const hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16));
  function graver({ el, mot }) {
    const cs = getComputedStyle(el), u = +cs.getPropertyValue('--case') || 3, h = Math.round(parseFloat(cs.fontSize) / u);
    const large = Math.floor(el.clientWidth / u) - 4, [haut, bas] = [hex('#fbeec2'), hex('#d79b45')];
    const essai = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
    const police = `700 ${h}px Titre, Georgia, serif`; essai.font = police;
    const lignes = ['']; // les espaces insécables restent soudées
    for (const m of mot.split(' ')) {
      const l = lignes.at(-1), n = l ? `${l} ${m}` : m;
      if (l && essai.measureText(n).width > large) lignes.push(m); else lignes[lignes.length - 1] = n;
    }
    const pas = Math.round(h * .92), W = Math.ceil(Math.max(...lignes.map(l => essai.measureText(l).width))) + 6, H = pas * lignes.length + Math.round(h * .3);
    essai.canvas.width = W; essai.canvas.height = H; essai.font = police; essai.fillStyle = '#fff';
    lignes.forEach((l, i) => essai.fillText(l, 2, Math.round(h * .84) + i * pas));
    const src = essai.getImageData(0, 0, W, H).data, plein = (x, y) => x >= 0 && y >= 0 && x < W && y < H && src[(y * W + x) * 4 + 3] > 118;
    const c = document.createElement('canvas'), g = c.getContext('2d'); c.width = W; c.height = H;
    const im = g.createImageData(W, H), pose = (x, y, q) => { if (x >= 0 && y >= 0 && x < W && y < H) im.data.set([...q, 255], (y * W + x) * 4); };
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (plein(x, y)) for (const [a, b] of OMBRE) pose(x + a - 1, y + b - 1, [5, 9, 13]);
    for (let y = 0; y < H; y++) {
      const n = Math.max(0, Math.min(lignes.length - 1, Math.floor((y - h * .13) / pas))), t = Math.min(1, Math.max(0, (y - n * pas - h * .15) / (h * .75)));
      for (let x = 0; x < W; x++) if (plein(x, y)) pose(x, y, haut.map((v, i) => v + (bas[i] - v) * t));
    }
    // Rogné au plus juste, pour s'aligner sur le texte qui suit.
    let x0 = W, x1 = 0, y0 = H, y1 = 0;
    for (let i = 0; i < W * H; i++) if (im.data[i * 4 + 3]) { const x = i % W, y = i / W | 0; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
    c.width = x1 - x0 + 1; c.height = y1 - y0 + 1; g.putImageData(im, -x0, -y0);
    c.style.width = `${c.width * u}px`; c.setAttribute('aria-hidden', 'true');
    const s = document.createElement('span'); s.className = 'lu'; s.textContent = mot;
    el.replaceChildren(s, c); el.classList.add('grave');
    el.eclat = () => { // un reflet traverse le titre
      const net = g.getImageData(0, 0, c.width, c.height), t0 = performance.now(), fin = c.width + c.height;
      const pas = m => {
        const p = (m - t0) / 1100, x = p * (fin + 16) - 8, o = new ImageData(new Uint8ClampedArray(net.data), net.width);
        if (p < 1 && c.isConnected) {
          for (let i = 0; i < o.data.length; i += 4) {
            const n = i / 4, e = Math.abs(n % c.width + (n / c.width | 0) - x);
            if (e < 6 && o.data[i] > 100) { const k = e < 3 ? .95 : .5; for (let q = 0; q < 3; q++) o.data[i + q] += (255 - o.data[i + q]) * k; }
          }
          requestAnimationFrame(pas);
        }
        g.putImageData(o, 0, 0);
      };
      requestAnimationFrame(pas);
    };
  }
  let large = 0, prete = false;
  const tous = () => { if (innerWidth !== large) { large = innerWidth; titres.forEach(graver); } };
  titrer = (el, mot) => { // un titre connu plus tard, comme le nom d'un équipage
    const t = titres.find(x => x.el === el); t.mot = mot; el.textContent = mot;
    if (prete) graver(t);
  };
  document.fonts.load('700 40px Titre', 'Rise').then(() => {
    prete = true; tous(); addEventListener('resize', tous);
    addEventListener('gravure', () => { large = 0; tous(); }); // un titre caché n'avait pas de largeur
    const o = new IntersectionObserver(l => l.forEach(e => { if (e.isIntersecting) { o.unobserve(e.target); if (!enPause()) setTimeout(() => e.target.eclat(), 250); } }), { threshold: .9 });
    titres.forEach(({ el }) => o.observe(el));
  }, () => {});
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

return { $, calme, visible, enPause, reprises, animer, titrer, pavillon };
})();
