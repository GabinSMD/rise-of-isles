import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { after, before, beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { delierDiscord } from '../src/comptes.js';
import { empreinte } from '../src/outils.js';
import { base } from './d1.js';

const MORVAN = '11111111-1111-4111-8111-111111111111', LIA = '22222222-2222-4222-8222-222222222222';
const ANNE = '800000000000000001', BOB = '800000000000000002';
const SITE = 'https://capitainerie.test', DEBUT = 1_798_402_292_000, HEURE = 3_600_000;
const vraiFetch = globalThis.fetch;
const court = uuid => uuid.replaceAll('-', '');
let env, mojang, pendant;

/** Un Mojang de poche : qui a acheté le jeu, et qui vient de s'annoncer sur quel serveur. */
class FauxMojang {
  comptes = new Map([[MORVAN, 'Morvan'], [LIA, 'Lia']]); annonces = new Map(); panne = false; appels = 0;
  /** Ce que fait le jeu, lancé avec le vrai compte. */
  annoncer(uuid, preuve) {
    this.annonces.set(createHash('sha256').update(preuve).digest('hex').slice(0, 40), uuid);
  }
  repondre(adresse) {
    this.appels++;
    if (this.panne) return new Response('{}', { status: 502 });
    const url = new URL(adresse), q = url.searchParams;
    assert.equal(url.origin, 'https://sessionserver.mojang.com');
    let uuid;
    if (url.pathname.endsWith('/hasJoined')) {
      uuid = this.annonces.get(q.get('serverId'));
      if (this.comptes.get(uuid) !== q.get('username')) uuid = undefined;
    } else {
      assert.equal(q.get('unsigned'), 'false');
      uuid = [...this.comptes.keys()].find(u => url.pathname.endsWith(`/profile/${court(u)}`));
    }
    if (!uuid) return new Response(null, { status: 204 });
    const nom = this.comptes.get(uuid);
    return Response.json({ id: court(uuid), name: nom,
      properties: [{ name: 'textures', value: `skin-${nom}`, signature: `mojang-${nom}` }] });
  }
}

// `pendant` : ce qui arrive pendant que Mojang réfléchit.
before(() => {
  globalThis.fetch = async adresse => {
    const faire = pendant;
    pendant = null;
    await faire?.();
    return mojang.repondre(adresse);
  };
});
after(() => { globalThis.fetch = vraiFetch; });
beforeEach(async () => {
  mock.timers.reset();
  mock.timers.enable({ apis: ['Date'], now: DEBUT });
  mojang = new FauxMojang();
  pendant = null;
  env = { BASE: base(), SITE: 'https://riseofisles.test', CLE_JEU: 'jeu' };
  for (const [compte, nom, jeton] of [[ANNE, 'Anne', 'anne'], [BOB, 'Bob', 'bob']]) {
    await env.BASE.prepare('INSERT INTO comptes VALUES (?, ?, 0, NULL, 0)').bind(compte, nom).run();
    await env.BASE.prepare("INSERT INTO sessions VALUES (?, ?, 'launcher', ?, NULL)")
      .bind(await empreinte(jeton), compte, DEBUT + 90 * 24 * HEURE).run();
  }
});

async function appel(methode, chemin, corps, entetes = {}) {
  const r = await service.fetch(new Request(SITE + chemin, { method: methode, body: corps && JSON.stringify(corps),
    headers: { ...(corps && { 'content-type': 'application/json' }), ...entetes } }), env, { waitUntil() {} });
  return { code: r.status, lu: r.status === 204 ? null : await r.json() };
}
const partie = qui => appel('POST', '/v1/moi/partie', {}, { authorization: `Bearer ${qui}` });
const prouver = (preuve, nom) => appel('POST', '/v1/preuve', { preuve, nom });
async function verifie(qui = 'anne', uuid = MORVAN) {
  const { preuve } = (await partie(qui)).lu;
  mojang.annoncer(uuid, preuve);
  assert.equal((await prouver(preuve, mojang.comptes.get(uuid))).code, 200);
  return (await partie(qui)).lu.partie;
}
const SESSION = '/yggdrasil/sessionserver/session/minecraft', PORTE = '-1a2b3c';
const rejoindre = (jeton, uuid = MORVAN, serverId = PORTE) =>
  appel('POST', `${SESSION}/join`, { accessToken: jeton, selectedProfile: court(uuid), serverId });
const entre = (nom = 'Morvan', serveur = PORTE) => appel('GET', `${SESSION}/hasJoined?username=${nom}&serverId=${serveur}`);
const lier = async (uuid, nom, qui) => {
  const { code } = (await appel('POST', '/v1/jeu/lien', { uuid, nom }, { authorization: 'Bearer jeu' })).lu;
  assert.equal((await appel('POST', '/v1/moi', { code }, { authorization: `Bearer ${qui}` })).code, 200);
};

test('sans achat confirmé par Mojang, aucun compte maison', async () => {
  assert.equal((await partie('inconnu')).code, 401);
  const { preuve, partie: rien } = (await partie('anne')).lu;
  assert.equal(rien, undefined);
  assert.equal((await prouver(preuve, 'Morvan')).code, 403, 'jamais annoncé chez Mojang');
  assert.equal((await prouver('anne', 'Morvan')).code, 404, 'une session de launcher n’est pas une preuve');
  assert.equal((await prouver(preuve, 'pas un nom')).code, 400);
  await lier(MORVAN, 'Morvan', 'anne');
  assert.ok((await partie('anne')).lu.preuve, 'un code /lier ne prouve pas un achat');
  assert.equal((await rejoindre(preuve)).code, 403, 'une preuve n’ouvre pas de partie');
  assert.deepEqual((await env.BASE.prepare('SELECT * FROM joueurs').all()).results, []);
});

test('une fois vérifié, le joueur entre avec son identifiant, son pseudo et son skin signé', async () => {
  const p = await verifie();
  assert.deepEqual([p.uuid, p.nom], [MORVAN, 'Morvan']);
  assert.equal((await entre()).code, 204, 'pas encore à la porte');
  assert.equal((await rejoindre(p.jeton)).code, 204);
  assert.deepEqual((await entre('morvan')).lu, { id: court(MORVAN), name: 'Morvan',
    properties: [{ name: 'textures', value: 'skin-Morvan', signature: 'mojang-Morvan' }] });
  assert.equal((await appel('GET', '/v1/moi', undefined, { authorization: 'Bearer anne' })).lu.capitaine.nom, 'Morvan');
  mock.timers.tick(30_000);
  assert.equal((await entre()).code, 204, 'la porte se referme après trente secondes');
});

test('personne n’entre avec le pseudo ou l’identifiant d’un autre', async () => {
  const anne = await verifie(), bob = await verifie('bob', LIA);
  assert.equal((await rejoindre(bob.jeton, MORVAN)).code, 403);
  assert.equal((await rejoindre('faux')).code, 403);
  assert.equal((await rejoindre('anne')).code, 403, 'la session du launcher n’est pas celle du jeu');
  assert.equal((await rejoindre(bob.jeton, LIA)).code, 204);
  assert.equal((await entre('Morvan')).code, 204);
  assert.equal((await entre('Lia')).lu.id, court(LIA));
  assert.equal((await rejoindre(anne.jeton, MORVAN, 'pas un serveur')).code, 403);
  // Anne se fait soutirer un code /lier : Bob y gagne un rang sur Discord, pas son compte de jeu.
  await lier(MORVAN, 'Morvan', 'bob');
  assert.ok((await partie('bob')).lu.preuve);
  assert.equal((await rejoindre(bob.jeton, MORVAN)).code, 403);
});

test('une session fermée, remplacée ou périmée n’ouvre plus la porte, même entre les deux appels', async () => {
  const vieille = await verifie(), neuve = (await partie('anne')).lu.partie;
  assert.equal((await rejoindre(vieille.jeton)).code, 403, 'la dernière partie ferme l’autre');
  assert.equal((await rejoindre(neuve.jeton)).code, 204);
  await appel('DELETE', '/v1/moi', undefined, { authorization: 'Bearer anne' });
  assert.equal((await entre()).code, 204);
  assert.equal((await rejoindre(neuve.jeton)).code, 403);
  const bob = await verifie('bob', LIA);
  mock.timers.tick(24 * HEURE);
  assert.equal((await rejoindre(bob.jeton, LIA)).code, 403);
});

test('délier ou perdre son compte Minecraft ferme la partie', async () => {
  const anne = await verifie();
  await env.BASE.prepare('UPDATE discord SET uuid = NULL WHERE compte = ?').bind(ANNE).run();
  assert.equal((await rejoindre(anne.jeton)).code, 403);
  const encore = await verifie();
  await verifie('bob', MORVAN); // le vrai propriétaire, sous un autre Discord
  assert.equal((await rejoindre(encore.jeton)).code, 403);
  assert.ok((await partie('anne')).lu.preuve);
});

test('un jeton fermé ne revient pas : délier puis relier, se le faire prendre puis le reprendre', async () => {
  const anne = await verifie();
  await delierDiscord(env.BASE, ANNE, DEBUT);
  await lier(MORVAN, 'Morvan', 'anne');
  assert.equal((await rejoindre(anne.jeton)).code, 403);
  const { jeton } = (await partie('anne')).lu.partie;
  await lier(MORVAN, 'Morvan', 'bob');
  await lier(MORVAN, 'Morvan', 'anne');
  assert.equal((await rejoindre(jeton)).code, 403);
  assert.equal((await rejoindre((await partie('anne')).lu.partie.jeton)).code, 204, 'la preuve, elle, tient toujours');
});

test('pendant que Mojang réfléchit : se déconnecter, ou perdre le compte, l’emporte', async () => {
  const anne = await verifie();
  mock.timers.tick(HEURE);
  let bob;
  pendant = async () => { bob = await verifie('bob', MORVAN); };
  await partie('anne');
  assert.equal((await rejoindre(anne.jeton)).code, 403);
  assert.equal((await rejoindre(bob.jeton)).code, 204, 'relire le skin ne rend pas le joueur à Anne');
  mock.timers.tick(HEURE);
  pendant = () => appel('DELETE', '/v1/moi', undefined, { authorization: 'Bearer bob' });
  assert.equal((await partie('bob')).code, 401);
  assert.equal((await rejoindre(bob.jeton)).code, 403);
});

test('deux parties demandées ensemble n’en laissent qu’une', async () => {
  await verifie();
  const jetons = (await Promise.all([partie('anne'), partie('anne')])).map(r => r.lu.partie.jeton);
  const codes = [];
  for (const j of jetons) codes.push((await rejoindre(j)).code);
  assert.deepEqual(codes.sort(), [204, 403]);
});

test('une preuve vaut deux heures, et le jeton du jeu n’ouvre pas le compte', async () => {
  const { jeton } = await verifie();
  assert.equal((await appel('GET', '/v1/moi', undefined, { authorization: `Bearer ${jeton}` })).code, 401);
  assert.equal((await partie(jeton)).code, 401);
  const { preuve } = (await partie('bob')).lu;
  mojang.annoncer(LIA, preuve);
  mock.timers.tick(2 * HEURE);
  assert.equal((await prouver(preuve, 'Lia')).code, 404);
});

test('une preuve sert une fois, et ne change pas un Discord déjà relié ailleurs', async () => {
  const { preuve } = (await partie('anne')).lu;
  mojang.annoncer(MORVAN, preuve);
  mojang.panne = true;
  assert.equal((await prouver(preuve, 'Morvan')).code, 503);
  mojang.panne = false;
  assert.equal((await prouver(preuve, 'Morvan')).code, 200, 'une panne de Mojang ne gâche pas la preuve');
  assert.equal((await prouver(preuve, 'Morvan')).code, 404);

  await lier(LIA, 'Lia', 'bob');
  const autre = (await partie('bob')).lu.preuve;
  mojang.annoncer(MORVAN, autre);
  const refus = await prouver(autre, 'Morvan');
  assert.equal(refus.code, 409);
  assert.match(refus.lu.erreur, /Lia/);
});

test('pseudo et skin se relisent chez Mojang, sans dépendre de lui', async () => {
  await verifie();
  const avant = mojang.appels;
  await partie('anne');
  assert.equal(mojang.appels, avant, 'pas plus d’une fois par heure');
  mock.timers.tick(HEURE);
  mojang.panne = true;
  assert.equal((await partie('anne')).lu.partie.nom, 'Morvan', 'Mojang en panne : on joue quand même');
  mojang.panne = false;
  mojang.comptes.set(MORVAN, 'Morvan2');
  assert.equal((await partie('anne')).lu.partie.nom, 'Morvan2');
  mock.timers.tick(HEURE);
  mojang.comptes.delete(MORVAN);
  assert.equal((await partie('anne')).code, 403);
});

test('un pseudo passé à un autre joueur quitte aussitôt l’ancien', async () => {
  const anne = await verifie();
  mojang.comptes.set(MORVAN, 'Ancien').set(LIA, 'Morvan');
  await verifie('bob', LIA);
  assert.equal((await rejoindre(anne.jeton)).code, 403);
  mojang.panne = true;
  assert.equal((await partie('anne')).code, 503);
  mojang.panne = false;
  assert.equal((await partie('anne')).lu.partie.nom, 'Ancien');
});

test('le serveur retrouve un absent par son pseudo ou son identifiant', async () => {
  await verifie();
  assert.deepEqual((await appel('POST', '/yggdrasil/api/profiles/minecraft', ['MORVAN', 'Lia', 3])).lu,
    [{ id: court(MORVAN), name: 'Morvan' }]);
  assert.equal((await appel('POST', '/yggdrasil/api/profiles/minecraft', { a: 1 })).code, 400);
  const lu = async (uuid, suite = '') => (await appel('GET', `${SESSION}/profile/${court(uuid)}${suite}`));
  assert.equal((await lu(MORVAN)).lu.properties[0].signature, undefined);
  assert.equal((await lu(MORVAN, '?unsigned=false')).lu.properties[0].signature, 'mojang-Morvan');
  assert.equal((await lu(LIA)).code, 204);
  assert.equal((await lu('x')).code, 404);
  for (const racine of ['/yggdrasil', '/yggdrasil/']) assert.equal((await appel('GET', racine)).lu.meta.serverName, 'Rise of Isles');
});
