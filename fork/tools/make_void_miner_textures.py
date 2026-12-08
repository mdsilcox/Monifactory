"""Bakes the void drill head's item texture from GT's own drill head textures (lane E1, the void miner).

GT draws a material's drill head as two grayscale layers, each tinted: the head in the material's color and the
secondary layer (the bit's cutting edge) in its secondary color. This does the same once and saves the result:
a titanium head (GT titanium, #ED8EEA) with a diamond edge (GT diamond, #C8FFFF), the two things the drill head is
assembled from. Recolored GT art, not new art.

    python make_void_miner_textures.py <gtceu jar> <repo root>

Needs Pillow. The output is committed.
"""
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageChops

SET = "assets/gtceu/textures/item/material_sets/shiny/"
HEAD = ("tool_head_drill.png", 0xED8EEA)
EDGE = ("tool_head_drill_secondary.png", 0xC8FFFF)
OUT = "kubejs/assets/kubejs/textures/item/forkres/void_drill_head.png"


def tinted(jar, name, rgb):
    img = Image.open(io.BytesIO(jar.read(SET + name))).convert("RGBA")
    color = Image.new("RGBA", img.size, ((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255))
    out = ImageChops.multiply(img, color)
    out.putalpha(img.getchannel("A"))
    return out


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    with zipfile.ZipFile(sys.argv[1]) as jar:
        head = tinted(jar, *HEAD)
        edge = tinted(jar, *EDGE)
    head.alpha_composite(edge)
    out = Path(sys.argv[2]) / OUT
    out.parent.mkdir(parents=True, exist_ok=True)
    head.save(out)
    print(f"wrote {out}")


if __name__ == "__main__":
    main()
