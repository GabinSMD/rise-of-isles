import assert from 'node:assert/strict';
import { after, before, beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { ecrire } from '../src/outils.js';
import { base } from './d1.js';

const DEBUT = 1_798_402_260_000, MINUTE = 60_000, HEURE = 60 * MINUTE, SITE = 'https://capitainerie.test';
const vraiFetch = globalThis.fetch;
let env, envois, panne, temps;

before(() => {
  globalThis.fetch = async (url, { body }) => {
    if (panne) return new Response('{}', { status: panne });
    assert.equal(url, 'https://discord.com/api/v10/channels/55/messages');
    const m = JSON.parse(body);
    envois.push({ dit: m.components[0].components[0].content, notifies: m.allowed_mentions.users ?? [] });
    return new Response('{}');
  };
});
after(() => { globalThis.fetch = vraiFetch; });

beforeEach(async () => {
  mock.timers.reset();
  mock.timers.enable({ apis: ['Date'], now: temps = DEBUT });
  mock.method(console, 'error', () => {});
  [envois, panne] = [[], null];
  env = { BASE: base(), SITE, CLE_JEU: 'jeu', DISCORD_JETON: 'jeton' };
  await ecrire(env.BASE, 'discord', { origine: SITE, proprietaire: '9', salons: { moderation: '55' } }, DEBUT).run();
});

const poster = (chemin, corps, cle = 'jeu') => service.fetch(new Request(`${SITE}/v1/jeu/${chemin}`, { method: 'POST',
  body: JSON.stringify(corps), headers: { 'content-type': 'application/json', authorization: `Bearer ${cle}` } }), env, { waitUntil() {} });
const rapport = tps => poster('rapport', { serveur: { version: '1', max: 20, tps, navires: 3, joueurs: [] } });
const machine = reste => poster('machine', { sauvegarde: { reussie: temps, erreur: null }, ailleurs: null,
  disque: { libre: 5e10, total: 1e11 }, relance: null, ...reste });
async function passer(minutes, chaqueMinute = async () => {}) {
  for (let i = 0; i < minutes; i++) {
    mock.timers.setTime(temps += MINUTE);
    await chaqueMinute();
    await service.scheduled({}, env);
  }
}
const dits = () => envois.splice(0).map(e => e.dit.split('\n')[0]);

test('un serveur qui se tait : une alerte qui notifie, puis un retour qui ne notifie pas', async () => {
  await rapport(20);
  await passer(5);
  assert.deepEqual(envois, []);
  await passer(30);
  assert.deepEqual(envois.map(e => e.notifies), [['9']]);
  assert.match(envois[0].dit, /^## Le serveur ne répond plus\nSilencieux depuis 6 min\.\n<@9>$/);
  dits();
  await passer(2, () => rapport(20));
  assert.deepEqual(envois, [{ dit: '## Le serveur est revenu\nAprès 30 min.', notifies: [] }]);
});

test('jamais branché ou en maintenance : rien', async () => {
  await passer(10);
  await rapport(20);
  await ecrire(env.BASE, 'maintenance', true, temps).run();
  await passer(20);
  assert.deepEqual(envois, []);
});

test('l’alerte dit si la machine tient encore debout', async () => {
  await rapport(20);
  await passer(7, () => machine());
  assert.match(envois[0].dit, /La machine, elle, est debout/);
});

test('un ralentissement se dit s’il dure, pas pour un à-coup', async () => {
  await passer(6, () => rapport(20));
  await passer(2, () => rapport(9));
  await passer(6, () => rapport(20));
  assert.deepEqual(dits(), []);
  await passer(7, () => rapport(12.5));
  assert.match(envois[0].dit, /^## Le serveur rame\n12,5 tours/);
  assert.deepEqual(dits(), ['## Le serveur rame']);
  await passer(10, () => rapport(17));
  assert.deepEqual(dits(), [], 'entre les deux seuils, on ne crie pas victoire');
  await passer(7, () => rapport(20));
  assert.deepEqual(dits(), ['## Le serveur a retrouvé sa cadence']);
});

test('sauvegarde en retard, copie en retard, disque plein, relance : chacun une fois', async () => {
  const vieux = { sauvegarde: { reussie: DEBUT - 7 * HEURE, erreur: 'plus que 1,2 Go libres' },
    ailleurs: { reussie: null, erreur: null }, disque: { libre: 5e9, total: 1e11 },
    relance: { quand: DEBUT - 1000, raison: 'le jeu ne répondait plus' } };
  await passer(3, async () => { await rapport(20); await machine(vieux); });
  assert.match(envois[0].dit, /Dernière réussie il y a 7 h\.\nplus que 1,2 Go libres/);
  assert.deepEqual(dits(), ['## Plus de sauvegarde', '## Plus de copie hors de la machine', '## Le disque est presque plein',
    '## Serveur relancé tout seul']);
  await passer(2, async () => { await rapport(20); await machine({ relance: vieux.relance }); });
  assert.deepEqual(dits(), ['## Les sauvegardes ont repris', '## Le disque a de nouveau de la place']);
});

test('machine éteinte longtemps : une seule alerte', async () => {
  await rapport(20);
  await machine();
  await passer(8 * 60);
  assert.deepEqual(dits(), ['## Le serveur ne répond plus']);
});

test('Discord en panne : l’alerte attend', async () => {
  await rapport(20);
  panne = 503;
  await passer(10);
  panne = null;
  await passer(2);
  assert.deepEqual(dits(), ['## Le serveur ne répond plus']);
});

test('l’état de la machine demande la clé du jeu, et ne se lit pas en public', async () => {
  assert.equal((await poster('machine', {}, 'autre')).status, 401);
  assert.equal((await machine()).status, 200);
  await rapport(20);
  const lu = await (await service.fetch(new Request(`${SITE}/v1/etat`), env, { waitUntil() {} })).json();
  assert.deepEqual([lu.navires, lu.machine], [3, undefined]);
});
