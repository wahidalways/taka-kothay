"""Makes the two PDF guides, the README pictures and the link preview from pages.py and shots/.

    python docs/guide/build.py

Needs Python with Pillow, and Chrome or Edge, which draws Bangla letters properly.
"""
import base64
import html
import io
import math
import re
import shutil
import subprocess
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

from pages import FAQ, HERO, INTRO, MAKER, PAGES

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
FONTS = ROOT / "app/src/main/res/font"
BROWSERS = [
    "google-chrome", "chromium", "chrome", "msedge",
    r"C:\Program Files\Google\Chrome\Application\chrome.exe", r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
]
# The app's notes (Look.kt), and the icons in the same order with white and gold after them (ic_launcher_background.xml)
NOTES = {"green": "#17403a", "blue": "#1b3d62", "purple": "#46304f", "pink": "#7d2f49", "brown": "#5e3425", "black": "#24282b"}
ICONS = [("#17594d", "#f1f7f4", "#e3a04a"), ("#1f5288", "#f1f7f4", "#e3a04a"), ("#6a4678", "#f1f7f4", "#e3a04a"), ("#97395a", "#f1f7f4", "#f0b45e"), ("#874a33", "#f1f7f4", "#f0b45e"), ("#1d2022", "#f1f7f4", "#e3a04a"), ("#fffefa", "#17594d", "#e3a04a"), ("#e3a04a", "#18211e", "#fffefa")]

CSS = """
@font-face { font-family: Anek; src: url('%(fonts)s/anek_regular.ttf'); font-weight: 400 }
@font-face { font-family: Anek; src: url('%(fonts)s/anek_medium.ttf'); font-weight: 600 }
@font-face { font-family: Narrow; src: url('%(fonts)s/anek_narrow.ttf') }
@page { size: 148mm 210mm; margin: 0 }
* { box-sizing: border-box; margin: 0; padding: 0 }
body { font: 400 10.6pt/1.42 Anek; color: #17211e; -webkit-print-color-adjust: exact }
.page { width: 148mm; height: 210mm; padding: 13mm 11mm 12mm; position: relative; overflow: hidden; break-after: page }
.page:last-child { break-after: auto }
h1 { font-size: 19.5pt; line-height: 1.2; font-weight: 600 }
.note { position: relative; overflow: hidden; background: #17403a; color: #f1f7f4 } .note > * { position: relative }
.note svg.waves { position: absolute; left: 0; top: 0 }
.top { margin: -13mm -11mm 6mm; padding: 9mm 11mm 7.6mm }
.note > .print { position: absolute; left: 0; right: 0; bottom: 0 }
.print { height: 3.5mm; background: inherit; color: #f1f7f4; display: flex; align-items: center; justify-content: space-evenly; font: 600 4.4pt/1 Anek; white-space: nowrap; opacity: .9 }
.print i { width: .35mm; height: .35mm; border-radius: 50%%; background: currentColor }
h2 { font-size: 14pt; line-height: 1.3; font-weight: 600; margin: 6mm 0 2mm; color: #185a4b }
.lead { color: #dbe7e2; margin: 1mm 0 0; font-size: 11pt }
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
.cover { padding: 18mm 14mm }
.cover h1 { font-size: 37pt } .cover .sub { font-size: 18pt; margin-top: 2mm } .cover .line { color: #c8d8d2; font-size: 12pt; margin-top: 2mm }
.cover .icon { width: 17mm; height: 17mm; margin-bottom: 3mm; display: block }
.cover img { position: absolute; left: 34mm; top: 88mm; width: 80mm; border-radius: 5mm; border: 1mm solid #2c5a50 }
.toc { columns: 2; column-gap: 8mm }
.toc a { break-inside: avoid; display: flex; justify-content: space-between; color: inherit; text-decoration: none; border-bottom: .2mm solid #dce2df; padding: 1.15mm 0 }
ul { padding-left: 5mm } li { margin-bottom: 1.2mm } p { margin-bottom: 2.4mm }
.faq b { margin-top: 3.4mm }
.maker { border-radius: 3.4mm; padding: 7mm 7mm 9.5mm; margin-bottom: 7mm } .maker small { font-size: 10.6pt; color: #dbe7e2 } .maker strong { display: block; font: 600 25pt/1.25 Anek }
.links a { display: flex; justify-content: space-between; gap: 6mm; color: inherit; text-decoration: none; border-bottom: .2mm solid #dce2df; padding: 2mm 0 } .links a span:last-child { color: #185a4b }
"""


def digits(n, lang):
    return str(n).translate(str.maketrans("0123456789", "০১২৩৪৫৬৭৮৯")) if lang == "bn" else str(n)


def picture(name, lang):
    """As JPEG, which the PDF keeps as it is: anything else makes it three times as big."""
    out = io.BytesIO()
    Image.open(HERE / "shots" / lang / f"{name}.webp").convert("RGB").save(out, "JPEG", quality=90, subsampling=0)
    return "data:image/jpeg;base64," + base64.b64encode(out.getvalue()).decode()


def waves(width, height, step=11, line=0.7):
    """The quiet waves of the app's note (wavePath in Note.kt), in pixels."""
    k = step / 11
    paths = []
    for i in range(-2, int(height / step) + 3):
        points = (f"{x:.1f} {i * step + k * (9 * math.sin(x / k / 38 + i * 0.42) + 5 * math.sin(x / k / 17 - i * 0.3)):.1f}" for x in range(0, int(width) + 8, 6))
        paths.append("M" + "L".join(points))
    return f'<svg class="waves" width="{width}" height="{height}"><path d="{"".join(paths)}" fill="none" stroke="#f1f7f4" stroke-opacity=".13" stroke-width="{line}"/></svg>'


def strip(names):
    """The app's microprint (SmallPrint in Note.kt): its Bangla name, whole, from edge to edge."""
    return '<div class="print">' + "<i></i>".join(["<span>টাকা কোথায়?</span>"] * names) + "</div>"


def icon(back, ink, coin):
    return f'<svg class="icon" viewBox="18 18 72 72"><circle cx="54" cy="54" r="36" fill="{back}"/><g transform="translate(22.61 22.14) scale(.236)" fill="none" stroke="{ink}"><path stroke-width="29" d="M59,41C88,41 102,54 102,85V182A47,47 0,1 0,149 135"/><path stroke-width="26" d="M57,94H207"/><circle cx="149" cy="182" r="18.5" fill="{coin}" stroke="none"/></g></svg>'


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

    def head(title, lead=""):
        return f'<div class="top note">{waves(560, 130)}<h1>{e(title)}</h1>{f'<p class="lead">{e(lead)}</p>' if lead else ""}{strip(13)}</div>'

    def sheet(title, body):
        at = len(sheets) + 1
        toc.append((title, at))
        sheets.append(f'<section class="page" id="p{at}">{body}<div class="foot"><span>{e(t["title"])}</span><span>{digits(at, lang)}</span></div></section>')

    sheets.append(f'<section class="page cover note">{waves(560, 794)}{icon("#17594d", "#f1f7f4", "#e3a04a")}<h1>{e(t["title"])}</h1><div class="sub">{e(t["sub"])}</div><div class="line">{e(t["line"])}</div><img src="{picture("home", lang)}">{strip(13)}</section>')
    sheets.append("")  # the contents, once the page numbers are known
    for name, title, lead, marks in PAGES:
        dots = "".join(mark(k, m[0] if isinstance(m[0], tuple) else m[0][lang], lang) for k, m in enumerate(marks, 1))
        rows = "".join(f'<div><span class="n">{digits(k, lang)}</span><span><b>{e(m[1 + i][0])}</b>{e(m[1 + i][1])}</span></div>' for k, m in enumerate(marks, 1))
        sheet(title[i], f'{head(title[i], lead[i])}<div class="two"><div class="phone"><img src="{picture(name, lang)}">{dots}</div><div class="list{" long" if len(marks) > 7 else ""}">{rows}</div></div>')
    for title, items in FAQ:
        sheet(title[i], f'{head(title[i])}<div class="faq">' + "".join(f"<b>{e(q)}</b><p>{e(a)}</p>" for q, a in (x[i] for x in items)) + "</div>")
    m = MAKER[lang]
    rows = "".join(f'<a href="https://{address}"><span>{e(what)}</span><span>{address}</span></a>' for what, address in m["links"])
    sheet(m["title"], f'{head(m["title"])}<div class="maker note">{waves(480, 150)}<small>{e(m["by"])}</small><strong>wahidalways</strong>{strip(11)}</div><div class="links">{rows}</div><p style="margin-top:7mm">{e(m["free"])}</p><p>{e(m["not_bank"])}</p>')
    links = "".join(f'<a href="#p{at}"><span>{e(title)}</span><span>{digits(at, lang)}</span></a>' for title, at in toc)
    sheets[1] = (
        f'<section class="page" id="p2">{head(t["about"])}' + "".join(f"<p>{e(p)}</p>" for p in t["about_text"])
        + f'<h2>{e(t["need"])}</h2><ul>' + "".join(f"<li>{e(p)}</li>" for p in t["need_text"]) + "</ul>"
        + f'<h2>{e(t["contents"])}</h2><div class="toc">{links}</div><div class="foot"><span>{e(t["sample"])}</span><span>{digits(2, lang)}</span></div></section>'
    )
    return f'<!doctype html><html lang="{lang}"><meta charset="utf-8"><title>{e(t["title"])}: {e(t["sub"])}</title><style>{CSS % {"fonts": FONTS.as_uri()}}</style><body>{"".join(sheets)}</body></html>'


ART = """
@font-face { font-family: Anek; src: url('%(fonts)s/anek_regular.ttf'); font-weight: 400 }
@font-face { font-family: Anek; src: url('%(fonts)s/anek_medium.ttf'); font-weight: 600 }
* { box-sizing: border-box; margin: 0; padding: 0 } body { font: 400 30px/1.35 Anek }
.panel { position: relative; overflow: hidden; border-radius: 36px; color: #f1f7f4 } .panel.square { border-radius: 0 }
.waves { position: absolute; left: 0; top: 0 }
.print { position: absolute; left: 0; right: 0; bottom: 0; height: 26px; background: inherit; display: flex; align-items: center; justify-content: space-evenly; font: 600 13px/1 Anek; white-space: nowrap } .print i { width: 3px; height: 3px; border-radius: 50%%; background: currentColor }
.phones { position: absolute; left: 0; right: 0; top: 48px; display: flex; justify-content: center; gap: 56px }
.phones img, .free { border-radius: 26px; box-shadow: 0 10px 34px #0006, 0 0 0 2px #ffffff40; display: block } .free { position: absolute }
.icon { width: 96px; height: 96px; display: block }
"""


def phones(colour, shots, lang):
    """Three pages of the app on the note they are coloured after."""
    pictures = "".join(f'<img src="{picture(s, lang)}" width="430" height="860">' for s in shots)
    return 1600, 984, f'background:{NOTES[colour]}', f'{waves(1600, 984, 26, 1.6)}<div class="phones">{pictures}</div>{strip(16)}'


def hero(lang, width=1600, height=800):
    h, e, k = HERO[lang], html.escape, width / 1600
    points = "".join(f'<div style="display:flex;gap:16px;align-items:center;margin-top:15px"><span style="width:12px;height:12px;border-radius:50%;background:#e3a04a"></span>{e(p)}</div>' for p in h["points"])
    back = "".join(f'<img class="free" src="{picture(s, lang)}" width="330" height="660" style="left:{x}px;top:{y}px">' for s, x, y in (("blue-plan", 790, 190), ("pink-entries", 1230, 190)))
    inside = f'<div style="position:absolute;left:84px;top:96px;width:670px">{icon("#1c6557", "#f1f7f4", "#e3a04a")}<div style="font:600 92px/1.15 Anek;margin-top:20px">{e(h["name"])}</div><div style="font-size:37px;line-height:1.32;margin-top:10px">{e(h["line"])}</div><div style="margin-top:26px;color:#dbe7e2;font-size:29px">{points}</div></div>{back}<img class="free" src="{picture("c-green", lang)}" width="410" height="820" style="left:970px;top:84px">'
    return width, height, f'background:{NOTES["green"]}', f'{waves(width, height, 26, 1.6)}<div style="position:absolute;left:0;top:0;zoom:{k}">{inside}</div>{strip(16 if k == 1 else 12)}'


def colours(lang):
    homes = "".join(f'<img src="{picture("c-" + c, lang)}" width="236" height="472" style="border-radius:18px;box-shadow:0 0 0 2px #0002;display:block">' for c in NOTES)
    icons = "".join(icon(*i) for i in ICONS)
    return 1600, 736, "background:#e3e9e6", f'<div style="position:absolute;left:0;right:0;top:48px;display:flex;justify-content:center;gap:22px">{homes}</div><div style="position:absolute;left:0;right:0;top:576px;display:flex;justify-content:center;gap:60px">{icons}</div>'


def dark(lang):
    shots = "".join(f'<img class="free" src="{picture(s, lang)}" width="380" height="760" style="left:{x}px;top:48px">' for s, x in (("dark", 128), ("black", 558)))
    widgets = "".join(f'<div class="free" style="left:998px;top:{y}px;width:474px;height:360px;border-radius:38px;background:url({picture(s, lang)}) -35.3px -244.5px/668.5px 1337px"></div>' for s, y in (("w-green", 48), ("w-pink", 448)))
    return 1600, 860, "background:#2a302e", shots + widgets


def pages(lang):
    """Three pages out of the guide itself."""
    whole = guide(lang)
    sheets = "".join(f'<div style="zoom:.86;border-radius:10px;overflow:hidden;box-shadow:0 0 0 1px #0002">{re.search(rf'<section class="page" id="p{at}">.*?</section>', whole).group()}</div>' for at in (4, 10, 14))
    return 1600, 778, "background:#e3e9e6", f'<style>{CSS % {"fonts": FONTS.as_uri()}} .page {{ background: #fff; color: #17211e }}</style><div style="position:absolute;left:0;right:0;top:48px;display:flex;justify-content:center;gap:26px">{sheets}</div>'


def button(colour, words):
    return 640, 128, f"background:{NOTES[colour]};border-radius:22px", f'{waves(640, 128, 20, 1.3)}<div style="position:absolute;left:0;right:0;top:27px;text-align:center;font:600 38px/1.3 Anek">{words}</div>{strip(7).replace('"print"', '"print" style="height:22px;font-size:11px"')}'


def draw(browser, lang, name, made, kind="webp"):
    width, height, style, inside = made
    square = " square" if kind == "png" else ""
    body = f'<!doctype html><html lang="{lang}"><meta charset="utf-8"><style>{ART % {"fonts": FONTS.as_uri()}}</style><body><div class="panel{square}" style="width:{width}px;height:{height}px;{style}">{inside}</div></body></html>'
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        page, shot = Path(tmp) / "p.html", Path(tmp) / "p.png"
        page.write_text(body, encoding="utf-8")
        subprocess.run([browser, "--headless", "--disable-gpu", f"--user-data-dir={tmp}/profile", "--hide-scrollbars", "--default-background-color=00000000", f"--window-size={width},{height}", f"--screenshot={shot}", page.as_uri()], check=True, capture_output=True, timeout=60)
        out = ROOT / f"docs/readme/{name}-{lang}.{kind}"
        Image.open(shot).save(out, **({"quality": 86, "method": 6} if kind == "webp" else {"optimize": True}))


def pdf(browser, lang):
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        page = Path(tmp) / "guide.html"
        page.write_text(guide(lang), encoding="utf-8")
        out = HERE / f"taka-kothay-guide-{lang}.pdf"
        subprocess.run([browser, "--headless", "--disable-gpu", f"--user-data-dir={tmp}/profile", "--no-pdf-header-footer", f"--print-to-pdf={out}", page.as_uri()], check=True, capture_output=True, timeout=60)
        print(out.name, out.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    browser = next(p for p in (shutil.which(b) or (b if Path(b).exists() else None) for b in BROWSERS) if p)
    with ThreadPoolExecutor(4) as pool:
        jobs = [pool.submit(pdf, browser, lang) for lang in ("en", "bn")]
        for lang in ("en", "bn"):
            made = {
                "hero": hero(lang), "colours": colours(lang), "dark": dark(lang),
                "month": phones("pink", ["pink-entries", "pink-cal", "pink-entry"], lang),
                "plan": phones("blue", ["blue-afford", "blue-plan", "blue-plan2"], lang),
                "loans": phones("purple", ["purple-people", "purple-person", "purple-loan"], lang),
                "guide": pages(lang),
                "button": button("green", "Read the guide (PDF)") if lang == "en" else button("pink", "বাংলা গাইড পড়ুন (PDF)"),
                "reports": phones("brown", ["brown-money", "brown-report", "brown-end"], lang),
            }
            jobs += [pool.submit(draw, browser, lang, name, m) for name, m in made.items()]
            # What Facebook, WhatsApp and LinkedIn show with a link: the owner puts it in the repo's settings
            jobs.append(pool.submit(draw, browser, lang, "social", hero(lang, 1280, 640), "png"))
        for job in jobs:
            job.result()
