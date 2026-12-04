# YouTube Audio Downloader

A small Python app that saves the audio track from YouTube videos (or playlists) as MP3, M4A, Opus, WAV or FLAC. It uses [yt-dlp](https://github.com/yt-dlp/yt-dlp) for downloading and ffmpeg for conversion, and embeds the title, artist and cover art when the format supports it.

Use it only for content you own or have permission to download, and follow YouTube's Terms of Service.

## Setup

1. Install **Python 3.9+** and **ffmpeg** (`brew install ffmpeg`, `sudo apt install ffmpeg`, or `winget install ffmpeg`).
2. Install the Python packages:

   ```bash
   cd YouTubeAudioDownloader
   python -m venv .venv
   source .venv/bin/activate      # Windows: .venv\Scripts\activate
   pip install -r requirements.txt
   ```

## Web app

```bash
python app.py
```

Open http://127.0.0.1:5000, paste a link, pick a format and quality, and click **Download**. Progress shows on the page and a download link appears when it is done. Files are also saved in `downloads/`.

## Command line

```bash
python cli.py "https://www.youtube.com/watch?v=VIDEO_ID"
python cli.py URL1 URL2 -f m4a -q 256 -o ~/Music
python cli.py "https://www.youtube.com/playlist?list=..." --playlist
```

| Option | Default | Choices |
|---|---|---|
| `-f`, `--format` | `mp3` | mp3, m4a, opus, wav, flac |
| `-q`, `--quality` | `192` | 320, 256, 192, 128 (kbps; ignored for wav/flac) |
| `-o`, `--output` | `downloads` | any folder |
| `--playlist` | off | download every video in a playlist link |

## Troubleshooting

YouTube changes often. If downloads start failing, update yt-dlp first: `pip install -U yt-dlp`.
