-- Le registre reçoit aussi ce que l'équipe fait en jeu. `jeu` : l'identifiant donné par le jeu, pour ne compter
-- chaque action qu'une fois ; vide pour un ordre donné ici.
ALTER TABLE ordres ADD COLUMN jeu TEXT;
CREATE UNIQUE INDEX ordres_jeu ON ordres (jeu) WHERE jeu IS NOT NULL;
