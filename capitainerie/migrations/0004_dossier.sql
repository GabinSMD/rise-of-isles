-- Le dossier des joueurs : signalements, avertissements, silences, expulsions, bannissements. Pour
-- l'équipe seulement, donc à part des `evenements`, qui sont publics.
-- `fin` : la fin d'un silence, vide s'il dure. `regle` : qui a clos un signalement. `dit` : 1 une fois
-- écrit dans le salon de l'équipe.
CREATE TABLE dossier (
  n INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, quand INTEGER NOT NULL, genre TEXT NOT NULL,
  joueur TEXT NOT NULL, nom TEXT NOT NULL COLLATE NOCASE, par TEXT NOT NULL, raison TEXT, fin INTEGER, lieu TEXT,
  regle TEXT, regle_le INTEGER, dit INTEGER NOT NULL DEFAULT 0);
CREATE INDEX dossier_nom ON dossier (nom, n);
CREATE INDEX dossier_ouverts ON dossier (n) WHERE genre = 'signaler' AND regle_le IS NULL;
CREATE INDEX dossier_a_dire ON dossier (n) WHERE dit = 0;
