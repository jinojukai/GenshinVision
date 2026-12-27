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
            CREATE TABLE IF NOT EXISTS knowledge (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                extract TEXT NOT NULL,
                source_url TEXT NOT NULL UNIQUE,
                source_name TEXT NOT NULL,
                fetched_at TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_knowledge_title ON knowledge(title);
            CREATE TABLE IF NOT EXISTS brain_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                question TEXT NOT NULL,
                answer TEXT NOT NULL,
                evidence_count INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_brain_sessions_created
                ON brain_sessions(created_at DESC);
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



def fetch_genshin_knowledge(query: str) -> list[dict[str, str]]:
    """Fetch up to three short, attributed extracts using two bounded API calls."""
    import json
    import urllib.parse
    import urllib.request

    endpoint = "https://genshin-impact.fandom.com/vi/api.php"

    def api(params: dict[str, str]) -> dict[str, Any]:
        url = endpoint + "?" + urllib.parse.urlencode(params)
        req = urllib.request.Request(
            url,
            headers={"User-Agent": "GenshinVision/0.5 (personal read-only learning companion)"},
        )
        with urllib.request.urlopen(req, timeout=10) as response:
            data = response.read(1_000_000)
        return json.loads(data.decode("utf-8"))

    search_data = api({
        "action": "query", "list": "search", "srsearch": query,
        "srlimit": "3", "format": "json", "formatversion": "2", "utf8": "1",
    })
    hits = search_data.get("query", {}).get("search", [])
    titles = [str(hit.get("title", "")).strip() for hit in hits]
    titles = [title for title in titles if title]
    if not titles:
        return []

    page_data = api({
        "action": "query", "prop": "extracts|info",
        "explaintext": "1", "exintro": "1", "exchars": "1600",
        "inprop": "url", "titles": "|".join(titles),
        "format": "json", "formatversion": "2", "utf8": "1",
    })
    pages = page_data.get("query", {}).get("pages", [])
    saved: list[dict[str, str]] = []
    for page in pages:
        title = str(page.get("title", "")).strip()
        extract = str(page.get("extract", "")).strip()
        source_url = str(page.get("fullurl", "")).strip()
        if not title or not extract or not source_url.startswith("https://"):
            continue
        saved.append({
            "title": title,
            "extract": extract[:1600],
            "source_url": source_url,
            "source_name": "Genshin Impact Wiki (cộng đồng)",
            "fetched_at": utc_now(),
        })
    return saved

@app.post("/learn")
def learn_online():
    payload: dict[str, Any] = request.get_json(silent=True) or {}
    query = payload.get("query")
    if not isinstance(query, str):
        return jsonify(error="query must be a string", saved=False), 400
    query = query.strip()[:120]
    if len(query) < 2:
        return jsonify(error="query must contain at least 2 characters", saved=False), 400
    try:
        articles = fetch_genshin_knowledge(query)
        if not articles:
            return jsonify(query=query, learned=0, saved=True,
                           message="Không tìm thấy bài phù hợp."), 200
        with connect_db() as conn:
            for article in articles:
                conn.execute(
                    """INSERT INTO knowledge(title, extract, source_url, source_name, fetched_at)
                       VALUES (?, ?, ?, ?, ?)
                       ON CONFLICT(source_url) DO UPDATE SET
                         title=excluded.title, extract=excluded.extract,
                         source_name=excluded.source_name, fetched_at=excluded.fetched_at""",
                    (article["title"], article["extract"], article["source_url"],
                     article["source_name"], article["fetched_at"]),
                )
        return jsonify(query=query, learned=len(articles), articles=articles, saved=True), 200
    except Exception as error:
        app.logger.warning("Online knowledge lookup failed: %s", error)
        return jsonify(error="Không thể tra cứu lúc này. Kiểm tra Internet hoặc thử lại sau.",
                       saved=False), 502


@app.get("/knowledge")
def knowledge():
    query = request.args.get("q", "").strip()[:120]
    try:
        with connect_db() as conn:
            if query:
                rows = conn.execute(
                    """SELECT title, extract, source_url, source_name, fetched_at
                       FROM knowledge WHERE title LIKE ? OR extract LIKE ?
                       ORDER BY fetched_at DESC LIMIT 20""",
                    (f"%{query}%", f"%{query}%"),
                ).fetchall()
            else:
                rows = conn.execute(
                    """SELECT title, extract, source_url, source_name, fetched_at
                       FROM knowledge ORDER BY fetched_at DESC LIMIT 20"""
                ).fetchall()
        return jsonify(items=[dict(row) for row in rows], count=len(rows))
    except sqlite3.Error:
        app.logger.exception("Could not read knowledge store")
        return jsonify(error="knowledge database read failed"), 500



def tokenize(text: str) -> set[str]:
    import re
    return {
        token for token in re.findall(r"[a-zA-ZÀ-ỹ0-9]{2,}", text.lower())
        if token not in {"của", "cho", "trong", "được", "với", "the", "and", "from"}
    }


@app.post("/think")
def think():
    """Small retrieval-and-reasoning core; it does not claim to train a model."""
    payload: dict[str, Any] = request.get_json(silent=True) or {}
    question = payload.get("question")
    if not isinstance(question, str):
        return jsonify(error="question must be a string"), 400
    question = question.strip()[:500]
    if len(question) < 3:
        return jsonify(error="question must contain at least 3 characters"), 400

    terms = tokenize(question)
    if not terms:
        return jsonify(error="Không nhận diện được từ khóa trong câu hỏi."), 400

    try:
        with connect_db() as conn:
            knowledge_rows = conn.execute(
                "SELECT title, extract, source_url, source_name FROM knowledge ORDER BY fetched_at DESC LIMIT 300"
            ).fetchall()
            observation_rows = conn.execute(
                """SELECT o.id, o.category, o.content,
                          COALESCE(SUM(CASE WHEN f.helpful=1 THEN 1 ELSE 0 END),0) AS good,
                          COALESCE(SUM(CASE WHEN f.helpful=0 THEN 1 ELSE 0 END),0) AS bad
                   FROM observations o LEFT JOIN feedback f ON f.observation_id=o.id
                   GROUP BY o.id ORDER BY o.id DESC LIMIT 200"""
            ).fetchall()

        evidence = []
        for row in knowledge_rows:
            text_value = f"{row['title']} {row['extract']}"
            candidate_terms = tokenize(text_value)
            overlap = len(terms & candidate_terms)
            if overlap:
                coverage = overlap / max(len(terms), 1)
                precision = overlap / max(len(candidate_terms), 1)
                title_bonus = 0.15 if (terms & tokenize(row["title"])) else 0.0
                score = (0.7 * coverage + 0.3 * precision + title_bonus)
                evidence.append({
                    "kind": "knowledge", "title": row["title"],
                    "excerpt": row["extract"][:700], "source": row["source_name"],
                    "url": row["source_url"], "score": round(min(score, 1.0), 4)
                })
        for row in observation_rows:
            text_value = f"{row['category']} {row['content']}"
            candidate_terms = tokenize(text_value)
            overlap = len(terms & candidate_terms)
            if overlap:
                coverage = overlap / max(len(terms), 1)
                precision = overlap / max(len(candidate_terms), 1)
                quality = 1.0 + min(row["good"], 3) * 0.10 - min(row["bad"], 3) * 0.15
                evidence.append({
                    "kind": "experience", "title": row["category"],
                    "excerpt": row["content"][:500],
                    "score": round(max(0.0, (0.7 * coverage + 0.3 * precision) * quality), 4),
                    "feedback": {"helpful": row["good"], "not_helpful": row["bad"]}
                })

        evidence.sort(key=lambda item: item["score"], reverse=True)
        selected = evidence[:5]
        if selected:
            lines = [
                "Mình tìm thấy một số dữ liệu liên quan trong bộ nhớ:",
                *[f"- {item['title']}: {item['excerpt'][:260]}" for item in selected],
                "Đây là kết quả đối chiếu từ khóa, chưa phải kết luận của mô hình AI đã huấn luyện.",
                "Hãy kiểm tra nguồn và tình huống thực tế trước khi làm theo."
            ]
        else:
            lines = [
                "Bộ nhớ hiện chưa có dữ liệu đủ liên quan để trả lời chắc chắn.",
                "Hãy dùng chức năng Học kiến thức Genshin online với chủ đề cụ thể, rồi hỏi lại."
            ]
        answer = "\n".join(lines)
        with connect_db() as conn:
            conn.execute(
                "INSERT INTO brain_sessions(question, answer, evidence_count, created_at) VALUES (?, ?, ?, ?)",
                (question, answer, len(selected), utc_now())
            )
        return jsonify(question=question, answer=answer, evidence=selected,
                       evidence_count=len(selected), engine="GenshinVision Retrieval Brain",
                       model_trained=False), 200
    except sqlite3.Error:
        app.logger.exception("Brain retrieval failed")
        return jsonify(error="Không đọc được bộ nhớ AI."), 500


@app.get("/brain")
def brain_status():
    try:
        with connect_db() as conn:
            counts = {
                "observations": conn.execute("SELECT COUNT(*) FROM observations").fetchone()[0],
                "knowledge": conn.execute("SELECT COUNT(*) FROM knowledge").fetchone()[0],
                "feedback": conn.execute("SELECT COUNT(*) FROM feedback").fetchone()[0],
                "reasoning_sessions": conn.execute("SELECT COUNT(*) FROM brain_sessions").fetchone()[0],
            }
            recent = conn.execute(
                "SELECT question, evidence_count, created_at FROM brain_sessions ORDER BY id DESC LIMIT 5"
            ).fetchall()
        return jsonify(name="GenshinVision Retrieval Brain", memory=counts,
                       recent=[dict(row) for row in recent], model_trained=False)
    except sqlite3.Error:
        app.logger.exception("Brain status failed")
        return jsonify(error="Không đọc được trạng thái bộ não."), 500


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
