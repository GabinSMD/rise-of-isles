// Le navire en coupe et sa physique, version simplifiée de ce que calcule le mod :
// chaque cale est un volume, chaque brèche laisse entrer l'eau selon sa profondeur,
// et la poussée perdue enfonce et incline la coque.
(() => {
'use strict';

// D pont, P bordé, K carène, B cloison, c cabine (ouverte), 1 à 4 cales
const PLAN = [
  'DDDDDDDD                               ',
  'PccccccP                         DDDDDD',
  'PccccccP                         PccccP',
  'DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD',
  'P1111111B22222222B33333333B44444444444P',
  'P1111111B22222222B33333333B4444444444P ',
  ' K111111B22222222B33333333B444444444K  ',
  ' K111111B22222222B33333333B44444444K   ',
  '  K11111B22222222B33333333B4444444K    ',
  '   KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK     ',
];
const L = 39, REPOS = 5.7, HAUT = 25; // tirant d'eau au repos, hauteur des mâts
const TEINTES = {
  D: ['#a86f38', '#b57c42', '#96602d'], P: ['#8a5529', '#7b4a22', '#986033'],
  K: ['#b8301d', '#a32817', '#c73d27'], B: ['#6d4220', '#5f3819', '#7a4c27'],
  c: ['#3d2a1b', '#38261a', '#432f1f'], cale: ['#33251b', '#2d2018', '#3a2a1e'],
  M: ['#7a4c27', '#6a401f', '#865631'], V: ['#fff8e6', '#f7edd2', '#fffdf5'],
};
const hasard = n => { const s = Math.sin(n * 127.1 + 11.7) * 43758.5453; return s - Math.floor(s); };

const cellules = [], cales = [[], [], [], []];
PLAN.forEach((r, y) => [...r].forEach((t, x) => {
  if (t === ' ') return;
  const cel = { x, y, t, cale: '1234'.includes(t) ? +t - 1 : -1, eau: 0 };
  cellules.push(cel);
}));
cellules.forEach(c => { if (c.cale >= 0) cales[c.cale].push(c); });
const porteuses = cellules.filter(c => c.y >= 3);
const immergee = c => Math.max(0, Math.min(1, c.y + 1 - REPOS));
const POIDS = porteuses.reduce((s, c) => s + immergee(c), 0);
const CX = porteuses.reduce((s, c) => s + immergee(c) * (c.x + .5), 0) / POIDS;
const ECOUTILLES = [4, 12, 21, 31];

function bloc(g, x, y, s, t, graine) {
  const p = TEINTES[t], q = s / 4;
  for (let j = 0; j < 4; j++) for (let i = 0; i < 4; i++) {
    const h = hasard(graine + i * 3 + j * 17);
    g.fillStyle = p[h > .8 ? 2 : h > .5 ? 1 : 0];
    g.fillRect(x + i * q, y + j * q, q + .6, q + .6);
  }
}

// Le gréement, en blocs : trois mâts, vergues et voiles carrées gonflées d'un cran
function greement(g, s, oy) {
  const B = (x, y, t) => bloc(g, x * s, (y + oy) * s, s, t, x * 31 + y * 57 + 900);
  const mat = (x, bas, haut) => { for (let y = haut; y < bas; y++) B(x, y, 'M'); };
  const voile = (x, y, l, h) => {
    for (let i = -l; i <= l; i++) B(x + i, y, 'M');
    for (let j = 1; j <= h; j++) for (let i = -l + (j === h ? 1 : 0); i <= l - (j === h ? 1 : 0); i++) B(x + i + (j > 1 && j < h ? 1 : 0), y + j, 'V');
  };
  mat(5, 0, -14); mat(17, 3, -21); mat(29, 3, -17);
  voile(5, -12, 3, 6); voile(17, -20, 3, 5); voile(17, -13, 5, 8); voile(29, -16, 3, 5); voile(29, -9, 4, 6);
  for (let i = 0; i < 5; i++) B(39 + i, 1 - Math.floor(i / 2), 'M');
  g.fillStyle = '#c8331f';
  for (let i = 0; i < 4; i++) g.fillRect((18 + i) * s, (-24 + (i > 1 ? .25 : 0) + oy) * s, s + .5, s * 2);
  for (let y = -24; y < -21; y++) B(17, y, 'M');
}

class Navire {
  constructor() { this.neuf(); }
  neuf() {
    this.y = 0; this.a = 0; this.vy = 0; this.va = 0;
    this.eau = [0, 0, 0, 0]; this.breches = []; this.coule = false;
    this.cel = cellules.map(c => ({ ...c }));
    this.cale = [0, 1, 2, 3].map(i => this.cel.filter(c => c.cale === i));
    this.port = this.cel.filter(c => c.y >= 3);
  }
  // profondeur (en blocs) d'un point du navire sous la surface
  prof(x, y) { return this.y + (y - REPOS) * Math.cos(this.a) + (x - CX) * Math.sin(this.a); }
  percer(x, y) {
    let m = null, d = 9;
    for (const c of this.cel) if (c.cale >= 0) { const e = Math.hypot(c.x + .5 - x, c.y + .5 - y); if (e < d) { d = e; m = c; } }
    if (!m || d > 2.6 || this.breches.length > 11) return null;
    this.breches.push({ x: m.x, y: m.y, cale: m.cale });
    return { cale: m.cale, noyee: this.prof(m.x + .5, m.y + .5) > 0 };
  }
  pas(dt) {
    for (let i = 0; i < 4; i++) {
      const cs = this.cale[i];
      for (const c of cs) c.p = this.prof(c.x + .5, c.y + .5);
      cs.sort((a, b) => b.p - a.p);
      let v = this.eau[i], surf = 99;
      for (const c of cs) { c.eau = Math.max(0, Math.min(1, v)); v -= 1; if (c.eau > 0) surf = c.p - c.eau + .5; }
      let q = 0;
      const entree = (p, k) => { if (p > 0) q += k * Math.sqrt(Math.max(0, Math.min(p, surf))); };
      for (const b of this.breches) if (b.cale === i) entree(this.prof(b.x + .5, b.y + .5), 1.5);
      entree(this.prof(ECOUTILLES[i], 3), 7);
      this.eau[i] = Math.min(cs.length, this.eau[i] + q * dt);
    }
    let f = POIDS, m = 0;
    for (const c of this.port) {
      const p = this.prof(c.x + .5, c.y + .5), b = Math.max(0, Math.min(1, p + .5)) - c.eau;
      f -= b; m -= b * (c.x + .5 - CX);
    }
    if (this.coule) f += POIDS * .5; // une fois noyé, il file au fond
    this.vy += (f / POIDS * 7 - this.vy * 1.5) * dt;
    this.va += (m / (POIDS * 150) * 7 - this.va * 1.5) * dt;
    this.y += this.vy * dt;
    this.a = Math.max(-.5, Math.min(.5, this.a + this.va * dt));
    if (this.prof(CX, 3) > 3) this.coule = true;
  }
  // dessine le navire, la flottaison étant à (px, py) en pixels et s la taille d'un bloc
  dessiner(g, px, py, s) {
    if (this.s !== s) {
      this.s = s;
      const o = this.img = document.createElement('canvas');
      o.width = Math.ceil((L + 6) * s); o.height = Math.ceil((HAUT + 10) * s);
      const h = o.getContext('2d');
      greement(h, s, HAUT);
      for (const c of cellules) bloc(h, c.x * s, (c.y + HAUT) * s, s, c.cale >= 0 ? 'cale' : c.t, c.x * 7 + c.y * 131);
      h.fillStyle = '#f3cf6d';
      for (const x of [2, 5]) h.fillRect(x * s, (1.3 + HAUT) * s, s, s);
    }
    g.save();
    g.translate(px, py + this.y * s); g.rotate(this.a); g.translate(-CX * s, -REPOS * s);
    g.drawImage(this.img, 0, -HAUT * s);
    for (const c of this.cel) if (c.eau > .02) {
      g.fillStyle = c.eau < 1 ? '#7fd0d3' : (c.x + c.y) % 2 ? '#3fa3b0' : '#389aa8';
      g.fillRect(c.x * s, (c.y + 1 - c.eau) * s, s + .5, s * c.eau + .5);
    }
    for (const b of this.breches) {
      const e = this.prof(b.x + .5, b.y + .5) > 0;
      g.fillStyle = '#0a1a22'; g.fillRect((b.x - .1) * s, (b.y + .15) * s, s * 1.2, s * .7); g.fillRect((b.x + .15) * s, (b.y - .1) * s, s * .7, s * 1.2);
      g.fillStyle = e ? '#bff0ec' : '#f3cf6d'; g.fillRect((b.x + .25) * s, (b.y + .25) * s, s * .5, s * .5);
    }
    g.restore();
  }
  // point de l'écran -> repère du navire
  local(X, Y, px, py, s) {
    const dx = (X - px) / s, dy = (Y - py) / s - this.y, c = Math.cos(this.a), n = Math.sin(this.a);
    return [dx * c + dy * n + CX, -dx * n + dy * c + REPOS];
  }
}
window.Bateau = { Navire, hasard, CX };
})();
