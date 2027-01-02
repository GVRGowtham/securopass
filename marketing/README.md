# SecuroPass Marketing Assets & Promo Video Pipeline

All Play Store graphics and the 9:16 SecuroPass walkthrough promo video are generated reproducibly from code and assets checked into this folder.

## Directory Layout

- `generate_play_assets.py` — Generates the `512×512` app icon, `1024×500` feature graphic, and `1080×1920` Play Store screenshots into `play_store/`.
- `generate_promo_video.py` — Generates the `1080×1920` 30 fps H.264 + AAC walkthrough video (`../docs/assets/securopass-story.mp4`) and hero poster (`../docs/assets/video-poster.webp`) from the screenshots in `play_store/screenshots/`.
- `play_store/` — Checked-in PNG outputs and source HTML templates (`play_store/templates/`).

## Prerequisites

- Python 3.10+ with `pillow` and `piper-tts` (`pip install pillow piper-tts`)
- `ffmpeg` & `ffprobe` on `PATH`
- Google Chrome or Chromium (`google-chrome` / `chromium`, or set `CHROME_BIN`)

## Regenerate Assets

```bash
# 1. Update Play Store icon, feature graphic, and screenshots
python3 marketing/generate_play_assets.py

# 2. Rebuild the promo video & website poster (auto-caches Piper neural voice in marketing/.cache/)
python3 marketing/generate_promo_video.py
```

To edit the video storyboard, narration lines, captions, or featured screenshots, update the `SCENES` list near the top of `marketing/generate_promo_video.py` and re-run Step 2.
