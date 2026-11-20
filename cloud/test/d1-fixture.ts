import { readFileSync } from 'node:fs';
import { DatabaseSync, type SQLInputValue } from 'node:sqlite';
import type { TestContext } from 'node:test';
import { URL as NodeURL } from 'node:url';

/** Actual SQLite statements and transactional D1 batches; no SQL outcome stubs. */
class SQLiteStatement {
  constructor(
    readonly sqlite: DatabaseSync,
    readonly query: string,
    readonly parameters: SQLInputValue[] = [],
  ) {}

  bind(...parameters: SQLInputValue[]): SQLiteStatement {
    return new SQLiteStatement(this.sqlite, this.query, parameters);
  }

  execute<T>(): D1Result<T> {
    const statement = this.sqlite.prepare(this.query);
    let results: T[] = [];
    let changes = 0;
    let lastRowId: number | bigint = 0;
    if (statement.columns().length) {
      results = statement.all(...this.parameters) as T[];
      if (!/^\s*(SELECT|PRAGMA|EXPLAIN)\b/i.test(this.query)) {
        changes = Number(this.sqlite.prepare('SELECT changes() AS count').get()?.count);
      }
    } else {
      const result = statement.run(...this.parameters);
      changes = Number(result.changes);
      lastRowId = result.lastInsertRowid;
    }
    return {
      success: true,
      results,
      meta: { changes, last_row_id: Number(lastRowId), rows_written: changes, duration: 0 },
    } as D1Result<T>;
  }

  async first<T>(column?: string): Promise<T | null> {
    const row = this.sqlite.prepare(this.query).get(...this.parameters);
    return row ? (column === undefined ? row : row[column]) as T : null;
  }

  async all<T>(): Promise<D1Result<T>> { return this.execute<T>(); }
  async run<T>(): Promise<D1Result<T>> { return this.execute<T>(); }
  async raw<T>(options?: { columnNames?: boolean }): Promise<T[]> {
    const statement = this.sqlite.prepare(this.query);
    const names = statement.columns().map((column) => column.name);
    const rows = statement.all(...this.parameters).map((row) => names.map((name) => row[name]));
    return (options?.columnNames ? [names, ...rows] : rows) as T[];
  }
}

class SQLiteDatabase {
  constructor(readonly sqlite: DatabaseSync) {}
  prepare(query: string): SQLiteStatement { return new SQLiteStatement(this.sqlite, query); }

  async batch<T>(statements: SQLiteStatement[]): Promise<Array<D1Result<T>>> {
    this.sqlite.exec('BEGIN IMMEDIATE');
    try {
      const results = statements.map((statement) => statement.execute<T>());
      this.sqlite.exec('COMMIT');
      return results;
    } catch (error) {
      this.sqlite.exec('ROLLBACK');
      throw error;
    }
  }

  async exec(query: string): Promise<D1ExecResult> {
    this.sqlite.exec(query);
    return { count: 0, duration: 0 };
  }

  withSession(): SQLiteDatabase { return this; }
}

export function createD1Fixture(t: TestContext) {
  const sqlite = new DatabaseSync(':memory:');
  sqlite.exec('PRAGMA foreign_keys = ON');
  for (const migration of ['0001_inbox.sql', '0002_openfinance.sql']) {
    sqlite.exec(readFileSync(new NodeURL('../migrations/' + migration, import.meta.url), 'utf8'));
  }
  t.after(() => sqlite.close());
  let time = Date.parse('2026-11-14T12:00:00.000Z');
  return {
    sqlite,
    db: new SQLiteDatabase(sqlite) as unknown as D1Database,
    now: () => time,
    advance: (milliseconds: number) => { time += milliseconds; },
    row: (sql: string, ...values: SQLInputValue[]) => sqlite.prepare(sql).get(...values),
    rows: (sql: string, ...values: SQLInputValue[]) => sqlite.prepare(sql).all(...values),
  };
}
