"""Gera ícones Android (sXtream adaptativo + mipmaps), banner Fire Stick/TV (sXtream) e ícones Desktop (.ico/.png).

Fonte única das artes do app: tudo é renderizado aqui (gradiente + wordmark itálico),
sem depender de PNG/SVG externos. O texto 1:1 e o banner 16:9 usam a marca "sXtream".
"""

import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
FONT_PATH = r"C:\Windows\Fonts\ariblk.ttf"
RES_ROOT = ROOT / "apps" / "android" / "src" / "main" / "res"

# 160x90 dp em cada densidade, a tabela do Google para Android TV.
TV_SIZES = {"mdpi": (160, 90), "hdpi": (240, 135), "xhdpi": (320, 180), "xxhdpi": (480, 270), "xxxhdpi": (640, 360)}


def make_gradient(w: int, h: int) -> Image.Image:
    img = Image.new("RGBA", (w, h))
    px = img.load()
    c0, c1, c2 = (0x64, 0x72, 0x7D), (0x33, 0x3C, 0x44), (0x00, 0x00, 0x00)
    for y in range(h):
        t = y / max(1, h - 1)
        if t <= 0.30:
            u = t / 0.30
            col = tuple(int(c0[i] + (c1[i] - c0[i]) * u) for i in range(3))
        else:
            u = (t - 0.30) / 0.70
            col = tuple(int(c1[i] + (c2[i] - c1[i]) * u) for i in range(3))
        for x in range(w):
            px[x, y] = (*col, 255)
    return img


def char_widths(text: str, font: ImageFont.FreeTypeFont) -> list[int]:
    """Largura de cada caractere (uma medição por char)."""
    dummy = ImageDraw.Draw(Image.new("RGBA", (10, 10)))
    out = []
    for ch in text:
        bbox = dummy.textbbox((0, 0), ch, font=font)
        out.append(bbox[2] - bbox[0])
    return out


def render_skewed_text(w: int, h: int, text: str, font_size: int, tracking: int = -5) -> Image.Image:
    font = ImageFont.truetype(FONT_PATH, font_size)
    dummy = ImageDraw.Draw(Image.new("RGBA", (10, 10)))
    chars = list(text)
    widths = char_widths(text, font)
    total_w = sum(widths) + tracking * (len(chars) - 1)
    txt_img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw = ImageDraw.Draw(txt_img)
    x = (w - total_w) / 2.0
    full_bbox = dummy.textbbox((0, 0), text, font=font)
    y = (h - (full_bbox[3] - full_bbox[1])) / 2.0 - full_bbox[1]
    for ch, cw in zip(chars, widths):
        bbox = dummy.textbbox((0, 0), ch, font=font)
        draw.text((x - bbox[0], y), ch, font=font, fill=(255, 255, 255, 255))
        x += cw + tracking

    k = math.tan(math.radians(-14.0))
    cy = h / 2.0
    skewed = txt_img.transform(
        (w, h), Image.Transform.AFFINE, (1.0, -k, k * cy, 0.0, 1.0, 0.0), resample=Image.Resampling.BICUBIC
    )
    scale = h / 1024.0
    alpha = skewed.split()[3]

    def shadow(rgb, opacity, dy, blur):
        s = Image.new("RGBA", (w, h), (*rgb, 0))
        s.putalpha(alpha.point(lambda a: int(a * opacity)))
        shifted = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        shifted.paste(s, (0, int(round(dy * scale))))
        return shifted.filter(ImageFilter.GaussianBlur(radius=max(1.0, blur * scale)))

    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    layer = Image.alpha_composite(layer, shadow((0, 0, 0), 0.65, 22, 28))
    layer = Image.alpha_composite(layer, shadow((0x33, 0x3C, 0x44), 0.85, 9, 13))
    return Image.alpha_composite(layer, skewed)


def fit_font_size(text: str, target_w: float, tracking: int) -> int:
    """Tamanho de fonte para a largura do texto (com tracking) caber em target_w."""
    ref = 300
    font = ImageFont.truetype(FONT_PATH, ref)
    total = sum(char_widths(text, font)) + tracking * (len(text) - 1)
    return max(10, int(ref * target_w / total))


def make_round(img: Image.Image) -> Image.Image:
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).ellipse((0, 0, img.size[0] - 1, img.size[1] - 1), fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def main() -> None:
    bg_1_1 = make_gradient(1024, 1024)
    icon_1024 = Image.alpha_composite(
        bg_1_1, render_skewed_text(1024, 1024, "sXtream", fit_font_size("sXtream", 1024 * 0.74, -6), -6)
    )

    for density, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        # Em drawable, não em mipmap: no Fire OS 7 há relato de ícone em mipmap que não aparece na tela inicial.
        d = RES_ROOT / f"drawable-{density}"
        d.mkdir(parents=True, exist_ok=True)
        resized = icon_1024.resize((size, size), Image.Resampling.LANCZOS)
        resized.save(d / "ic_launcher.png")
        make_round(resized).save(d / "ic_launcher_round.png")

    nodpi = RES_ROOT / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    bg_1_1.resize((432, 432), Image.Resampling.LANCZOS).save(nodpi / "ic_launcher_bg.png")
    render_skewed_text(1024, 1024, "sXtream", fit_font_size("sXtream", 1024 * 0.58, -5), -5).resize(
        (432, 432), Image.Resampling.LANCZOS
    ).save(nodpi / "ic_launcher_fg.png")

    banner_1080 = Image.alpha_composite(make_gradient(1920, 1080), render_skewed_text(1920, 1080, "sXtream", 300, -6))
    # Ícone comum na TV: o Fire TV pode usá-lo no lugar do banner e cortar em quadrado. O nome inteiro fica dentro do
    # quadrado central, então serve largo ou cortado.
    tv_icon_1080 = Image.alpha_composite(make_gradient(1920, 1080), render_skewed_text(1920, 1080, "sXtream", 220, -5))
    for density, (w, h) in TV_SIZES.items():
        for folder, name, image in [("drawable", "banner", banner_1080), ("drawable-television", "ic_launcher", tv_icon_1080)]:
            bd = RES_ROOT / f"{folder}-{density}"
            bd.mkdir(parents=True, exist_ok=True)
            # Sem transparência: launcher de TV não pinta fundo atrás.
            image.resize((w, h), Image.Resampling.LANCZOS).convert("RGB").save(bd / f"{name}.png")

    pkg_dir = ROOT / "apps" / "desktop" / "packaging"
    res_dir = ROOT / "apps" / "desktop" / "src" / "main" / "resources"
    pkg_dir.mkdir(parents=True, exist_ok=True)
    res_dir.mkdir(parents=True, exist_ok=True)
    img256 = icon_1024.resize((256, 256), Image.Resampling.LANCZOS)
    img256.save(res_dir / "icon.png")
    img256.save(pkg_dir / "sxtream.png")
    img256.save(pkg_dir / "sxtream.ico", format="ICO", sizes=[(16, 16), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    print("Ícones sXtream (Android/Desktop) e banner sXtream (Fire Stick/TV) gerados com sucesso.")


if __name__ == "__main__":
    main()
