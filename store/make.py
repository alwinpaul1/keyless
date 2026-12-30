# Builds Keyless's Google Play graphics into store/play from the emulator screenshots in store/raw: the 512 px icon,
# the 1024x500 feature graphic and five 1080x1920 phone screenshots. Renders HTML with headless Edge.
# Run: python store/make.py
import pathlib, subprocess, tempfile

HERE = pathlib.Path(__file__).resolve().parent
RAW, OUT = HERE / "raw", HERE / "play"
FONT = (HERE.parent / "assets/fonts/InstrumentSans.ttf").as_uri()
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
INK, GROUND, ACCENT = "#17181C", "#F6F5F2", "#FF6B4A"

# The launcher icon's key (res/drawable/ic_launcher_foreground.xml).
KEY = """<path fill="#B8401F" d="M42,32h24a11,11 0,0 1,11 11v26a11,11 0,0 1,-11 11h-24a11,11 0,0 1,-11 -11v-26a11,11 0,0 1,11 -11z"/>
<path fill="#FF6B4A" d="M42,30h24a11,11 0,0 1,11 11v26a11,11 0,0 1,-11 11h-24a11,11 0,0 1,-11 -11v-26a11,11 0,0 1,11 -11z"/>
<path d="M41,51v6M47.5,46v16M54,41v26M60.5,46v16M67,51v6" fill="none" stroke="#17181C" stroke-width="3.6" stroke-linecap="round"/>"""

# (screenshot, caption, dark background)
SHOTS = [
    ("dictate", "Tap the mic<br>and talk.", True),
    ("typed", "Your words, typed<br>where you are.", False),
    ("languages", "75 languages.<br>It knows which one.", False),
    ("words", "Teach it names<br>and terms.", False),
    ("home", "It all stays<br>on your phone.", True),
]


def render(name, css, body, w, h):
    page = f"""<!doctype html><meta charset="utf-8"><style>
@font-face {{ font-family: Instrument; src: url({FONT}); font-weight: 400 700; }}
* {{ margin: 0; box-sizing: border-box; }}
body {{ width: {w}px; height: {h}px; overflow: hidden; position: relative; font-family: Instrument; }}
{css}</style>{body}"""
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as d:
        f = pathlib.Path(d) / "page.html"
        f.write_text(page, encoding="utf-8")
        subprocess.run([EDGE, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
                        f"--user-data-dir={d}/edge", "--force-device-scale-factor=1", f"--window-size={w},{h}",
                        f"--screenshot={OUT / name}", "--virtual-time-budget=3000", f.as_uri()],
                       check=True, capture_output=True, timeout=60)


OUT.mkdir(exist_ok=True)
# Google Play rounds the corners itself.
render("icon-512.png", f"body {{ background: {INK}; }}", f'<svg width="512" height="512" viewBox="18 18 72 72">{KEY}</svg>', 512, 512)
render("feature-1024x500.png", f"""body {{ background: {INK}; color: {GROUND}; }}
h1 {{ position: absolute; left: 72px; top: 142px; font-size: 76px; line-height: 1.06; font-weight: 600; letter-spacing: -2px; }}
p {{ position: absolute; left: 74px; top: 330px; font-size: 27px; color: #9FA0A8; }}
svg {{ position: absolute; right: 60px; top: 60px; }}""",
       f'<h1>Speak instead<br>of typing.</h1><p>In any app. Your voice stays on your phone.</p>'
       f'<svg width="380" height="380" viewBox="24 25 60 60">{KEY}</svg>', 1024, 500)
for i, (shot, caption, dark) in enumerate(SHOTS, 1):
    bg, fg = (INK, GROUND) if dark else (GROUND, INK)
    # The image is a little larger than its frame, which hides the emulator's outline at the edge.
    render(f"phone-{i}.png", f"""body {{ background: {bg}; color: {fg}; }}
h1 {{ position: absolute; left: 90px; top: 96px; font-size: 92px; line-height: 1.06; font-weight: 600; letter-spacing: -2.8px; }}
i {{ position: absolute; left: 90px; top: 0; width: 120px; height: 12px; background: {ACCENT}; }}
div {{ position: absolute; left: 190px; top: 366px; width: 700px; height: 1530px; border-radius: 64px; border: 12px solid #2C2D33; overflow: hidden; }}
img {{ position: absolute; left: -7px; top: -8px; width: 690px; }}""",
           f'<i></i><h1>{caption}</h1><div><img src="{(RAW / (shot + ".png")).as_uri()}"></div>', 1080, 1920)
