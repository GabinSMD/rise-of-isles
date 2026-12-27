/** Une base D1 en mémoire, sur le SQLite de Node : juste ce que le service utilise. */
import { readdirSync, readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';

const DOSSIER = new URL('../migrations/', import.meta.url);

class Demande {
  constructor(db, sql, valeurs = []) { Object.assign(this, { db, sql, valeurs }); }
  bind(...valeurs) { return new Demande(this.db, this.sql, valeurs); }
  async all() { return { results: this.db.prepare(this.sql).all(...this.valeurs).map(l => ({ ...l })) }; }
  async first() { return (await this.all()).results[0] ?? null; }
  async run() { return this.all(); }
}

export function base() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(DOSSIER).sort()) db.exec(readFileSync(new URL(f, DOSSIER), 'utf8'));
  return {
    prepare: sql => new Demande(db, sql),
    async batch(lot) {
      db.exec('BEGIN');
      try {
        const rendus = [];
        for (const d of lot) rendus.push(await d.all());
        db.exec('COMMIT');
        return rendus;
      } catch (e) { db.exec('ROLLBACK'); throw e; }
    },
  };
}
