import assert from 'node:assert/strict';
import { after, before, beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { base } from './d1.js';

const MORVAN = '11111111-1111-4111-8111-111111111111', LIA = '22222222-2222-4222-8222-222222222222';
const SITE = 'https://capitainerie.test', DEBUT = 1_798_402_292_000;
const GUILDE = '900000000000000001', ANNE = '800000000000000001', BOB = '800000000000000002';
const hexa = o => Buffer.from(o).toString('hex');
const vraiFetch = globalThis.fetch;
let env, faux, cles, cookie, taches;

/** Un Discord de poche : il garde ce qu'on lui crée, et tombe en panne sur commande. */
class FauxDiscord {
  guildes = []; roles = []; salons = []; messages = []; membres = new Map(); commandes = [];
  appels = []; panne = null; avatar = null; suivant = 1;
  id() { return String(700000000000000000n + BigInt(this.suivant++)); }
  async repondre(methode, chemin, corps) {
    this.appels.push(`${methode} ${chemin}`);
    if (this.panne) return [this.panne, { message: 'panne' }];
    const [a, b, c, d, e, f] = chemin.split('/').slice(1), quoi = `${methode} ${a}/${a === 'users' ? c ?? '' : c}`;
    if (chemin === '/applications/@me') {
      if (methode === 'PATCH') {
        // Comme le vrai : une bonne et une mauvaise signature avant d'accepter l'adresse.
        assert.equal((await envoyer({ type: 1 })).code, 200);
        assert.equal((await envoyer({ type: 1 }, { fausse: true })).code, 401);
      }
      return [200, { id: '600000000000000001', verify_key: cles.publique }];
    }
    if (chemin === '/users/@me/guilds') return [200, this.guildes];
    if (chemin === '/users/@me') { if (corps) this.avatar = corps.avatar; return [200, { avatar: this.avatar }]; }
    if (a === 'applications') { this.commandes = corps; return [200, corps]; }
    if (quoi === 'GET guilds/roles') return [200, this.roles];
    if (quoi === 'GET guilds/channels') return [200, this.salons];
    if (quoi === 'POST guilds/roles') { this.roles.push({ id: this.id(), managed: false, ...corps }); return [200, this.roles.at(-1)]; }
    if (quoi === 'POST guilds/channels') { this.salons.push({ id: this.id(), ...corps }); return [200, this.salons.at(-1)]; }
    if (a === 'guilds' && c === 'members') {
      const portes = this.membres.get(d);
      if (!portes) return [404, { message: 'Unknown Member' }];
      assert.equal(e, 'roles');
      const { name } = this.roles.find(r => r.id === f);
      if (methode === 'PUT') portes.add(name); else portes.delete(name);
      return [204, null];
    }
    if (quoi === 'POST channels/messages') {
      const salon = this.salons.find(s => s.id === b);
      if (!salon) return [404, { message: 'Unknown Channel' }];
      if (!corps.nonce || !this.messages.some(m => m.nonce === corps.nonce)) this.messages.push({ salon: salon.name, ...corps });
      return [200, {}];
    }
    throw new Error(`Appel imprévu : ${methode} ${chemin}`);
  }
  dans(salon) { return this.messages.filter(m => m.salon === salon).map(textes); }
}

const morceaux = m => m.components.flatMap(c => c.components);
const textes = m => morceaux(m).filter(c => c.type === 10).map(c => c.content).join('\n');
const boutons = m => morceaux(m).filter(c => c.type === 1).flatMap(c => c.components);

before(async () => {
  const paire = await crypto.subtle.generateKey('Ed25519', true, ['sign', 'verify']);
  cles = { ...paire, publique: hexa(await crypto.subtle.exportKey('raw', paire.publicKey)) };
  globalThis.fetch = async (url, { method, body, headers }) => {
    assert.ok(url.startsWith('https://discord.com/api/v10/'), url);
    assert.equal(headers.authorization, 'Bot jeton');
    assert.match(headers['user-agent'], /^DiscordBot \(/);
    const [code, lu] = await faux.repondre(method, url.slice(27), body && JSON.parse(body));
    return new Response(lu && JSON.stringify(lu), { status: code });
  };
});
after(() => { globalThis.fetch = vraiFetch; });

beforeEach(async () => {
  mock.timers.reset();
  mock.timers.enable({ apis: ['Date'], now: DEBUT });
  mock.method(console, 'error', () => {});
  faux = new FauxDiscord();
  faux.membres.set(ANNE, new Set()).set(BOB, new Set());
  env = { BASE: base(), CLE_JEU: 'jeu', CLE_PANEL: 'panel', DISCORD_JETON: 'jeton',
    ASSETS: { fetch: async () => new Response(new Uint8Array([1, 2, 3])) } };
  cookie = (await appel('POST', '/panel/session', { cle: 'panel' }, { origin: SITE })).entetes.get('set-cookie').split(';')[0];
});

async function appel(methode, chemin, corps, entetes = {}) {
  taches = [];
  const r = await service.fetch(new Request(SITE + chemin, { method: methode, body: corps && JSON.stringify(corps),
    headers: { ...(corps && { 'content-type': 'application/json' }), ...entetes } }), env, { waitUntil: p => taches.push(p) });
  const rendu = { code: r.status, lu: await r.json(), entetes: r.headers };
  await Promise.all(taches);
  return rendu;
}
const panel = (methode, chemin, corps) => appel(methode, `/panel/${chemin}`, corps, { cookie, origin: SITE });
const rapport = reste => appel('POST', '/v1/jeu/rapport',
  { serveur: { version: '0.7.0', max: 20, tps: 20, navires: 2, joueurs: [] }, ...reste }, { authorization: 'Bearer jeu' });
let numero = 0;
const evenement = (genre, texte, reste) => ({ id: `e${numero++}`, quand: DEBUT, genre, texte, ...reste });

async function envoyer(interaction, { fausse = false } = {}) {
  const corps = JSON.stringify(interaction), quand = '1798402292';
  const signature = await crypto.subtle.sign('Ed25519', cles.privateKey, Buffer.from(quand + corps + (fausse ? ' ' : '')));
  const suites = [];
  const r = await service.fetch(new Request(`${SITE}/discord`, { method: 'POST', body: corps,
    headers: { 'x-signature-ed25519': hexa(signature), 'x-signature-timestamp': quand } }), env, { waitUntil: p => suites.push(p) });
  const rendu = { code: r.status, lu: await r.json() };
  await Promise.all(suites);
  return rendu;
}
const agir = async (type, data, compte = ANNE, guild_id = GUILDE) =>
  (await envoyer({ type, data, guild_id, member: { user: { id: compte } } })).lu;
const taper = (name, option, compte) =>
  agir(2, { name, ...(option && { options: [{ name: 'x', value: option }] }) }, compte);

const code = async (uuid = MORVAN, nom = 'Morvan') =>
  (await appel('POST', '/v1/jeu/lien', { uuid, nom }, { authorization: 'Bearer jeu' })).lu.code;

async function brancher() {
  faux.guildes = [{ id: GUILDE, name: 'Rise of Isles' }];
  assert.deepEqual((await panel('POST', 'discord', {})).lu, { branche: 'Rise of Isles' });
}

test("sans jeton, rien ne part et le panel dit ce qui manque", async () => {
  delete env.DISCORD_JETON;
  const r = await panel('POST', 'discord', {});
  assert.deepEqual([r.code, /DISCORD_JETON/.test(r.lu.erreur)], [409, true]);
  await rapport({ evenements: [evenement('naufrage', 'Un navire a sombré.')] });
  assert.deepEqual(faux.appels, []);
});

test('brancher : une invitation d’abord, puis tout se crée, une seule fois', async () => {
  const { lu } = await panel('POST', 'discord', {});
  assert.match(lu.invitation, /client_id=600000000000000001&scope=bot\+applications\.commands&permissions=268487696$/);
  await brancher();
  assert.deepEqual(faux.roles.map(r => [r.name, r.permissions]), [['Marin', '0'], ['Capitaine', '0'], ['Roi des mers', '0']]);
  assert.deepEqual(faux.salons.map(s => s.name), ['Rise of Isles', 'embarquer', 'annonces', 'gazette']);
  assert.equal(faux.commandes.length, 6);
  assert.match(faux.avatar, /^data:image\/png;base64,AQID$/);
  assert.deepEqual(faux.messages.map(m => m.salon), ['embarquer']);
  await brancher();
  assert.deepEqual([faux.roles.length, faux.salons.length, faux.messages.length], [3, 4, 1]);
  assert.equal((await panel('GET', 'tout')).lu.discord.serveur, 'Rise of Isles');
});

test('un rôle du même nom qui donne des droits n’est jamais distribué', async () => {
  faux.roles = [{ id: '1', name: 'Capitaine', permissions: '8', managed: false }];
  await brancher();
  assert.equal(faux.roles.filter(r => r.name === 'Capitaine').length, 2);
  await taper('lier', await code());
  await rapport({ capitaines: [{ uuid: MORVAN, nom: 'Morvan', equipage: '1', role: 'capitaine' }] });
  assert.ok(!faux.appels.some(a => a.endsWith('/roles/1')));
});

test('la gazette raconte chaque nouvelle une fois, sans les contrats ni le passé', async () => {
  await rapport({ evenements: [evenement('naufrage', 'Avant le branchement.')] });
  await brancher();
  const prise = evenement('ile-prise', 'Anse aux Cendres prise par **Les** <@1>.');
  await rapport({ evenements: [evenement('contrat-honore', 'Un contrat.'), prise] });
  await rapport({ evenements: [prise] });
  const [seule, ...reste] = faux.dans('gazette');
  assert.deepEqual(reste, []);
  assert.match(seule, /^## Île prise\nAnse aux Cendres prise par \\\*\\\*Les\\\*\\\* \\<\\@1\\>\.$/);
  assert.deepEqual(faux.messages.at(-1).allowed_mentions, { parse: [] });
});

test('Discord en panne : le jeu ne le voit pas, et la nouvelle part au retour', async () => {
  await brancher();
  faux.panne = 503;
  assert.equal((await rapport({ evenements: [evenement('naufrage', 'Un'), evenement('naufrage', 'Deux')] })).code, 200);
  assert.match((await panel('GET', 'tout')).lu.discord.souci, /503/);
  faux.panne = null;
  await rapport();
  assert.equal(faux.dans('gazette').length, 2);
  assert.equal((await panel('GET', 'tout')).lu.discord.souci, null);
});

test('un salon supprimé se signale sans bloquer les autres', async () => {
  await brancher();
  faux.salons = faux.salons.filter(s => s.name !== 'gazette');
  await rapport({ evenements: [evenement('naufrage', 'Perdue')] });
  assert.match((await panel('GET', 'tout')).lu.discord.souci, /Unknown Channel/);
  await panel('POST', 'ordres', { genre: 'annonce', texte: 'Ce soir' });
  assert.equal(faux.dans('annonces').length, 1);
  await brancher();
  await rapport({ evenements: [evenement('naufrage', 'Recréé')] });
  assert.equal(faux.dans('gazette').length, 1);
});

test('« J’en suis » compte par équipage, se retire, et ferme à l’heure dite', async () => {
  await brancher();
  await rapport({ capitaines: [{ uuid: MORVAN, nom: 'Morvan', equipage: '1' }], equipages: [{ id: '1', nom: 'Les Tenaces' }] });
  await taper('lier', await code());
  await panel('POST', 'ordres', { genre: 'annonce', texte: 'Blocus ce soir', rendezvous: DEBUT + 3_600_000 });
  const affiche = faux.messages.at(-1), [{ custom_id }] = boutons(affiche);
  assert.match(textes(affiche), /Inscrits : 0/);
  assert.match(textes((await agir(3, { custom_id })).data), /Inscrits : 1\*\*\nLes Tenaces : 1/);
  const deux = await agir(3, { custom_id }, BOB);
  assert.equal(deux.type, 7);
  assert.match(textes(deux.data), /Inscrits : 2\*\*\nLes Tenaces : 1\nSans équipage : 1/);
  assert.match(textes((await agir(3, { custom_id })).data), /Inscrits : 1\*\*\nSans équipage : 1/);
  mock.timers.tick(3_600_000);
  const trop = (await agir(3, { custom_id })).data;
  assert.deepEqual([/Inscrits : 1/.test(textes(trop)), boutons(trop)], [true, []]);
  assert.deepEqual((await appel('GET', '/v1/journal')).lu.evenements, [], 'une annonce n’est pas dans le journal');
  assert.equal((await panel('POST', 'ordres', { genre: 'annonce', texte: 'Hier', rendezvous: DEBUT })).code, 400);
});

test('une bataille annoncée par le jeu devient un rendez-vous', async () => {
  await brancher();
  await rapport({ evenements: [evenement('bataille', 'Bataille ce soir.', { rendezvous: DEBUT + 60_000 }),
    evenement('bataille', 'Elle commence.')] });
  assert.equal(boutons(faux.messages.find(m => m.salon === 'annonces')).length, 1);
  assert.equal(faux.dans('gazette').length, 1);
});

test('les rôles suivent le rang, la couronne et la liaison', async () => {
  await brancher();
  const porte = compte => [...faux.membres.get(compte)].sort();
  const bouton = await agir(3, { custom_id: 'lier' });
  assert.equal(bouton.type, 9);
  await agir(5, { custom_id: 'lier', components: [{ type: 18, component: { custom_id: 'code', value: await code() } }] });
  assert.deepEqual(porte(ANNE), ['Marin']);
  const chef = { uuid: MORVAN, nom: 'Morvan', equipage: '1', role: 'capitaine' };
  await rapport({ capitaines: [chef] });
  assert.deepEqual(porte(ANNE), ['Capitaine', 'Marin']);
  await rapport({ evenements: [evenement('couronne', 'Un roi.', { equipage: '1' })] });
  assert.deepEqual(porte(ANNE), ['Capitaine', 'Marin', 'Roi des mers']);
  const avant = faux.appels.length;
  await rapport({ capitaines: [{ ...chef, contratsHonores: 3 }] });
  assert.equal(faux.appels.length, avant, 'même rang, aucun appel');
  await rapport({ evenements: [evenement('couronne', 'Un autre.', { equipage: '2' })] });
  assert.deepEqual(porte(ANNE), ['Capitaine', 'Marin']);
  // Le même joueur se relie depuis un autre compte Discord : le premier perd tout.
  await taper('lier', await code(), BOB);
  assert.deepEqual([porte(ANNE), porte(BOB)], [[], ['Capitaine', 'Marin']]);
  await taper('delier', null, BOB);
  assert.deepEqual(porte(BOB), []);
  assert.match(textes((await taper('capitaine', null, BOB)).data), /pas relié/);
});

test('un membre parti ne bloque pas les rôles des autres', async () => {
  await brancher();
  faux.membres.delete(ANNE);
  await taper('lier', await code());
  await taper('lier', await code(LIA, 'Lia'), BOB);
  assert.deepEqual([...faux.membres.get(BOB)], ['Marin']);
});

test('les commandes disent ce que sait la capitainerie', async () => {
  await brancher();
  assert.match(textes((await taper('serveur')).data), /fermé\nPas encore pris la mer/);
  assert.match(textes((await taper('iles')).data), /Aucune île/);
  await rapport({
    capitaines: [{ uuid: MORVAN, nom: 'Mor_van', contratsHonores: 7, equipage: '1', role: 'capitaine',
      contrat: { titre: 'Courrier', livre: 2, quantite: 5 } }],
    equipages: [{ id: '1', nom: 'Les Éveillés', chef: MORVAN, membres: 1 }],
    iles: [{ id: 'a', nom: 'Anse', equipage: '1', conteste: true }, { id: 'b', nom: 'Brume', equipage: null }],
  });
  assert.match(textes((await taper('serveur')).data), /ouvert\n\*\*0\*\* en mer, 20 places/);
  const fiche = textes((await taper('capitaine', 'mor_van')).data);
  assert.match(fiche, /Mor\\_van\nCapitaine, Les Éveillés\nContrats honorés : \*\*7\*\*\nEn cours : Courrier, 2 sur 5/);
  assert.match(textes((await taper('equipage', 'les eveilles')).data), /Îles : Anse\n\n\*\*Mor\\_van\*\*, capitaine/);
  assert.match(textes((await taper('iles')).data), /\*\*Les Éveillés\*\*, 1\nAnse ⚔️\n\*\*Libres\*\*, 1\nBrume/);
  const choix = await agir(4, { name: 'equipage', options: [{ value: 'éveil' }] });
  assert.deepEqual(choix, { type: 8, data: { choices: [{ name: 'Les Éveillés', value: '1' }] } });
});

test('une signature fausse, un autre serveur ou une commande inconnue n’obtiennent rien', async () => {
  await brancher();
  const i = { type: 2, guild_id: GUILDE, data: { name: 'serveur' }, member: { user: { id: ANNE } } };
  assert.equal((await envoyer(i, { fausse: true })).code, 401);
  assert.equal((await appel('POST', '/discord', i)).code, 401);
  for (const refus of [await agir(2, { name: 'serveur' }, ANNE, '1'), await taper('constructor'),
    await taper('lier', 'FAUXCODE'), await agir(3, { custom_id: 'suis:99' })]) {
    assert.deepEqual([refus.type, refus.data.flags & 64], [4, 64]);
  }
});
