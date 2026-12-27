-- Un rendez-vous (une bataille annoncée) porte son heure : Discord y met un bouton « J'en suis ».
ALTER TABLE evenements ADD COLUMN rendezvous INTEGER;
-- Pour retrouver la dernière couronne sans relire tout le journal.
CREATE INDEX evenements_genre ON evenements (genre, n);

-- Qui vient au rendez-vous.
CREATE TABLE presences (evenement INTEGER NOT NULL, compte TEXT NOT NULL, PRIMARY KEY (evenement, compte)) WITHOUT ROWID;

-- `uuid` vide : compte délié, dont il reste les rôles à retirer. `roles` vide : on ignore ceux qu'il
-- a. `a_revoir` : l'heure du dernier changement, vide quand les rôles sont à jour.
CREATE TABLE discord_2 (compte TEXT PRIMARY KEY, uuid TEXT UNIQUE, roles TEXT, a_revoir INTEGER);
INSERT INTO discord_2 (compte, uuid, a_revoir) SELECT compte, uuid, 1 FROM discord;
DROP TABLE discord;
ALTER TABLE discord_2 RENAME TO discord;
CREATE INDEX discord_a_revoir ON discord (a_revoir) WHERE a_revoir IS NOT NULL;
