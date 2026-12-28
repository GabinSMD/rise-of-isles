(() => {
'use strict';
const { Navire, CX: CENTRE } = window.Bateau;
const $ = i => document.getElementById(i);
const calme = matchMedia('(prefers-reduced-motion: reduce)');

function toile(c) {
  const w = c.clientWidth, h = c.clientHeight, d = Math.min(2, devicePixelRatio || 1); // sans le cadre de bois
  c.width = Math.round(w * d); c.height = Math.round(h * d);
  return { g: c.getContext('2d'), w, h, d };
}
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

/* ---------- L'ouverture filmée ----------
   L'image reste dessous : elle s'affiche tout de suite, et seule si la connexion est comptée. */
{
  const boite = document.querySelector('.ouverture picture'), haut = matchMedia('(max-width: 700px) and (orientation: portrait)');
  let v, vu = true;
  const jouer = () => {
    if (enPause() || !vu) { v?.pause(); return; }
    if (!v) {
      if (navigator.connection?.saveData) return;
      v = document.createElement('video');
      v.muted = v.loop = v.playsInline = true; v.setAttribute('aria-hidden', 'true'); v.src = haut.matches ? 'img/flotte-tel.mp4' : 'img/flotte.mp4';
      v.addEventListener('playing', () => v.classList.add('prete'), { once: true });
      boite.append(v);
    }
    v.play().catch(() => {});
  };
  visible(boite, x => { vu = x; jouer(); }); reprises.push(jouer);
}

/* ---------- Les arrivées à l'écran ---------- Chaque élément « data-arrive » joue son entrée une seule fois. */
if (!calme.matches) {
  const o = new IntersectionObserver(l => l.forEach(e => { if (e.isIntersecting) { e.target.classList.add('joue'); o.unobserve(e.target); } }), { rootMargin: '0px 0px -14% 0px' });
  document.querySelectorAll('.feuilles, .essai .feuille, dl.feuille, .cases, .etapes').forEach(el => {
    [...el.children].forEach((c, i) => c.style.setProperty('--i', i)); el.classList.add('scene-jouee'); o.observe(el);
  });
}

/* ---------- Le menu suit la lecture ---------- */
{
  const liens = [...document.querySelectorAll('.tete nav a')];
  const o = new IntersectionObserver(l => l.forEach(e => { if (e.isIntersecting) liens.forEach(a => a.hash === '#' + e.target.id ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current')); }), { rootMargin: '-45% 0px -50% 0px' });
  document.querySelectorAll('main > section').forEach(s => o.observe(s));
}

/* ---------- Les titres dorés, dessinés en pixels comme dans le jeu et le launcher ----------
   Le texte reste dans la page (lecteurs d'écran, recherche) ; sans script, style.css le montre en doré lisse. */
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
  let large = 0;
  const tous = () => { if (innerWidth !== large) { large = innerWidth; titres.forEach(graver); } };
  document.fonts.load('700 40px Titre', 'Rise').then(() => { 
    tous(); addEventListener('resize', tous);
    addEventListener('gravure', () => { large = 0; tous(); }); // un titre caché n'avait pas de largeur
    const o = new IntersectionObserver(l => l.forEach(e => { if (e.isIntersecting) { o.unobserve(e.target); if (!enPause()) setTimeout(() => e.target.eclat(), 250); } }), { threshold: .9 });
    titres.forEach(({ el }) => o.observe(el));
  }, () => {});
}

/* ---------- Le navire à percer ---------- */
{
  const c = $('mer'), dit = $('journal');
  let T, s, X, Y, nav = new Navire(), glisse = 0, vu = true, avant = 0, t = 0, dernier = '', attente = 0;
  const taille = () => {
    T = toile(c);
    s = Math.max(4, Math.floor(Math.min((T.w - 16) / 46, T.h / 41) * T.d) / T.d);
    X = T.w / 2 - s * 1.5; Y = Math.round(T.h * .75);
    dessin();
  };
  const houle = x => Math.round((Math.sin(x * .55 + t * .9) + Math.sin(x * .23 - t * .6)) * .9) * .25;
  function dessin() {
    const g = T.g; g.setTransform(T.d, 0, 0, T.d, 0, 0);
    g.clearRect(0, 0, T.w, T.h);
    const col = n => { g.fillStyle = n; };
    col('#16465a');
    for (let x = 0; x * s < T.w; x++) g.fillRect(x * s, Y + houle(x) * s, s + .6, T.h - Y + s);
    col('#2a6a80');
    for (let x = 0; x * s < T.w; x++) g.fillRect(x * s, Y + houle(x) * s, s + .6, s * .5);
    nav.dessiner(g, X + glisse * s, Y, s);
    g.globalAlpha = .3; col('#16465a'); // la mer passe devant ce qui est noyé
    if (nav.y > 1.5) g.fillRect(0, Y, T.w, T.h - Y);
    g.globalAlpha = 1;
  }
  // Le boulet, puis les éclats de bois et l'écume, en cases comme le reste.
  let boulet = null, eclats = [];
  function effets(g, dt) {
    if (boulet) {
      boulet.t += dt / .3; const p = Math.min(1, boulet.t), x = T.w + 20 + (boulet.x - T.w - 20) * p, y = boulet.y - Math.sin(p * Math.PI) * s * 5;
      g.fillStyle = '#0b1712'; g.fillRect(x - s * .5, y - s, s, s * 2); g.fillRect(x - s, y - s * .5, s * 2, s);
      if (p === 1) { const b = boulet; boulet = null; eclater(b.x, b.y, trouer(...b.cible)); }
    }
    for (const e of eclats) { e.t += dt; e.vy += 60 * dt; e.x += e.vx * dt * s; e.y += e.vy * dt * s; g.fillStyle = e.c; g.fillRect(e.x, e.y, s * e.k, s * e.k); }
    eclats = eclats.filter(e => e.t < .9);
  }
  function eclater(x, y, touche) {
    if (!touche || enPause()) return;
    for (let i = 0; i < 22; i++) eclats.push({ x, y, t: Math.random() * .3, vx: (Math.random() - .5) * 34, vy: -8 - Math.random() * 20, k: .4 + Math.random() * .6, c: ['#a86f38', '#6d4220', '#d9b274', '#d8f4f0', '#7fd0d3'][i % 5] });
    c.classList.remove('choc'); void c.offsetWidth; c.classList.add('choc');
  }
  const dire = m => { if (m !== dernier) { dernier = m; dit.textContent = m; } };
  function raconter() {
    if (!nav.breches.length) return;
    const pleines = nav.eau.filter((v, i) => v > nav.cale[i].length * .55).length;
    const mouille = nav.eau.filter(v => v > 1).length;
    if (nav.coule) dire('Il a coulé. Un autre arrive.');
    else if (pleines >= 2) dire('Trop de cales noyées : le pont passe sous l’eau.');
    else if (pleines === 1) dire('Une cale noyée. Il penche, mais les cloisons tiennent.');
    else if (mouille) dire('Voie d’eau. La cale se remplit.');
  }
  function boucle(m) {
    if (!vu) { avant = 0; return; }
    requestAnimationFrame(boucle);
    if (avant && m - avant < 30) return;
    const dt = avant ? Math.min(.05, (m - avant) / 1000) : .016; avant = m;
    if (!calme.matches) t += dt;
    nav.pas(dt / 2); nav.pas(dt / 2);
    raconter();
    if (nav.coule && !attente && Y + (nav.y - 24) * s > T.h) {
      attente = 1;
      setTimeout(() => { nav.neuf(); attente = 0; glisse = calme.matches ? 0 : -(X / s + 30); dire('Un navire neuf. À toi.'); }, 900);
    }
    if (glisse < 0) { glisse += Math.max(.6, -glisse * 1.6) * dt; if (glisse > -.05) glisse = 0; }
    dessin(); effets(T.g, dt);
  }
  function trouer(x, y) {
    if (nav.coule || glisse < -1) return;
    const r = nav.percer(x, y);
    if (r) dire(r.noyee ? 'Voie d’eau. La cale se remplit.' : 'Au-dessus de l’eau, rien n’entre. Vise plus bas.');
    return r;
  }
  c.addEventListener('pointerdown', e => {
    const r = c.getBoundingClientRect();
    const x = e.clientX - r.left - c.clientLeft, y = e.clientY - r.top - c.clientTop;
    eclater(x, y, trouer(...nav.local(x, y, X + glisse * s, Y, s)));
  });
  let tour = 0;
  $('percer').addEventListener('click', () => { 
    if (boulet) return;
    const x = [5, 13, 21, 30][[3, 2, 1, 0][tour++ % 4]], y = 7.5;
    if (enPause() || nav.coule || glisse < -1) { trouer(x, y); return; }
    const a = Math.cos(nav.a), b = Math.sin(nav.a), dx = x - CENTRE, dy = y - 5.7; // repère du navire -> écran
    boulet = { t: 0, cible: [x, y], x: X + (dx * a - dy * b) * s, y: Y + (nav.y + dx * b + dy * a) * s };
  });
  new ResizeObserver(taille).observe(c);
  taille();
  visible(c, v => { if (v && !vu || v && !avant) { vu = true; requestAnimationFrame(boucle); } vu = v; });
}

/* ---------- La course à la couronne ---------- */
{
  const c = $('archipel'), dit = $('annonce'), bouton = $('prendre');
  const VOUS = 0, LIBRE = 4, COULEUR = ['#e0452c', '#4f8fd0', '#58a65c', '#e0a540', '#8fa3ab'];
  // Places en fraction de la carte, large puis haute (téléphone) ; r est le rayon en carreaux.
  const ILES = [
    { l: [.14, .3], h: [.24, .13], r: 9, q: 0 }, { l: [.33, .2], h: [.74, .11], r: 6, q: 4 },
    { l: [.29, .54], h: [.26, .37], r: 7, q: 4 }, { l: [.5, .42], h: [.52, .27], r: 7, q: 4 },
    { l: [.66, .17], h: [.8, .32], r: 7, q: 1 }, { l: [.86, .24], h: [.79, .53], r: 8, q: 1 },
    { l: [.76, .5], h: [.53, .48], r: 6, q: 1 }, { l: [.11, .78], h: [.2, .62], r: 7, q: 2 },
    { l: [.36, .84], h: [.22, .87], r: 8, q: 2 }, { l: [.55, .74], h: [.5, .72], r: 6, q: 2 },
    { l: [.73, .83], h: [.55, .88], r: 7, q: 3 }, { l: [.89, .72], h: [.82, .78], r: 7, q: 3 },
  ];
  let T, s, lieux = [], visees = [], attente = 0, tour = 0;
  const tenues = q => ILES.filter(i => i.q === q).length;
  const nombre = n => ['Aucune île', 'Une île', 'Deux îles', 'Trois îles', 'Quatre îles', 'Cinq îles', 'Six îles', 'Sept îles'][n];

  // Un contour irrégulier mais toujours le même pour une île donnée.
  const bord = (n, a) => 1 + .16 * Math.sin(a * 2 + n * 1.7) + .1 * Math.sin(a * 3 + n * 2.9);
  function ile(g, n, k, couleur) {
    const { x, y, r } = lieux[n], R = r * k; g.fillStyle = couleur;
    for (let j = -Math.ceil(R * 1.4); j <= R * 1.4; j++) for (let i = -Math.ceil(R * 1.7); i <= R * 1.7; i++) {
      if (Math.hypot(i / 1.25, j) < R * bord(n, Math.atan2(j, i))) g.fillRect((x + i) * s, (y + j) * s, s + .4, s + .4);
    }
  }
  // Les îles ne changent qu'à une prise : on les garde dans une image, seules la mer, les voiles et les prises bougent.
  let fond, prises = [], t = 0;
  function terres() {
    fond = document.createElement('canvas'); fond.width = c.width; fond.height = c.height;
    const g = fond.getContext('2d'); g.setTransform(T.d, 0, 0, T.d, 0, 0);
    ILES.forEach((v, n) => {
      const { x, y } = lieux[n], k = COULEUR[v.q];
      ile(g, n, 1.42, '#0f3444'); ile(g, n, 1.24, k); ile(g, n, 1, '#dcc88e'); ile(g, n, .76, '#5f8f45');
      const p = (a, b, w, h, q) => { g.fillStyle = q; g.fillRect((x + a) * s, (y + b) * s, w * s, h * s); };
      p(0, -8, 1, 10, '#0b1a24'); p(1, -8, 7, 5, '#0b1a24'); p(1, -8, 6, 4, k);
    });
  }
  // Un petit navire vu de côté, aux couleurs de son équipage.
  function voile(g, x, y, q, gauche) {
    x = Math.round(x); y = Math.round(y + Math.sin(t * 3 + x) * .5);
    const p = (a, b, w, h, k) => { g.fillStyle = k; g.fillRect((x + (gauche ? -a - w : a)) * s, (y + b) * s, w * s, h * s); };
    p(-5, 2, 11, 1, '#2f7690'); p(-4, 0, 8, 2, '#5b3b1a'); p(3, -1, 2, 1, '#5b3b1a'); p(-1, -6, 1, 6, '#1a1008'); p(0, -6, 3, 4, '#f6ecd9'); p(-4, -5, 3, 3, '#f6ecd9'); p(-1, -8, 3, 2, COULEUR[q]);
  }
  const ROUTES = [[4, 5], [7, 8], [10, 11], [0, 2]]; // chaque équipage relie deux de ses îles
  function dessin() {
    if (!T.w || !T.h) return; // pas encore mis en page
    const g = T.g; g.setTransform(T.d, 0, 0, T.d, 0, 0);
    g.fillStyle = '#16465a'; g.fillRect(0, 0, T.w, T.h);
    g.fillStyle = '#23607a';
    const large = Math.ceil(T.w / s) + 8;
    for (let i = 0; i < 90; i++) g.fillRect(((i * 53 + Math.floor(t * (1 + i % 3))) % large - 6) * s, (i * 29 % Math.ceil(T.h / s)) * s, s * (3 + i % 4), s);
    ROUTES.forEach(([a, b], i) => {
      const u = (t / 14 + i * .37) % 2, k = u < 1 ? u : 2 - u, A = lieux[a], B = lieux[b];
      voile(g, A.x + (B.x - A.x) * k, A.y + (B.y - A.y) * k + 3, ILES[a].q, (B.x < A.x) === (u < 1));
    });
    g.setTransform(1, 0, 0, 1, 0, 0); g.drawImage(fond, 0, 0); g.setTransform(T.d, 0, 0, T.d, 0, 0);
    prises = enPause() ? [] : prises.filter(p => t - p.t < .7);
    prises.forEach(p => { const k = (t - p.t) / .7, l = lieux[p.n]; g.globalAlpha = 1 - k; g.strokeStyle = '#f6d48a'; g.lineWidth = s * 2; const R = l.r * (1.3 + k) * s; g.strokeRect(l.x * s - R * 1.2, l.y * s - R, R * 2.4, R * 2); g.globalAlpha = 1; });
    visees.forEach((n, i) => {
      const { x, y } = lieux[n], R = Math.round(ILES[n].r * 1.7 + (Math.sin(t * 9) + 1)), p = (a, b, w, h) => { g.fillStyle = '#fff'; g.fillRect((x + a) * s, (y + b) * s, w * s, h * s); };
      for (const a of [-1, 1]) for (const b of [-1, 1]) { p(a * R - (a > 0 ? 3 : 0), b * R, 4, 1); p(a * R, b * R - (b > 0 ? 3 : 0), 1, 4); }
      if (!enPause()) { // l'alliance arrive par le bord le plus proche
        const k = Math.min(1, (t - assaut) / 1.4), d = x * s > T.w / 2 ? T.w / s + 8 : -8;
        for (const j of [-1, 1]) voile(g, d + (x + Math.sign(d) * 9 - d) * k, y + j * 6, 1 + (tour + i - 1) % 3, d > 0);
      }
    });
  }
  let assaut = 0;
  function taille() {
    T = toile(c);
    const haute = T.w < 560;
    s = Math.max(2, Math.ceil(T.w / (haute ? 96 : 150) * T.d) / T.d); // carreaux entiers à l'écran, sinon des joints apparaissent
    lieux = ILES.map(i => { const [a, b] = haute ? i.h : i.l; return { x: Math.round(a * T.w / s), y: Math.round(b * T.h / s), r: haute ? i.r * .85 : i.r }; });
    terres(); dessin();
  }
  function prendre(n) {
    if (attente || ILES[n].q === VOUS) return;
    ILES[n].q = VOUS; prises.push({ n, t }); terres();
    const k = tenues(VOUS);
    if (k < 5) dit.textContent = `${nombre(k)}. ${k < 4 ? 'Facile à ravitailler.' : 'Une de plus, et les autres s’inquiètent.'}`;
    else if (k === 5) dit.textContent = 'Cinq îles : la couronne est à toi. Les autres équipages s’allient.';
    else riposte(k);
    dessin();
  }
  // Au-delà de cinq îles, les autres reprennent : une île, et deux le même soir une fois sur deux. L’île de départ (0) ne se prend pas.
  function riposte(k) {
    const miennes = ILES.map((v, n) => n).filter(n => n && ILES[n].q === VOUS);
    visees = tour % 2 ? [miennes[tour % miennes.length], miennes[(tour + 2) % miennes.length]] : [miennes[tour % miennes.length]];
    tour++; attente = 1; assaut = t; bouton.setAttribute('aria-disabled', 'true');
    dit.textContent = `${nombre(k)}. ${visees.length > 1 ? 'Deux attaques le même soir.' : 'L’alliance attaque.'}`;
    setTimeout(() => {
      const perdues = visees.length;
      visees.forEach((n, i) => { ILES[n].q = 1 + (tour + i) % 3; });
      visees.forEach(n => prises.push({ n, t })); visees = []; attente = 0; terres(); bouton.removeAttribute('aria-disabled');
      const roi = [1, 2, 3].every(q => tenues(q) < tenues(VOUS));
      dit.textContent = `${perdues > 1 ? 'Deux îles perdues' : 'Une île perdue'}. ${roi ? 'Tu règnes encore, mais chacun attend son tour.' : 'La couronne t’échappe.'}`;
      dessin();
    }, 1600);
  }
  c.addEventListener('pointerdown', e => {
    const r = c.getBoundingClientRect(), x = (e.clientX - r.left - c.clientLeft) / s, y = (e.clientY - r.top - c.clientTop) / s;
    const n = lieux.findIndex(l => Math.hypot((l.x - x) / 1.25, l.y - y) < l.r * 1.6);
    if (n >= 0) prendre(n);
  });
  bouton.addEventListener('click', () => {
    const n = ILES.findIndex(i => i.q === LIBRE);
    prendre(n >= 0 ? n : ILES.findIndex(i => i.q !== VOUS));
  });
  new ResizeObserver(taille).observe(c);
  taille();
  let avant = 0;
  animer(c, 20, m => { t += Math.min(.1, m - avant); avant = m; dessin(); });
}

/* ---------- Les pavillons et les petits dessins ---------- */
{
  const C = { o: '#f3cf6d', b: '#1f8a97', t: '#fff8e6', r: '#c8331f', n: '#0b1318', g: '#2f6b46' };
  const P = {
    marchand: 'ggggggggggggggg ggggggggggggggg ggggooooooogggg ggggorrorrogggg ggggorrorrogggg ggggooooooogggg ggggorrorrogggg ggggooooooogggg ggggggggggggggg ggggggggggggggg'.split(' '),
    marine: 'bbbbbbttbbbbbbb bbbbbbttbbbbbbb bbbbbbttbbbbbbb bbbbbbttbbbbbbb ttttttttttttttt ttttttttttttttt bbbbbbttbbbbbbb bbbbbbttbbbbbbb bbbbbbttbbbbbbb bbbbbbttbbbbbbb'.split(' '),
    corsaire: 'rrrrrrrrrrrrrrr rrrrrrrrrrrrrrr rrrorrrorrrorrr rrrooroooroorrr rrrooooooooorrr rrrooooooooorrr rrrooooooooorrr rrrrrrrrrrrrrrr rrrrrrrrrrrrrrr rrrrrrrrrrrrrrr'.split(' '),
    pirate: 'nnnnnnnnnnnnnnn nnnntttttttnnnn nnnntnntnntnnnn nnnntnntnntnnnn nnnntttttttnnnn nnnnntttttnnnnn nnnnntntntnnnnn nnttnnnnnnnttnn nnnntttttttnnnn nnttnnnnnnnttnn'.split(' '),
  };
  const nuance = (c, k) => '#' + [1, 3, 5].map(i => Math.min(255, Math.round(parseInt(c.slice(i, i + 2), 16) * k)).toString(16).padStart(2, '0')).join('');
  const carre = (x, y, w, h, c) => `<path fill="${c}" d="M${x} ${y}h${w}v${h}h-${w}z"/>`;
  const svg = (w, h, r) => `<svg viewBox="0 0 ${w} ${h}" aria-hidden="true" shape-rendering="crispEdges">${r}</svg>`;
  // Le pavillon ondule : chaque demi-case monte, descend et s'éclaire selon la houle du tissu, et il se déroule à l'arrivée.
  document.querySelectorAll('[data-p]').forEach((li, rang) => {
    const l = P[li.dataset.p], cv = document.createElement('canvas'), g = cv.getContext('2d'); cv.width = 65; cv.height = 50; cv.setAttribute('aria-hidden', 'true');
    const p = (x, y, w, h, c) => { g.fillStyle = c; g.fillRect(x, y, w, h); };
    const tissu = [...Array(60)].map((_, x) => l.map(m => C[m[x >> 2]]));
    function lever(t, ouvert) {
      g.clearRect(0, 0, 65, 50); p(0, 0, 4, 50, '#1a1008'); p(1, 1, 2, 48, '#c08f3c'); p(1, 1, 1, 48, '#f2d488');
      const n = Math.round(60 * ouvert);
      for (let x = 0; x < n; x++) {
        const q = x / 4 * .75 / (.4 + .6 * ouvert) - t * 4, dy = 5 + Math.round((Math.sin(q) - Math.sin(-t * 4)) * 1.6 * Math.min(1, x / 14)), k = 1 + .16 * Math.cos(q);
        p(4 + x, dy - 1, 1, 42, '#0b1712');
        for (let y = 0, y0 = 0; y < 10; y++) if (y === 9 || tissu[x][y + 1] !== tissu[x][y]) { p(4 + x, dy + y0 * 4, 1, (y + 1 - y0) * 4, nuance(tissu[x][y], k)); y0 = y + 1; }
        p(4 + x, dy + 1, 1, 1, nuance('#c08f3c', k)); p(4 + x, dy + 38, 1, 1, nuance('#c08f3c', k));
      }
    }
    lever(0, 1); li.prepend(cv);
    let debut = 0;
    animer(cv, 14, m => { debut ||= m + rang * .12; const u = Math.min(1, Math.max(.06, (m - debut) / .7)); lever(m - debut, 1 - (1 - u) ** 3); });
  });

  // Les petits dessins des feuilles, douze cases de côté.
  const K = { n: '#1a1008', o: '#f0b04a', l: '#f2d488', b: '#8a6238', c: '#d9b274', p: '#e0b48c', r: '#c2311d', v: '#f6ecd9', g: '#5f8f45', f: '#3f6b35', s: '#dcc88e', e: '#23607a' };
  const I = {
    equipage: '............ ..nnnnnnnn.. ..nrrrrrrn.. ..nrrrrrrn.. ..nrvrrvrn.. ..nppppppn.. ..npvnnvpn.. ..nppppppn.. ..npbbbbpn.. ..npbppbpn.. ..nnnnnnnn.. ............',
    ile: '............ .....nn..... ....nffn.... ...nfggfn... ...nggfgn... ....nbbn.... .nnnnbbnnnn. nssgggggggsn nsssgggsssen neesssssseen .neeeeeeeen. ..nnnnnnnn..',
    flotte: '.....n...... .....nnnn... .....nrrn... ..nnnnnnnn.. ..nvvvvvvn.. ..nvvvvvvn.. ..nvvvvvvn.. ..nnnnnnnn.. nnnnnnnnnnnn nccccccccccn .nbbbbbbbbn. ..nnnnnnnn..',
    nom: '.nn......... .noonnnnnnn. .noorrrrrrn. .noorvrvrrn. .noorrvrrrn. .noorvrvrrn. .noorrrrrrn. .noonnnnnnn. .non........ .non........ .non........ .nnn........',
    couronne: '............ ............ nn...nn...nn non.nlln.non noononnonoon nooloooolon. noooorroooon nooororoooon noooorroooon nllllllllln. nnnnnnnnnnnn ............',
  };
  document.querySelectorAll('[data-i]').forEach(li => {
    let r = '';
    I[li.dataset.i].split(' ').forEach((l, y) => [...l].forEach((k, x) => { if (K[k]) r += carre(x, y, 1, 1, K[k]); }));
    li.insertAdjacentHTML('afterbegin', svg(12, 12, r));
  });
}
})();
