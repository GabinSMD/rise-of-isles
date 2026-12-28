-- Les comptes maison : un compte Minecraft dont Mojang a confirmé, à nous et sans intermédiaire, qu'il est à
-- `compte`. Seul ce compte Discord-là peut jouer avec, même si un code /lier a été donné à un autre.
-- `nom` vide : Mojang a donné ce pseudo à quelqu'un d'autre, à relire avant de jouer.
-- `textures`, `signature` : le skin tel que Mojang l'a signé. `vu` : sa dernière lecture.
CREATE TABLE joueurs (
  uuid TEXT PRIMARY KEY, compte TEXT NOT NULL, nom TEXT UNIQUE COLLATE NOCASE,
  textures TEXT, signature TEXT, vu INTEGER NOT NULL);

-- Un joueur qui frappe à la porte d'un serveur Minecraft, pour trente secondes. `empreinte` : celle de sa session.
CREATE TABLE entrees (serveur TEXT PRIMARY KEY, empreinte TEXT NOT NULL, limite INTEGER NOT NULL);
