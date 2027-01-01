import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { after, before, beforeEach, mock, test } from 'node:test';
import service from '../src/index.js';
import { base } from './d1.js';

const MORVAN = '11111111-1111-4111-8111-111111111111', LIA = '22222222-2222-4222-8222-222222222222';
const SITE = 'https://capitainerie.test', DEBUT = 1_798_402_292_000;
const GUILDE = '900000000000000001', ANNE = '800000000000000001', BOB = '800000000000000002', PATRON = '800000000000000009';
const OUVERTURE = 'https://riseofisles.test';
const hexa = o => Buffer.from(o).toString('hex');
const vraiFetch = globalThis.fetch;
let env, faux, cles, cookie, taches;

/** Un Discord de poche : il garde ce qu'on lui crée, et tombe en panne sur commande. */
class FauxDiscord {
  guildes = []; roles = []; salons = []; messages = []; membres = new Map(); commandes = [];
  personnes = new Map(); defis = new Map(); adresses = [];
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
      return [200, { id: '600000000000000001', verify_key: cles.publique, redirect_uris: this.adresses }];
    }
    if (chemin === '/users/@me/guilds') return [200, this.guildes];
    if (chemin === '/users/@me') { if (corps) this.avatar = corps.avatar; return [200, { avatar: this.avatar }]; }
    if (a === 'applications') { this.commandes = corps; return [200, corps]; }
    if (quoi === 'GET guilds/undefined') return [200, { owner_id: PATRON }];
    if (quoi === 'GET guilds/members') {
      const portes = this.membres.get(d);
      return portes ? [200, { roles: this.roles.filter(r => portes.has(r.name)).map(r => r.id) }] : [404, { message: 'Unknown Member' }];
    }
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
      let recu = corps.nonce && this.messages.find(m => m.nonce === corps.nonce);
      if (!recu) this.messages.push(recu = { id: this.id(), salon: salon.name, ...corps });
      return [200, { id: recu.id }];
    }
    if (quoi.startsWith('GET channels/messages')) return [200, this.messages.filter(m => m.salon === this.salons.find(s => s.id === b)?.name)];
    if (quoi === 'DELETE channels/messages') {
      const avant = this.messages.length;
      this.messages = this.messages.filter(m => m.id !== d);
      return this.messages.length < avant ? [204, null] : [404, { message: 'Unknown Message' }];
    }
    throw new Error(`Appel imprévu : ${methode} ${chemin}`);
  }
  /** La connexion : le code vaut une fois, pour qui connaît le secret du défi. */
  async connecter(chemin, entetes, corps) {
    if (this.panne) return [this.panne, {}];
    if (chemin === '/users/@me') return [200, this.personnes.get(entetes.authorization.replace('Bearer acces-', ''))];
    assert.equal(chemin, '/oauth2/token');
    const q = new URLSearchParams(corps), compte = q.get('code').slice(5), defi = this.defis.get(compte);
    this.defis.delete(compte);
    const bon = createHash('sha256').update(q.get('code_verifier')).digest('base64url') === defi;
    assert.deepEqual([q.get('redirect_uri'), q.get('client_secret')], [`${SITE}/retour`, null]);
    return bon ? [200, { access_token: `acces-${compte}` }] : [400, { error: 'invalid_grant' }];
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
    assert.match(headers['user-agent'], /^DiscordBot \(/);
    const chemin = url.slice(27);
    const [code, lu] = headers.authorization === 'Bot jeton' ? await faux.repondre(method, chemin, body && JSON.parse(body))
      : await faux.connecter(chemin, headers, body);
    return new Response(lu && JSON.stringify(lu), { status: code });
  };
});
after(() => { globalThis.fetch = vraiFetch; });

beforeEach(async () => {
  mock.timers.reset();
  mock.timers.enable({ apis: ['Date'], now: DEBUT });
  mock.method(console, 'error', () => {});
  faux = new FauxDiscord();
  faux.membres.set(ANNE, new Set()).set(BOB, new Set()).set(PATRON, new Set());
  for (const [id, nom] of [[ANNE, 'Anne'], [BOB, 'Bob'], [PATRON, 'Patron']]) {
    faux.personnes.set(id, { id, username: nom.toLowerCase(), global_name: nom, mfa_enabled: true });
  }
  env = { BASE: base(), SITE: OUVERTURE, CLE_JEU: 'jeu', CLE_PANEL: 'panel', DISCORD_JETON: 'jeton',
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
  assert.equal((await panel('POST', 'discord', {})).lu.branche, 'Rise of Isles');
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
  assert.deepEqual(faux.roles.map(r => [r.name, r.permissions]), 
    [['Marin', '0'], ['Capitaine', '0'], ['Roi des mers', '0'], ['Admin', '0'], ['Modérateur', '0']]);
  assert.deepEqual(faux.salons.map(s => s.name), ['Rise of Isles', 'embarquer', 'annonces', 'gazette', 'moderation']);
  assert.equal(faux.commandes.length, 6);
  assert.match(faux.avatar, /^data:image\/png;base64,AQID$/);
  assert.deepEqual(faux.messages.map(m => m.salon), ['embarquer']);
  await brancher();
  assert.deepEqual([faux.roles.length, faux.salons.length, faux.messages.length], [5, 5, 1]);
  assert.equal((await panel('GET', 'tout')).lu.discord.serveur, 'Rise of Isles');
});

test('le salon de l’équipe : caché aux autres, chaque ligne du dossier une fois', async () => {
  faux.salons = [{ id: '77', type: 0, name: 'moderation' }];
  await brancher();
  const salon = faux.salons.find(s => s.name === 'moderation' && s.id !== '77');
  assert.deepEqual(salon.permission_overwrites[0], { id: GUILDE, type: 0, allow: '0', deny: '1024' });
  assert.equal(salon.permission_overwrites.length, 4, 'tous, admin, modérateur et le bot');
  const vu = { id: 'd1', quand: DEBUT, genre: 'signaler', joueur: MORVAN, nom: 'Morvan', par: 'Bob', raison: '@everyone [il](triche)', lieu: 'overworld 1 2 3' };
  await rapport({ dossier: [vu, { ...vu, id: 'd0', quand: DEBUT - 2 * 86_400_000 }] });
  await rapport({ dossier: [vu] });
  const [dit, ...reste] = faux.dans('moderation');
  assert.deepEqual([reste.length, /Morvan signalé/.test(dit), /\\@everyone \\\[il\\\]/.test(dit)], [0, true, true]);
  assert.deepEqual(faux.dans('gazette'), []);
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

test('une annonce supprimée quitte Discord, même après une panne ou si son numéro manque', async () => {
  await brancher();
  const annoncer = (texte, reste) => panel('POST', 'ordres', { genre: 'annonce', texte, ...reste });
  const annonces = async () => (await panel('GET', 'tout')).lu.annonces;
  await annoncer('Un test [1]', { rendezvous: DEBUT + 3_600_000 }); await annoncer('Un test'); await annoncer('À garder');
  const [, deux, un] = await annonces();
  const [{ custom_id }] = boutons(faux.messages.find(m => m.salon === 'annonces'));
  await env.BASE.prepare('UPDATE evenements SET message = NULL').run(); // annoncées avant la mise à jour
  assert.equal((await panel('POST', 'ordres', { genre: 'supprimer-annonce', n: deux.n })).code, 200);
  assert.equal(faux.dans('annonces').length, 2);
  assert.ok(!faux.dans('annonces').some(t => t.endsWith('Un test')), 'la bonne, pas celle qui commence pareil');
  faux.panne = 503;
  assert.equal((await panel('POST', 'ordres', { genre: 'supprimer-annonce', n: un.n })).code, 200);
  assert.deepEqual((await annonces()).map(a => a.texte), ['À garder']);
  assert.equal(faux.dans('annonces').length, 2);
  faux.panne = null;
  await rapport();
  assert.equal(faux.dans('annonces').length, 1);
  assert.match(textes((await agir(3, { custom_id })).data), /n'existe plus/);
  const avant = faux.appels.length;
  await rapport();
  assert.equal(faux.appels.slice(avant).filter(a => a.includes('/messages')).length, 0, 'rien à refaire');
  // Supprimée à la main sur Discord, puis au panel.
  const [trois] = await annonces();
  faux.messages = [];
  await panel('POST', 'ordres', { genre: 'supprimer-annonce', n: trois.n });
  assert.equal((await env.BASE.prepare("SELECT count(*) AS n FROM evenements WHERE effacer = 2 AND texte = ''").first()).n, 3);
  assert.equal((await panel('GET', 'tout')).lu.discord.souci, null);
});

test('une annonce supprimée avant de partir ne part pas, et rattrapée en plein départ elle repart', async () => {
  await brancher();
  faux.panne = 503;
  await panel('POST', 'ordres', { genre: 'annonce', texte: 'Trop tôt' });
  const [a] = (await panel('GET', 'tout')).lu.annonces;
  await panel('POST', 'ordres', { genre: 'supprimer-annonce', n: a.n });
  faux.panne = null;
  await rapport();
  assert.equal(faux.dans('annonces').length, 0);
  const vrai = faux.repondre.bind(faux);
  faux.repondre = async (...x) => {
    const r = await vrai(...x);
    if (x[0] === 'POST' && x[1].endsWith('/messages')) await env.BASE.prepare('UPDATE evenements SET effacer = 2').run();
    return r;
  };
  await panel('POST', 'ordres', { genre: 'annonce', texte: 'Pendant' });
  assert.equal(faux.dans('annonces').length, 0);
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
      rang: { saison: 1, titre: 'Gabier', experience: 320, suivant: 650, passees: [] },
      contrat: { titre: 'Courrier', livre: 2, quantite: 5 } }],
    equipages: [{ id: '1', nom: 'Les Éveillés', chef: MORVAN, membres: 1 }],
    iles: [{ id: 'a', nom: 'Anse', equipage: '1', conteste: true }, { id: 'b', nom: 'Brume', equipage: null }],
  });
  assert.match(textes((await taper('serveur')).data), /ouvert\n\*\*0\*\* en mer, 20 places/);
  const fiche = textes((await taper('capitaine', 'mor_van')).data);
  assert.match(fiche, /Mor\\_van\nCapitaine, Les Éveillés\nRang : \*\*Gabier\*\*, saison 1\nContrats honorés : \*\*7\*\*\nEn cours : Courrier, 2 sur 5/);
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

/* ---------- Se connecter avec Discord ---------- */

async function aller(chemin, cookie = '') {
  const r = await service.fetch(new Request(SITE + chemin, { headers: { cookie } }), env, { waitUntil() {} });
  const poses = Object.fromEntries(r.headers.getSetCookie().map(c => c.split(';')[0].split(/=(.*)/s)));
  return { code: r.status, vers: r.headers.get('location'), poses };
}
/** Le parcours entier : partir, accepter chez Discord, revenir. */
async function connexion(compte, pour = 'panel', suite = '') {
  const depart = await aller(`/entrer?pour=${pour}${suite}`), q = new URL(depart.vers).searchParams;
  faux.defis.set(compte, q.get('code_challenge'));
  return aller(`/retour?code=code-${compte}&state=${q.get('state')}`, `__Host-passage=${depart.poses['__Host-passage']}`);
}
const comme = jeton => (methode, chemin, corps) => appel(methode, `/panel/${chemin}`, corps, { cookie: `__Host-panel=${jeton}`, origin: SITE });

test('le rôle Discord ouvre le panel, et le retirer le ferme dans la minute', async () => {
  await brancher();
  assert.deepEqual([(await connexion(ANNE)).vers, (await connexion(ANNE)).poses['__Host-panel']], [`${SITE}/#souci=role`, undefined]);
  faux.membres.get(ANNE).add('Modérateur');
  const r = await connexion(ANNE);
  assert.equal(r.vers, `${SITE}/#compte`);
  const anne = comme(r.poses['__Host-panel']);
  assert.deepEqual((await anne('GET', 'tout')).lu.moi, { nom: 'Anne', rang: 'moderateur', jeu: null, couleur: null });
  assert.equal((await anne('POST', 'ordres', { genre: 'expulser', joueur: 'Morvan' })).code, 200);
  assert.equal((await panel('GET', 'tout')).lu.ordres[0].par, 'Anne');
  for (const genre of ['sauvegarder', 'maintenance']) assert.equal((await anne('POST', 'ordres', { genre })).code, 403);
  assert.equal((await anne('POST', 'discord', {})).code, 403);

  assert.equal((await anne('POST', 'couleur', { couleur: 'rhum' })).code, 200);
  assert.equal((await anne('GET', 'tout')).lu.moi.couleur, 'rhum');

  faux.membres.get(ANNE).clear();
  mock.timers.tick(60_000);
  assert.equal((await anne('GET', 'tout')).code, 401);
});

test('un admin a tout, sauf sans double authentification', async () => {
  await brancher();
  faux.membres.get(ANNE).add('Admin');
  faux.personnes.get(ANNE).mfa_enabled = false;
  assert.equal((await connexion(ANNE)).vers, `${SITE}/#souci=double`);
  faux.personnes.get(ANNE).mfa_enabled = true;
  const jeton = (await connexion(ANNE)).poses['__Host-panel'], anne = comme(jeton);
  assert.equal((await anne('POST', 'ordres', { genre: 'sauvegarder' })).code, 200);
  // Une connexion plus récente sans double authentification ferme aussi la session ouverte.
  faux.personnes.get(ANNE).mfa_enabled = false;
  await connexion(ANNE, 'site');
  assert.equal((await anne('GET', 'tout')).code, 401);
});

test('le propriétaire du Discord est admin sans rôle ; sortir ferme sa session', async () => {
  await brancher();
  const patron = comme((await connexion(PATRON)).poses['__Host-panel']);
  assert.equal((await patron('GET', 'tout')).lu.moi.rang, 'admin');
  await patron('DELETE', 'session');
  assert.equal((await patron('GET', 'tout')).code, 401);
});

test('le propriétaire reçoit le rôle Admin ; un rôle hors de portée ne bloque rien', async () => {
  await brancher();
  assert.ok(faux.membres.get(PATRON).has('Admin'));
  assert.ok(!faux.membres.get(ANNE).has('Admin'));
  faux.membres.delete(PATRON); // le vrai répond 403 quand le rôle est plus haut que le bot : un refus définitif aussi
  assert.equal((await panel('POST', 'discord', {})).code, 200);
});

test('une installation plus ancienne se complète seule, sans clé ni bouton', async () => {
  await brancher();
  const vieillir = () => env.BASE.prepare(
    "UPDATE etat SET valeur = json_remove(valeur, '$.pose', '$.equipe', '$.proprietaire', '$.salons.moderation') WHERE cle = 'discord'").run();
  const perdre = () => { faux.roles = faux.roles.filter(r => r.name !== 'Admin'); faux.membres.get(PATRON).clear(); };
  await vieillir(); perdre();
  faux.panne = 503;
  assert.equal((await rapport()).code, 200);
  faux.panne = null;
  await rapport();
  assert.ok(!faux.membres.get(PATRON).has('Admin'), 'pas d’acharnement après un refus');
  mock.timers.tick(600_000);
  await rapport();
  assert.ok(faux.membres.get(PATRON).has('Admin'));
  assert.equal(faux.salons.filter(s => s.name === 'moderation').length, 1, 'rien en double');
  const avant = faux.appels.length;
  await rapport();
  assert.ok(!faux.appels.slice(avant).some(a => a.startsWith('POST') || a.includes('/roles')), 'une fois suffit');
  assert.equal((await comme((await connexion(PATRON)).poses['__Host-panel'])('GET', 'tout')).lu.moi.rang, 'admin');
});

test('Discord en panne : l’équipe attend, la clé de secours ouvre', async () => {
  await brancher();
  const patron = comme((await connexion(PATRON)).poses['__Host-panel']);
  faux.panne = 503;
  mock.timers.tick(60_000);
  assert.equal((await patron('GET', 'tout')).code, 503);
  assert.equal((await panel('GET', 'tout')).lu.moi.rang, 'admin');
  assert.equal((await connexion(PATRON)).vers, `${SITE}/#souci=panne`);
});

test('un retour que ce navigateur n’a pas demandé n’ouvre rien', async () => {
  await brancher();
  const depart = await aller('/entrer?pour=panel'), q = new URL(depart.vers).searchParams;
  faux.defis.set(PATRON, q.get('code_challenge'));
  const passage = `__Host-passage=${depart.poses['__Host-passage']}`;
  for (const [chemin, cookie, souci] of [[`/retour?code=code-${PATRON}&state=${q.get('state')}`, '', 'perdu'],
    [`/retour?code=code-${PATRON}&state=autre`, passage, 'perdu'],
    [`/retour?error=access_denied&state=${q.get('state')}`, passage, 'annule']]) {
    const r = await aller(chemin, cookie);
    assert.deepEqual([r.vers, r.poses['__Host-panel']], [`${SITE}/#souci=${souci}`, undefined]);
  }
  for (const suite of ['pour=ailleurs', 'pour=launcher', 'pour=launcher&port=80&defi=' + 'a'.repeat(43), 'pour=launcher&port=5000&defi=x']) {
    assert.equal((await aller(`/entrer?${suite}`)).code, 400);
  }
  delete env.DISCORD_JETON;
  assert.equal((await aller('/entrer?pour=site')).vers, `${OUVERTURE}/#souci=absent`);
});

test('le site : une session à lui, que lui seul lit et change', async () => {
  await brancher();
  const r = await connexion(BOB, 'site');
  assert.equal(r.vers, `${OUVERTURE}/#compte`);
  const cookie = `__Host-compte=${r.poses['__Host-compte']}`, moi = (methode, corps, origin = OUVERTURE) => appel(methode, '/v1/moi', corps, { cookie, origin });
  const lu = await moi('GET');
  assert.deepEqual(lu.lu, { nom: 'Bob', capitaine: null, couleur: null });
  assert.deepEqual(['origin', 'credentials'].map(e => lu.entetes.get(`access-control-allow-${e}`)), [OUVERTURE, 'true']);
  assert.equal((await moi('POST', { code: await code() }, 'https://pirate.test')).code, 403);
  assert.equal((await moi('POST', { code: await code() })).lu.capitaine.nom, 'Morvan');
  assert.deepEqual([...faux.membres.get(BOB)], ['Marin']);
  // Cette session n'ouvre pas le panel, même portée par un admin.
  faux.membres.get(BOB).add('Admin');
  await connexion(BOB, 'site');
  assert.equal((await comme(r.poses['__Host-compte'])('GET', 'tout')).code, 401);
  await moi('DELETE');
  assert.equal((await moi('GET')).code, 401);
});

test('le launcher : un billet, une fois, pour la fenêtre qui l’a demandé', async () => {
  await brancher();
  const secret = 's'.repeat(43), defi = createHash('sha256').update(secret).digest('base64url');
  const billet = async () => {
    const vers = new URL((await connexion(BOB, 'launcher', `&port=50123&defi=${defi}`)).vers);
    assert.equal(vers.origin, 'http://127.0.0.1:50123');
    return vers.searchParams.get('billet');
  };
  const echanger = (b, s = secret) => appel('POST', '/v1/billet', { billet: b, secret: s });
  const un = await billet();
  const { jeton } = (await echanger(un)).lu;
  assert.equal((await appel('GET', '/v1/moi', undefined, { authorization: `Bearer ${jeton}` })).lu.nom, 'Bob');
  assert.equal((await echanger(un)).code, 404);
  assert.equal((await echanger(await billet(), 'autre')).code, 404);
  const tard = await billet();
  mock.timers.tick(60_000);
  assert.equal((await echanger(tard)).code, 404);
});

test('le jeu reçoit l’équipe reliée et protégée, et perd qui la quitte', async () => {
  assert.ok(!('equipe' in (await rapport()).lu), 'pas branché : le jeu ne touche à rien');
  await brancher();
  assert.deepEqual((await rapport()).lu.equipe, []);
  faux.membres.get(ANNE).add('Modérateur');
  await connexion(ANNE, 'site');
  assert.deepEqual((await rapport()).lu.equipe, [], 'pas encore reliée');
  await taper('lier', await code());
  assert.deepEqual((await rapport()).lu.equipe, [{ uuid: MORVAN, rang: 'moderateur' }]);
  // Le rôle tombe sans que personne n'ouvre le panel.
  faux.membres.delete(ANNE);
  mock.timers.tick(60_000);
  await rapport();
  assert.deepEqual((await rapport()).lu.equipe, []);
});

test('le bot ne donne un rôle de l’équipe qu’au propriétaire du Discord', async () => {
  await brancher();
  faux.membres.get(ANNE).add('Admin');
  await connexion(ANNE, 'site');
  await taper('lier', await code());
  const { id } = faux.roles.find(r => r.name === 'Admin');
  assert.deepEqual(faux.appels.filter(a => a.includes(`/roles/${id}`)), [`PUT /guilds/${GUILDE}/members/${PATRON}/roles/${id}`]);
});

test('brancher dit s’il manque l’adresse de retour chez Discord', async () => {
  faux.guildes = [{ id: GUILDE, name: 'Rise of Isles' }];
  assert.equal((await panel('POST', 'discord', {})).lu.retour, `${SITE}/retour`);
  faux.adresses = [`${SITE}/retour`];
  assert.deepEqual((await panel('POST', 'discord', {})).lu, { branche: 'Rise of Isles' });
});
