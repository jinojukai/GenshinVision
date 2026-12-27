#!/usr/bin/env python3
"""GenshinVision local companion API.

Stores OCR text and user feedback in a SQLite database on this device.
This is a local data service, not a trained AI model.
"""
from __future__ import annotations

import os
import sqlite3
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from flask import Flask, jsonify, request

APP_DIR = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("GENSHINVISION_DB", str(APP_DIR / "memory.db")))
HOST = "127.0.0.1"
PORT = 8765
MAX_CONTENT_LENGTH = 3000
MAX_CATEGORY_LENGTH = 80

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 64 * 1024


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def connect_db() -> sqlite3.Connection:
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(DB_PATH), timeout=10)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON")
    return conn


def init_db() -> None:
    with connect_db() as conn:
        conn.execute("PRAGMA journal_mode = WAL")
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS observations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS feedback (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                observation_id INTEGER NOT NULL,
                helpful INTEGER NOT NULL CHECK (helpful IN (0, 1)),
                created_at TEXT NOT NULL,
                FOREIGN KEY (observation_id) REFERENCES observations(id)
                    ON DELETE CASCADE
            );
            CREATE INDEX IF NOT EXISTS idx_observations_created
                ON observations(created_at DESC);
            CREATE INDEX IF NOT EXISTS idx_feedback_observation
                ON feedback(observation_id);
            """
        )


@app.get("/health")
def health():
    try:
        with connect_db() as conn:
            conn.execute("SELECT 1").fetchone()
        return jsonify(engine="GenshinVision Local AI", status="ready", storage="local")
    except sqlite3.Error:
        app.logger.exception("Database health check failed")
        return jsonify(engine="GenshinVision Local AI", status="error", storage="local"), 503


@app.post("/observe")
def observe():
    payload: dict[str, Any] = request.get_json(silent=True) or {}
    category = payload.get("category")
    content = payload.get("content")

    if not isinstance(category, str) or not isinstance(content, str):
        return jsonify(error="category and content must be strings", saved=False), 400

    category = category.strip()[:MAX_CATEGORY_LENGTH]
    content = content.strip()[:MAX_CONTENT_LENGTH]
    if not category or not content:
        return jsonify(error="category and content cannot be empty", saved=False), 400

    try:
        with connect_db() as conn:
            cursor = conn.execute(
                "INSERT INTO observations(category, content, created_at) VALUES (?, ?, ?)",
                (category, content, utc_now()),
            )
            observation_id = int(cursor.lastrowid)
        return jsonify(id=observation_id, saved=True), 201
    except sqlite3.Error:
        app.logger.exception("Could not save observation")
        return jsonify(error="database write failed", saved=False), 500


@app.post("/feedback")
def feedback():
    payload: dict[str, Any] = request.get_json(silent=True) or {}
    observation_id = payload.get("observation_id")
    helpful = payload.get("helpful")

    # bool is a subclass of int in Python, so explicitly reject booleans as IDs.
    if isinstance(observation_id, bool) or not isinstance(observation_id, int) or observation_id <= 0:
        return jsonify(error="observation_id must be a positive integer", saved=False), 400
    if not isinstance(helpful, bool):
        return jsonify(error="helpful must be true or false", saved=False), 400

    try:
        with connect_db() as conn:
            exists = conn.execute(
                "SELECT 1 FROM observations WHERE id = ?", (observation_id,)
            ).fetchone()
            if exists is None:
                return jsonify(error="observation not found", saved=False), 404
            cursor = conn.execute(
                "INSERT INTO feedback(observation_id, helpful, created_at) VALUES (?, ?, ?)",
                (observation_id, int(helpful), utc_now()),
            )
            feedback_id = int(cursor.lastrowid)
        return jsonify(id=feedback_id, observation_id=observation_id, saved=True), 201
    except sqlite3.Error:
        app.logger.exception("Could not save feedback")
        return jsonify(error="database write failed", saved=False), 500


@app.get("/memory")
def memory():
    try:
        with connect_db() as conn:
            rows = conn.execute(
                """
                SELECT o.id, o.category, o.content, o.created_at,
                       COUNT(f.id) AS feedback_count,
                       SUM(CASE WHEN f.helpful = 1 THEN 1 ELSE 0 END) AS helpful_count
                FROM observations AS o
                LEFT JOIN feedback AS f ON f.observation_id = o.id
                GROUP BY o.id
                ORDER BY o.id DESC
                LIMIT 20
                """
            ).fetchall()
            totals = conn.execute(
                """
                SELECT
                    (SELECT COUNT(*) FROM observations) AS observations,
                    (SELECT COUNT(*) FROM feedback) AS feedback,
                    (SELECT COUNT(*) FROM feedback WHERE helpful = 1) AS helpful,
                    (SELECT COUNT(*) FROM feedback WHERE helpful = 0) AS not_helpful
                """
            ).fetchone()

        observations = [
            {
                "id": row["id"],
                "category": row["category"],
                "content": row["content"],
                "created_at": row["created_at"],
                "feedback_count": row["feedback_count"],
                "helpful_count": row["helpful_count"] or 0,
            }
            for row in rows
        ]
        return jsonify(
            observations=observations,
            stats={
                "observations": totals["observations"],
                "feedback": totals["feedback"],
                "helpful": totals["helpful"],
                "not_helpful": totals["not_helpful"],
            },
        )
    except sqlite3.Error:
        app.logger.exception("Could not read local memory")
        return jsonify(error="database read failed"), 500


@app.errorhandler(413)
def request_too_large(_error):
    return jsonify(error="request body is too large"), 413


if __name__ == "__main__":
    init_db()
    print("GenshinVision Local AI Engine")
    print("Local API: http://127.0.0.1:8765")
    print("Database: " + str(DB_PATH))
    print("Press Ctrl+C to stop.")
    # Keep the service on loopback; do not expose OCR data to the local network.
    app.run(host=HOST, port=PORT, debug=False, threaded=True)
