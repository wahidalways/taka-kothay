"""Makes the two PDF guides and the README pictures from pages.py and shots/.

    python docs/guide/build.py

Needs Python with Pillow, and Chrome or Edge, which draws Bangla letters properly.
"""
import base64
import html
import io
import shutil
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw

from pages import FAQ, INTRO, PAGES

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
FONTS = ROOT / "app/src/main/res/font"
BROWSERS = [
    "google-chrome", "chromium", "chrome", "msedge",
    r"C:\Program Files\Google\Chrome\Application\chrome.exe", r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
]
ROW = {"readme-1": ["home", "entries", "plan", "people"], "readme-2": ["afford", "money", "report", "dark"]}

CSS = """
@font-face { font-family: Anek; src: url('%(fonts)s/anek_regular.ttf'); font-weight: 400 }
@font-face { font-family: Anek; src: url('%(fonts)s/anek_medium.ttf'); font-weight: 600 }
@page { size: 148mm 210mm; margin: 0 }
* { box-sizing: border-box; margin: 0; padding: 0 }
body { font: 400 10.6pt/1.42 Anek; color: #17211e; -webkit-print-color-adjust: exact }
.page { width: 148mm; height: 210mm; padding: 13mm 11mm 12mm; position: relative; overflow: hidden; break-after: page }
.page:last-child { break-after: auto }
h1 { font-size: 21pt; line-height: 1.2; font-weight: 600; color: #185a4b }
h2 { font-size: 14pt; line-height: 1.3; font-weight: 600; margin: 6mm 0 2mm; color: #185a4b }
.lead { color: #46524e; margin: 1mm 0 5mm; font-size: 11.4pt }
.two { display: flex; gap: 5mm; align-items: flex-start }
.phone { position: relative; margin-left: 2mm; width: 66mm; flex: none }
.phone img { width: 66mm; height: 132mm; display: block; border-radius: 3.4mm; border: .35mm solid #c4cdc9 }
.n { display: inline-block; width: 5.4mm; height: 5.4mm; border-radius: 50%%; background: #b8480b; color: #fff; font: 600 9pt/5.6mm Anek; text-align: center }
.phone .n { position: absolute; transform: translate(-50%%, -50%%); box-shadow: 0 0 0 .5mm #fff }
.phone i { position: absolute; border: .45mm solid #d9560f; border-radius: 1.4mm }
.list > div { display: flex; gap: 2.4mm; margin-bottom: 2.7mm; break-inside: avoid }
.list.long { font-size: 9.9pt; line-height: 1.36 } .list.long > div { margin-bottom: 1.9mm }
.list .n { flex: none; margin-top: .3mm }
b { font-weight: 600; display: block; line-height: 1.3 }
.foot { position: absolute; left: 11mm; right: 11mm; bottom: 6.5mm; display: flex; justify-content: space-between; color: #65716c; font-size: 8.6pt }
.cover { background: #17423a; color: #fff; padding: 20mm 14mm }
.cover h1 { color: #fff; font-size: 37pt } .cover .sub { font-size: 18pt; margin-top: 2mm } .cover .line { color: #c8d8d2; font-size: 12pt; margin-top: 2mm }
.cover img { position: absolute; left: 34mm; top: 82mm; width: 80mm; border-radius: 5mm; border: 1mm solid #2c5a50 }
.toc { columns: 2; column-gap: 8mm }
.toc a { break-inside: avoid; display: flex; justify-content: space-between; color: inherit; text-decoration: none; border-bottom: .2mm solid #dce2df; padding: 1.15mm 0 }
ul { padding-left: 5mm } li { margin-bottom: 1.2mm } p { margin-bottom: 2.4mm }
.faq b { margin-top: 3.4mm }
"""


def digits(n, lang):
    return str(n).translate(str.maketrans("0123456789", "০১২৩৪৫৬৭৮৯")) if lang == "bn" else str(n)


def picture(name, lang):
    """As JPEG, which the PDF keeps as it is: anything else makes it three times as big."""
    out = io.BytesIO()
    Image.open(HERE / "shots" / lang / f"{name}.webp").convert("RGB").save(out, "JPEG", quality=90, subsampling=0)
    return "data:image/jpeg;base64," + base64.b64encode(out.getvalue()).decode()


def mark(k, box, lang):
    """A line round what you tap, and its number on that line: beside a row or a small button, under an icon, or on a big button's corner."""
    x0, y0, x1, y1 = box
    wide, middle = x1 - x0, (y0 + y1) / 2
    if x0 < 100 or 140 < wide < 500 and y1 - y0 < 100:
        x, y = x0 - 46, middle
    elif wide < 140:
        x, y = (x0 + x1) / 2, y1 + 34
    elif x1 > 1000 and wide < 215:
        x, y = x1 + 46, middle
    else:
        x, y = x0, y0
    place = f"left:{x0 / 10.8:.2f}%;top:{y0 / 21.6:.2f}%;width:{(x1 - x0) / 10.8:.2f}%;height:{(y1 - y0) / 21.6:.2f}%"
    return f'<i style="{place}"></i><span class="n" style="left:{x / 10.8:.2f}%;top:{y / 21.6:.2f}%">{digits(k, lang)}</span>'


def guide(lang):
    i = ("en", "bn").index(lang)
    t, e = INTRO[lang], html.escape
    sheets = []
    toc = []

    def sheet(title, body, number=True):
        at = len(sheets) + 1
        if number:
            toc.append((title, at))
        sheets.append(f'<section class="page" id="p{at}">{body}<div class="foot"><span>{e(t["title"])}</span><span>{digits(at, lang)}</span></div></section>')

    sheets.append(f'<section class="page cover"><h1>{e(t["title"])}</h1><div class="sub">{e(t["sub"])}</div><div class="line">{e(t["line"])}</div><img src="{picture("home", lang)}"></section>')
    sheets.append("")  # the contents, once the page numbers are known
    for name, title, lead, marks in PAGES:
        dots = "".join(mark(k, m[0] if isinstance(m[0], tuple) else m[0][lang], lang) for k, m in enumerate(marks, 1))
        rows = "".join(f'<div><span class="n">{digits(k, lang)}</span><span><b>{e(m[1 + i][0])}</b>{e(m[1 + i][1])}</span></div>' for k, m in enumerate(marks, 1))
        sheet(title[i], f'<h1>{e(title[i])}</h1><p class="lead">{e(lead[i])}</p><div class="two"><div class="phone"><img src="{picture(name, lang)}">{dots}</div><div class="list{" long" if len(marks) > 7 else ""}">{rows}</div></div>')
    for title, items in FAQ:
        sheet(title[i], f'<h1>{e(title[i])}</h1><div class="faq">' + "".join(f"<b>{e(q)}</b><p>{e(a)}</p>" for q, a in (x[i] for x in items)) + "</div>")
    links = "".join(f'<a href="#p{at}"><span>{e(title)}</span><span>{digits(at, lang)}</span></a>' for title, at in toc)
    sheets[1] = (
        f'<section class="page" id="p2"><h1>{e(t["about"])}</h1><div style="height:2mm"></div>' + "".join(f"<p>{e(p)}</p>" for p in t["about_text"])
        + f'<h2>{e(t["need"])}</h2><ul>' + "".join(f"<li>{e(p)}</li>" for p in t["need_text"]) + "</ul>"
        + f'<h2>{e(t["contents"])}</h2><div class="toc">{links}</div><div class="foot"><span>{e(t["sample"])}</span><span>{digits(2, lang)}</span></div></section>'
    )
    return f'<!doctype html><html lang="{lang}"><meta charset="utf-8"><title>{e(t["title"])}: {e(t["sub"])}</title><style>{CSS % {"fonts": FONTS.as_uri()}}</style><body>{"".join(sheets)}</body></html>'


def row(lang, name, shots):
    """Phones side by side with a see-through background, so it suits GitHub's light and dark."""
    w, h, gap = 540, 1080, 36
    whole = Image.new("RGBA", (w * len(shots) + gap * (len(shots) - 1), h), (0, 0, 0, 0))
    for k, s in enumerate(shots):
        shot = Image.open(HERE / "shots" / lang / f"{s}.webp").convert("RGBA").resize((w, h), Image.LANCZOS)
        mask = Image.new("L", (w * 2, h * 2), 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, w * 2 - 1, h * 2 - 1), 72, fill=255)
        ImageDraw.Draw(shot).rounded_rectangle((0, 0, w - 1, h - 1), 36, outline=(150, 162, 157, 255), width=3)
        whole.paste(shot, (k * (w + gap), 0), mask.resize((w, h), Image.LANCZOS))
    whole.save(ROOT / f"docs/readme/{name}-{lang}.webp", quality=88, method=6)


if __name__ == "__main__":
    browser = next(p for p in (shutil.which(b) or (b if Path(b).exists() else None) for b in BROWSERS) if p)
    for lang in ("en", "bn"):
        with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
            page = Path(tmp) / "guide.html"
            page.write_text(guide(lang), encoding="utf-8")
            out = HERE / f"taka-kothay-guide-{lang}.pdf"
            subprocess.run([browser, "--headless", "--disable-gpu", f"--user-data-dir={tmp}/profile", "--no-pdf-header-footer", f"--print-to-pdf={out}", page.as_uri()], check=True, capture_output=True, timeout=60)
            print(out.name, out.stat().st_size // 1024, "KB")
        for name, shots in ROW.items():
            row(lang, name, shots)
