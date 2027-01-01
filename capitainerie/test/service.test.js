import assert from 'node:assert/strict';
import { beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { empreinte } from '../src/outils.js';
import { base } from './d1.js';

const MORVAN = '11111111-1111-4111-8111-111111111111', LIA = '22222222-2222-4222-8222-222222222222';
const SITE = 'https://capitainerie.test';
const DEBUT = 1_798_402_292_000;
let env;

beforeEach(() => {
  mock.timers.reset();
  mock.timers.enable({ apis: ['Date'], now: DEBUT });
  env = { BASE: base(), SITE: 'https://riseofisles.test', CLE_JEU: 'jeu', CLE_PANEL: 'panel' };
});
const attendre = ms => mock.timers.tick(ms);

async function appel(methode, chemin, corps, entetes = {}) {
  const r = await service.fetch(new Request(SITE + chemin, {
    method: methode, body: corps && JSON.stringify(corps),
    headers: { ...(corps && { 'content-type': 'application/json' }), ...entetes },
  }), env, { waitUntil() {} });
  return { code: r.status, lu: r.status === 204 ? null : await r.json(), entetes: r.headers };
}
const lire = async chemin => (await appel('GET', chemin)).lu;
const SERVEUR = { version: '0.5.0', max: 20, tps: 20, navires: 2, joueurs: [{ uuid: MORVAN, nom: 'Morvan' }] };
const rapport = (reste = {}, cle = 'jeu') =>
  appel('POST', '/v1/jeu/rapport', { serveur: SERVEUR, ...reste }, { authorization: `Bearer ${cle}` });

async function panel() {
  const r = await appel('POST', '/panel/session', { cle: 'panel' }, { origin: SITE });
  assert.equal(r.code, 200);
  const cookie = r.entetes.get('set-cookie').split(';')[0];
  return (methode, chemin, corps) => appel(methode, `/panel/${chemin}`, corps, { cookie, origin: SITE });
}

test("avant tout rapport, les outils savent que le serveur n'a jamais été vu", async () => {
  assert.deepEqual(await lire('/v1/etat'), { ouvert: false, joueurs: 0, max: null, navires: null, version: null,
    vuLe: null, maintenance: false, annonce: null });
  assert.deepEqual(await lire('/v1/equipages'), { equipages: [] });
  assert.deepEqual(await lire('/v1/journal'), { evenements: [] });
});

test('un rapport ouvre le serveur, quarante-cinq secondes de silence le ferment', async () => {
  assert.equal((await rapport()).lu.complet, true);
  assert.equal((await rapport()).lu.complet, false);
  const e = await lire('/v1/etat');
  assert.deepEqual([e.ouvert, e.joueurs, e.max, e.version], [true, 1, 20, '0.5.0']);
  assert.ok(!JSON.stringify(e).includes('Morvan'), 'les noms des présents ne sont pas publics');
  attendre(45_000);
  assert.deepEqual([(await lire('/v1/etat')).ouvert, (await lire('/v1/etat')).joueurs], [false, 0]);
});

test('sans la bonne clé, rien ne s’écrit et rien ne s’ouvre', async () => {
  assert.equal((await rapport({}, 'autre')).code, 401);
  assert.equal((await appel('POST', '/v1/jeu/rapport', { serveur: SERVEUR })).code, 401);
  delete env.CLE_JEU;
  assert.equal((await rapport({}, 'undefined')).code, 401);
  assert.equal((await appel('GET', '/panel/tout')).code, 401);
  assert.equal((await appel('POST', '/panel/session', { cle: 'non' }, { origin: SITE })).code, 401);
  assert.equal((await lire('/v1/etat')).vuLe, null);
});

test('fiches, équipages et îles se relisent partout', async () => {
  await rapport({
    capitaines: [{ uuid: MORVAN, nom: 'Morvan', contratsHonores: 7, equipage: 'tenaces' },
      { uuid: LIA, nom: 'Lia', contratsHonores: 0 }, { uuid: 'faux', nom: 'Pirate' }],
    equipages: [{ id: 'tenaces', nom: 'Les Tenaces' }], iles: [{ id: 'braise', nom: 'Port-Braise', equipage: 'tenaces' }],
  });
  const fiche = await lire('/v1/capitaines/morvan');
  assert.deepEqual([fiche.nom, fiche.contratsHonores, fiche.equipageNom], ['Morvan', 7, 'Les Tenaces']);
  assert.deepEqual(await lire(`/v1/capitaines/${MORVAN}`), fiche);
  assert.equal((await appel('GET', '/v1/capitaines/Pirate')).code, 404);
  const equipage = await lire('/v1/equipages/tenaces');
  assert.deepEqual([equipage.membres.map(m => m.nom), equipage.iles.map(i => i.id)], [['Morvan'], ['braise']]);

  await rapport({ capitaines: [{ uuid: MORVAN, nom: 'Morvan2', contratsHonores: 8 }], equipages: [] });
  assert.equal((await lire(`/v1/capitaines/${MORVAN}`)).contratsHonores, 8);
  assert.equal((await appel('GET', '/v1/capitaines/Morvan')).code, 404);
  assert.deepEqual(await lire('/v1/equipages'), { equipages: [] });
  assert.equal((await lire('/v1/iles')).iles.length, 1, 'une liste absente du rapport ne change pas');
});

test('les marins de la saison se classent, une vieille saison ne compte plus', async () => {
  assert.deepEqual(await lire('/v1/marins'), { saison: null, marins: [] });
  const rang = (saison, titre, experience) => ({ saison, titre, experience, suivant: 650, passees: [] });
  const ZOE = '33333333-3333-4333-8333-333333333333', NEUF = '44444444-4444-4444-8444-444444444444';
  await rapport({ equipages: [{ id: '1', nom: 'Les Tenaces' }], capitaines: [
    { uuid: MORVAN, nom: 'Morvan', equipage: '1', rang: rang(2, 'Matelot', 99 + 1) },
    { uuid: LIA, nom: 'Lia', rang: rang(2, 'Capitaine', 2100) },
    { uuid: ZOE, nom: 'Zoe', rang: rang(1, 'Légende', 9000) }, { uuid: NEUF, nom: 'Neuf', rang: rang(2, 'Mousse', 0) }] });
  assert.deepEqual(await lire('/v1/marins'), { saison: 2, marins: [
    { uuid: LIA, nom: 'Lia', titre: 'Capitaine', experience: 2100, equipage: null, equipageNom: null },
    { uuid: MORVAN, nom: 'Morvan', titre: 'Matelot', experience: 100, equipage: '1', equipageNom: 'Les Tenaces' }] });
});

test('un événement renvoyé après une coupure ne compte qu’une fois', async () => {
  const e = (id, texte) => ({ id, quand: DEBUT, genre: 'contrat-honore', texte, joueur: MORVAN });
  await rapport({ evenements: [e('a', 'Un'), e('b', 'Deux')] });
  await rapport({ evenements: [e('b', 'Deux'), e('c', '§cTrois\n')] });
  const recent = (await lire('/v1/journal')).evenements;
  assert.deepEqual(recent.map(x => x.texte), ['Trois', 'Deux', 'Un']);
  assert.deepEqual((await lire(`/v1/journal?apres=${recent[2].n}`)).evenements.map(x => x.texte), ['Deux', 'Trois']);
});

test('un ordre est redonné jusqu’à son résultat, puis plus jamais', async () => {
  const p = await panel();
  const { lu: { id } } = await p('POST', 'ordres', { genre: 'expulser', joueur: 'Morvan', raison: 'Trop de rhum', op: true });
  const attendu = [{ joueur: 'Morvan', raison: 'Trop de rhum', id, genre: 'expulser', par: 'Panel' }];
  assert.deepEqual((await rapport()).lu.ordres, attendu);
  assert.deepEqual((await rapport()).lu.ordres, attendu);
  assert.deepEqual((await rapport({ resultats: [{ ordre: id, reussi: true, message: 'Fait' }] })).lu.ordres, []);
  const [ordre] = (await p('GET', 'tout')).lu.ordres;
  assert.deepEqual([ordre.etat, ordre.message], ['fait', 'Fait']);
});

test('une annonce oubliée ne part pas trois jours plus tard, mais reste affichée', async () => {
  const p = await panel();
  await p('POST', 'ordres', { genre: 'annonce', texte: 'Blocus ce soir' });
  attendre(600_000);
  assert.deepEqual((await rapport()).lu.ordres, []);
  assert.equal((await p('GET', 'tout')).lu.ordres[0].etat, 'oublie');
  assert.equal((await lire('/v1/etat')).annonce.texte, 'Blocus ce soir');
  await p('POST', 'ordres', { genre: 'retirer-annonce' });
  assert.equal((await lire('/v1/etat')).annonce, null);
});

test('la maintenance ferme le serveur aux yeux des outils', async () => {
  const p = await panel();
  await rapport();
  await p('POST', 'ordres', { genre: 'maintenance', actif: true });
  const e = await lire('/v1/etat');
  assert.deepEqual([e.ouvert, e.maintenance], [false, true]);
  assert.deepEqual((await rapport()).lu.ordres, [], "elle n'est pas un ordre pour le jeu");
});

test('le panel n’accepte que les ordres prévus', async () => {
  const p = await panel();
  for (const demande of [{ genre: 'op', joueur: 'Morvan' }, { genre: 'constructor' }, { genre: 'annonce', texte: ' ' },
    { genre: 'bannir', joueur: 'Morvan @a' }, { genre: 'inviter' }]) {
    assert.equal((await p('POST', 'ordres', demande)).code, 400, JSON.stringify(demande));
  }
});

test('le panel refuse une autre origine, un cookie périmé ou retouché', async () => {
  const r = await appel('POST', '/panel/session', { cle: 'panel' }, { origin: SITE });
  assert.match(r.entetes.get('set-cookie'), /HttpOnly; Secure; SameSite=Strict/);
  const cookie = r.entetes.get('set-cookie').split(';')[0];
  assert.equal((await appel('GET', '/panel/tout', undefined, { cookie })).code, 200);
  assert.equal((await appel('POST', '/panel/ordres', { genre: 'sauvegarder' }, { cookie, origin: 'https://pirate.test' })).code, 403);
  assert.equal((await appel('GET', '/panel/tout', undefined, { cookie: cookie.replace('=1', '=2') })).code, 401);
  attendre(12 * 3_600_000);
  assert.equal((await appel('GET', '/panel/tout', undefined, { cookie })).code, 401);
});

test('la recherche du panel prend le _ au pied de la lettre', async () => {
  const p = await panel();
  await rapport({ capitaines: [{ uuid: MORVAN, nom: 'a_b' }, { uuid: LIA, nom: 'aXb' }] });
  assert.deepEqual((await p('GET', 'capitaines?nom=A_')).lu.map(c => c.nom), ['a_b']);
  assert.equal((await p('GET', 'capitaines')).lu.length, 2);
  assert.equal((await p('GET', 'mesures')).lu.length, 1);
});

const lien = async (uuid = MORVAN, nom = 'Morvan') =>
  (await appel('POST', '/v1/jeu/lien', { uuid, nom }, { authorization: 'Bearer jeu' })).lu.code;

const MIEN = { authorization: 'Bearer jeton' };
async function connecte() {
  await env.BASE.prepare("INSERT INTO comptes VALUES ('800000000000000001', 'Anne', 0, NULL, 0)").run();
  await env.BASE.prepare("INSERT INTO sessions VALUES (?, '800000000000000001', 'launcher', ?, NULL)")
    .bind(await empreinte('jeton'), DEBUT + 90 * 86_400_000).run();
}
const donner = code => appel('POST', '/v1/moi', { code }, MIEN);

test('un code relie une fois, un joueur jamais vu y compris', async () => {
  await connecte();
  assert.deepEqual((await appel('GET', '/v1/moi', undefined, MIEN)).lu, { nom: 'Anne', capitaine: null, couleur: null });
  const code = await lien();
  assert.match(code, /^[A-Z2-9]{8}$/);
  assert.equal((await donner(` ${code.slice(0, 4)}-${code.slice(4).toLowerCase()}`)).lu.capitaine.nom, 'Morvan');
  assert.equal((await donner(code)).code, 404);
  assert.equal((await appel('GET', '/v1/moi', undefined, MIEN)).lu.capitaine.nom, 'Morvan');
  await appel('DELETE', '/v1/moi', undefined, MIEN);
  assert.equal((await appel('GET', '/v1/moi', undefined, MIEN)).code, 401);
});

test('un laissez-passer du launcher relie une fois, sans code', async () => {
  const passe = (entetes = MIEN) => appel('POST', '/v1/moi/passe', {}, entetes);
  const presenter = (p, qui = { uuid: MORVAN, nom: 'Morvan' }, cle = 'jeu') =>
    appel('POST', '/v1/jeu/passe', { ...qui, passe: p }, { authorization: `Bearer ${cle}` });
  assert.equal((await passe()).code, 401);
  await connecte();
  const ancien = (await passe()).lu.passe, bon = (await passe()).lu.passe;
  assert.equal((await presenter(ancien)).code, 404, 'le dernier demandé annule les autres');
  assert.equal((await presenter(bon, undefined, 'autre')).code, 401);
  assert.equal((await presenter(bon, { uuid: 'x', nom: 'Morvan' })).code, 400);
  assert.equal((await presenter('jeton')).code, 404, 'une session n’est pas un laissez-passer');
  assert.equal((await appel('GET', '/v1/moi', undefined, { authorization: `Bearer ${bon}` })).code, 401);
  assert.deepEqual((await presenter(bon)).lu, { compte: 'Anne' });
  assert.equal((await presenter(bon)).code, 404);
  assert.equal((await appel('GET', '/v1/moi', undefined, MIEN)).lu.capitaine.nom, 'Morvan');
  assert.equal((await passe()).lu.passe, null, 'déjà relié : plus rien ne change tout seul');
});

test('un laissez-passer vaut deux heures', async () => {
  await connecte();
  const { passe } = (await appel('POST', '/v1/moi/passe', {}, MIEN)).lu;
  attendre(2 * 3_600_000);
  assert.equal((await appel('POST', '/v1/jeu/passe', { uuid: MORVAN, nom: 'Morvan', passe }, { authorization: 'Bearer jeu' })).code, 404);
});

test('un code périmé ou remplacé ne vaut plus rien', async () => {
  await connecte();
  const ancien = await lien(), nouveau = await lien();
  assert.equal((await donner(ancien)).code, 404);
  attendre(600_000);
  assert.equal((await donner(nouveau)).code, 404);
});

test('une demande mal formée est refusée avec une phrase, pas une panne', async () => {
  const cle = { authorization: 'Bearer jeu', 'content-type': 'application/json' };
  for (const [body, code] of [['{', 400], ['null', 400], ['[]', 400], ['{}', 400],
    [JSON.stringify({ serveur: SERVEUR, iles: 'x' }), 400], [`"${'a'.repeat(1_000_001)}"`, 413]]) {
    const r = await service.fetch(new Request(`${SITE}/v1/jeu/rapport`, { method: 'POST', body, headers: cle }), env, {});
    assert.equal(r.status, code, body.slice(0, 30));
    assert.ok((await r.json()).erreur);
  }
  assert.equal((await appel('GET', '/v1/rien')).code, 404);
  assert.equal((await appel('OPTIONS', '/v1/moi')).code, 204);
});

test('le dossier n’est lu que par l’équipe, et un signalement se règle une fois', async () => {
  const vu = { id: 'd1', quand: DEBUT, genre: 'signaler', joueur: MORVAN, nom: 'Morvan', par: 'Lia', raison: 'Il vole', lieu: 'overworld 1 2 3' };
  await rapport({ dossier: [vu, { ...vu, id: 'd2', genre: 'muet', par: 'Anne', fin: DEBUT + 60_000 },
    { ...vu, id: 'd3', genre: 'autre' }, { ...vu, id: 'd4', nom: '@a' }] });
  await rapport({ dossier: [vu] });
  assert.ok(!JSON.stringify([await lire('/v1/journal'), await lire('/v1/capitaines/Morvan')]).includes('vole'));
  assert.equal((await appel('GET', '/panel/dossier')).code, 401);

  const p = await panel(), { lu: { signalements } } = await p('GET', 'tout');
  assert.deepEqual(signalements.map(d => [d.nom, d.par, d.raison]), [['Morvan', 'Lia', 'Il vole']]);
  assert.deepEqual((await p('GET', 'dossier?nom=morvan')).lu.map(d => d.genre), ['muet', 'signaler']);
  assert.deepEqual((await p('GET', 'dossier?nom=Mor')).lu, []);
  const { n } = signalements[0];
  assert.deepEqual([(await p('POST', 'ordres', { genre: 'regler', n })).code, (await p('POST', 'ordres', { genre: 'regler', n })).code], [200, 409]);
  assert.deepEqual((await p('GET', 'tout')).lu.signalements, []);
  assert.equal((await p('GET', 'dossier?nom=Morvan')).lu[1].regle, 'Clé de secours');
  assert.deepEqual((await rapport()).lu.ordres.map(o => [o.genre, o.signalement]), [['regler', 'd1']], 'le jeu le ferme aussi');
});

test('ce que l’équipe fait en jeu entre au registre, une fois', async () => {
  await rapport({ dossier: [{ id: 'd1', quand: DEBUT, genre: 'signaler', joueur: MORVAN, nom: 'Morvan', par: 'Lia' }] });
  const fait = { quand: DEBUT, par: 'Anne' };
  const actions = [{ ...fait, id: 'a1', genre: 'muet', joueur: 'Morvan', duree: '1h', raison: 'Insultes' },
    { ...fait, id: 'a2', genre: 'regler', joueur: 'Morvan', signalement: 'd1' },
    { ...fait, id: 'a3', genre: 'op', joueur: 'Anne' }, { ...fait, id: 'a4', genre: 'aller', joueur: '@a' }];
  await rapport({ actions });
  assert.deepEqual((await rapport({ actions })).lu.ordres, [], 'déjà fait : rien à renvoyer au jeu');
  const p = await panel(), { lu: { ordres, signalements } } = await p('GET', 'tout');
  assert.deepEqual(ordres.map(o => [o.genre, o.par, o.etat, o.details]), [['aller', 'Anne', 'fait', {}],
    ['regler', 'Anne', 'fait', { joueur: 'Morvan' }], ['muet', 'Anne', 'fait', { joueur: 'Morvan', duree: '1h', raison: 'Insultes' }]]);
  assert.deepEqual(signalements, []);
  assert.equal((await p('GET', 'dossier?nom=Morvan')).lu[0].regle, 'Anne');
});

test('une annonce faite en jeu s’affiche partout, et une fois retirée ne revient pas', async () => {
  const actions = [{ id: 'a1', quand: DEBUT, genre: 'annonce', par: 'Anne', texte: 'Blocus ce soir' }];
  await rapport({ actions });
  assert.equal((await lire('/v1/etat')).annonce.texte, 'Blocus ce soir');
  await (await panel())('POST', 'ordres', { genre: 'retirer-annonce' });
  await rapport({ actions });
  assert.equal((await lire('/v1/etat')).annonce, null);
  assert.equal((await env.BASE.prepare("SELECT count(*) AS n FROM evenements WHERE genre = 'annonce'").first()).n, 1, 'Discord la dit une fois');
  attendre(700_000);
  await rapport({ actions: [{ ...actions[0], id: 'a2', texte: 'Trop vieille' }] });
  assert.equal((await lire('/v1/etat')).annonce, null);
});

test('supprimer une annonce la retire partout, et un rapport renvoyé ne la ramène pas', async () => {
  const p = await panel(), annonces = async () => (await p('GET', 'tout')).lu.annonces.map(a => a.texte);
  const actions = [{ id: 'a1', quand: DEBUT, genre: 'annonce', par: 'Anne', texte: 'Dite en jeu' }];
  await rapport({ actions });
  attendre(1000);
  await p('POST', 'ordres', { genre: 'annonce', texte: 'Blocus ce soir' });
  const [blocus, dite] = (await p('GET', 'tout')).lu.annonces;
  const supprimer = n => p('POST', 'ordres', { genre: 'supprimer-annonce', n });
  await supprimer(dite.n);
  assert.equal((await lire('/v1/etat')).annonce.texte, 'Blocus ce soir', 'celle qui est affichée reste');
  await supprimer(blocus.n);
  assert.equal((await lire('/v1/etat')).annonce, null);
  assert.deepEqual((await rapport({ actions })).lu.ordres, [], 'le jeu ne la dira plus');
  assert.deepEqual(await annonces(), []);
  assert.equal((await lire('/v1/etat')).annonce, null);
  assert.equal((await supprimer(blocus.n)).code, 409);
  for (const n of [undefined, 'x', 999]) assert.equal((await supprimer(n)).code, 409);
  assert.deepEqual((await p('GET', 'tout')).lu.ordres[0].details, { texte: 'Blocus ce soir' }, 'le registre garde qui a supprimé quoi');
});

test('la couleur choisie dans le launcher suit le compte, sans ouvrir la porte à une autre valeur', async () => {
  const dire = (couleur, entetes = MIEN) => appel('POST', '/v1/moi/couleur', { couleur }, entetes);
  assert.equal((await dire('rhum')).code, 401);
  await connecte();
  assert.deepEqual((await dire('rhum')).lu, { couleur: 'rhum' });
  await dire('vert');
  assert.equal((await appel('GET', '/v1/moi', undefined, MIEN)).lu.couleur, 'vert');
  for (const faute of ['mauve', null, 'RHUM', ['vert']]) assert.equal((await dire(faute)).code, 400);
  assert.equal((await (await panel())('POST', 'couleur', { couleur: 'rhum' })).code, 409, 'la clé de secours n’a pas de compte');
});

test('rendre muet demande une durée connue, avertir une raison', async () => {
  const p = await panel();
  for (const demande of [{ genre: 'muet', joueur: 'Morvan' }, { genre: 'muet', joueur: 'Morvan', duree: '1h; op' },
    { genre: 'avertir', joueur: 'Morvan', raison: ' ' }]) {
    assert.equal((await p('POST', 'ordres', demande)).code, 400, JSON.stringify(demande));
  }
  const { lu: { id } } = await p('POST', 'ordres', { genre: 'muet', joueur: 'Morvan', duree: '7j', raison: 'Insultes' });
  assert.deepEqual((await rapport()).lu.ordres, [{ joueur: 'Morvan', raison: 'Insultes', duree: '7j', id, genre: 'muet', par: 'Panel' }]);
});
