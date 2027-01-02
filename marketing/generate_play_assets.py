import os
import shutil
import subprocess
from pathlib import Path
from PIL import Image

BASE_DIR = Path(__file__).resolve().parent
OUT_DIR = BASE_DIR / "play_store"
HTML_DIR = OUT_DIR / "templates"
SHOTS_DIR = OUT_DIR / "screenshots"
HTML_DIR.mkdir(parents=True, exist_ok=True)
SHOTS_DIR.mkdir(parents=True, exist_ok=True)

CHROME_BIN = (
    os.environ.get("CHROME_BIN")
    or shutil.which("google-chrome")
    or shutil.which("chromium")
    or shutil.which("chromium-browser")
    or "/usr/bin/google-chrome"
)

SHIELD_SVG = """<svg viewBox="0 0 108 108" fill="none" xmlns="http://www.w3.org/2000/svg" width="100%" height="100%">
  <path d="M54 14 L84 25 V52 C84 72 71 88 54 94 C37 88 24 72 24 52 V25 Z" fill="#FFFFFF"/>
  <path d="M54 22 L76 30.5 V52 C76 67.5 66 80 54 85.2 C42 80 32 67.5 32 52 V30.5 Z" fill="#0F4C45"/>
  <circle cx="54" cy="48" r="7.5" fill="#D1FAE5"/>
  <path d="M50 53 H58 L60 70 H48 Z" fill="#D1FAE5"/>
</svg>"""

COMMON_CSS = """
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Noto Sans', Ubuntu, Cantarell, sans-serif;
  -webkit-font-smoothing: antialiased;
  overflow: hidden;
}
.mono { font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', Consolas, monospace; }
"""

def render_html(html: str, out_png: Path, width: int, height: int):
    html_path = HTML_DIR / f"{out_png.stem}.html"
    html_path.write_text(html, encoding="utf-8")
    tmp_png = HTML_DIR / f"{out_png.stem}_raw.png"
    cmd = [
        CHROME_BIN,
        "--headless=new",
        "--no-sandbox",
        "--disable-gpu",
        "--hide-scrollbars",
        "--force-device-scale-factor=1",
        f"--window-size={width},{height}",
        f"--screenshot={tmp_png}",
        f"file://{html_path}"
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    im = Image.open(tmp_png).convert("RGB")
    if im.size != (width, height):
        im = im.crop((0, 0, width, height))
    im.save(out_png, "PNG", optimize=True)
    tmp_png.unlink(missing_ok=True)
    print(f"Rendered {out_png.name}: {im.size} {im.mode} ({out_png.stat().st_size // 1024} KB)")

# ---------------------------------------------------------------------------
# 1. Play Store Icon (512x512 RGB PNG)
# ---------------------------------------------------------------------------
ICON_HTML = f"""<!DOCTYPE html><html><head><style>{COMMON_CSS}
body {{
  width: 512px; height: 512px;
  background: radial-gradient(circle at 38% 28%, #16685E 0%, #0F4C45 52%, #082E29 100%);
  display: grid; place-items: center;
  position: relative;
}}
.ring {{
  position: absolute; width: 420px; height: 420px; border-radius: 50%;
  border: 1.5px solid rgba(209, 250, 229, 0.10);
}}
.shield {{
  width: 344px; height: 344px;
  filter: drop-shadow(0 18px 28px rgba(0, 0, 0, 0.34));
}}
</style></head><body>
  <div class="ring"></div>
  <div class="shield">{SHIELD_SVG}</div>
</body></html>"""

render_html(ICON_HTML, OUT_DIR / "play_store_icon_512.png", 512, 512)

# ---------------------------------------------------------------------------
# Reusable Android Phone Mockup Builders for Screenshots & Feature Graphic
# ---------------------------------------------------------------------------
def phone_status_bar(dark=False):
    fg = "#F1F3F2" if dark else "#111413"
    return f"""
    <div style="display:flex;justify-content:space-between;align-items:center;padding:18px 28px 6px;font-size:19px;font-weight:600;color:{fg};">
      <span>10:42</span>
      <div style="width:108px;height:24px;background:#0C0E0D;border-radius:999px;"></div>
      <span style="font-size:17px;opacity:0.85;">5G · 94%</span>
    </div>"""

def bottom_nav(active="passwords", dark=False):
    bg = "#161918" if dark else "#FFFFFF"
    border = "#262B29" if dark else "#E6E8E4"
    act_color = "#2DD4BF" if dark else "#0F766E"
    act_pill = "#122D2A" if dark else "#E6F4F1"
    muted = "#8A9490" if dark else "#5F6864"
    tabs = [
        ("passwords", "⚷", "Passwords"),
        ("health", "✚", "Health"),
        ("settings", "⚙", "Settings"),
    ]
    items_html = []
    for key, glyph, label in tabs:
        pill_bg = act_pill if active == key else "transparent"
        color = act_color if active == key else muted
        items_html.append(f"""
      <div style="display:flex;flex-direction:column;align-items:center;gap:5px;">
        <div style="padding:6px 24px;border-radius:999px;background:{pill_bg};color:{color};font-size:22px;font-weight:700;">{glyph}</div>
        <span style="font-size:16px;font-weight:600;color:{color};">{label}</span>
      </div>""")
    return f"""
    <div style="margin-top:auto;background:{bg};border-top:1px solid {border};padding:14px 18px 24px;display:grid;grid-template-columns:1fr 1fr 1fr;gap:8px;">
      {"".join(items_html)}
    </div>"""

def screenshot_shell(kicker, headline, subtitle, phone_inner_html, dark_bg=False, dark_phone=False):
    bg_css = (
        "radial-gradient(circle at 80% 15%, #134E4A 0%, #0B1B19 48%, #070A09 100%)"
        if dark_bg else
        "radial-gradient(circle at 20% 10%, #134E4A 0%, #0D2D29 45%, #091412 100%)"
    )
    screen_bg = "#0D0F0E" if dark_phone else "#F6F7F5"
    bezel_border = "rgba(255,255,255,0.18)" if dark_phone else "rgba(255,255,255,0.14)"
    return f"""<!DOCTYPE html><html><head><style>{COMMON_CSS}
    body {{
      width: 1080px; height: 1920px;
      background: {bg_css};
      display: flex; flex-direction: column; align-items: center;
      padding: 86px 64px 0;
      color: #FFFFFF;
    }}
    .kicker {{
      display: inline-flex; align-items: center; gap: 10px;
      padding: 10px 24px; border-radius: 999px;
      background: rgba(45, 212, 191, 0.14);
      border: 1px solid rgba(45, 212, 191, 0.34);
      color: #99F6E4; font-size: 21px; font-weight: 700;
      letter-spacing: 0.08em; text-transform: uppercase;
      margin-bottom: 26px;
    }}
    h1 {{
      font-size: 68px; font-weight: 800; line-height: 1.08;
      letter-spacing: -0.03em; text-align: center;
      max-width: 920px; margin-bottom: 22px;
    }}
    .sub {{
      font-size: 31px; line-height: 1.42; color: rgba(241, 245, 243, 0.80);
      text-align: center; max-width: 880px; margin-bottom: 52px; font-weight: 400;
    }}
    .phone-frame {{
      width: 780px; height: 1350px;
      background: #121514;
      border-radius: 68px;
      padding: 18px;
      border: 2px solid {bezel_border};
      box-shadow: 0 42px 96px rgba(0,0,0,0.58), 0 8px 24px rgba(0,0,0,0.35);
      display: flex;
    }}
    .phone-screen {{
      flex: 1; background: {screen_bg}; border-radius: 52px;
      overflow: hidden; display: flex; flex-direction: column;
      position: relative;
    }}
    </style></head><body>
      <div class="kicker">{kicker}</div>
      <h1>{headline}</h1>
      <p class="sub">{subtitle}</p>
      <div class="phone-frame">
        <div class="phone-screen">
          {phone_inner_html}
        </div>
      </div>
    </body></html>"""

def vault_row(initial, bg, fg, title, sub, star=False, dark=False):
    ink = "#F1F3F2" if dark else "#111413"
    muted = "#9AA39F" if dark else "#5A625F"
    chip_bg = "#1E2220" if dark else "#EEF0EC"
    star_html = '<span style="color:#D97706;margin-left:6px;font-size:19px;">★</span>' if star else ""
    return f"""
    <div style="display:flex;align-items:center;padding:18px 22px;gap:18px;">
      <div style="width:58px;height:58px;border-radius:50%;background:{bg};color:{fg};display:grid;place-items:center;font-weight:700;font-size:25px;flex-shrink:0;">{initial}</div>
      <div style="flex:1;min-width:0;">
        <div style="font-size:23px;font-weight:600;color:{ink};display:flex;align-items:center;">{title}{star_html}</div>
        <div style="font-size:19px;color:{muted};margin-top:3px;">{sub}</div>
      </div>
      <div style="width:46px;height:46px;border-radius:14px;background:{chip_bg};color:{muted};display:grid;place-items:center;font-size:20px;">⧉</div>
    </div>"""

# ---------------------------------------------------------------------------
# Screenshot 01: Vault Passwords + Active 5-Min Unlock Banner
# ---------------------------------------------------------------------------
S1_PHONE = f"""
{phone_status_bar(False)}
<div style="display:flex;align-items:center;justify-content:space-between;padding:18px 28px 14px;">
  <span style="font-size:38px;font-weight:700;color:#111413;letter-spacing:-0.02em;">Passwords</span>
  <div style="display:inline-flex;align-items:center;gap:8px;background:#FFFFFF;border:1.5px solid #E6E8E4;padding:8px 18px;border-radius:999px;font-size:18px;font-weight:600;color:#525B57;">
    <span style="width:10px;height:10px;border-radius:50%;background:#16A34A;display:inline-block;"></span>
    Backed up
  </div>
</div>

<!-- Active Unlock Session Banner -->
<div style="margin:0 24px 16px;background:#E6F6EC;border:1.5px solid rgba(21,128,61,0.22);border-radius:22px;padding:14px 18px;display:flex;align-items:center;gap:14px;">
  <div style="width:48px;height:48px;border-radius:50%;background:rgba(21,128,61,0.14);display:grid;place-items:center;font-size:22px;color:#15803D;">🔓</div>
  <div style="flex:1;">
    <div style="font-size:20px;font-weight:700;color:#15803D;">Vault unlocked</div>
    <div style="font-size:17px;color:rgba(21,128,61,0.85);">Auto-locks in 4:38</div>
  </div>
  <div style="background:#FFFFFF;border:1.5px solid rgba(21,128,61,0.28);border-radius:999px;padding:10px 20px;font-size:18px;font-weight:700;color:#15803D;">🔒 Lock</div>
</div>

<!-- Search bar -->
<div style="margin:0 24px 16px;background:#EEF0EC;border-radius:999px;padding:16px 24px;font-size:21px;color:#6C7571;display:flex;align-items:center;gap:12px;">
  <span>🔍</span><span>Search passwords</span>
</div>

<!-- Category chips -->
<div style="display:flex;gap:10px;padding:0 24px 18px;">
  <span style="background:#0F766E;color:#FFFFFF;padding:10px 22px;border-radius:999px;font-size:18px;font-weight:600;">All (12)</span>
  <span style="background:#FFFFFF;border:1.5px solid #E6E8E4;color:#525B57;padding:10px 20px;border-radius:999px;font-size:18px;font-weight:500;">Banking</span>
  <span style="background:#FFFFFF;border:1.5px solid #E6E8E4;color:#525B57;padding:10px 20px;border-radius:999px;font-size:18px;font-weight:500;">Work</span>
  <span style="background:#FFFFFF;border:1.5px solid #E6E8E4;color:#525B57;padding:10px 20px;border-radius:999px;font-size:18px;font-weight:500;">Wi-Fi</span>
</div>

<div style="padding:0 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#5F6864;">FAVORITES</div>
<div style="margin:0 24px 20px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  {vault_row("H", "#E6F4F1", "#0F766E", "HDFC Bank", "hdfcbank.com", star=True)}
  <div style="height:1px;background:#ECEEEB;margin-left:96px;"></div>
  {vault_row("G", "#EAF2FA", "#1D4ED8", "GitHub", "github.com", star=True)}
</div>

<div style="padding:0 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#5F6864;">ALL PASSWORDS</div>
<div style="margin:0 24px 20px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  {vault_row("A", "#FCE7F3", "#9D174D", "Amazon India", "amazon.in")}
  <div style="height:1px;background:#ECEEEB;margin-left:96px;"></div>
  {vault_row("J", "#F3EFE6", "#92400E", "JioFiber Home Wi-Fi", "Wi-Fi")}
  <div style="height:1px;background:#ECEEEB;margin-left:96px;"></div>
  {vault_row("S", "#EDE9FE", "#5B21B6", "Swiggy", "in.swiggy.android")}
</div>

<div style="position:absolute;right:26px;bottom:112px;background:#0F766E;color:#FFFFFF;padding:18px 28px;border-radius:22px;font-size:21px;font-weight:700;box-shadow:0 12px 28px rgba(15,118,110,0.34);">+ Add</div>
{bottom_nav("passwords", False)}
"""

render_html(
    screenshot_shell(
        "FINGERPRINT + 5-MIN WINDOW",
        "Browse Instantly.<br/>Unlock Once.",
        "No login wall on open — verify fingerprint once for a smooth 5-minute window, or lock in one tap.",
        S1_PHONE
    ),
    SHOTS_DIR / "01_vault_passwords.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 02: Quick Copy Detail Sheet
# ---------------------------------------------------------------------------
S2_PHONE = f"""
{phone_status_bar(False)}
<div style="opacity:0.32;pointer-events:none;">
  <div style="display:flex;align-items:center;justify-content:space-between;padding:18px 28px 14px;">
    <span style="font-size:38px;font-weight:700;color:#111413;">Passwords</span>
    <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;padding:8px 18px;border-radius:999px;font-size:18px;font-weight:600;color:#525B57;">● Backed up</div>
  </div>
  <div style="margin:0 24px 16px;background:#EEF0EC;border-radius:999px;padding:16px 24px;font-size:21px;color:#6C7571;">🔍 Search passwords</div>
  <div style="margin:0 24px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
    {vault_row("H", "#E6F4F1", "#0F766E", "HDFC Bank", "hdfcbank.com", star=True)}
    <div style="height:1px;background:#ECEEEB;margin-left:96px;"></div>
    {vault_row("G", "#EAF2FA", "#1D4ED8", "GitHub", "github.com", star=True)}
  </div>
</div>

<!-- Scrim + Modal Bottom Sheet -->
<div style="position:absolute;inset:0;background:rgba(17,20,19,0.38);display:flex;flex-direction:column;justify-content:flex-end;">
  <div style="background:#F6F7F5;border-radius:36px 36px 0 0;padding:16px 28px 40px;box-shadow:0 -18px 48px rgba(0,0,0,0.22);">
    <div style="width:58px;height:6px;background:#CBD2CD;border-radius:999px;margin:0 auto 24px;"></div>

    <div style="display:flex;align-items:center;gap:18px;margin-bottom:26px;">
      <div style="width:68px;height:68px;border-radius:50%;background:#E6F4F1;color:#0F766E;display:grid;place-items:center;font-weight:800;font-size:30px;">H</div>
      <div style="flex:1;">
        <div style="font-size:31px;font-weight:700;color:#111413;">HDFC Bank</div>
        <div style="font-size:20px;color:#5A625F;margin-top:2px;">Banking · hdfcbank.com</div>
      </div>
      <div style="font-size:30px;color:#D97706;">★</div>
    </div>

    <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;margin-bottom:24px;">
      <div style="padding:20px 22px;display:flex;align-items:center;justify-content:space-between;">
        <div>
          <div style="font-size:17px;font-weight:600;color:#5F6864;">Phone number</div>
          <div style="font-size:24px;font-weight:600;color:#111413;margin-top:4px;">+91 98765 43210</div>
        </div>
        <div style="padding:10px 18px;border-radius:14px;background:#EEF0EC;color:#111413;font-size:18px;font-weight:600;">Copy</div>
      </div>
      <div style="height:1px;background:#ECEEEB;margin:0 22px;"></div>
      <div style="padding:20px 22px;display:flex;align-items:center;justify-content:space-between;">
        <div>
          <div style="font-size:17px;font-weight:600;color:#5F6864;">Password</div>
          <div class="mono" style="font-size:25px;font-weight:600;color:#111413;margin-top:4px;letter-spacing:0.08em;">kR9#mQ4!vT2xL8</div>
        </div>
        <div style="padding:10px 16px;border-radius:14px;background:#E6F4F1;color:#0F766E;font-size:18px;font-weight:600;">Hide</div>
      </div>
      <div style="height:1px;background:#ECEEEB;margin:0 22px;"></div>
      <div style="padding:20px 22px;">
        <div style="font-size:17px;font-weight:600;color:#5F6864;">Notes</div>
        <div style="font-size:20px;color:#525B57;margin-top:4px;">Customer ID: 48291034 · NetBanking</div>
      </div>
    </div>

    <div style="background:#0F766E;color:#FFFFFF;border-radius:999px;padding:22px;text-align:center;font-size:24px;font-weight:700;margin-bottom:14px;box-shadow:0 10px 26px rgba(15,118,110,0.28);">Copy Password</div>

    <div style="display:grid;grid-template-columns:1fr 1fr;gap:14px;margin-bottom:20px;">
      <div style="background:#FFFFFF;border:1.5px solid #D5D9D3;border-radius:999px;padding:16px;text-align:center;font-size:21px;font-weight:600;color:#111413;">Edit</div>
      <div style="background:#FFFFFF;border:1.5px solid #FECACA;border-radius:999px;padding:16px;text-align:center;font-size:21px;font-weight:600;color:#DC2626;">Delete</div>
    </div>

    <div style="text-align:center;font-size:18px;color:#5F6864;">🛡 Hidden from clipboard previews · Auto-clears in 30s</div>
  </div>
</div>
"""

render_html(
    screenshot_shell(
        "ONE-TAP COPY & CLIPBOARD SAFETY",
        "Reveal & Copy<br/>in One Tap",
        "Copied passwords stay hidden from clipboard previews, auto-clear in 30s, and screenshots are blocked.",
        S2_PHONE
    ),
    SHOTS_DIR / "02_quick_copy_sheet.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 03: Smart Add Password (Email / Phone / Username chips)
# ---------------------------------------------------------------------------
S3_PHONE = f"""
{phone_status_bar(False)}
<div style="display:flex;align-items:center;justify-content:space-between;padding:18px 24px 16px;">
  <span style="font-size:24px;font-weight:600;color:#525B57;">✕</span>
  <span style="font-size:27px;font-weight:700;color:#111413;">New Password</span>
  <span style="background:#0F766E;color:#FFFFFF;padding:10px 22px;border-radius:999px;font-size:19px;font-weight:700;">Save</span>
</div>

<div style="padding:10px 24px;display:flex;flex-direction:column;gap:20px;">
  <!-- Field 1: Title -->
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:22px;padding:18px 22px;">
    <div style="font-size:17px;font-weight:600;color:#5F6864;margin-bottom:8px;">Site or App Name</div>
    <div style="font-size:25px;font-weight:600;color:#111413;">ICICI Bank</div>
  </div>

  <!-- Field 2: Login ID with chips -->
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:22px;padding:18px 22px;">
    <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:14px;">
      <span style="font-size:17px;font-weight:600;color:#5F6864;">Login ID (Optional)</span>
      <span style="font-size:16px;color:#0F766E;font-weight:600;">Switches keyboard</span>
    </div>
    <div style="display:flex;gap:10px;margin-bottom:16px;">
      <span style="padding:10px 20px;border-radius:999px;background:#EEF0EC;color:#525B57;font-size:18px;font-weight:600;">Email</span>
      <span style="padding:10px 22px;border-radius:999px;background:#0F766E;color:#FFFFFF;font-size:18px;font-weight:700;">✓ Phone</span>
      <span style="padding:10px 20px;border-radius:999px;background:#EEF0EC;color:#525B57;font-size:18px;font-weight:600;">Username</span>
    </div>
    <div style="background:#F6F7F5;border:1.5px solid #D5D9D3;border-radius:16px;padding:16px 18px;font-size:24px;font-weight:600;color:#111413;">+91 98765 43210</div>
    <div style="font-size:16px;color:#5F6864;margin-top:10px;">Leave blank anytime for PIN-only or Wi-Fi passwords.</div>
  </div>

  <!-- Field 3: Password + Generator + Strength -->
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:22px;padding:18px 22px;">
    <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:12px;">
      <span style="font-size:17px;font-weight:600;color:#5F6864;">Password or PIN</span>
      <span style="background:#E6F4F1;color:#0F766E;padding:8px 16px;border-radius:999px;font-size:17px;font-weight:700;">✦ Generate</span>
    </div>
    <div class="mono" style="background:#F6F7F5;border:1.5px solid #0F766E;border-radius:16px;padding:16px 18px;font-size:24px;font-weight:600;color:#111413;">T8$pN4@qW9#mZ2!</div>
    <div style="display:flex;align-items:center;gap:12px;margin-top:14px;">
      <div style="flex:1;height:8px;border-radius:999px;background:#E6E8E4;overflow:hidden;">
        <div style="width:94%;height:100%;background:#16A34A;border-radius:999px;"></div>
      </div>
      <span style="font-size:17px;font-weight:700;color:#15803D;">Strong</span>
    </div>
  </div>

  <!-- Collapsible More Details -->
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:22px;padding:18px 22px;display:flex;align-items:center;justify-content:space-between;">
    <div>
      <div style="font-size:21px;font-weight:600;color:#111413;">More details</div>
      <div style="font-size:17px;color:#5F6864;margin-top:2px;">Category (Banking), Website URL, App ID, Notes</div>
    </div>
    <span style="font-size:22px;color:#5F6864;">⌄</span>
  </div>
</div>

<div style="margin:auto 24px 36px;background:#0F766E;color:#FFFFFF;border-radius:999px;padding:22px;text-align:center;font-size:24px;font-weight:700;box-shadow:0 12px 26px rgba(15,118,110,0.30);">Encrypt & Save Password</div>
"""

render_html(
    screenshot_shell(
        "EFFORTLESS MOBILE ENTRY",
        "Email, Phone,<br/>or PIN-Only",
        "One-tap login chips switch your keyboard automatically — plus a built-in strong password generator.",
        S3_PHONE
    ),
    SHOTS_DIR / "03_smart_add_entry.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 04: Private Drive Backup & Zero-Server Settings
# ---------------------------------------------------------------------------
def settings_row(icon, title, sub, pill_text=None, pill_bg="#E6F6EC", pill_fg="#15803D", dot=None, trailing_text=None, dark=False):
    ink = "#F1F3F2" if dark else "#111413"
    muted = "#9AA39F" if dark else "#5A625F"
    icon_bg = "#1E2220" if dark else "#E6F4F1"
    icon_fg = "#2DD4BF" if dark else "#0F766E"
    trailing_html = ""
    if pill_text:
        dot_html = f'<span style="width:8px;height:8px;border-radius:50%;background:{dot};display:inline-block;"></span>' if dot else ""
        trailing_html = f'<span style="display:inline-flex;align-items:center;gap:6px;background:{pill_bg};color:{pill_fg};padding:6px 14px;border-radius:999px;font-size:17px;font-weight:700;">{dot_html}{pill_text}</span>'
    elif trailing_text:
        trailing_html = f'<span style="font-size:19px;color:{muted};font-weight:500;">{trailing_text}</span>'
    return f"""
    <div style="display:flex;align-items:center;padding:18px 22px;gap:16px;">
      <div style="width:48px;height:48px;border-radius:50%;background:{icon_bg};color:{icon_fg};display:grid;place-items:center;font-size:21px;font-weight:700;">{icon}</div>
      <div style="flex:1;min-width:0;">
        <div style="font-size:22px;font-weight:600;color:{ink};">{title}</div>
        <div style="font-size:17px;color:{muted};margin-top:2px;">{sub}</div>
      </div>
      {trailing_html}
      <span style="font-size:24px;color:{muted};opacity:0.6;">›</span>
    </div>"""

S4_PHONE = f"""
{phone_status_bar(False)}
<div style="padding:18px 28px 8px;">
  <span style="font-size:38px;font-weight:700;color:#111413;letter-spacing:-0.02em;">Settings</span>
</div>

<div style="padding:12px 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#5F6864;">BACKUP & SYNC</div>
<div style="margin:0 24px 18px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  {settings_row("☁", "Google Drive Backup", "Last sync · Just now", pill_text="Backed up", dot="#16A34A")}
  <div style="height:1px;background:#ECEEEB;margin-left:86px;"></div>
  {settings_row("⚷", "Cloud Key Backup", "Device-lock E2EE recovery", pill_text="Protected", dot="#16A34A")}
  <div style="height:1px;background:#ECEEEB;margin-left:86px;"></div>
  {settings_row("⊞", "Transfer Key QR", "Key ID · A4C9-8E12", trailing_text="")}
</div>

<div style="padding:6px 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#5F6864;">SECURITY</div>
<div style="margin:0 24px 18px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  {settings_row("◷", "Auto-lock", "Keep unlocked after fingerprint", trailing_text="5 min")}
  <div style="height:1px;background:#ECEEEB;margin-left:86px;"></div>
  {settings_row("⌫", "Clear clipboard", "Wipe copied passwords automatically", trailing_text="30s")}
</div>

<div style="padding:6px 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#5F6864;">AUTOFILL & MIGRATION</div>
<div style="margin:0 24px 18px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  {settings_row("✦", "Android Autofill", "Fill passwords in apps & browsers", pill_text="Active", dot="#16A34A")}
  <div style="height:1px;background:#ECEEEB;margin-left:86px;"></div>
  {settings_row("↓", "Import passwords (CSV)", "From Google, Chrome, Apple, or Bitwarden")}
  <div style="height:1px;background:#ECEEEB;margin-left:86px;"></div>
  {settings_row("↑", "Export passwords (CSV)", "Save a standard unencrypted CSV copy")}
</div>

{bottom_nav("settings", False)}
"""

render_html(
    screenshot_shell(
        "ZERO VENDOR SERVERS",
        "Private Google Drive<br/>Encrypted Backup",
        "4 KiB-padded AES-256-GCM blobs in your Drive's hidden app folder — zero master password to remember.",
        S4_PHONE
    ),
    SHOTS_DIR / "04_private_drive_backup.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 05: Offline CSV Import & Export
# ---------------------------------------------------------------------------
S5_PHONE = f"""
{phone_status_bar(False)}
<div style="opacity:0.32;pointer-events:none;">
  <div style="padding:18px 28px 8px;"><span style="font-size:38px;font-weight:700;color:#111413;">Settings</span></div>
  <div style="margin:12px 24px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
    {settings_row("☁", "Google Drive Backup", "Last sync · Just now", pill_text="Backed up", dot="#16A34A")}
  </div>
</div>

<div style="position:absolute;inset:0;background:rgba(17,20,19,0.38);display:flex;flex-direction:column;justify-content:flex-end;">
  <div style="background:#F6F7F5;border-radius:36px 36px 0 0;padding:16px 28px 40px;box-shadow:0 -18px 48px rgba(0,0,0,0.22);">
    <div style="width:58px;height:6px;background:#CBD2CD;border-radius:999px;margin:0 auto 24px;"></div>

    <div style="font-size:32px;font-weight:700;color:#111413;margin-bottom:20px;">Review CSV import</div>

    <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;padding:22px;margin-bottom:22px;">
      <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:10px;">
        <span style="font-size:26px;font-weight:700;color:#111413;">84 passwords found</span>
        <span style="background:#E6F6EC;color:#15803D;padding:6px 16px;border-radius:999px;font-size:18px;font-weight:700;">Google / Chrome</span>
      </div>
      <div style="font-size:18px;color:#5A625F;margin-bottom:8px;">File: Google Passwords.csv</div>
      <div style="font-size:18px;color:#5F6864;">Includes: HDFC Bank, GitHub, Amazon, Swiggy + 80 more</div>
    </div>

    <div style="font-size:20px;font-weight:700;color:#111413;margin-bottom:12px;">If a password already exists</div>
    <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;margin-bottom:22px;">
      <div style="padding:18px 22px;display:flex;align-items:center;justify-content:space-between;">
        <div>
          <div style="font-size:22px;font-weight:700;color:#0F766E;">Skip duplicates</div>
          <div style="font-size:17px;color:#5A625F;margin-top:2px;">Keep your existing SecuroPass entry</div>
        </div>
        <span style="font-size:26px;color:#0F766E;font-weight:700;">✓</span>
      </div>
      <div style="height:1px;background:#ECEEEB;margin:0 22px;"></div>
      <div style="padding:18px 22px;display:flex;align-items:center;justify-content:space-between;">
        <div>
          <div style="font-size:22px;font-weight:500;color:#111413;">Overwrite duplicates</div>
          <div style="font-size:17px;color:#5A625F;margin-top:2px;">Replace existing matching site/app + login</div>
        </div>
      </div>
    </div>

    <div style="background:#FEF3C7;border:1.5px solid rgba(180,83,9,0.22);border-radius:20px;padding:16px 20px;margin-bottom:22px;display:flex;gap:12px;align-items:flex-start;">
      <span style="font-size:24px;color:#B45309;font-weight:700;line-height:1;">⚠</span>
      <div style="font-size:17px;color:#92400E;line-height:1.4;">
        <strong>Auto-maps Android apps & deletes CSV:</strong> Parses Google's <span class="mono">android://</span> packages for instant Autofill and offers 1-tap CSV deletion after import.
      </div>
    </div>

    <div style="background:#0F766E;color:#FFFFFF;border-radius:999px;padding:22px;text-align:center;font-size:24px;font-weight:700;box-shadow:0 10px 26px rgba(15,118,110,0.28);">⬇ Import 84 passwords</div>
  </div>
</div>
"""

render_html(
    screenshot_shell(
        "EASY MIGRATION · ZERO LOCK-IN",
        "Import & Export<br/>in Seconds",
        "Move offline from Google, Chrome, Apple, or Bitwarden — choose Skip or Overwrite and delete CSV in 1 tap.",
        S5_PHONE
    ),
    SHOTS_DIR / "05_csv_migration.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 06: Neutral OLED Dark Mode + Native Android Autofill
# ---------------------------------------------------------------------------
S6_PHONE = f"""
{phone_status_bar(True)}
<div style="display:flex;align-items:center;justify-content:space-between;padding:18px 28px 14px;">
  <span style="font-size:38px;font-weight:700;color:#F1F3F2;letter-spacing:-0.02em;">Passwords</span>
  <div style="display:inline-flex;align-items:center;gap:8px;background:#161918;border:1.5px solid #262B29;padding:8px 18px;border-radius:999px;font-size:18px;font-weight:600;color:#A4ADA9;">
    <span style="width:10px;height:10px;border-radius:50%;background:#4ADE80;display:inline-block;"></span>
    Backed up
  </div>
</div>

<!-- Dark Active Unlock Session Banner -->
<div style="margin:0 24px 16px;background:#11291B;border:1.5px solid rgba(134,239,172,0.24);border-radius:22px;padding:14px 18px;display:flex;align-items:center;gap:14px;">
  <div style="width:48px;height:48px;border-radius:50%;background:rgba(134,239,172,0.14);display:grid;place-items:center;font-size:22px;color:#86EFAC;">🔓</div>
  <div style="flex:1;">
    <div style="font-size:20px;font-weight:700;color:#86EFAC;">Vault unlocked</div>
    <div style="font-size:17px;color:rgba(134,239,172,0.85);">Auto-locks in 4:52</div>
  </div>
  <div style="background:#161918;border:1.5px solid rgba(134,239,172,0.28);border-radius:999px;padding:10px 20px;font-size:18px;font-weight:700;color:#86EFAC;">🔒 Lock</div>
</div>

<div style="margin:0 24px 16px;background:#1E2220;border-radius:999px;padding:16px 24px;font-size:21px;color:#8A9490;display:flex;align-items:center;gap:12px;">
  <span>🔍</span><span>Search passwords</span>
</div>

<div style="padding:4px 28px 10px;font-size:16px;font-weight:700;letter-spacing:0.08em;color:#8A9490;">FAVORITES</div>
<div style="margin:0 24px 20px;background:#161918;border:1.5px solid #262B29;border-radius:24px;overflow:hidden;">
  {vault_row("H", "#122D2A", "#5EEAD4", "HDFC Bank", "hdfcbank.com", star=True, dark=True)}
  <div style="height:1px;background:#222725;margin-left:96px;"></div>
  {vault_row("G", "#15253B", "#93C5FD", "GitHub", "github.com", star=True, dark=True)}
</div>

<!-- Native Android Autofill Inline Keyboard Preview Card -->
<div style="margin:0 24px 20px;background:#161918;border:1.5px solid #2DD4BF;border-radius:24px;padding:22px;">
  <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:14px;">
    <span style="font-size:16px;font-weight:700;letter-spacing:0.08em;color:#2DD4BF;">NATIVE ANDROID AUTOFILL</span>
    <span style="background:#11291B;color:#86EFAC;padding:5px 12px;border-radius:999px;font-size:15px;font-weight:700;">Active</span>
  </div>
  <div style="font-size:20px;color:#A4ADA9;margin-bottom:16px;line-height:1.4;">
    Fills credentials across apps & Chrome/Firefox with Android 11+ inline keyboard chips and save-on-submit.
  </div>
  <!-- Simulated Android keyboard suggestion strip -->
  <div style="background:#0D0F0E;border:1.5px solid #262B29;border-radius:18px;padding:12px 14px;display:flex;align-items:center;gap:12px;">
    <div style="display:inline-flex;align-items:center;gap:10px;background:#122D2A;border:1.5px solid rgba(45,212,191,0.45);border-radius:999px;padding:10px 18px;">
      <div style="width:24px;height:24px;">{SHIELD_SVG}</div>
      <span style="font-size:18px;font-weight:700;color:#99F6E4;">HDFC Bank · +91 98765…</span>
    </div>
    <span style="font-size:17px;color:#8A9490;">🔒 Fingerprint</span>
  </div>
</div>

{bottom_nav("passwords", True)}
"""

render_html(
    screenshot_shell(
        "OLED DARK MODE & AUTOFILL",
        "Calm Dark Mode.<br/>Native Autofill.",
        "True neutral OLED dark theme plus Android 11+ inline keyboard chips across apps & browsers.",
        S6_PHONE,
        dark_bg=True,
        dark_phone=True
    ),
    SHOTS_DIR / "06_dark_mode_autofill.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# Screenshot 07: Offline Password Health Check (v1.1.1)
# ---------------------------------------------------------------------------
S7_PHONE = f"""
{phone_status_bar(False)}
<div style="padding:18px 26px 10px;display:flex;justify-content:space-between;align-items:center;">
  <span style="font-size:38px;font-weight:800;letter-spacing:-0.02em;color:#111413;">Health</span>
  <span style="display:inline-flex;align-items:center;gap:8px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:999px;padding:9px 16px;font-size:18px;font-weight:600;color:#525B57;">
    <span style="width:11px;height:11px;border-radius:50%;background:#16A34A;"></span>100% offline
  </span>
</div>

<!-- Contextual Active Unlock Session Banner -->
<div style="margin:6px 24px 16px;background:#E6F6EC;border:1.5px solid rgba(22,163,74,0.28);border-radius:18px;padding:12px 16px;display:flex;align-items:center;justify-content:space-between;">
  <span style="font-size:18px;font-weight:700;color:#15803D;">🔓 Unlocked · Auto-locks in 4:42</span>
  <span style="background:#FFFFFF;color:#15803D;border-radius:999px;padding:6px 16px;font-size:17px;font-weight:700;">Lock</span>
</div>

<!-- Health Score Hero Card -->
<div style="margin:0 24px 16px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;padding:24px;display:flex;align-items:center;gap:22px;">
  <div style="width:118px;height:118px;border-radius:50%;background:conic-gradient(#16A34A 0deg 316deg, #EEF0EC 316deg 360deg);display:grid;place-items:center;flex-shrink:0;">
    <div style="width:94px;height:94px;border-radius:50%;background:#FFFFFF;display:grid;place-items:center;font-size:36px;font-weight:800;color:#16A34A;">88</div>
  </div>
  <div style="flex:1;">
    <div style="font-size:26px;font-weight:800;color:#111413;">Mostly healthy</div>
    <div style="font-size:19px;color:#525B57;margin-top:4px;">21 of 24 passwords healthy</div>
    <div style="display:inline-flex;align-items:center;gap:6px;margin-top:12px;background:#EEF0EC;border-radius:999px;padding:7px 15px;font-size:17px;font-weight:600;color:#525B57;">↻ Re-scan</div>
  </div>
</div>

<!-- 3 Metric Tiles -->
<div style="margin:0 24px 18px;display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px;">
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:20px;padding:16px 10px;text-align:center;">
    <div style="font-size:32px;font-weight:800;color:#DC2626;">1</div>
    <div style="font-size:17px;font-weight:600;color:#525B57;margin-top:2px;">Weak</div>
  </div>
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:20px;padding:16px 10px;text-align:center;">
    <div style="font-size:32px;font-weight:800;color:#D97706;">2</div>
    <div style="font-size:17px;font-weight:600;color:#525B57;margin-top:2px;">Reused</div>
  </div>
  <div style="background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:20px;padding:16px 10px;text-align:center;">
    <div style="font-size:32px;font-weight:800;color:#0F766E;">1</div>
    <div style="font-size:17px;font-weight:600;color:#525B57;margin-top:2px;">Old (180d+)</div>
  </div>
</div>

<div style="padding:2px 28px 10px;font-size:18px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;color:#5F6864;">Needs attention (3)</div>

<!-- Flagged Entries Card -->
<div style="margin:0 24px;background:#FFFFFF;border:1.5px solid #E6E8E4;border-radius:24px;overflow:hidden;">
  <div style="display:flex;align-items:center;gap:16px;padding:18px 20px;">
    <div style="width:54px;height:54px;border-radius:50%;background:#FEE2E2;color:#DC2626;display:grid;place-items:center;font-size:24px;font-weight:800;">S</div>
    <div style="flex:1;">
      <div style="font-size:23px;font-weight:700;color:#111413;">ShopEasy</div>
      <div style="font-size:18px;color:#525B57;">shopeasy.in</div>
      <div style="display:flex;gap:8px;margin-top:8px;">
        <span style="background:rgba(220,38,38,0.12);color:#DC2626;font-size:16px;font-weight:700;padding:4px 12px;border-radius:999px;">Weak</span>
        <span style="background:rgba(217,119,6,0.14);color:#B45309;font-size:16px;font-weight:700;padding:4px 12px;border-radius:999px;">Reused ×2</span>
      </div>
    </div>
    <span style="font-size:26px;color:#8A9490;">›</span>
  </div>
  <div style="height:1.5px;background:#ECEEEB;margin-left:90px;"></div>
  <div style="display:flex;align-items:center;gap:16px;padding:18px 20px;">
    <div style="width:54px;height:54px;border-radius:50%;background:#FEF3C7;color:#B45309;display:grid;place-items:center;font-size:24px;font-weight:800;">F</div>
    <div style="flex:1;">
      <div style="font-size:23px;font-weight:700;color:#111413;">ForumHub</div>
      <div style="font-size:18px;color:#525B57;">forumhub.org</div>
      <div style="display:flex;gap:8px;margin-top:8px;">
        <span style="background:rgba(217,119,6,0.14);color:#B45309;font-size:16px;font-weight:700;padding:4px 12px;border-radius:999px;">Reused ×2</span>
      </div>
    </div>
    <span style="font-size:26px;color:#8A9490;">›</span>
  </div>
  <div style="height:1.5px;background:#ECEEEB;margin-left:90px;"></div>
  <div style="display:flex;align-items:center;gap:16px;padding:18px 20px;">
    <div style="width:54px;height:54px;border-radius:50%;background:#E6F4F1;color:#0F766E;display:grid;place-items:center;font-size:24px;font-weight:800;">W</div>
    <div style="flex:1;">
      <div style="font-size:23px;font-weight:700;color:#111413;">Work Portal</div>
      <div style="font-size:18px;color:#525B57;">portal.company.com</div>
      <div style="display:flex;gap:8px;margin-top:8px;">
        <span style="background:rgba(15,118,110,0.14);color:#0F766E;font-size:16px;font-weight:700;padding:4px 12px;border-radius:999px;">Old · 214d</span>
      </div>
    </div>
    <span style="font-size:26px;color:#8A9490;">›</span>
  </div>
</div>

{bottom_nav("health", False)}
"""

render_html(
    screenshot_shell(
        "100% OFFLINE HEALTH CHECK",
        "Audit your vault.<br/>Zero servers.",
        "Spot weak, reused, or older passwords locally—and update them with passphrases & history.",
        S7_PHONE,
        dark_bg=False,
        dark_phone=False
    ),
    SHOTS_DIR / "07_password_health.png", 1080, 1920
)

# ---------------------------------------------------------------------------
# 2. Feature Graphic (1024x500 RGB PNG) — Triple-Phone Editorial Hero
# ---------------------------------------------------------------------------
def mini_phone(inner_html, dark=False):
    bg = "#0D0F0E" if dark else "#F6F7F5"
    return f"""
    <div style="width:196px;height:392px;background:#111413;border-radius:28px;padding:7px;border:1.5px solid rgba(255,255,255,0.18);box-shadow:0 24px 48px rgba(0,0,0,0.55);display:flex;">
      <div style="flex:1;background:{bg};border-radius:22px;overflow:hidden;display:flex;flex-direction:column;">
        <div style="width:44px;height:10px;background:#111413;border-radius:999px;margin:7px auto 5px;"></div>
        {inner_html}
      </div>
    </div>"""

MINI_LEFT = """
<div style="padding:4px 12px 6px;display:flex;justify-content:space-between;align-items:center;">
  <span style="font-size:14px;font-weight:800;color:#111413;">Passwords</span>
  <span style="font-size:8px;font-weight:700;color:#15803D;background:#E6F6EC;padding:2px 6px;border-radius:999px;">● Backed up</span>
</div>
<div style="margin:0 10px 8px;background:#EEF0EC;border-radius:999px;padding:5px 9px;font-size:9px;color:#6C7571;">🔍 Search passwords</div>
<div style="margin:0 10px 8px;background:#FFFFFF;border:1px solid #E6E8E4;border-radius:12px;padding:6px 8px;display:flex;flex-direction:column;gap:7px;">
  <div style="display:flex;align-items:center;gap:7px;"><div style="width:22px;height:22px;border-radius:50%;background:#E6F4F1;color:#0F766E;display:grid;place-items:center;font-size:10px;font-weight:700;">H</div><div><div style="font-size:10px;font-weight:700;color:#111413;">HDFC Bank</div><div style="font-size:8px;color:#5A625F;">hdfcbank.com</div></div></div>
  <div style="height:1px;background:#ECEEEB;"></div>
  <div style="display:flex;align-items:center;gap:7px;"><div style="width:22px;height:22px;border-radius:50%;background:#EAF2FA;color:#1D4ED8;display:grid;place-items:center;font-size:10px;font-weight:700;">G</div><div><div style="font-size:10px;font-weight:700;color:#111413;">GitHub</div><div style="font-size:8px;color:#5A625F;">github.com</div></div></div>
  <div style="height:1px;background:#ECEEEB;"></div>
  <div style="display:flex;align-items:center;gap:7px;"><div style="width:22px;height:22px;border-radius:50%;background:#F3EFE6;color:#92400E;display:grid;place-items:center;font-size:10px;font-weight:700;">J</div><div><div style="font-size:10px;font-weight:700;color:#111413;">JioFiber Wi-Fi</div><div style="font-size:8px;color:#5A625F;">Wi-Fi</div></div></div>
</div>
<div style="margin:0 10px;background:#FFFFFF;border:1px solid #E6E8E4;border-radius:12px;padding:6px 8px;display:flex;flex-direction:column;gap:7px;">
  <div style="display:flex;align-items:center;gap:7px;"><div style="width:22px;height:22px;border-radius:50%;background:#FCE7F3;color:#9D174D;display:grid;place-items:center;font-size:10px;font-weight:700;">A</div><div><div style="font-size:10px;font-weight:700;color:#111413;">Amazon</div><div style="font-size:8px;color:#5A625F;">amazon.in</div></div></div>
  <div style="height:1px;background:#ECEEEB;"></div>
  <div style="display:flex;align-items:center;gap:7px;"><div style="width:22px;height:22px;border-radius:50%;background:#EDE9FE;color:#5B21B6;display:grid;place-items:center;font-size:10px;font-weight:700;">S</div><div><div style="font-size:10px;font-weight:700;color:#111413;">Swiggy</div><div style="font-size:8px;color:#5A625F;">in.swiggy.android</div></div></div>
</div>
"""

MINI_CENTER = """
<div style="padding:4px 12px 6px;display:flex;justify-content:space-between;align-items:center;">
  <span style="font-size:14px;font-weight:800;color:#111413;">Passwords</span>
  <span style="font-size:8px;font-weight:700;color:#525B57;background:#FFFFFF;border:1px solid #E6E8E4;padding:2px 6px;border-radius:999px;">● Backed up</span>
</div>
<div style="margin:0 10px 7px;background:#E6F6EC;border:1px solid rgba(21,128,61,0.22);border-radius:10px;padding:5px 7px;display:flex;align-items:center;justify-content:space-between;">
  <div><div style="font-size:8.5px;font-weight:700;color:#15803D;">🔓 Unlocked</div><div style="font-size:7.5px;color:#15803D;">4:38 left</div></div>
  <span style="background:#FFFFFF;border:1px solid rgba(21,128,61,0.3);color:#15803D;font-size:8px;font-weight:700;padding:2px 7px;border-radius:999px;">Lock</span>
</div>
<div style="margin:0 10px 7px;background:#FFFFFF;border:1px solid #E6E8E4;border-radius:12px;padding:6px 8px;display:flex;flex-direction:column;gap:5px;">
  <div style="display:flex;align-items:center;gap:6px;"><div style="width:20px;height:20px;border-radius:50%;background:#E6F4F1;color:#0F766E;display:grid;place-items:center;font-size:9px;font-weight:700;">H</div><div><div style="font-size:9.5px;font-weight:700;color:#111413;">HDFC Bank</div><div style="font-size:7.5px;color:#5A625F;">hdfcbank.com</div></div></div>
  <div style="height:1px;background:#ECEEEB;"></div>
  <div style="display:flex;align-items:center;gap:6px;"><div style="width:20px;height:20px;border-radius:50%;background:#EAF2FA;color:#1D4ED8;display:grid;place-items:center;font-size:9px;font-weight:700;">G</div><div><div style="font-size:9.5px;font-weight:700;color:#111413;">GitHub</div><div style="font-size:7.5px;color:#5A625F;">github.com</div></div></div>
</div>
<div style="margin-top:auto;background:#FFFFFF;border-top:1px solid #E6E8E4;border-radius:16px 16px 0 0;padding:7px 10px 10px;box-shadow:0 -6px 16px rgba(17,20,19,0.08);">
  <div style="width:24px;height:3px;background:#D5D9D3;border-radius:999px;margin:0 auto 7px;"></div>
  <div style="display:flex;align-items:center;gap:7px;margin-bottom:7px;">
    <div style="width:24px;height:24px;border-radius:50%;background:#E6F4F1;color:#0F766E;display:grid;place-items:center;font-size:10px;font-weight:800;">H</div>
    <div><div style="font-size:10.5px;font-weight:700;color:#111413;">HDFC Bank</div><div style="font-size:7.5px;color:#5A625F;">Banking · hdfcbank.com</div></div>
  </div>
  <div style="background:#F6F7F5;border:1px solid #E6E8E4;border-radius:10px;padding:6px 8px;margin-bottom:8px;">
    <div style="font-size:7px;color:#5A625F;font-weight:600;">Phone number</div>
    <div style="font-size:9.5px;color:#111413;font-weight:600;margin-bottom:5px;">+91 98765 43210</div>
    <div style="height:1px;background:#E6E8E4;margin-bottom:5px;"></div>
    <div style="font-size:7px;color:#5A625F;font-weight:600;">Password</div>
    <div class="mono" style="font-size:9.5px;color:#111413;letter-spacing:0.06em;">••••••••••••</div>
  </div>
  <div style="background:#0F766E;color:#FFFFFF;border-radius:999px;padding:7px;text-align:center;font-size:9.5px;font-weight:700;">Copy Password</div>
</div>
"""

MINI_RIGHT = """
<div style="padding:4px 12px 6px;">
  <span style="font-size:14px;font-weight:800;color:#F1F3F2;">Settings</span>
</div>
<div style="padding:4px 12px;font-size:7.5px;font-weight:700;letter-spacing:0.08em;color:#8A9490;">BACKUP & SYNC</div>
<div style="margin:0 10px 8px;background:#161918;border:1px solid #262B29;border-radius:12px;padding:7px 8px;display:flex;flex-direction:column;gap:7px;">
  <div style="display:flex;justify-content:space-between;align-items:center;">
    <div><div style="font-size:9.5px;font-weight:700;color:#F1F3F2;">Google Drive</div><div style="font-size:7.5px;color:#8A9490;">appDataFolder</div></div>
    <span style="font-size:7.5px;font-weight:700;background:#11291B;color:#86EFAC;padding:2px 6px;border-radius:999px;">Synced</span>
  </div>
  <div style="height:1px;background:#222725;"></div>
  <div style="display:flex;justify-content:space-between;align-items:center;">
    <div><div style="font-size:9.5px;font-weight:700;color:#F1F3F2;">Cloud Key E2EE</div><div style="font-size:7.5px;color:#8A9490;">Block Store</div></div>
    <span style="font-size:7.5px;font-weight:700;background:#11291B;color:#86EFAC;padding:2px 6px;border-radius:999px;">Active</span>
  </div>
</div>
<div style="padding:4px 12px;font-size:7.5px;font-weight:700;letter-spacing:0.08em;color:#8A9490;">AUTOFILL & CSV</div>
<div style="margin:0 10px 8px;background:#161918;border:1px solid #262B29;border-radius:12px;padding:7px 8px;display:flex;flex-direction:column;gap:7px;">
  <div style="display:flex;justify-content:space-between;align-items:center;">
    <div><div style="font-size:9.5px;font-weight:700;color:#F1F3F2;">Android Autofill</div><div style="font-size:7.5px;color:#8A9490;">Apps & Chrome</div></div>
    <span style="font-size:7.5px;font-weight:700;background:#11291B;color:#86EFAC;padding:2px 6px;border-radius:999px;">Active</span>
  </div>
  <div style="height:1px;background:#222725;"></div>
  <div><div style="font-size:9.5px;font-weight:700;color:#F1F3F2;">Import / Export CSV</div><div style="font-size:7.5px;color:#8A9490;">Google · Apple · Bitwarden</div></div>
</div>
"""

FEATURE_HTML = f"""<!DOCTYPE html><html><head><style>{COMMON_CSS}
body {{
  width: 1024px; height: 500px;
  background: radial-gradient(circle at 76% 42%, #13544D 0%, #0D2E2A 46%, #081210 100%);
  display: flex; align-items: center; justify-content: space-between;
  padding: 0 44px 0 50px;
  position: relative;
  color: #FFFFFF;
}}
.left {{ width: 500px; z-index: 2; }}
.eyebrow {{
  display: inline-flex; align-items: center; gap: 7px;
  padding: 7px 14px; border-radius: 999px;
  background: rgba(45, 212, 191, 0.14);
  border: 1px solid rgba(45, 212, 191, 0.36);
  color: #99F6E4; font-size: 11.5px; font-weight: 700;
  letter-spacing: 0.08em; text-transform: uppercase;
  margin-bottom: 22px;
}}
.brand-row {{
  display: flex; align-items: center; gap: 18px; margin-bottom: 18px;
}}
.icon-box {{
  width: 78px; height: 78px; border-radius: 20px;
  background: radial-gradient(circle at 35% 30%, #16685E 0%, #0F4C45 65%, #092F2B 100%);
  padding: 10px; flex-shrink: 0;
  border: 1.5px solid rgba(209, 250, 229, 0.22);
  box-shadow: 0 12px 28px rgba(0,0,0,0.35);
}}
.brand-title {{
  font-size: 54px; font-weight: 800; letter-spacing: -0.03em; line-height: 1.02;
}}
.desc {{
  font-size: 19px; line-height: 1.48; color: rgba(241, 245, 243, 0.84);
  margin-bottom: 24px; max-width: 470px;
}}
.pills {{
  display: flex; flex-wrap: wrap; gap: 9px;
}}
.pill {{
  background: rgba(255, 255, 255, 0.09);
  border: 1px solid rgba(255, 255, 255, 0.16);
  color: #E6F4F1; font-size: 12.5px; font-weight: 600;
  padding: 7px 13px; border-radius: 999px;
}}
.phones {{
  position: relative; width: 430px; height: 430px;
  display: flex; align-items: center; justify-content: center;
}}
.p-left {{ position: absolute; left: -8px; top: 30px; transform: rotate(-6deg) scale(0.88); z-index: 1; }}
.p-right {{ position: absolute; right: -8px; top: 34px; transform: rotate(6deg) scale(0.88); z-index: 1; }}
.p-center {{ position: relative; z-index: 3; transform: translateY(8px); }}
</style></head><body>
  <div class="left">
    <div class="eyebrow">🛡 OFFLINE-FIRST · OPEN SOURCE · ZERO SERVERS</div>
    <div class="brand-row">
      <div class="icon-box">{SHIELD_SVG}</div>
      <div class="brand-title">SecuroPass</div>
    </div>
    <p class="desc">
      Fingerprint-locked Android password vault with opaque Google Drive backup, native Autofill &amp; offline CSV migration.
    </p>
    <div class="pills">
      <span class="pill">🔒 AES-256-GCM</span>
      <span class="pill">☁ Drive appData</span>
      <span class="pill">✦ Autofill</span>
      <span class="pill">⇄ CSV Import</span>
    </div>
  </div>
  <div class="phones">
    <div class="p-left">{mini_phone(MINI_LEFT, False)}</div>
    <div class="p-right">{mini_phone(MINI_RIGHT, True)}</div>
    <div class="p-center">{mini_phone(MINI_CENTER, False)}</div>
  </div>
</body></html>"""

render_html(FEATURE_HTML, OUT_DIR / "play_store_feature_graphic_1024x500.png", 1024, 500)
print("ALL PLAY STORE GRAPHICS GENERATED SUCCESSFULLY!")
