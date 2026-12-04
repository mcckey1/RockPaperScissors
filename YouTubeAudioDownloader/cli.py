#!/usr/bin/env python3
"""Command-line interface: python cli.py <url> [url ...] [-f mp3] [-q 192] [-o downloads]"""
import argparse
import sys

from downloader import FORMATS, QUALITIES, download_audio


def main() -> int:
    p = argparse.ArgumentParser(description="Download audio from YouTube videos.")
    p.add_argument("urls", nargs="+", help="video or playlist URL(s)")
    p.add_argument("-f", "--format", default="mp3", choices=FORMATS)
    p.add_argument("-q", "--quality", default="192", choices=QUALITIES, help="bitrate in kbps (lossy formats)")
    p.add_argument("-o", "--output", default="downloads", help="output folder")
    p.add_argument("--playlist", action="store_true", help="download the whole playlist if the URL has one")
    args = p.parse_args()

    def progress(d: dict) -> None:
        if d["status"] == "downloading":
            total = d.get("total_bytes") or d.get("total_bytes_estimate")
            pct = f"{d.get('downloaded_bytes', 0) / total * 100:5.1f}%" if total else "..."
            print(f"\r  downloading {pct}", end="", flush=True)
        elif d["status"] == "finished":
            print("\r  downloaded, converting...   ")
        elif d["status"] == "converted":
            print(f"  saved: {d['filename']}")

    failures = 0
    for url in args.urls:
        print(f"> {url}")
        try:
            download_audio(url, args.output, args.format, args.quality, args.playlist, progress)
        except Exception as e:  # noqa: BLE001
            failures += 1
            print(f"  error: {str(e).removeprefix('ERROR: ')}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
