"""Bakes the space elevator's item textures from GregTech's own item textures (recolors, no new art).

    python make_space_elevator_items.py <gtceu jar> <repo root>

- Planetary samples: GT's glass vial with its contents layer tinted the planet's stone color.
- Modules: GT's LuV conveyor module (freight) and LuV electric pump (space pump), shifted toward the module's color.

Needs Pillow. Outputs go to kubejs/assets/kubejs/textures/item/space_elevator/ and are committed.
"""
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageChops

OUT = "kubejs/assets/kubejs/textures/item/space_elevator"
TEX = "assets/gtceu/textures/item/"

# id -> stone color of the planet (Ad Astra's own block colors, sampled by eye from the stone textures)
SAMPLES = {
    "mars": 0xC2643A,
    "venus": 0xD8B354,
    "mercury": 0x8E7C70,
    "glacio": 0x9CD3EA,
}

# id -> (GT texture, tint)
MODULES = {
    "freight_module": ("luv_conveyor_module.png", 0xFFB347),
    "pump_module": ("luv_electric_pump.png", 0x6FE3FF),
}


def load(jar: zipfile.ZipFile, name: str) -> Image.Image:
    return Image.open(io.BytesIO(jar.read(TEX + name))).convert("RGBA")


def tint(img: Image.Image, rgb: int, keep: float = 0.0) -> Image.Image:
    """Multiplies the image by a color, keeping `keep` of the original so details survive."""
    color = Image.new("RGBA", img.size, ((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255))
    lit = img.convert("L").point(lambda p: min(255, int(p * 1.6))).convert("RGBA")
    out = ImageChops.multiply(lit, color)
    if keep > 0:
        out = Image.blend(out, img, keep)
    out.putalpha(img.getchannel("A"))
    return out


def main() -> None:
    jar = zipfile.ZipFile(sys.argv[1])
    out = Path(sys.argv[2]) / OUT
    out.mkdir(parents=True, exist_ok=True)
    base = load(jar, "glass_vial/base.png")
    contents = load(jar, "glass_vial/overlay.png")
    for planet, rgb in SAMPLES.items():
        # The overlay is the vial's contents (GT tints it with a fluid's color in game); draw it under the glass.
        img = Image.alpha_composite(tint(contents, rgb), base)
        img.save(out / f"sample_{planet}.png")
        print(f"sample_{planet}: #{rgb:06X}")
    for module, (texture, rgb) in MODULES.items():
        tint(load(jar, texture), rgb, keep=0.55).save(out / f"{module}.png")
        print(f"{module}: {texture} #{rgb:06X}")


if __name__ == "__main__":
    main()
