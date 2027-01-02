#!/usr/bin/env python3
"""
SecuroPass — Reproducible 9:16 Promo Video Generator (1080x1920, 30 fps, H.264 + AAC)

Renders a studio-grade vertical product walkthrough video using:
  1. Checked-in Play Store UI screenshots & icon (marketing/play_store/)
  2. Headless Chrome HTML/CSS scene rendering (crisp typography, frosted glass, bezels)
  3. Offline neural voiceover via piper-tts (en_US-lessac-medium, auto-cached)
  4. Pure-Python synthesized warm ambient pad mixed gently underneath narration
  5. FFmpeg smooth Ken Burns motion, crossfades, continuous story progress bar & WebP poster

Outputs:
  - docs/assets/securopass-story.mp4   (embedded on the SecuroPass website)
  - docs/assets/video-poster.webp      (crisp hero poster thumbnail)

Usage:
  python3 marketing/generate_promo_video.py
"""

from __future__ import annotations

import base64
import math
import os
import shutil
import struct
import subprocess
import urllib.request
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import List, Optional

from PIL import Image

# ---------------------------------------------------------------------------
# Paths & Environment
# ---------------------------------------------------------------------------
MARKETING_DIR = Path(__file__).resolve().parent
REPO_ROOT = MARKETING_DIR.parent
PLAY_STORE_DIR = MARKETING_DIR / "play_store"
SHOTS_DIR = PLAY_STORE_DIR / "screenshots"
ICON_PATH = PLAY_STORE_DIR / "play_store_icon_512.png"

CACHE_DIR = MARKETING_DIR / ".cache"
VOICE_DIR = CACHE_DIR / "voices"
TMP_DIR = MARKETING_DIR / "tmp" / "promo_build"

DOCS_ASSETS_DIR = REPO_ROOT / "docs" / "assets"
OUT_VIDEO = DOCS_ASSETS_DIR / "securopass-story.mp4"
OUT_POSTER = DOCS_ASSETS_DIR / "video-poster.webp"

WIDTH = 1080
HEIGHT = 1920
FPS = 30
APP_VERSION = "v1.1.1"

VOICE_NAME = "en_US-lessac-medium"
VOICE_BASE_URL = (
    "https://huggingface.co/rhasspy/piper-voices/resolve/main/"
    "en/en_US/lessac/medium"
)

CHROME_BIN = (
    os.environ.get("CHROME_BIN")
    or shutil.which("google-chrome")
    or shutil.which("chromium")
    or shutil.which("chromium-browser")
    or "/usr/bin/google-chrome"
)

# ---------------------------------------------------------------------------
# Editable Storyboard (Update headlines, captions, narration, or screenshots here)
# ---------------------------------------------------------------------------
@dataclass
class SceneSpec:
    scene_id: str
    kind: str  # "hook", "hero", "feature", "dual_feature", "outro"
    narration: str
    caption: str
    theme: str = "dark"  # "dark" or "light"
    kicker: str = ""
    headline: str = ""
    screenshot: Optional[str] = None
    screenshot_secondary: Optional[str] = None
    pill_note: str = ""
    extra_pad_sec: float = 0.75


SCENES: List[SceneSpec] = [
    SceneSpec(
        scene_id="01_hook",
        kind="hook",
        theme="dark",
        narration=(
            "Managing your passwords shouldn't mean trusting a stranger's server, "
            "or memorizing yet another master password."
        ),
        caption="Managing passwords shouldn't mean trusting a stranger's server — or memorizing another master password.",
        extra_pad_sec=0.8,
    ),
    SceneSpec(
        scene_id="02_hero",
        kind="hero",
        theme="dark",
        kicker=f"OFFLINE-FIRST · OPEN SOURCE · {APP_VERSION}",
        headline="SecuroPass",
        narration=(
            "Meet SecuroPass — an open-source, offline-first Android password manager "
            "where every credential stays strictly under your control."
        ),
        caption="Meet SecuroPass — an offline-first, open-source Android vault that stays strictly yours.",
        extra_pad_sec=0.9,
    ),
    SceneSpec(
        scene_id="03_fingerprint",
        kind="feature",
        theme="light",
        kicker="FINGERPRINT + 5-MIN WINDOW",
        headline="Unlock once.<br/>Copy in a tap.",
        screenshot="02_quick_copy_sheet.png",
        pill_note="Auto-clearing clipboard · FLAG_SECURE",
        narration=(
            "Browse titles right away, then verify your fingerprint once to unlock a smooth "
            "five-minute window. Tap any login or password to copy, with automatic clipboard clearing."
        ),
        caption="Browse instantly, unlock once with your fingerprint, and copy with auto-clearing clipboard.",
    ),
    SceneSpec(
        scene_id="04_drive",
        kind="feature",
        theme="dark",
        kicker="ZERO-SERVER DRIVE BACKUP",
        headline="Encrypted before it<br/>leaves your phone.",
        screenshot="04_private_drive_backup.png",
        pill_note="AES-256-GCM · 4 KiB Padded · drive.appdata",
        narration=(
            "Every save encrypts your vault with AES-256-GCM, pads it into unreadable "
            "four-kilobyte blocks, and syncs privately to your own Google Drive hidden app folder."
        ),
        caption="AES-256-GCM encrypted, 4 KiB-padded blobs synced strictly to your own Google Drive.",
    ),
    SceneSpec(
        scene_id="05_health",
        kind="feature",
        theme="light",
        kicker="100% OFFLINE HEALTH CHECK",
        headline="Audit your vault.<br/>Zero cloud scans.",
        screenshot="07_password_health.png",
        pill_note="Weak · Reused · Old (180d+) · Password History",
        narration=(
            "Run a private Health Check completely offline to spot weak, reused, or older "
            "passwords — and update them in one tap with automatic five-step password history."
        ),
        caption="Spot weak, reused, and old passwords offline — with automatic 5-step password history.",
    ),
    SceneSpec(
        scene_id="06_autofill",
        kind="dual_feature",
        theme="dark",
        kicker="PASSPHRASES & NATIVE AUTOFILL",
        headline="Built for real<br/>everyday sign-ins.",
        screenshot="03_smart_add_entry.png",
        screenshot_secondary="06_dark_mode_autofill.png",
        pill_note="Email · Phone · PIN · Random & Passphrases",
        narration=(
            "Save emails, phone numbers, or PIN-only entries, generate random passwords or "
            "memorable passphrases, and autofill across apps and Chrome in a single tap."
        ),
        caption="Email, phone, or PIN entries, memorable passphrases, and 1-tap Android Autofill.",
    ),
    SceneSpec(
        scene_id="07_migration",
        kind="feature",
        theme="light",
        kicker="EFFORTLESS MIGRATION",
        headline="Switch in seconds.<br/>Keep full control.",
        screenshot="05_csv_migration.png",
        pill_note="Chrome & Apple CSV · 1-Tap Plaintext Delete",
        narration=(
            "Moving from Chrome, Google Password Manager, or Apple? Import your CSV completely "
            "offline, delete the plaintext file in one tap, and recover keys seamlessly on a new phone."
        ),
        caption="Import CSVs offline in seconds, delete plaintext in one tap, and recover keys effortlessly.",
    ),
    SceneSpec(
        scene_id="08_outro",
        kind="outro",
        theme="dark",
        headline="SecuroPass",
        narration=(
            "SecuroPass. Free, open source, and built so your passwords always stay yours. "
            "Join the Google Play Closed Beta today."
        ),
        caption="Free, open source (GPL-3.0), and built so your passwords always stay yours.",
        extra_pad_sec=1.6,
    ),
]

# ---------------------------------------------------------------------------
# Helpers: Assets & Cropping
# ---------------------------------------------------------------------------
def image_to_data_uri(path: Path) -> str:
    b64 = base64.b64encode(path.read_bytes()).decode("ascii")
    mime = "image/png" if path.suffix.lower() == ".png" else "image/webp"
    return f"data:{mime};base64,{b64}"


def extract_clean_phone_screen(screenshot_name: str, out_dir: Path) -> Path:
    """
    Crops just the crisp inner Android phone screen (excluding the Play Store promo
    header and outer dark bezel) from a 1080x1920 marketing screenshot so we can
    frame it cleanly inside any video composition without double headers.
    """
    src = SHOTS_DIR / screenshot_name
    out = out_dir / f"screen_{screenshot_name}"
    if out.exists():
        return out
    im = Image.open(src).convert("RGB")
    # Find the phone frame top by scanning vertical center for bezel (#121514) / inner screen
    # In generate_play_assets.py, phone-frame is 780x1350 centered at x=150..930 with 18px bezel.
    # Scan column x=540 from y=340..620 to locate exact inner screen top edge dynamically.
    px = im.load()
    screen_top = 485
    for y in range(340, 650):
        r, g, b = px[540, y]
        # Outer background is dark green (#091412..#134E4A); bezel is #121514;
        # Light screen starts at #F6F7F5 (r>230) and dark screen starts at #0D0F0E (after bezel border)
        if r > 220 and g > 220 and b > 220:
            screen_top = y
            break
    else:
        # Dark phone screenshot (06_dark_mode_autofill.png): find top bezel bright border line
        for y in range(340, 620):
            r, g, b = px[540, y]
            # Bezel border is subtle light gray (~50..90), inner screen starts 20px below bezel top
            if abs(r - g) < 8 and abs(g - b) < 8 and r > 32:
                screen_top = y + 20
                break

    # Phone inner screen is 744px wide (x=168..912), ~1314px tall
    crop_box = (168, screen_top, 912, min(im.height - 96, screen_top + 1314))
    cropped = im.crop(crop_box)
    cropped.save(out, "PNG", optimize=True)
    return out


# ---------------------------------------------------------------------------
# HTML/CSS Scene Renderers (1080x1920 via Headless Chrome)
# ---------------------------------------------------------------------------
BASE_SCENE_CSS = """
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  width: 1080px;
  height: 1920px;
  overflow: hidden;
  font-family: 'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Noto Sans', sans-serif;
  -webkit-font-smoothing: antialiased;
  position: relative;
}
.mono {
  font-family: 'JetBrains Mono', ui-monospace, 'DejaVu Sans Mono', Consolas, monospace;
}
.caption-wrap {
  position: absolute;
  left: 64px;
  right: 64px;
  bottom: 72px;
  text-align: center;
  z-index: 20;
}
.caption-dark {
  color: rgba(255, 255, 255, 0.94);
  font-size: 34px;
  font-weight: 600;
  line-height: 1.38;
  letter-spacing: -0.01em;
  text-shadow: 0 3px 18px rgba(0, 0, 0, 0.72);
}
.caption-light {
  color: #111413;
  font-size: 34px;
  font-weight: 600;
  line-height: 1.38;
  letter-spacing: -0.01em;
}
.phone-bezel {
  background: #121514;
  border-radius: 62px;
  padding: 16px;
  border: 2px solid rgba(255, 255, 255, 0.16);
  box-shadow: 0 42px 92px rgba(0, 0, 0, 0.42), 0 8px 24px rgba(0, 0, 0, 0.24);
  overflow: hidden;
}
.phone-bezel img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: top center;
  border-radius: 48px;
}
"""


def render_html_to_png(html: str, out_png: Path) -> Path:
    html_path = out_png.with_suffix(".html")
    html_path.write_text(html, encoding="utf-8")
    raw_png = out_png.with_name(f"{out_png.stem}_raw.png")
    cmd = [
        CHROME_BIN,
        "--headless=new",
        "--no-sandbox",
        "--disable-gpu",
        "--hide-scrollbars",
        "--force-device-scale-factor=1",
        f"--window-size={WIDTH},{HEIGHT}",
        f"--screenshot={raw_png}",
        f"file://{html_path}",
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    im = Image.open(raw_png).convert("RGB")
    if im.size != (WIDTH, HEIGHT):
        im = im.crop((0, 0, WIDTH, HEIGHT))
    im.save(out_png, "PNG", optimize=True)
    raw_png.unlink(missing_ok=True)
    return out_png


def build_hook_html(caption: str, visible_cards: int) -> str:
    cards = [
        (
            "#EF4444",
            "rgba(239,68,68,0.14)",
            "!",
            "Security Alert · Cloud Vault",
            "Third-party breach — reset 48 passwords now",
            "-1.4deg",
        ),
        (
            "#F59E0B",
            "rgba(245,158,11,0.16)",
            "🔑",
            "Master Password Required",
            "Enter your 24-character master phrase to continue",
            "1.1deg",
        ),
        (
            "#0F766E",
            "rgba(15,118,110,0.14)",
            "✕",
            "Subscription Expired · $4.99/mo",
            "Upgrade to Pro to sync passwords on your phone",
            "-0.6deg",
        ),
    ]
    cards_html = []
    for idx, (accent, bg_tint, glyph, title, body, tilt) in enumerate(cards):
        opacity = "1" if idx < visible_cards else "0"
        translate = "0px" if idx < visible_cards else "36px"
        cards_html.append(
            f"""
            <div style="
              opacity:{opacity};
              transform: translateY({translate}) rotate({tilt});
              width: 860px;
              background: rgba(255,255,255,0.96);
              border-radius: 30px;
              padding: 28px 32px;
              display: flex;
              align-items: center;
              gap: 24px;
              border-left: 10px solid {accent};
              box-shadow: 0 28px 64px rgba(0,0,0,0.48);
            ">
              <div style="
                width: 72px; height: 72px; border-radius: 20px;
                background: {bg_tint}; color: {accent};
                display: grid; place-items: center;
                font-size: 34px; font-weight: 800; flex-shrink: 0;
              ">{glyph}</div>
              <div style="flex:1;">
                <div style="font-size:24px;font-weight:700;color:{accent};margin-bottom:5px;">{title}</div>
                <div style="font-size:28px;font-weight:700;color:#111413;line-height:1.25;">{body}</div>
              </div>
            </div>
            """
        )

    return f"""<!DOCTYPE html><html><head><style>{BASE_SCENE_CSS}
    body {{
      background:
        radial-gradient(circle at 75% 78%, rgba(185, 28, 28, 0.28) 0%, transparent 54%),
        radial-gradient(circle at 22% 22%, rgba(15, 118, 110, 0.24) 0%, transparent 55%),
        linear-gradient(165deg, #0D1114 0%, #090C0B 60%, #140D0E 100%);
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 160px 64px 260px;
      gap: 34px;
    }}
    </style></head><body>
      {"".join(cards_html)}
      <div class="caption-wrap caption-dark">{caption}</div>
    </body></html>"""


def build_hero_html(
    spec: SceneSpec,
    icon_uri: str,
    left_uri: str,
    center_uri: str,
    right_uri: str,
    show_phones: bool = True,
    show_caption: bool = True,
) -> str:
    phones_opacity = "1" if show_phones else "0"
    phones_shift = "0px" if show_phones else "60px"
    caption_block = (
        f'<div class="caption-wrap caption-dark">{spec.caption}</div>'
        if show_caption
        else ""
    )
    return f"""<!DOCTYPE html><html><head><style>{BASE_SCENE_CSS}
    body {{
      background:
        radial-gradient(circle at 50% 18%, rgba(20, 184, 166, 0.26) 0%, transparent 52%),
        radial-gradient(circle at 82% 88%, rgba(15, 118, 110, 0.34) 0%, transparent 52%),
        linear-gradient(170deg, #0A1B19 0%, #0B1110 52%, #071311 100%);
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 145px 48px 0;
      color: #FFFFFF;
    }}
    .app-icon {{
      width: 174px; height: 174px;
      border-radius: 42px;
      overflow: hidden;
      border: 2.5px solid rgba(209, 250, 229, 0.28);
      box-shadow: 0 26px 64px rgba(0, 0, 0, 0.55), 0 0 42px rgba(45, 212, 191, 0.22);
      margin-bottom: 34px;
    }}
    .app-icon img {{ width: 100%; height: 100%; display: block; }}
    .kicker {{
      padding: 12px 26px;
      border-radius: 999px;
      background: rgba(45, 212, 191, 0.14);
      border: 1.5px solid rgba(45, 212, 191, 0.36);
      color: #99F6E4;
      font-size: 21px;
      font-weight: 700;
      letter-spacing: 0.09em;
      margin-bottom: 24px;
    }}
    h1 {{
      font-size: 96px;
      font-weight: 800;
      letter-spacing: -0.035em;
      line-height: 1.02;
      margin-bottom: 18px;
      text-align: center;
    }}
    .sub {{
      font-size: 32px;
      font-weight: 600;
      color: #5EEAD4;
      letter-spacing: -0.01em;
      margin-bottom: 62px;
      text-align: center;
    }}
    .stage {{
      position: relative;
      width: 980px;
      height: 820px;
      display: flex;
      justify-content: center;
      align-items: center;
      opacity: {phones_opacity};
      transform: translateY({phones_shift});
    }}
    .p-side {{
      position: absolute;
      width: 374px;
      height: 648px;
      border-radius: 44px;
      padding: 11px;
      top: 96px;
    }}
    .p-side img {{ border-radius: 34px; }}
    .p-left {{ left: 10px; transform: rotate(-6deg); z-index: 1; }}
    .p-right {{ right: 10px; transform: rotate(6deg); z-index: 1; }}
    .p-center {{
      position: relative;
      width: 428px;
      height: 740px;
      border-radius: 50px;
      padding: 13px;
      z-index: 3;
      box-shadow: 0 42px 96px rgba(0, 0, 0, 0.72), 0 0 48px rgba(45, 212, 191, 0.16);
    }}
    .p-center img {{ border-radius: 38px; }}
    </style></head><body>
      <div class="app-icon"><img src="{icon_uri}" alt="SecuroPass" /></div>
      <div class="kicker mono">{spec.kicker}</div>
      <h1>{spec.headline}</h1>
      <div class="sub">Fingerprint Vault · Drive Backup · Health Check</div>
      <div class="stage">
        <div class="phone-bezel p-side p-left"><img src="{left_uri}" alt="" /></div>
        <div class="phone-bezel p-side p-right"><img src="{right_uri}" alt="" /></div>
        <div class="phone-bezel p-center"><img src="{center_uri}" alt="" /></div>
      </div>
      {caption_block}
    </body></html>"""


def build_feature_html(spec: SceneSpec, screen_uri: str) -> str:
    is_dark = spec.theme == "dark"
    bg_css = (
        "radial-gradient(circle at 78% 14%, rgba(20, 184, 166, 0.24) 0%, transparent 48%), "
        "radial-gradient(circle at 20% 85%, rgba(15, 118, 110, 0.26) 0%, transparent 52%), "
        "linear-gradient(170deg, #091614 0%, #0D0F0E 55%, #071210 100%)"
        if is_dark
        else "radial-gradient(circle at 80% 12%, rgba(15, 118, 110, 0.12) 0%, transparent 48%), "
        "radial-gradient(circle at 18% 82%, rgba(22, 163, 74, 0.10) 0%, transparent 52%), "
        "linear-gradient(175deg, #F8FAF8 0%, #EEF3F0 100%)"
    )
    kicker_bg = "rgba(45, 212, 191, 0.14)" if is_dark else "#E6F4F1"
    kicker_border = "rgba(45, 212, 191, 0.36)" if is_dark else "rgba(15, 118, 110, 0.26)"
    kicker_fg = "#99F6E4" if is_dark else "#0B5D56"
    h_color = "#FFFFFF" if is_dark else "#111413"
    pill_bg = "rgba(255, 255, 255, 0.08)" if is_dark else "#FFFFFF"
    pill_border = "rgba(255, 255, 255, 0.16)" if is_dark else "#D5D9D3"
    pill_fg = "#D1FAE5" if is_dark else "#33403C"
    caption_cls = "caption-dark" if is_dark else "caption-light"

    return f"""<!DOCTYPE html><html><head><style>{BASE_SCENE_CSS}
    body {{
      background: {bg_css};
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 108px 56px 0;
    }}
    .kicker {{
      padding: 10px 24px;
      border-radius: 999px;
      background: {kicker_bg};
      border: 1.5px solid {kicker_border};
      color: {kicker_fg};
      font-size: 21px;
      font-weight: 700;
      letter-spacing: 0.08em;
      margin-bottom: 22px;
    }}
    h2 {{
      font-size: 66px;
      font-weight: 800;
      line-height: 1.08;
      letter-spacing: -0.03em;
      text-align: center;
      color: {h_color};
      margin-bottom: 22px;
    }}
    .pill-note {{
      padding: 10px 22px;
      border-radius: 999px;
      background: {pill_bg};
      border: 1.5px solid {pill_border};
      color: {pill_fg};
      font-size: 21px;
      font-weight: 600;
      margin-bottom: 36px;
    }}
    .main-phone {{
      width: 676px;
      height: 1170px;
    }}
    </style></head><body>
      <div class="kicker mono">{spec.kicker}</div>
      <h2>{spec.headline}</h2>
      <div class="pill-note">{spec.pill_note}</div>
      <div class="phone-bezel main-phone"><img src="{screen_uri}" alt="" /></div>
      <div class="caption-wrap {caption_cls}">{spec.caption}</div>
    </body></html>"""


def build_dual_feature_html(spec: SceneSpec, primary_uri: str, secondary_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><style>{BASE_SCENE_CSS}
    body {{
      background:
        radial-gradient(circle at 22% 16%, rgba(45, 212, 191, 0.22) 0%, transparent 48%),
        radial-gradient(circle at 80% 82%, rgba(22, 163, 74, 0.20) 0%, transparent 52%),
        linear-gradient(170deg, #091614 0%, #0D0F0E 55%, #071210 100%);
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 108px 48px 0;
      color: #FFFFFF;
    }}
    .kicker {{
      padding: 10px 24px;
      border-radius: 999px;
      background: rgba(45, 212, 191, 0.14);
      border: 1.5px solid rgba(45, 212, 191, 0.36);
      color: #99F6E4;
      font-size: 21px;
      font-weight: 700;
      letter-spacing: 0.08em;
      margin-bottom: 22px;
    }}
    h2 {{
      font-size: 66px;
      font-weight: 800;
      line-height: 1.08;
      letter-spacing: -0.03em;
      text-align: center;
      color: #FFFFFF;
      margin-bottom: 22px;
    }}
    .pill-note {{
      padding: 10px 22px;
      border-radius: 999px;
      background: rgba(255, 255, 255, 0.08);
      border: 1.5px solid rgba(255, 255, 255, 0.16);
      color: #D1FAE5;
      font-size: 21px;
      font-weight: 600;
      margin-bottom: 44px;
    }}
    .dual-stage {{
      position: relative;
      width: 960px;
      height: 1120px;
    }}
    .dual-left {{
      position: absolute;
      left: 22px;
      top: 52px;
      width: 500px;
      height: 920px;
      transform: rotate(-3.5deg);
      border-radius: 52px;
      padding: 13px;
      z-index: 1;
    }}
    .dual-left img {{ border-radius: 41px; }}
    .dual-right {{
      position: absolute;
      right: 18px;
      top: 120px;
      width: 520px;
      height: 950px;
      transform: rotate(3deg);
      border-radius: 54px;
      padding: 14px;
      z-index: 2;
      box-shadow: 0 46px 96px rgba(0, 0, 0, 0.72), 0 0 42px rgba(45, 212, 191, 0.16);
    }}
    .dual-right img {{ border-radius: 42px; }}
    </style></head><body>
      <div class="kicker mono">{spec.kicker}</div>
      <h2>{spec.headline}</h2>
      <div class="pill-note">{spec.pill_note}</div>
      <div class="dual-stage">
        <div class="phone-bezel dual-left"><img src="{primary_uri}" alt="" /></div>
        <div class="phone-bezel dual-right"><img src="{secondary_uri}" alt="" /></div>
      </div>
      <div class="caption-wrap caption-dark">{spec.caption}</div>
    </body></html>"""


def build_outro_html(spec: SceneSpec, icon_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><style>{BASE_SCENE_CSS}
    body {{
      background:
        radial-gradient(circle at 50% 20%, rgba(20, 184, 166, 0.28) 0%, transparent 50%),
        radial-gradient(circle at 80% 88%, rgba(15, 118, 110, 0.36) 0%, transparent 54%),
        linear-gradient(168deg, #0A1D1B 0%, #0A0F0E 55%, #071916 100%);
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 120px 64px 210px;
      color: #FFFFFF;
    }}
    .app-icon {{
      width: 186px; height: 186px;
      border-radius: 44px;
      overflow: hidden;
      border: 3px solid rgba(94, 234, 212, 0.45);
      box-shadow: 0 28px 68px rgba(0, 0, 0, 0.58), 0 0 48px rgba(45, 212, 191, 0.24);
      margin-bottom: 34px;
    }}
    .app-icon img {{ width: 100%; height: 100%; display: block; }}
    h1 {{
      font-size: 92px;
      font-weight: 800;
      letter-spacing: -0.035em;
      margin-bottom: 14px;
      text-align: center;
    }}
    .tagline {{
      font-size: 34px;
      font-weight: 600;
      color: #5EEAD4;
      margin-bottom: 54px;
      text-align: center;
    }}
    .grid {{
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 22px;
      width: 100%;
      max-width: 920px;
      margin-bottom: 58px;
    }}
    .card {{
      background: rgba(255, 255, 255, 0.06);
      border: 1.5px solid rgba(255, 255, 255, 0.14);
      border-radius: 28px;
      padding: 28px;
    }}
    .card-glyph {{
      font-size: 34px;
      margin-bottom: 12px;
    }}
    .card-title {{
      font-size: 27px;
      font-weight: 700;
      color: #99F6E4;
      margin-bottom: 8px;
    }}
    .card-body {{
      font-size: 22px;
      line-height: 1.42;
      color: rgba(241, 245, 243, 0.84);
    }}
    .cta-pill {{
      background: #FFFFFF;
      color: #082F2C;
      font-size: 30px;
      font-weight: 800;
      padding: 24px 52px;
      border-radius: 999px;
      box-shadow: 0 22px 52px rgba(0, 0, 0, 0.48), 0 0 32px rgba(45, 212, 191, 0.22);
      margin-bottom: 24px;
    }}
    .url {{
      font-size: 24px;
      font-weight: 600;
      color: rgba(209, 250, 229, 0.82);
      letter-spacing: 0.02em;
    }}
    </style></head><body>
      <div class="app-icon"><img src="{icon_uri}" alt="SecuroPass" /></div>
      <h1>SecuroPass</h1>
      <div class="tagline">Passwords That Stay Yours.</div>
      <div class="grid">
        <div class="card">
          <div class="card-glyph">🔒</div>
          <div class="card-title">Hardware-Sealed Vault</div>
          <div class="card-body">AES-256-GCM behind Android Keystore &amp; fingerprint unlock.</div>
        </div>
        <div class="card">
          <div class="card-glyph">☁️</div>
          <div class="card-title">Your Google Drive</div>
          <div class="card-body">Opaque 4 KiB-padded blobs in your hidden appDataFolder.</div>
        </div>
        <div class="card">
          <div class="card-glyph">🛡️</div>
          <div class="card-title">Offline Health Check</div>
          <div class="card-body">Spot weak, reused &amp; old logins with 5-step password history.</div>
        </div>
        <div class="card">
          <div class="card-glyph">✦</div>
          <div class="card-title">Free &amp; Open Source</div>
          <div class="card-body">GNU GPL-3.0, zero ads, zero tracking, zero vendor servers.</div>
        </div>
      </div>
      <div class="cta-pill">▶ Join Google Play Closed Beta</div>
      <div class="url mono">gvrgowtham.github.io/securopass</div>
      <div class="caption-wrap caption-dark">{spec.caption}</div>
    </body></html>"""


# ---------------------------------------------------------------------------
# Voiceover (Offline Neural Piper TTS) & Warm Ambient Audio Pad
# ---------------------------------------------------------------------------
def ensure_piper_voice() -> Path:
    VOICE_DIR.mkdir(parents=True, exist_ok=True)
    onnx_path = VOICE_DIR / f"{VOICE_NAME}.onnx"
    json_path = VOICE_DIR / f"{VOICE_NAME}.onnx.json"
    if not onnx_path.exists():
        print(f"Downloading Piper neural voice ({VOICE_NAME})...")
        urllib.request.urlretrieve(f"{VOICE_BASE_URL}/{VOICE_NAME}.onnx", onnx_path)
    if not json_path.exists():
        urllib.request.urlretrieve(f"{VOICE_BASE_URL}/{VOICE_NAME}.onnx.json", json_path)
    return onnx_path


def synthesize_narration_wav(text: str, model_path: Path, out_wav: Path) -> float:
    from piper import PiperVoice

    voice = PiperVoice.load(str(model_path))
    with wave.open(str(out_wav), "wb") as wf:
        voice.synthesize_wav(text, wf)
    return get_media_duration(out_wav)


def get_media_duration(path: Path) -> float:
    out = subprocess.check_output(
        [
            "ffprobe",
            "-v",
            "quiet",
            "-show_entries",
            "format=duration",
            "-of",
            "csv=p=0",
            str(path),
        ],
        text=True,
    ).strip()
    return float(out)


def synthesize_ambient_pad(duration_sec: float, out_wav: Path, sample_rate: int = 44100) -> Path:
    """
    Generates a calm, warm, royalty-free stereo ambient chord pad (Cmaj9 -> Am9 -> Fmaj7 -> G6)
    in pure Python to sit gently underneath the voiceover.
    """
    chords = [
        [261.63, 329.63, 392.00, 493.88, 587.33],  # Cmaj9
        [220.00, 261.63, 329.63, 392.00, 493.88],  # Am9
        [174.61, 220.00, 261.63, 329.63, 392.00],  # Fmaj7
        [196.00, 246.94, 293.66, 329.63, 440.00],  # G6
    ]
    bar_sec = 5.5
    total_samples = int(duration_sec * sample_rate)
    two_pi = 2.0 * math.pi

    with wave.open(str(out_wav), "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)

        chunk_size = 4410  # 0.1s chunks for fast Python rendering
        for start in range(0, total_samples, chunk_size):
            end = min(total_samples, start + chunk_size)
            buf = bytearray((end - start) * 4)
            offset = 0
            for i in range(start, end):
                t = i / sample_rate
                chord_pos = t / bar_sec
                idx = int(chord_pos) % len(chords)
                next_idx = (idx + 1) % len(chords)
                frac = chord_pos - math.floor(chord_pos)
                # Smooth crossfade during last 22% of each bar
                blend = max(0.0, (frac - 0.78) / 0.22)
                blend = blend * blend * (3.0 - 2.0 * blend)

                # Slow breathing LFO
                lfo_l = 0.85 + 0.15 * math.sin(two_pi * 0.18 * t)
                lfo_r = 0.85 + 0.15 * math.sin(two_pi * 0.18 * t + 1.1)

                val_l = 0.0
                val_r = 0.0
                for k in range(5):
                    f0 = chords[idx][k]
                    f1 = chords[next_idx][k]
                    amp = 0.22 if k == 0 else (0.16 if k < 3 else 0.10)
                    s0_l = math.sin(two_pi * f0 * t)
                    s0_r = math.sin(two_pi * (f0 * 1.0018) * t + 0.4 * k)
                    s1_l = math.sin(two_pi * f1 * t)
                    s1_r = math.sin(two_pi * (f1 * 1.0018) * t + 0.4 * k)
                    val_l += amp * ((1.0 - blend) * s0_l + blend * s1_l)
                    val_r += amp * ((1.0 - blend) * s0_r + blend * s1_r)

                # Gentle fade-in (1.8s) and fade-out (2.6s)
                env = 1.0
                if t < 1.8:
                    env = t / 1.8
                elif t > duration_sec - 2.6:
                    env = max(0.0, (duration_sec - t) / 2.6)

                sample_l = max(-1.0, min(1.0, val_l * lfo_l * env * 0.52))
                sample_r = max(-1.0, min(1.0, val_r * lfo_r * env * 0.52))
                struct.pack_into("<hh", buf, offset, int(sample_l * 32767), int(sample_r * 32767))
                offset += 4
            wf.writeframes(buf)

    return out_wav


# ---------------------------------------------------------------------------
# FFmpeg Clip Builders & Final Assembly
# ---------------------------------------------------------------------------
def image_to_motion_clip(
    image_path: Path,
    duration_sec: float,
    out_mp4: Path,
    zoom_direction: str = "in",
) -> Path:
    frames = max(1, int(round(duration_sec * FPS)))
    # Gentle 1.00 -> 1.032 Ken Burns motion (or 1.032 -> 1.00) at 30 fps
    if zoom_direction == "in":
        z_expr = f"1.0+0.032*(on/{frames})"
    else:
        z_expr = f"1.032-0.032*(on/{frames})"

    vf = (
        f"scale=1440:2560:flags=lanczos,"
        f"zoompan=z='{z_expr}':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':"
        f"d={frames}:s={WIDTH}x{HEIGHT}:fps={FPS},"
        f"format=yuv420p"
    )
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-loop",
            "1",
            "-i",
            str(image_path),
            "-t",
            f"{duration_sec:.3f}",
            "-vf",
            vf,
            "-c:v",
            "libx264",
            "-preset",
            "fast",
            "-crf",
            "16",
            "-pix_fmt",
            "yuv420p",
            "-an",
            str(out_mp4),
        ],
        check=True,
    )
    return out_mp4


def concat_with_xfade(clips: List[Path], durations: List[float], out_mp4: Path, xfade_sec: float = 0.40) -> float:
    """Concatenates video clips with smooth crossfade transitions and returns total duration."""
    if len(clips) == 1:
        shutil.copy2(clips[0], out_mp4)
        return durations[0]

    inputs: List[str] = []
    for c in clips:
        inputs.extend(["-i", str(c)])

    filters: List[str] = []
    current_label = "[0:v]"
    running_duration = durations[0]

    for idx in range(1, len(clips)):
        offset = max(0.0, running_duration - xfade_sec)
        next_label = f"[v{idx}]"
        filters.append(
            f"{current_label}[{idx}:v]xfade=transition=fade:duration={xfade_sec:.3f}:offset={offset:.3f}{next_label}"
        )
        current_label = next_label
        running_duration = offset + durations[idx]

    filter_complex = ";".join(filters)
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            *inputs,
            "-filter_complex",
            filter_complex,
            "-map",
            current_label,
            "-c:v",
            "libx264",
            "-preset",
            "medium",
            "-crf",
            "18",
            "-pix_fmt",
            "yuv420p",
            "-r",
            str(FPS),
            "-an",
            str(out_mp4),
        ],
        check=True,
    )
    return running_duration


def main() -> None:
    if not ICON_PATH.exists():
        raise FileNotFoundError(
            f"Missing Play Store icon at {ICON_PATH}. Run `python3 marketing/generate_play_assets.py` first."
        )

    if TMP_DIR.exists():
        shutil.rmtree(TMP_DIR)
    TMP_DIR.mkdir(parents=True, exist_ok=True)
    DOCS_ASSETS_DIR.mkdir(parents=True, exist_ok=True)

    print("1/5 Loading Piper neural voice model...")
    voice_model = ensure_piper_voice()

    print("2/5 Extracting crisp phone UI screens from marketing/play_store/screenshots/...")
    icon_uri = image_to_data_uri(ICON_PATH)
    cropped_uris = {}
    for name in [
        "01_vault_passwords.png",
        "02_quick_copy_sheet.png",
        "03_smart_add_entry.png",
        "04_private_drive_backup.png",
        "05_csv_migration.png",
        "06_dark_mode_autofill.png",
        "07_password_health.png",
    ]:
        cropped_path = extract_clean_phone_screen(name, TMP_DIR)
        cropped_uris[name] = image_to_data_uri(cropped_path)

    print("3/5 Synthesizing voiceover clips and rendering 1080x1920 HTML scenes...")
    beat_clips: List[Path] = []
    beat_durations: List[float] = []
    voice_events: List[tuple[Path, float]] = []  # (wav_path, start_time_sec)

    xfade_sec = 0.40
    timeline_cursor = 0.0

    for idx, spec in enumerate(SCENES):
        wav_path = TMP_DIR / f"{spec.scene_id}.wav"
        speech_dur = synthesize_narration_wav(spec.narration, voice_model, wav_path)
        lead_in = 0.35
        scene_dur = max(4.6, lead_in + speech_dur + spec.extra_pad_sec)

        # Schedule narration slightly after scene enters
        voice_events.append((wav_path, timeline_cursor + lead_in))
        print(f"  - {spec.scene_id}: narration={speech_dur:.2f}s, scene={scene_dur:.2f}s (starts @{timeline_cursor:.2f}s)")

        if spec.kind == "hook":
            # 3 progressive animated beats as alert cards appear one by one
            b_durs = [scene_dur * 0.32, scene_dur * 0.32, scene_dur * 0.36 + 0.50]
            for beat_i in range(1, 4):
                png = render_html_to_png(
                    build_hook_html(spec.caption, visible_cards=beat_i),
                    TMP_DIR / f"{spec.scene_id}_b{beat_i}.png",
                )
                clip = image_to_motion_clip(
                    png, b_durs[beat_i - 1], TMP_DIR / f"{spec.scene_id}_b{beat_i}.mp4",
                    zoom_direction="in",
                )
                beat_clips.append(clip)
                beat_durations.append(b_durs[beat_i - 1])
            effective_scene_dur = sum(b_durs) - 2 * xfade_sec
            timeline_cursor += effective_scene_dur - xfade_sec

        elif spec.kind == "hero":
            # Also save a clean caption-free poster frame for the website hero video player!
            poster_png = render_html_to_png(
                build_hero_html(
                    spec,
                    icon_uri=icon_uri,
                    left_uri=cropped_uris["01_vault_passwords.png"],
                    center_uri=cropped_uris["07_password_health.png"],
                    right_uri=cropped_uris["06_dark_mode_autofill.png"],
                    show_phones=True,
                    show_caption=False,
                ),
                TMP_DIR / "poster_clean.png",
            )
            Image.open(poster_png).save(OUT_POSTER, "WEBP", quality=88, method=6)
            print(f"    -> Saved website poster: {OUT_POSTER.relative_to(REPO_ROOT)} ({OUT_POSTER.stat().st_size // 1024} KB)")

            # 2 progressive beats: icon+title -> 3 fanned phones reveal
            d1 = 2.0
            d2 = max(3.2, scene_dur - d1 + xfade_sec)
            p1 = render_html_to_png(
                build_hero_html(
                    spec,
                    icon_uri=icon_uri,
                    left_uri=cropped_uris["01_vault_passwords.png"],
                    center_uri=cropped_uris["07_password_health.png"],
                    right_uri=cropped_uris["06_dark_mode_autofill.png"],
                    show_phones=False,
                    show_caption=True,
                ),
                TMP_DIR / f"{spec.scene_id}_b1.png",
            )
            p2 = render_html_to_png(
                build_hero_html(
                    spec,
                    icon_uri=icon_uri,
                    left_uri=cropped_uris["01_vault_passwords.png"],
                    center_uri=cropped_uris["07_password_health.png"],
                    right_uri=cropped_uris["06_dark_mode_autofill.png"],
                    show_phones=True,
                    show_caption=True,
                ),
                TMP_DIR / f"{spec.scene_id}_b2.png",
            )
            beat_clips.append(image_to_motion_clip(p1, d1, TMP_DIR / f"{spec.scene_id}_b1.mp4", "in"))
            beat_durations.append(d1)
            beat_clips.append(image_to_motion_clip(p2, d2, TMP_DIR / f"{spec.scene_id}_b2.mp4", "out"))
            beat_durations.append(d2)
            timeline_cursor += (d1 + d2 - xfade_sec) - xfade_sec

        elif spec.kind == "feature":
            assert spec.screenshot is not None
            png = render_html_to_png(
                build_feature_html(spec, cropped_uris[spec.screenshot]),
                TMP_DIR / f"{spec.scene_id}.png",
            )
            direction = "in" if idx % 2 == 0 else "out"
            clip = image_to_motion_clip(png, scene_dur, TMP_DIR / f"{spec.scene_id}.mp4", direction)
            beat_clips.append(clip)
            beat_durations.append(scene_dur)
            timeline_cursor += scene_dur - xfade_sec

        elif spec.kind == "dual_feature":
            assert spec.screenshot is not None and spec.screenshot_secondary is not None
            png = render_html_to_png(
                build_dual_feature_html(
                    spec,
                    cropped_uris[spec.screenshot],
                    cropped_uris[spec.screenshot_secondary],
                ),
                TMP_DIR / f"{spec.scene_id}.png",
            )
            clip = image_to_motion_clip(png, scene_dur, TMP_DIR / f"{spec.scene_id}.mp4", "in")
            beat_clips.append(clip)
            beat_durations.append(scene_dur)
            timeline_cursor += scene_dur - xfade_sec

        elif spec.kind == "outro":
            png = render_html_to_png(
                build_outro_html(spec, icon_uri=icon_uri),
                TMP_DIR / f"{spec.scene_id}.png",
            )
            clip = image_to_motion_clip(png, scene_dur, TMP_DIR / f"{spec.scene_id}.mp4", "in")
            beat_clips.append(clip)
            beat_durations.append(scene_dur)
            timeline_cursor += scene_dur

    print("4/5 Compositing smooth crossfades, continuous story progress bar & stereo audio mix...")
    merged_video = TMP_DIR / "merged_video.mp4"
    total_duration = concat_with_xfade(beat_clips, beat_durations, merged_video, xfade_sec=xfade_sec)
    print(f"  -> Merged visual track: {total_duration:.2f}s")

    # Generate warm ambient soundtrack matching total video duration
    ambient_wav = synthesize_ambient_pad(total_duration + 0.5, TMP_DIR / "ambient_pad.wav")

    # Build audio mix filter: delayed normalized voiceover clips + gentle low-passed ambient bed
    audio_inputs = ["-i", str(ambient_wav)]
    audio_filters = [
        "[0:a]lowpass=f=950,volume=0.13[bg]"
    ]
    mix_labels = ["[bg]"]

    for i, (wav_path, start_sec) in enumerate(voice_events, start=1):
        audio_inputs.extend(["-i", str(wav_path)])
        delay_ms = max(0, int(round(start_sec * 1000)))
        audio_filters.append(
            f"[{i}:a]aresample=44100,aformat=channel_layouts=stereo,"
            f"highpass=f=85,acompressor=threshold=-18dB:ratio=2.5:attack=10:release=120,"
            f"volume=1.35,adelay={delay_ms}|{delay_ms}[v{i}]"
        )
        mix_labels.append(f"[v{i}]")

    audio_filters.append(
        f"{''.join(mix_labels)}amix=inputs={len(mix_labels)}:duration=first:dropout_transition=0:normalize=0,"
        f"alimiter=limit=0.92,atrim=0:{total_duration:.3f}[aout]"
    )

    mixed_audio = TMP_DIR / "mixed_audio.m4a"
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            *audio_inputs,
            "-filter_complex",
            ";".join(audio_filters),
            "-map",
            "[aout]",
            "-c:a",
            "aac",
            "-b:a",
            "128k",
            "-ar",
            "44100",
            "-ac",
            "2",
            str(mixed_audio),
        ],
        check=True,
    )

    print("5/5 Adding top story progress bar and encoding final web-ready H.264 MP4...")
    # Top story progress bar: track at y=36 (height 8, x=56..1024), active teal fill growing linearly
    bar_x = 56
    bar_y = 36
    bar_w = WIDTH - 2 * bar_x  # 968
    bar_h = 8
    fast_filter = (
        f"color=c=#14B8A6:s={bar_w}x{bar_h}:r={FPS}:d={total_duration:.3f}[bar];"
        f"[0:v]drawbox=x={bar_x}:y={bar_y}:w={bar_w}:h={bar_h}:color=#64748B@0.38:t=fill[tracked];"
        f"[tracked][bar]overlay=x='{bar_x}-{bar_w}+({bar_w}*t/{total_duration:.3f})':y={bar_y}:shortest=1[vtmp];"
        f"[0:v]crop={bar_x}:{bar_h}:0:{bar_y}[leftmask];"
        f"[vtmp][leftmask]overlay=x=0:y={bar_y}:shortest=1,format=yuv420p[vout]"
    )

    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-i",
            str(merged_video),
            "-i",
            str(mixed_audio),
            "-filter_complex",
            fast_filter,
            "-map",
            "[vout]",
            "-map",
            "1:a",
            "-c:v",
            "libx264",
            "-profile:v",
            "high",
            "-level:v",
            "4.1",
            "-preset",
            "medium",
            "-crf",
            "25",
            "-pix_fmt",
            "yuv420p",
            "-r",
            str(FPS),
            "-c:a",
            "copy",
            "-movflags",
            "+faststart",
            "-shortest",
            str(OUT_VIDEO),
        ],
        check=True,
    )

    final_dur = get_media_duration(OUT_VIDEO)
    size_mb = OUT_VIDEO.stat().st_size / (1024 * 1024)
    print(f"SUCCESS! Rendered {OUT_VIDEO.relative_to(REPO_ROOT)}: {final_dur:.2f}s, {size_mb:.2f} MB")


if __name__ == "__main__":
    main()
