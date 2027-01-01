/* Le joueur en pied, avec son skin : le même dessin que dans le launcher (Captain.kt), sans bibliothèque. Vu de loin,
   sans perspective, chaque face d'un cube est un parallélogramme où l'on pose son morceau d'image. */
window.personnage = (() => {
'use strict';
const { animer } = window.Commun;
const HAUT = 33, PENCHE = .13;
const plus = (a, b) => a.map((v, i) => v + b[i]), fois = (a, k) => a.map(v => v * k);
const autourX = ([x, y, z], a) => [x, y * Math.cos(a) - z * Math.sin(a), y * Math.sin(a) + z * Math.cos(a)];
const autourY = ([x, y, z], a) => [x * Math.cos(a) + z * Math.sin(a), y, -x * Math.sin(a) + z * Math.cos(a)];
const E = [1, 0, 0], O = [-1, 0, 0], H = [0, 1, 0], B = [0, -1, 0], S = [0, 0, 1], N = [0, 0, -1];

/** Les six faces d'un cube : coin, bord droit, bord bas, face vers, puis leur place sur l'image. */
function faces(w, h, d, u, v) {
  const [x, y, z] = [w / 2, h / 2, d / 2];
  return [[[-x, y, z], E, B, S, u + d, v + d, w, h], [[x, y, -z], O, B, N, u + 2 * d + w, v + d, w, h],
    [[-x, y, -z], S, B, O, u, v + d, d, h], [[x, y, z], N, B, E, u + d + w, v + d, d, h],
    [[-x, y, -z], E, S, H, u + d, v, w, d], [[-x, -y, -z], E, S, B, u + d + w, v, w, d]];
}
/** Les skins d'avant 2014 n'ont que la moitié droite : on la retourne pour la gauche. */
function corps(fin, vieux, bras) {
  const a = fin ? 3 : 4, c = 4 + a / 2;
  const m = (centre, w, h, d, peau, dessus, angle = 0, retourne = false) => ({ centre, w, h, d, peau, dessus, angle, retourne });
  return [m([-2, 6, 0], 4, 12, 4, [0, 16], !vieux && [0, 32]),
    vieux ? m([2, 6, 0], 4, 12, 4, [0, 16], null, 0, true) : m([2, 6, 0], 4, 12, 4, [16, 48], [0, 48]),
    m([-c, 18, 0], a, 12, 4, [40, 16], !vieux && [40, 32], bras),
    vieux ? m([c, 18, 0], a, 12, 4, [40, 16], null, -bras, true) : m([c, 18, 0], a, 12, 4, [32, 48], [48, 48], -bras),
    m([0, 18, 0], 8, 12, 4, [16, 16], !vieux && [16, 32]), m([0, 28, 0], 8, 8, 8, [0, 0], [32, 0])];
}

/** Trois copies de l'image, de l'ombre au soleil : assombrir chaque face à chaque image coûterait bien plus. */
function eclairer(image) {
  return [.62, .78, .92, 1].map(k => {
    const c = document.createElement('canvas'), g = c.getContext('2d'); c.width = image.width; c.height = image.height;
    g.drawImage(image, 0, 0); g.globalCompositeOperation = 'source-atop';
    g.fillStyle = `rgba(18,16,34,${1 - k})`; g.fillRect(0, 0, c.width, c.height);
    return c;
  });
}

/** Rend le canevas du personnage, qui respire et se tourne à la souris ou au doigt. Rejette si l'image ne vient pas. */
return async function personnage(adresse, nom) {
  const image = new Image(); image.crossOrigin = 'anonymous'; image.src = adresse;
  await image.decode();
  if (image.width !== 64 || ![32, 64].includes(image.height)) throw new Error('skin inattendu');
  const teintes = eclairer(image), vieux = image.height === 32;
  // Un bras fin laisse vide la dernière colonne de sa feuille.
  const fin = !vieux && teintes[3].getContext('2d').getImageData(54, 20, 1, 1).data[3] === 0;
  const cv = document.createElement('canvas'), g = cv.getContext('2d'); cv.width = 660; cv.height = 1056;
  cv.setAttribute('role', 'img'); cv.setAttribute('aria-label', `Le personnage de ${nom}`);
  let tour = -.48, souffle = 0;
  function dessiner() {
    const pixel = cv.height / HAUT, voir = p => autourX(autourY(p, tour), PENCHE);
    g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, cv.width, cv.height); g.imageSmoothingEnabled = false;
    const membres = corps(fin, vieux, .06 + Math.sin(souffle) * .035), profondeur = m => voir(m.centre)[2];
    // De l'arrière vers l'avant, jambes d'abord et tête en dernier : assez pour un corps debout.
    const ordre = [...membres.slice(0, 2).sort((a, b) => profondeur(a) - profondeur(b)),
      ...membres.slice(2, 5).sort((a, b) => profondeur(a) - profondeur(b)), membres[5]];
    for (const m of ordre) {
      const attache = [0, m.h / 2, 0];
      const poser = p => voir(plus(plus(autourX(plus(p, fois(attache, -1)), m.angle), attache), m.centre));
      const viser = p => voir(autourX(p, m.angle));
      for (const [place, k] of [[m.peau, 1], [m.dessus, m.h === 8 ? 1.125 : 1.0625]]) {
        if (!place) continue;
        for (const [coin, droite, bas, face, u, v, w, h] of faces(m.w, m.h, m.d, ...place)) {
          const n = viser(face);
          if (n[2] <= .001) continue;
          const depart = m.retourne ? plus(coin, fois(droite, w)) : coin;
          const o = poser(fois(depart, k)), r = fois(viser(m.retourne ? fois(droite, -1) : droite), k), s = fois(viser(bas), k);
          const soleil = Math.min(1, Math.max(0, n[0] * .75 + n[1] * .35 + n[2] * .45));
          g.setTransform(r[0] * pixel, -r[1] * pixel, s[0] * pixel, -s[1] * pixel, cv.width / 2 + o[0] * pixel, cv.height - 8 - o[1] * pixel);
          g.drawImage(teintes[Math.min(3, Math.floor(soleil * 4.5))], u, v, w, h, 0, 0, w + .03, h + .03);
        }
      }
    }
  }
  dessiner();
  animer(cv, 15, t => { souffle = t * 2 * Math.PI / 5.2; dessiner(); });
  cv.addEventListener('pointerdown', e => cv.setPointerCapture(e.pointerId));
  cv.addEventListener('pointermove', e => { if (cv.hasPointerCapture(e.pointerId)) { tour += e.movementX / 160; dessiner(); } });
  return cv;
};
})();
