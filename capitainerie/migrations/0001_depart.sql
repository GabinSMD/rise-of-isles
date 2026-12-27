-- Tout ce qui tient en une valeur : rapport du serveur, annonce, maintenance, équipages, îles.
CREATE TABLE etat (cle TEXT PRIMARY KEY, valeur TEXT NOT NULL, quand INTEGER NOT NULL);

CREATE TABLE capitaines (
  uuid TEXT PRIMARY KEY, nom TEXT NOT NULL COLLATE NOCASE, equipage TEXT,
  fiche TEXT NOT NULL, quand INTEGER NOT NULL);
CREATE INDEX capitaines_nom ON capitaines (nom, quand);
CREATE INDEX capitaines_equipage ON capitaines (equipage);

CREATE TABLE evenements (
  n INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, quand INTEGER NOT NULL,
  genre TEXT NOT NULL, texte TEXT NOT NULL, joueur TEXT, equipage TEXT);

-- Les ordres donnés au jeu, et le registre de tout ce que le panel a fait.
CREATE TABLE ordres (
  id INTEGER PRIMARY KEY AUTOINCREMENT, genre TEXT NOT NULL, details TEXT NOT NULL,
  quand INTEGER NOT NULL, limite INTEGER NOT NULL,
  etat TEXT NOT NULL, message TEXT, fini INTEGER);
CREATE INDEX ordres_etat ON ordres (etat, limite);

-- Une ligne par minute : c'est ce qui dira quelle machine louer, et s'il en faut une.
CREATE TABLE mesures (minute INTEGER PRIMARY KEY, joueurs INTEGER NOT NULL, tps REAL, navires INTEGER);

CREATE TABLE liens (code TEXT PRIMARY KEY, uuid TEXT NOT NULL, limite INTEGER NOT NULL);
-- L'empreinte du jeton, jamais le jeton.
CREATE TABLE jetons (empreinte TEXT PRIMARY KEY, uuid TEXT NOT NULL, limite INTEGER NOT NULL);
CREATE TABLE discord (compte TEXT PRIMARY KEY, uuid TEXT NOT NULL UNIQUE);
