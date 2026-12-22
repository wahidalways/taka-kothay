"""Makes the app's fonts (docs/07-architecture.md section 5): python tools/fonts.py <folder with the two sources>

Compose picks one bundled font for a whole text, so each file here carries everything: Anek Bangla (its Latin is Anek
Latin's) with Noto Sans Bengali's digits, because Anek Bangla's own digits differ in width. Needs fonttools 4.69.
Sources, from github.com/google/fonts at ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9:
  AnekBangla.ttf       ofl/anekbangla/AnekBangla[wdth,wght].ttf
  NotoSansBengali.ttf  ofl/notosansbengali/NotoSansBengali[wdth,wght].ttf
"""
import sys
import tempfile
from pathlib import Path

from fontTools import subset
from fontTools.merge import Merger
from fontTools.ttLib import TTFont
from fontTools.ttLib.scaleUpem import scale_upem
from fontTools.varLib.instancer import instantiateVariableFont

OUT = Path(__file__).parent.parent / "app/src/main/res/font"
DIGITS = set(range(0x9E6, 0x9F0))
# English and Western European letters, the punctuation the app writes, Bangla, the dari and the joiners
ANEK = (set(range(0x20, 0x7F)) | set(range(0xA0, 0x100)) | set(map(ord, "–—‘’“”•…−→⋮")) | set(range(0x980, 0xA00)) | {0x964, 0x965, 0x200C, 0x200D}) - DIGITS
# name: width, weight. Narrow is the mockups' "rd", for big readings
STYLES = {"anek_regular": (100, 400), "anek_medium": (100, 500), "anek_narrow": (75, 500)}


def cut(source: Path, width: int, weight: int, chars: set[int]) -> TTFont:
    font = instantiateVariableFont(TTFont(source), {"wdth": width, "wght": weight})
    options = subset.Options(layout_features=["*"], hinting=False, notdef_outline=True)
    cutter = subset.Subsetter(options)
    cutter.populate(unicodes=chars)
    cutter.subset(font)
    return font


def check(font: TTFont, name: str) -> None:
    cmap = font.getBestCmap()
    widths = {font["hmtx"][cmap[c]][0] for c in DIGITS}
    assert len(widths) == 1, f"{name}: Bangla digits have widths {widths}"
    lost = [chr(c) for c in range(0x20, 0x7F) if c not in cmap] + [c for c in "৳কঁং্ািয়।" if ord(c) not in cmap]
    assert not lost, f"{name}: missing {lost}"
    tags = {f.FeatureTag for f in font["GSUB"].table.FeatureList.FeatureRecord}
    assert {"tnum", "akhn", "half", "pres"} <= tags, f"{name}: lost letter joining or even digits, has {tags}"


def main(sources: Path) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for name, (width, weight) in STYLES.items():
        anek = cut(sources / "AnekBangla.ttf", width, weight, ANEK)
        digits = cut(sources / "NotoSansBengali.ttf", width, weight, DIGITS)
        scale_upem(digits, anek["head"].unitsPerEm)
        with tempfile.TemporaryDirectory() as tmp:
            parts = [f"{tmp}/anek.ttf", f"{tmp}/digits.ttf"]
            for font, path in zip((anek, digits), parts):
                font.save(path)
            merged = Merger().merge(parts)
        # The line height is Anek's, whatever the digits' font says
        for table, fields in {"hhea": ("ascent", "descent", "lineGap"), "OS/2": ("sTypoAscender", "sTypoDescender", "sTypoLineGap", "usWinAscent", "usWinDescent")}.items():
            for field in fields:
                setattr(merged[table], field, getattr(anek[table], field))
        check(merged, name)
        merged.save(OUT / f"{name}.ttf")
        print(name, (OUT / f"{name}.ttf").stat().st_size, "bytes")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
