-- Une annonce se supprime aussi sur Discord : `message` y est son numéro. `effacer` : 1, demandé, Discord ne l'a pas
-- encore fait ; 2, fait. La ligne reste, vide : sans elle, un rapport renvoyé par le jeu ramènerait l'annonce.
ALTER TABLE evenements ADD COLUMN message TEXT;
ALTER TABLE evenements ADD COLUMN effacer INTEGER NOT NULL DEFAULT 0;

-- La couleur des écrans, choisie en jeu, dans le launcher ou au panel. Une seule par compte.
CREATE TABLE couleurs (compte TEXT PRIMARY KEY, couleur TEXT NOT NULL) WITHOUT ROWID;
