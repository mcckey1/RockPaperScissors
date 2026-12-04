#!/usr/bin/env python3
"""Local web UI. Run: python app.py  then open http://127.0.0.1:5000"""
from __future__ import annotations

import threading
import uuid
from pathlib import Path

from flask import Flask, abort, jsonify, render_template, request, send_file

from downloader import FORMATS, QUALITIES, download_audio, ffmpeg_available

DOWNLOAD_DIR = Path(__file__).parent / "downloads"
app = Flask(__name__)
jobs: dict[str, dict] = {}
lock = threading.Lock()


def run_job(job_id: str, url: str, fmt: str, quality: str, playlist: bool) -> None:
    job = jobs[job_id]

    def progress(d: dict) -> None:
        with lock:
            if d["status"] == "downloading":
                total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
                done = d.get("downloaded_bytes") or 0
                job["percent"] = round(done / total * 100, 1) if total else None
                job["state"] = "downloading"
                job["title"] = d.get("info_dict", {}).get("title", job["title"])
            elif d["status"] == "finished":
                job["state"] = "converting"
            elif d["status"] == "converted":
                job["files"].append(Path(d["filename"]).name)

    try:
        download_audio(url, DOWNLOAD_DIR, fmt, quality, playlist, progress)
        with lock:
            job["state"] = "done" if job["files"] else "error"
            if not job["files"]:
                job["error"] = "No audio file was produced."
    except Exception as e:  # noqa: BLE001
        with lock:
            job["state"] = "error"
            job["error"] = str(e).removeprefix("ERROR: ")


@app.get("/")
def index():
    return render_template("index.html", formats=FORMATS, qualities=QUALITIES, ffmpeg=ffmpeg_available())


@app.post("/download")
def start_download():
    data = request.get_json(force=True)
    url = (data.get("url") or "").strip()
    fmt = data.get("format", "mp3")
    quality = data.get("quality", "192")
    if not url.startswith(("http://", "https://")):
        return jsonify(error="Please enter a valid URL."), 400
    if fmt not in FORMATS or quality not in QUALITIES:
        return jsonify(error="Invalid format or quality."), 400

    job_id = uuid.uuid4().hex[:12]
    jobs[job_id] = {"state": "queued", "percent": 0, "title": url, "files": [], "error": None}
    threading.Thread(
        target=run_job, args=(job_id, url, fmt, quality, bool(data.get("playlist"))), daemon=True
    ).start()
    return jsonify(id=job_id)


@app.get("/status/<job_id>")
def status(job_id: str):
    job = jobs.get(job_id) or abort(404)
    with lock:
        return jsonify(job)


@app.get("/file/<job_id>/<int:index>")
def get_file(job_id: str, index: int):
    job = jobs.get(job_id) or abort(404)
    if index >= len(job["files"]):
        abort(404)
    path = (DOWNLOAD_DIR / job["files"][index]).resolve()
    if path.parent != DOWNLOAD_DIR.resolve() or not path.is_file():
        abort(404)
    return send_file(path, as_attachment=True)


if __name__ == "__main__":
    DOWNLOAD_DIR.mkdir(exist_ok=True)
    app.run(host="127.0.0.1", port=5000)
