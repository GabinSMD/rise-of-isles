import assert from 'node:assert/strict';
import { beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { empreinte } from '../src/outils.js';
import { base } from './d1.js';

const MORVAN = '11111111-1111-4111-8111-111111111111', LIA = '22222222-2222-4222-8222-222222222222';
const ICI = 'https://capitainerie.test', SITE = 'https://riseofisles.test';
const MIEN = { authorization: 'Bearer jeton' };
let env;

const demander = (chemin, { methode = 'GET', corps, entetes } = {}) => service.fetch(new Request(ICI + chemin, {
  method: methode, body: corps && JSON.stringify(corps),
  headers: { ...(corps && { 'content-type': 'application/json' }), ...entetes } }), env, { waitUntil() {} });
const lire = async (chemin, entetes) => (await demander(chemin, { entetes })).json();

const rang = experience => ({ saison: 2, titre: 'Gabier', experience, suivant: 650, passees: [] });
beforeEach(async () => {
  env = { BASE: base(), SITE, CLE_JEU: 'jeu', CLE_PANEL: 'panel' };
  await env.BASE.prepare("INSERT INTO comptes VALUES ('800000000000000001', 'Anne', 0, NULL, 0)").run();
  for (const usage of ['launcher', 'site']) {
    await env.BASE.prepare('INSERT INTO sessions VALUES (?, ?, ?, ?, NULL)')
      .bind(await empreinte(usage === 'site' ? 'biscuit' : 'jeton'), '800000000000000001', usage, Date.now() + 1e9).run();
  }
});
const relier = () => env.BASE.prepare("INSERT INTO discord (compte, uuid) VALUES ('800000000000000001', ?)").bind(MORVAN).run();
const raconter = () => demander('/v1/jeu/rapport', { methode: 'POST', entetes: { authorization: 'Bearer jeu' }, corps: {
  serveur: { joueurs: [] }, equipages: [{ id: '1', nom: 'Les Tenaces' }],
  capitaines: [{ uuid: MORVAN, nom: 'Morvan', equipage: '1', rang: rang(320), exploits: [{ id: 'navire', titre: 'Navires coulés', nombre: 3 }],
    prive: { minutes: 130, secret: 'à moi' } }, { uuid: LIA, nom: 'Lia', rang: rang(500), prive: { minutes: 1 } }],
  evenements: [{ id: 'a', genre: 'naufrage', texte: 'Morvan a coulé Lia.', joueur: MORVAN }, { id: 'b', genre: 'prise', texte: 'Lia pille.', joueur: LIA }],
} });

test('la part privée d’une fiche n’est lue que par son joueur', async () => {
  await raconter(); await relier();
  const panel = await demander('/panel/session', { methode: 'POST', corps: { cle: 'panel' }, entetes: { origin: ICI } });
  const cookie = panel.headers.get('set-cookie').split(';')[0];
  for (const [chemin, entetes] of [['/v1/capitaines/Morvan'], [`/v1/capitaines/${MORVAN}`], ['/v1/equipages/1'], ['/v1/marins'],
    ['/panel/capitaines?nom=Mor', { cookie }]]) {
    const lu = JSON.stringify(await lire(chemin, entetes));
    assert.ok(lu.includes('Morvan') && !lu.includes('prive') && !lu.includes('à moi'), chemin);
  }
  assert.equal((await lire('/v1/capitaines/Morvan')).exploits[0].nombre, 3, 'les exploits, eux, sont publics');
  for (const entetes of [MIEN, { cookie: '__Host-compte=biscuit' }]) {
    const { capitaine } = await lire('/v1/moi', entetes);
    assert.deepEqual([capitaine.prive.minutes, capitaine.equipageNom], [130, 'Les Tenaces']);
  }
});

test('le carnet dit sa place et ses nouvelles, au seul joueur connecté', async () => {
  const refus = await demander('/v1/moi/carnet');
  assert.deepEqual([refus.status, refus.headers.get('access-control-allow-origin')], [401, SITE]);
  assert.deepEqual(await lire('/v1/moi/carnet', MIEN), { marins: null, place: null, nouvelles: [] });
  await raconter(); await relier();
  const carnet = await lire('/v1/moi/carnet', { cookie: '__Host-compte=biscuit' });
  assert.deepEqual([carnet.place, carnet.marins, carnet.nouvelles.map(n => n.texte)], [2, 2, ['Morvan a coulé Lia.']]);
});

test('un skin ne vient que de Mojang, et seulement pour un joueur connu', async t => {
  let image = 'http://textures.minecraft.net/texture/' + 'ab'.repeat(20);
  const vus = [];
  mock.method(console, 'error', () => {});
  t.after(() => mock.restoreAll());
  mock.method(globalThis, 'fetch', async url => {
    vus.push(String(url));
    if (String(url).startsWith('https://sessionserver.mojang.com/')) {
      if (image === null) return new Response('', { status: 429 });
      return Response.json({ properties: [{ name: 'textures', value: btoa(JSON.stringify({ textures: { SKIN: { url: image } } })) }] });
    }
    return new Response(new Uint8Array([1, 2, 3]));
  });
  assert.equal((await demander(`/v1/skins/${MORVAN}`)).status, 404);
  assert.equal(vus.length, 0, 'un inconnu ne fait appeler personne');
  await raconter();
  const r = await demander(`/v1/skins/${MORVAN}`);
  assert.deepEqual([r.status, r.headers.get('content-type'), r.headers.get('access-control-allow-origin')], [200, 'image/png', '*']);
  assert.equal(vus[1], 'https://textures.minecraft.net/texture/' + 'ab'.repeat(20));
  image = 'https://pirate.test/texture/' + 'ab'.repeat(20);
  assert.equal((await demander(`/v1/skins/${MORVAN}`)).status, 404);
  assert.ok(!vus.some(u => u.includes('pirate')));
  image = null;
  const panne = await demander(`/v1/skins/${MORVAN}`);
  assert.deepEqual([panne.status, panne.headers.get('cache-control')], [404, 'public, max-age=60']);
});
