-- Un compte Discord connu : il s'est connecté au moins une fois au panel, au site ou au launcher.
-- `rang` : son rang dans l'équipe, d'après ses rôles, vide pour un joueur. `rang_vu` : l'heure où
-- Discord l'a confirmé. `protege` : la double authentification était active à sa dernière connexion.
CREATE TABLE comptes (compte TEXT PRIMARY KEY, nom TEXT NOT NULL, protege INTEGER NOT NULL,
  rang TEXT, rang_vu INTEGER NOT NULL);
-- Le jeu demande l'équipe toutes les dix secondes : ne lire qu'elle.
CREATE INDEX comptes_rang ON comptes (rang) WHERE rang IS NOT NULL;

-- L'empreinte du jeton, jamais le jeton. `defi` : seulement pour un billet du launcher.
CREATE TABLE sessions (empreinte TEXT PRIMARY KEY, compte TEXT NOT NULL, usage TEXT NOT NULL,
  limite INTEGER NOT NULL, defi TEXT);

-- Qui a donné l'ordre. Vide : la clé de secours.
ALTER TABLE ordres ADD COLUMN par TEXT;

-- `jetons` (0001) ne sert plus : une session appartient désormais à un compte Discord.
