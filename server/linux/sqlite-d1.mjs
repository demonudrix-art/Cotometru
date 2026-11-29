import { DatabaseSync } from 'node:sqlite';

// Compatibility layer for the D1 calls used by the existing SB Radar workers.
// A restored database is opened read-only by default; no remote service is used.
export function openD1(path, { readOnly = true } = {}) {
  const db = new DatabaseSync(path, { readOnly, enableForeignKeyConstraints: true });
  db.exec('PRAGMA busy_timeout=5000');
  if (!readOnly) db.exec('PRAGMA journal_mode=WAL');
  function make(sql, args = []) {
    const statement = db.prepare(sql);
    const rows = () => statement.all(...args).map(row => ({ ...row }));
    const write = () => {
      const result = statement.run(...args);
      return { success: true, results: [], meta: { changes: Number(result.changes), last_row_id: Number(result.lastInsertRowid) } };
    };
    return {
      bind: (...values) => make(sql, values),
      all: async () => ({ success: true, results: rows(), meta: {} }),
      first: async (column) => {
        const row = statement.get(...args);
        if (!row) return null;
        if (column === undefined) return { ...row };
        if (!Object.hasOwn(row, column)) throw new Error('D1 column not found');
        return row[column];
      },
      run: async () => write(),
      _batch: () => statement.columns().length ? { success: true, results: rows(), meta: {} } : write()
    };
  }
  return {
    prepare: sql => make(sql),
    async batch(statements) {
      db.exec('BEGIN');
      try {
        const results = statements.map(s => s._batch());
        db.exec('COMMIT');
        return results;
      } catch (e) {
        db.exec('ROLLBACK');
        throw e;
      }
    },
    close: () => db.close()
  };
}
