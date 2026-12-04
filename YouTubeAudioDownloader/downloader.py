"""Core audio-download logic built on yt-dlp (requires ffmpeg on PATH)."""
from __future__ import annotations

import shutil
from pathlib import Path
from typing import Callable, Optional

import yt_dlp

FORMATS = ("mp3", "m4a", "opus", "wav", "flac")
QUALITIES = ("320", "256", "192", "128")

ProgressFn = Callable[[dict], None]


class _SilentLogger:
    """yt-dlp prints errors itself; the caller reports them from the raised exception instead."""

    def debug(self, msg: str) -> None: ...
    def info(self, msg: str) -> None: ...
    def warning(self, msg: str) -> None: ...
    def error(self, msg: str) -> None: ...


def ffmpeg_available() -> bool:
    return shutil.which("ffmpeg") is not None


def download_audio(
    url: str,
    output_dir: str | Path = "downloads",
    audio_format: str = "mp3",
    quality: str = "192",
    playlist: bool = False,
    on_progress: Optional[ProgressFn] = None,
) -> list[Path]:
    """Download the audio track(s) of a video or playlist URL.

    Returns the list of files written. Raises yt_dlp.utils.DownloadError on failure.
    """
    if audio_format not in FORMATS:
        raise ValueError(f"format must be one of {FORMATS}")
    if quality not in QUALITIES:
        raise ValueError(f"quality must be one of {QUALITIES}")
    if not ffmpeg_available():
        raise RuntimeError("ffmpeg was not found on PATH; install it first.")

    out = Path(output_dir).expanduser().resolve()
    out.mkdir(parents=True, exist_ok=True)
    written: list[Path] = []

    def hook(d: dict) -> None:
        if on_progress:
            on_progress(d)

    def post_hook(d: dict) -> None:
        # Fires after each post-processor; the final one holds the converted file.
        if d.get("status") == "finished" and d.get("postprocessor") == "MoveFiles":
            path = d.get("info_dict", {}).get("filepath")
            if path:
                written.append(Path(path))
                if on_progress:
                    on_progress({"status": "converted", "filename": path})

    postprocessors = [
        {
            "key": "FFmpegExtractAudio",
            "preferredcodec": audio_format,
            "preferredquality": quality,
        },
        {"key": "FFmpegMetadata", "add_metadata": True},
    ]
    if audio_format in ("mp3", "m4a", "opus", "flac"):
        postprocessors.append({"key": "EmbedThumbnail"})

    opts = {
        "format": "bestaudio/best",
        "outtmpl": str(out / "%(title)s [%(id)s].%(ext)s"),
        "noplaylist": not playlist,
        "writethumbnail": True,
        "postprocessors": postprocessors,
        "progress_hooks": [hook],
        "postprocessor_hooks": [post_hook],
        "quiet": True,
        "no_warnings": True,
        "noprogress": True,
        "logger": _SilentLogger(),
    }

    with yt_dlp.YoutubeDL(opts) as ydl:
        ydl.download([url])
    return written
