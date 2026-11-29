#!/usr/bin/env python3
"""Restore an official SQL dump offline to a new SQLite database on Linux."""
import argparse
import hashlib
import os
from pathlib import Path
import sqlite3
import tempfile

def restore(dump, expected, target):
    if target.exists():
        raise FileExistsError(target)
    digest = hashlib.sha256()
    with dump.open("rb") as stream:
        while chunk := stream.read(1024 * 1024):
            digest.update(chunk)
    if digest.hexdigest() != expected.lower():
        raise ValueError("SQL checksum mismatch")
    with tempfile.TemporaryDirectory(dir=target.parent) as work:
        staged = Path(work) / "restored.db"
        db = sqlite3.connect(staged, isolation_level=None)
        try:
            with dump.open(encoding="utf-8-sig") as stream:
                pending = []
                for line in stream:
                    for part in (line,):
                        start = 0
                        for i, char in enumerate(part):
                            if char != ";":
                                continue
                            pending.append(part[start:i + 1])
                            start = i + 1
                            sql = "".join(pending)
                            if sqlite3.complete_statement(sql):
                                db.execute(sql)
                                pending.clear()
                        pending.append(part[start:])
                tail = "".join(pending).strip()
                if tail:
                    db.execute(tail)
            if db.in_transaction:
                raise ValueError("SQL dump ended inside a transaction")
            if db.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                raise ValueError("integrity_check failed")
            if db.execute("PRAGMA foreign_key_check").fetchone():
                raise ValueError("foreign_key_check failed")
            if not db.execute("SELECT 1 FROM sqlite_schema WHERE type='table' LIMIT 1").fetchone():
                raise ValueError("dump contains no tables")
            if db.execute("PRAGMA journal_mode=WAL").fetchone() != ("wal",):
                raise ValueError("WAL unavailable")
        finally:
            db.close()
        os.chmod(staged, 0o600)
        os.link(staged, target)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dump", type=Path)
    parser.add_argument("sha256")
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    restore(args.dump, args.sha256, args.destination)
