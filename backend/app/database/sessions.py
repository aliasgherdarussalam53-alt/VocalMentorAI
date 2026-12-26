"""Practice history. SQLite locally; a DynamoDB class can offer the same methods."""
import json
import os
import sqlite3
import uuid
from contextlib import closing
from datetime import datetime, timezone
from pathlib import Path


class SqliteSessionStore:
    def __init__(self, folder: str | None = None):
        path = Path(folder or os.getenv("DATA_DIR", "data"))
        path.mkdir(parents=True, exist_ok=True)
        self.database = path / "sessions.db"
        with closing(self._connect()) as db, db:
            db.execute("CREATE TABLE IF NOT EXISTS sessions "
                       "(id TEXT PRIMARY KEY, created TEXT, body TEXT)")

    def _connect(self):
        return sqlite3.connect(self.database)

    def save(self, result: dict) -> dict:
        session = dict(result,
                       session_id=str(uuid.uuid4()),
                       created_at=datetime.now(timezone.utc).isoformat())
        with closing(self._connect()) as db, db:
            db.execute("INSERT INTO sessions VALUES (?, ?, ?)",
                       (session["session_id"], session["created_at"], json.dumps(session)))
        return session

    def list(self, limit: int = 50) -> list[dict]:
        with closing(self._connect()) as db:
            rows = db.execute("SELECT body FROM sessions ORDER BY created DESC LIMIT ?",
                              (limit,)).fetchall()
        return [json.loads(row[0]) for row in rows]

    def get(self, session_id: str) -> dict | None:
        with closing(self._connect()) as db:
            row = db.execute("SELECT body FROM sessions WHERE id = ?",
                             (session_id,)).fetchone()
        return json.loads(row[0]) if row else None
