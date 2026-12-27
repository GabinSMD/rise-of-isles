/* Les titres dorés en pixels, repris de site/public/page.js : même gravure partout. */
(() => {
'use strict';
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
  }
  let large = 0;
  const tous = () => { if (innerWidth !== large) { large = innerWidth; titres.forEach(graver); } };
  // Un titre caché n'a pas de largeur : panel.js appelle ceci une fois la page montrée.
  window.graverTitres = () => document.fonts.load('700 40px Titre', 'Rise')
    .then(() => { large = 0; tous(); addEventListener('resize', tous); }, () => {});
}
})();
