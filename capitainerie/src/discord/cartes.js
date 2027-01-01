/** Ce que Discord affiche. Une carte est un « container » : son trait de couleur, ses textes, ses boutons. */

const V2 = 1 << 15, POUR_TOI = 1 << 6;
export const ROUGE = 0xa8391f, OR = 0xd79b45, VERT = 0x3f6b45;

/** Un texte venu du jeu ou d'un joueur : ni mise en forme, ni lien, ni mention. */
export const brut = v => String(v).replace(/[\\*_~`|>#[\]<:@-]/g, '\\$&');

export const texte = content => ({ type: 10, content });
export const image = (origine, nom, description) => (
  { type: 12, items: [{ media: { url: `${origine}/discord/${nom}.jpg` }, description }] });
export const bouton = (label, custom_id, style = 3) => ({ type: 1, components: [{ type: 2, style, label, custom_id }] });
export const carte = (couleur, ...morceaux) => (
  { type: 17, accent_color: couleur, components: morceaux.filter(Boolean) });

/** Un message fait de cartes. Personne n'est jamais notifié par un nom d'équipage piégé. */
export const message = (...components) => ({ flags: V2, components, allowed_mentions: { parse: [] } });
export const prive = m => ({ ...m, flags: m.flags | POUR_TOI });

const heure = ms => Math.floor(ms / 1000);

const GENRES = {
  annonce: ['Annonce', ROUGE, 'flotte', 'Un navire toutes voiles dehors'],
  bataille: ['Bataille', ROUGE], blocus: ['Blocus', ROUGE], naufrage: ['Naufrage', ROUGE],
  'ile-prise': ['Île prise', OR, 'port', 'Un port au bord de l’eau'], 'ile-perdue': ['Île perdue', ROUGE],
  couronne: ['La couronne des mers', OR, 'flotte', 'Un navire toutes voiles dehors'],
  epave: ['Épave au trésor', OR, 'flotte', 'Un navire toutes voiles dehors'], cargaison: ['Cargaison abandonnée', OR],
  rescape: ['Naufragé en vue', VERT], foire: ['Grande foire', OR, 'port', 'Un port au bord de l’eau'],
  fantome: ['Vaisseau fantôme', ROUGE, 'flotte', 'Un navire toutes voiles dehors'],
  galion: ['Galion chargé d’or', OR, 'flotte', 'Un navire toutes voiles dehors'],
  course: ['Course en mer', OR, 'flotte', 'Un navire toutes voiles dehors'],
  saison: ['La saison', OR], legende: ['Une Légende', OR], loi: ['La loi de la semaine', OR], 'equipage-fonde': ['Nouvel équipage', VERT],
};

function inscrits(presents) {
  const parEquipage = new Map();
  for (const { equipage } of presents) {
    const nom = equipage ?? 'Sans équipage';
    parEquipage.set(nom, (parEquipage.get(nom) ?? 0) + 1);
  }
  const camps = [...parEquipage].sort((a, b) => b[1] - a[1]);
  const reste = camps.length - 10;
  return [`**Inscrits : ${presents.length}**`,
    ...camps.slice(0, 10).map(([nom, n]) => `${brut(nom)} : ${n}`),
    ...(reste > 0 ? [`et ${reste} autres équipages`] : [])].join('\n');
}

/** Un événement du journal. Tant que son rendez-vous est à venir, on peut s'y inscrire. */
export function nouvelle(origine, e, presents, maintenant) {
  const [titre, couleur, vue, description] = GENRES[e.genre] ?? ['Nouvelles du large', VERT];
  const rdv = e.rendezvous;
  const illustration = vue ? [vue, description] : rdv ? ['flotte', 'Un navire toutes voiles dehors'] : null;
  return message(carte(couleur, texte(`## ${titre}\n${brut(e.texte)}`),
    illustration && image(origine, ...illustration),
    rdv && texte(`<t:${heure(rdv)}:F>, <t:${heure(rdv)}:R>\n${inscrits(presents)}`),
    rdv > maintenant && bouton("J'en suis", `suis:${e.n}`)));
}

const FAITS = { signaler: 'signalé', avertir: 'averti', muet: 'rendu muet', parole: 'peut de nouveau parler',
  expulser: 'expulsé', bannir: 'banni', gracier: 'gracié' };

/** Une ligne du dossier, pour l'équipe. */
export function sanction(origine, d) {
  const signale = d.genre === 'signaler';
  return message(carte(signale ? ROUGE : OR, texte([`## ${brut(d.nom)} ${FAITS[d.genre]}`,
    d.raison && brut(d.raison),
    d.genre === 'muet' && (d.fin ? `Jusqu'à <t:${heure(d.fin)}:f>` : 'Pour toujours'),
    d.lieu && `Lieu : ${brut(d.lieu)}`,
    `Par ${brut(d.par)}, <t:${heure(d.quand)}:R>`].filter(Boolean).join('\n')),
  signale && { type: 1, components: [{ type: 2, style: 5, label: 'Ouvrir le panel', url: origine }] }));
}

/** L'état de la machine, pour l'équipe. Seule une panne notifie, et seulement `qui`. */
export function alerte(origine, { titre, phrase, qui, grave = false, bien = false }) {
  return { ...message(carte(grave ? ROUGE : bien ? VERT : OR,
    texte([`## ${titre}`, phrase && brut(phrase), grave && qui && `<@${qui}>`].filter(Boolean).join('\n')),
    grave && { type: 1, components: [{ type: 2, style: 5, label: 'Ouvrir le panel', url: origine }] })),
  ...(grave && qui && { allowed_mentions: { users: [qui] } }) };
}

export const accueil = origine => message(carte(VERT, image(origine, 'port', 'Un port au bord de l’eau'),
  texte('## Montez à bord\n1. En jeu, tapez `/lier`. Vous recevez un code.\n2. Donnez-le ici.\n\nVotre rang vous suit sur Discord.'),
  bouton('Relier mon compte', 'lier')));

export const mot = (phrase, couleur = ROUGE) => prive(message(carte(couleur, texte(phrase))));

export function serveur(e) {
  const titre = e.maintenance ? 'En maintenance' : e.ouvert ? 'Le serveur est ouvert' : 'Le serveur est fermé';
  return message(carte(e.ouvert ? VERT : ROUGE, texte([`## ${titre}`,
    e.ouvert ? `**${e.joueurs}** en mer, ${e.max ?? '?'} places` : e.vuLe ? `Vu <t:${heure(e.vuLe)}:R>` : 'Pas encore pris la mer',
    e.annonce && `\n${brut(e.annonce.texte)}`].filter(Boolean).join('\n'))));
}

export function capitaine(c) {
  const equipage = c.equipageNom && `${c.role === 'capitaine' ? 'Capitaine' : 'Marin'}, ${brut(c.equipageNom)}`;
  return message(carte(c.role === 'capitaine' ? OR : VERT, texte([`## ${brut(c.nom)}`,
    equipage ?? 'Sans équipage',
    c.renom !== undefined && `Renom : **${c.renom}**`,
    c.rang && `Rang : **${brut(c.rang.titre)}**, saison ${c.rang.saison}`,
    c.contratsHonores !== undefined && `Contrats honorés : **${c.contratsHonores}**`,
    c.contrat && `En cours : ${brut(c.contrat.titre)}, ${c.contrat.livre} sur ${c.contrat.quantite}`,
  ].filter(Boolean).join('\n'))));
}

export function equipage(q) {
  const noms = q.membres.slice(0, 30).map(m => (m.uuid === q.chef ? `**${brut(m.nom)}**, capitaine` : brut(m.nom)));
  return message(carte(OR, texte([`## ${brut(q.nom)}`,
    q.renom !== undefined && `Renom : **${q.renom}**`,
    q.iles.length ? `Îles : ${q.iles.map(i => brut(i.nom)).join(', ')}` : 'Aucune île',
    '', ...noms].filter(l => l !== false).join('\n'))));
}

/** La course à la couronne : qui tient quoi, du plus fort au plus faible. */
export function iles(toutes, equipages) {
  if (!toutes.length) return message(carte(VERT, texte("## Les îles\nAucune île n'est encore sur la carte.")));
  const tenues = new Map(), dire = i => brut(i.nom) + (i.conteste ? ' ⚔️' : '');
  for (const i of toutes) if (i.equipage) tenues.set(i.equipage, [...(tenues.get(i.equipage) ?? []), dire(i)]);
  const libres = toutes.filter(i => !i.equipage).map(dire);
  const lignes = [...tenues].sort((a, b) => b[1].length - a[1].length).map(([id, l]) =>
    `**${brut(equipages.find(e => e.id === id)?.nom ?? 'Équipage inconnu')}**, ${l.length}\n${l.join(', ')}`);
  if (libres.length) lignes.push(`**Libres**, ${libres.length}\n${libres.join(', ')}`);
  return message(carte(OR, texte(`## La course à la couronne\n${lignes.join('\n')}`.slice(0, 3900))));
}
