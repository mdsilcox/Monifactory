"""Bakes the textures for the resource systems' tier casings, one set per casing listed in casings.json.

Each casing takes a GT casing texture (its "style"), turns it to grayscale, lifts it, and multiplies it by the
casing's GregTech material color, the way GT colors its own frames and material blocks. The connected-texture
sheet gets the same treatment, so the casing connects like GT's own. Colors are baked into the PNGs (not tinted at
run time) because a multiblock's controller and hatches borrow the casing texture, and they can't be tinted.

    python make_casing_textures.py <gtceu jar> <repo root>

Needs Pillow. Add an entry to casings.json and rerun; the outputs are committed. Registering the block is
ForkRes.tierCasing() in kubejs/startup_scripts/fork_resources/_fork_resources.js.
"""
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageChops, ImageOps

# style -> GT texture (under assets/gtceu/textures/block/casings/)
STYLES = {
    "plated": "solid/machine_casing_stable_titanium",
    "robust": "solid/machine_casing_robust_tungstensteel",
    "sturdy": "solid/machine_casing_sturdy_hsse",
    "glass": "transparent/laminated_glass",
}
TARGET_MEAN = 200  # mean gray of opaque pixels before the color is applied, out of 255
OUT = "kubejs/assets/kubejs/textures/block/forkres/casing"


def gray_base(img: Image.Image) -> Image.Image:
    """Grayscale with the original alpha, contrast stretched and lifted so a tint keeps the material's own color."""
    rgba = img.convert("RGBA")
    alpha = rgba.getchannel("A")
    gray = ImageOps.autocontrast(rgba.convert("L"), cutoff=1)
    opaque = [p for p, a in zip(gray.tobytes(), alpha.tobytes()) if a > 0]
    mean = sum(opaque) / max(1, len(opaque))
    lift = TARGET_MEAN - mean
    gray = gray.point(lambda p: max(0, min(255, round(p * 0.75 + lift + mean * 0.25))))
    return Image.merge("RGBA", (gray, gray, gray, alpha))


def tint(base: Image.Image, rgb: int) -> Image.Image:
    r, g, b = (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF
    gray, _, _, alpha = base.split()
    return Image.merge("RGBA", (gray.point(lambda p: p * r // 255), gray.point(lambda p: p * g // 255),
                                gray.point(lambda p: p * b // 255), alpha))


def main(jar_path: str, repo: str) -> None:
    root = Path(repo)
    entries = json.loads((Path(__file__).parent / "casings.json").read_text())["casings"]
    out_dir = root / OUT
    out_dir.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(jar_path) as jar:
        for e in entries:
            cid, style, rgb = e["id"], e["style"], int(e["rgb"], 16)
            if style not in STYLES:
                sys.exit(f"{cid}: unknown style {style} (use one of {', '.join(STYLES)})")
            if e.get("animated"):
                # Opt-in: a material whose look is an animated texture (infinity) instead of a color. Each frame of
                # that texture (a repo path; its .mcmeta is copied) gets the casing's detail; no connected texture.
                detail = gray_base(Image.open(io.BytesIO(jar.read(
                    f"assets/gtceu/textures/block/casings/{STYLES[style]}.png")))).convert("L")
                detail = Image.merge("RGBA", [detail.point(lambda p: 110 + p * 6 // 10)] * 3 + [detail.point(lambda p: 255)])
                anim = Image.open(root / e["animated"]).convert("RGBA")
                w = anim.width
                frames = [ImageChops.multiply(anim.crop((0, i, w, i + w)), detail.resize((w, w))) for i in range(0, anim.height, w)]
                sheet = Image.new("RGBA", (w, w * len(frames)))
                for i, f in enumerate(frames):
                    sheet.paste(f, (0, i * w))
                sheet.save(out_dir / f"{cid}.png")
                (out_dir / f"{cid}_ctm.png").unlink(missing_ok=True)
                (out_dir / f"{cid}.png.mcmeta").write_text((root / (e["animated"] + ".mcmeta")).read_text(), newline="\n")
                print(f"{cid}: {style} over {e['animated']}, {e['material']}")
                continue
            for suffix in ("", "_ctm"):
                name = f"assets/gtceu/textures/block/casings/{STYLES[style]}{suffix}.png"
                tint(gray_base(Image.open(io.BytesIO(jar.read(name)))), rgb).save(out_dir / f"{cid}{suffix}.png")
            meta = {"ldlib": {"connection": f"kubejs:block/forkres/casing/{cid}_ctm"}}
            (out_dir / f"{cid}.png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n", newline="\n")
            print(f"{cid}: {style}, {e['material']} #{e['rgb']}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
