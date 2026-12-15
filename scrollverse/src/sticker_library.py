"""WrappiZ: Lost in the Scrollverse — Reusable Comic Book & Die-Cut Sticker Library.

Generates 40+ crisp, uniformly outlined (#171717), white-bordered die-cut RGBA stickers,
9 fictional illustrated Reel cards, 3 distinct Wrapped cards, torn-paper strips,
halftone Ben-Day patterns, and distorted checkerboard comic textures.

Uses only original artwork + WrappiZ's bundled Bricolage Grotesque / Anton TTF fonts.
"""

from __future__ import annotations

import json
import math
import os
from typing import Callable

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

SRC_DIR = os.path.dirname(os.path.abspath(__file__))
ROOT_DIR = os.path.abspath(os.path.join(SRC_DIR, ".."))
REPO_ROOT = os.path.abspath(os.path.join(ROOT_DIR, ".."))
ASSETS_DIR = os.path.join(ROOT_DIR, "assets")
STICKERS_DIR = os.path.join(ASSETS_DIR, "stickers")
CARDS_DIR = os.path.join(ASSETS_DIR, "cards")
TEX_DIR = os.path.join(ASSETS_DIR, "textures")
FONT_DIR = os.path.join(REPO_ROOT, "android", "app", "src", "main", "res", "font")

# Approved Comic Book × Sticker Universe Colour Palette
C_PURPLE = (113, 56, 232, 255)   # #7138E8
C_CORAL = (255, 98, 62, 255)     # #FF623E
C_YELLOW = (255, 230, 109, 255)  # #FFE66D
C_PINK = (255, 79, 154, 255)     # #FF4F9A
C_BLUE = (66, 99, 255, 255)      # #4263FF
C_CREAM = (255, 248, 243, 255)   # #FFF8F3
C_WHITE = (255, 255, 255, 255)
C_INK = (23, 23, 23, 255)        # #171717

_FONT_MAP = {
    "extrabold": "bricolage_grotesque_extrabold.ttf",
    "bold": "bricolage_grotesque_bold.ttf",
    "semibold": "bricolage_grotesque_semibold.ttf",
    "medium": "bricolage_grotesque_medium.ttf",
    "regular": "bricolage_grotesque_regular.ttf",
    "comic": "anton_regular.ttf",
}


def font(weight: str, size: int) -> ImageFont.FreeTypeFont:
    path = os.path.join(FONT_DIR, _FONT_MAP.get(weight, "bricolage_grotesque_bold.ttf"))
    if os.path.exists(path):
        return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def _dilate_alpha(alpha: Image.Image, radius_px: int) -> Image.Image:
    """Smooth circular dilation of an L-mode alpha mask using stacked 3x3/5x5 filters."""
    cur = alpha
    rem = max(0, int(radius_px))
    while rem >= 3:
        cur = cur.filter(ImageFilter.MaxFilter(7))
        rem -= 3
    while rem >= 1:
        cur = cur.filter(ImageFilter.MaxFilter(3))
        rem -= 1
    return cur


def make_diecut_sticker(
    size: tuple[int, int],
    draw_fn: Callable[[Image.Image, ImageDraw.ImageDraw], None],
    ink_outer: int = 5,
    white_border: int = 15,
    shadow_offset: tuple[int, int] = (7, 9),
) -> Image.Image:
    """Render arbitrary vector content, then wrap it in a comic ink outline + white die-cut sticker edge."""
    w, h = size
    fg = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    dr = ImageDraw.Draw(fg)
    draw_fn(fg, dr)

    alpha = fg.split()[3]
    ink_mask = _dilate_alpha(alpha, ink_outer)
    border_mask = _dilate_alpha(ink_mask, white_border)
    outer_edge_mask = _dilate_alpha(border_mask, 3)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    # 1. Crisp hard comic drop shadow
    if shadow_offset != (0, 0):
        sh_mask = ImageChops.offset(outer_edge_mask, shadow_offset[0], shadow_offset[1])
        sh = Image.new("RGBA", (w, h), (23, 23, 23, 180))
        out.paste(sh, (0, 0), sh_mask)

    # 2. Subtle outer dark contour around die-cut sticker so it pops against cream pages too
    edge_col = Image.new("RGBA", (w, h), (23, 23, 23, 230))
    out.paste(edge_col, (0, 0), outer_edge_mask)

    # 3. Clean white/cream die-cut sticker peel border
    white_col = Image.new("RGBA", (w, h), (255, 253, 250, 255))
    out.paste(white_col, (0, 0), border_mask)

    # 4. Expressive inner ink contour + cel-shaded artwork
    ink_col = Image.new("RGBA", (w, h), C_INK)
    out.paste(ink_col, (0, 0), ink_mask)
    out.alpha_composite(fg)
    return out


def draw_halftone_overlay(im: Image.Image, color: tuple[int, int, int, int], spacing: int = 16, max_r: float = 4.2, vertical_fade: bool = True) -> None:
    """Paint Spider-Verse / comic Ben-Day dot halftone texture directly over an image."""
    w, h = im.size
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for row, y in enumerate(range(spacing // 2, h, spacing)):
        fade = (y / float(max(1, h))) if vertical_fade else 0.72
        r = max_r * (0.25 + 0.75 * fade)
        if r < 0.8:
            continue
        x_off = (spacing // 2) if (row % 2 == 1) else 0
        for x in range(x_off, w, spacing):
            d.ellipse((x - r, y - r, x + r, y + r), fill=color)
    im.alpha_composite(layer)


def draw_folded_w_emblem(canvas: Image.Image, cx: int, cy: int, size_px: int, outline_ink: bool = True) -> None:
    """Draw WrappiZ's approved origami folded-W mark with optional comic ink outline."""
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    s = size_px / 96.0
    polys = [
        ([(cx - 42 * s, cy - 30 * s), (cx - 26 * s, cy - 30 * s), (cx - 8 * s, cy + 28 * s), (cx - 24 * s, cy + 28 * s)], (113, 56, 232, 255)),
        ([(cx - 24 * s, cy + 28 * s), (cx - 8 * s, cy + 28 * s), (cx + 9 * s, cy - 12 * s), (cx - 5 * s, cy - 18 * s)], (188, 62, 224, 255)),
        ([(cx - 5 * s, cy - 18 * s), (cx + 9 * s, cy - 12 * s), (cx + 24 * s, cy + 28 * s), (cx + 8 * s, cy + 28 * s)], (255, 79, 154, 255)),
        ([(cx + 8 * s, cy + 28 * s), (cx + 24 * s, cy + 28 * s), (cx + 42 * s, cy - 30 * s), (cx + 26 * s, cy - 30 * s)], (255, 98, 62, 255)),
    ]
    w_line = max(2, int(round(3.5 * s))) if outline_ink else 0
    for pts, col in polys:
        d.polygon(pts, fill=col, outline=C_INK if outline_ink else None, width=w_line)
    # Valley fold shading
    d.polygon([(cx - 24 * s, cy + 28 * s), (cx - 8 * s, cy + 28 * s), (cx - 12 * s, cy + 12 * s)], fill=(65, 22, 130, 175))
    d.polygon([(cx - 5 * s, cy - 18 * s), (cx + 9 * s, cy - 12 * s), (cx + 2 * s, cy - 2 * s)], fill=(155, 20, 82, 165))
    d.polygon([(cx + 8 * s, cy + 28 * s), (cx + 24 * s, cy + 28 * s), (cx + 20 * s, cy + 12 * s)], fill=(195, 48, 32, 170))
    canvas.alpha_composite(layer)


def _outlined_round_rect(d: ImageDraw.ImageDraw, xy, radius: int, fill, outline=C_INK, width: int = 8):
    d.rounded_rectangle(xy, radius=radius, fill=fill, outline=outline, width=width)


def _build_all_stickers() -> dict[str, str]:
    os.makedirs(STICKERS_DIR, exist_ok=True)
    registry: dict[str, str] = {}

    def save_stk(name: str, fn: Callable[[Image.Image, ImageDraw.ImageDraw], None], size=(420, 420)) -> str:
        img = make_diecut_sticker(size, fn)
        path = os.path.join(STICKERS_DIR, f"{name}.png")
        img.save(path)
        registry[name] = path
        return path

    # 1. Hand-drawn Smartphone Portal
    def _phone(im, d):
        _outlined_round_rect(d, (112, 48, 308, 372), 34, (36, 32, 48, 255), width=10)
        _outlined_round_rect(d, (130, 74, 290, 344), 22, C_PURPLE, width=7)
        d.polygon([(134, 180), (286, 95), (286, 225), (134, 305)], fill=C_PINK)
        d.ellipse((175, 162, 245, 232), fill=C_CORAL, outline=C_INK, width=6)
        d.polygon([(198, 180), (232, 197), (198, 214)], fill=C_CREAM, outline=C_INK, width=4)
        d.rounded_rectangle((184, 56, 236, 65), radius=4, fill=C_INK)
    save_stk("stk_smartphone", _phone)

    # 2. Clock Day (Cartoon Analog Clock)
    def _clock_day(im, d):
        d.ellipse((78, 84, 342, 348), fill=C_CORAL, outline=C_INK, width=10)
        d.ellipse((104, 110, 316, 322), fill=C_CREAM, outline=C_INK, width=7)
        for a in range(0, 360, 30):
            rad = math.radians(a)
            d.ellipse((210 + 82 * math.cos(rad) - 5, 216 + 82 * math.sin(rad) - 5, 210 + 82 * math.cos(rad) + 5, 216 + 82 * math.sin(rad) + 5), fill=C_INK)
        d.line([(210, 216), (210, 148)], fill=C_INK, width=12)
        d.line([(210, 216), (274, 200)], fill=C_PURPLE, width=10)
        d.ellipse((196, 202, 224, 230), fill=C_YELLOW, outline=C_INK, width=5)
    save_stk("stk_clock_day", _clock_day)

    # 3. Alarm Clock 2:00 AM
    def _alarm(im, d):
        d.pieslice((72, 68, 174, 164), 130, 320, fill=C_YELLOW, outline=C_INK, width=9)
        d.pieslice((246, 68, 348, 164), 220, 50, fill=C_YELLOW, outline=C_INK, width=9)
        d.ellipse((86, 102, 334, 350), fill=C_PINK, outline=C_INK, width=10)
        d.ellipse((110, 126, 310, 326), fill=C_CREAM, outline=C_INK, width=7)
        d.line([(125, 332), (102, 368)], fill=C_INK, width=14)
        d.line([(295, 332), (318, 368)], fill=C_INK, width=14)
        d.text((210, 226), "2:00", font=font("extrabold", 58), fill=C_INK, anchor="mm")
        d.text((210, 272), "AM", font=font("extrabold", 30), fill=C_CORAL, anchor="mm")
    save_stk("stk_alarm_clock", _alarm)

    # 4. Calendar Sticker
    def _calendar(im, d):
        _outlined_round_rect(d, (82, 86, 338, 342), 26, C_CREAM, width=10)
        d.rounded_rectangle((82, 86, 338, 168), radius=24, fill=C_CORAL, outline=C_INK, width=10)
        for rx in (140, 210, 280):
            _outlined_round_rect(d, (rx - 12, 56, rx + 12, 114), 10, C_YELLOW, width=7)
        d.text((210, 255), "24", font=font("extrabold", 104), fill=C_INK, anchor="mm")
        d.text((210, 128), "REELS DAY", font=font("extrabold", 24), fill=C_CREAM, anchor="mm")
    save_stk("stk_calendar_page", _calendar)

    # 5. Late-Night Coffee Cup
    def _coffee(im, d):
        d.arc((258, 182, 344, 282), 260, 100, fill=C_INK, width=22)
        d.arc((262, 186, 338, 276), 260, 100, fill=C_YELLOW, width=10)
        _outlined_round_rect(d, (96, 152, 284, 346), 34, C_YELLOW, width=10)
        d.ellipse((96, 134, 284, 178), fill=(116, 62, 36, 255), outline=C_INK, width=8)
        for sx in (152, 190, 228):
            d.arc((sx - 16, 56, sx + 16, 128), 110, 260, fill=C_CORAL, width=10)
    save_stk("stk_coffee_cup", _coffee)

    # 6. Night Crescent Moon
    def _moon(im, d):
        d.ellipse((80, 74, 340, 334), fill=C_YELLOW, outline=C_INK, width=10)
        d.ellipse((158, 54, 386, 282), fill=(0, 0, 0, 0))
        mask = Image.new("RGBA", im.size, (0, 0, 0, 0))
        md = ImageDraw.Draw(mask)
        md.ellipse((78, 74, 332, 328), fill=C_YELLOW, outline=C_INK, width=10)
        cut = Image.new("RGBA", im.size, (0, 0, 0, 0))
        cd = ImageDraw.Draw(cut)
        cd.ellipse((165, 58, 370, 264), fill=(255, 255, 255, 255))
        ma = ImageChops.subtract(mask.split()[3], cut.split()[3])
        im.paste(C_YELLOW, (0, 0), ma)
        # Redraw inner crescent edge cleanly
        d.arc((165, 58, 370, 264), 100, 255, fill=C_INK, width=9)
        d.arc((78, 74, 332, 328), 35, 315, fill=C_INK, width=9)
        d.ellipse((128, 178, 146, 196), fill=C_INK)
        d.arc((122, 206, 154, 228), 10, 170, fill=C_INK, width=6)
    save_stk("stk_crescent_moon", _moon)

    # 7. Comedy Laughing Emoji Sticker
    def _comedy(im, d):
        d.ellipse((76, 76, 344, 344), fill=C_YELLOW, outline=C_INK, width=10)
        d.arc((124, 146, 186, 192), 185, 355, fill=C_INK, width=11)
        d.arc((234, 146, 296, 192), 185, 355, fill=C_INK, width=11)
        d.chord((122, 198, 298, 310), 0, 180, fill=C_INK)
        d.chord((164, 256, 256, 304), 0, 180, fill=C_PINK)
        d.ellipse((74, 192, 114, 232), fill=C_BLUE, outline=C_INK, width=6)
        d.ellipse((306, 192, 346, 232), fill=C_BLUE, outline=C_INK, width=6)
    save_stk("stk_comedy_emoji", _comedy)

    # 8. Gaming Controller Sticker
    def _controller(im, d):
        d.polygon([(80, 190), (144, 140), (164, 298), (74, 322)], fill=C_BLUE, outline=C_INK, width=10)
        d.polygon([(340, 190), (276, 140), (256, 298), (346, 322)], fill=C_BLUE, outline=C_INK, width=10)
        _outlined_round_rect(d, (88, 134, 332, 266), 58, C_BLUE, width=10)
        d.rectangle((124, 188, 176, 208), fill=C_YELLOW, outline=C_INK, width=4)
        d.rectangle((140, 172, 160, 224), fill=C_YELLOW, outline=C_INK, width=4)
        d.ellipse((248, 168, 274, 194), fill=C_PINK, outline=C_INK, width=5)
        d.ellipse((276, 196, 302, 222), fill=C_CORAL, outline=C_INK, width=5)
        d.ellipse((226, 196, 252, 222), fill=C_YELLOW, outline=C_INK, width=5)
    save_stk("stk_controller", _controller)

    # 9. Fitness Dumbbell Sticker
    def _dumbbell(im, d):
        _outlined_round_rect(d, (118, 190, 302, 230), 10, C_CREAM, width=9)
        _outlined_round_rect(d, (64, 124, 118, 296), 20, C_CORAL, width=10)
        _outlined_round_rect(d, (110, 142, 152, 278), 16, C_PURPLE, width=9)
        _outlined_round_rect(d, (302, 124, 356, 296), 20, C_CORAL, width=10)
        _outlined_round_rect(d, (268, 142, 310, 278), 16, C_PURPLE, width=9)
    save_stk("stk_dumbbell", _dumbbell)

    # 10. Technology Microchip Sticker
    def _chip(im, d):
        for p in (130, 178, 242, 290):
            d.rectangle((p - 8, 66, p + 8, 354), fill=C_YELLOW, outline=C_INK, width=6)
            d.rectangle((66, p - 8, 354, p + 8), fill=C_YELLOW, outline=C_INK, width=6)
        _outlined_round_rect(d, (104, 104, 316, 316), 28, C_PURPLE, width=10)
        _outlined_round_rect(d, (144, 144, 276, 276), 18, C_BLUE, width=7)
        d.text((210, 210), "</>", font=font("extrabold", 52), fill=C_CREAM, anchor="mm")
    save_stk("stk_chip", _chip)

    # 11. Pizza Slice Sticker
    def _pizza(im, d):
        d.polygon([(210, 62), (76, 316), (344, 316)], fill=C_YELLOW, outline=C_INK, width=10)
        _outlined_round_rect(d, (66, 294, 354, 344), 22, C_CORAL, width=10)
        for px, py, r in [(178, 212, 22), (242, 246, 20), (208, 152, 16), (146, 268, 16)]:
            d.ellipse((px - r, py - r, px + r, py + r), fill=C_CORAL, outline=C_INK, width=6)
    save_stk("stk_pizza", _pizza)

    # 12. Travel Aeroplane Sticker
    def _plane(im, d):
        d.polygon([(195, 168), (82, 86), (144, 86), (255, 168)], fill=C_PINK, outline=C_INK, width=8)
        d.polygon([(195, 248), (82, 332), (144, 332), (255, 248)], fill=C_PINK, outline=C_INK, width=8)
        _outlined_round_rect(d, (72, 176, 346, 244), 34, C_CREAM, width=10)
        d.polygon([(84, 178), (62, 128), (118, 178)], fill=C_CORAL, outline=C_INK, width=8)
        for wx in (176, 220, 264):
            d.ellipse((wx - 11, 198, wx + 11, 220), fill=C_BLUE, outline=C_INK, width=5)
    save_stk("stk_aeroplane", _plane)

    # 13. Music Headphones Sticker
    def _headphones(im, d):
        d.arc((90, 74, 330, 314), 180, 360, fill=C_INK, width=32)
        d.arc((98, 82, 322, 306), 180, 360, fill=C_PINK, width=16)
        _outlined_round_rect(d, (68, 186, 132, 322), 28, C_PURPLE, width=10)
        _outlined_round_rect(d, (288, 186, 352, 322), 28, C_PURPLE, width=10)
        _outlined_round_rect(d, (112, 200, 148, 308), 14, C_YELLOW, width=7)
        _outlined_round_rect(d, (272, 200, 308, 308), 14, C_YELLOW, width=7)
    save_stk("stk_headphones", _headphones)

    # 14. Fashion Sneaker Sticker
    def _sneaker(im, d):
        d.polygon([(70, 262), (118, 120), (192, 138), (275, 208), (350, 232), (344, 278), (70, 278)], fill=C_CORAL, outline=C_INK, width=10)
        _outlined_round_rect(d, (62, 268, 358, 318), 16, C_CREAM, width=10)
        d.rectangle((66, 302, 354, 318), fill=C_PURPLE, outline=C_INK, width=5)
        for lx, ly in [(196, 168), (222, 184), (246, 200)]:
            d.line([(lx, ly), (lx + 18, ly - 16)], fill=C_YELLOW, width=9)
    save_stk("stk_sneaker", _sneaker)

    # 15. Playful Cat Sticker (Animals)
    def _cat(im, d):
        d.polygon([(104, 152), (124, 66), (184, 126)], fill=C_CORAL, outline=C_INK, width=9)
        d.polygon([(316, 152), (296, 66), (236, 126)], fill=C_CORAL, outline=C_INK, width=9)
        d.ellipse((96, 118, 324, 330), fill=C_CREAM, outline=C_INK, width=10)
        d.ellipse((152, 184, 178, 214), fill=C_INK)
        d.ellipse((242, 184, 268, 214), fill=C_INK)
        d.polygon([(200, 224), (220, 224), (210, 240)], fill=C_PINK, outline=C_INK, width=4)
        for wy in (218, 238):
            d.line([(68, wy), (132, wy + 4)], fill=C_INK, width=6)
            d.line([(288, wy + 4), (352, wy)], fill=C_INK, width=6)
    save_stk("stk_cat", _cat)

    # 16. Mini Chart Bars Sticker
    def _charts(im, d):
        _outlined_round_rect(d, (68, 78, 352, 342), 28, C_CREAM, width=10)
        for idx, (col, h_px) in enumerate([(C_CORAL, 176), (C_BLUE, 124), (C_YELLOW, 102), (C_PINK, 78)]):
            bx0 = 96 + idx * 60
            _outlined_round_rect(d, (bx0, 304 - h_px, bx0 + 44, 308), 10, col, width=7)
    save_stk("stk_chart_bars", _charts)

    # 17. Official Folded-W Sticker
    def _folded_w(im, d):
        draw_folded_w_emblem(im, 210, 210, 270, outline_ink=True)
    save_stk("stk_folded_w", _folded_w)

    # 18. Pop-Art Heart Sticker
    def _heart(im, d):
        d.ellipse((86, 102, 220, 236), fill=C_PINK)
        d.ellipse((200, 102, 334, 236), fill=C_PINK)
        d.polygon([(95, 198), (325, 198), (210, 342)], fill=C_PINK)
        # Bold outline silhouette around heart
        d.arc((86, 102, 220, 236), 140, 355, fill=C_INK, width=10)
        d.arc((200, 102, 334, 236), 185, 40, fill=C_INK, width=10)
        d.line([(98, 204), (210, 342), (322, 204)], fill=C_INK, width=10)
        d.arc((114, 126, 166, 178), 190, 260, fill=C_CREAM, width=9)
    save_stk("stk_heart", _heart)

    # 19. Coral Play Button Sticker
    def _play(im, d):
        _outlined_round_rect(d, (74, 96, 346, 324), 54, C_CORAL, width=10)
        d.polygon([(164, 148), (274, 210), (164, 272)], fill=C_CREAM, outline=C_INK, width=9)
    save_stk("stk_play_btn", _play)

    # 20. Notification Bell Sticker
    def _notif(im, d):
        d.arc((116, 86, 304, 280), 180, 360, fill=C_INK, width=10)
        d.chord((116, 86, 304, 280), 180, 360, fill=C_YELLOW, outline=C_INK, width=10)
        _outlined_round_rect(d, (92, 240, 328, 286), 18, C_YELLOW, width=10)
        d.ellipse((182, 282, 238, 334), fill=C_INK)
        d.ellipse((254, 74, 336, 156), fill=C_CORAL, outline=C_INK, width=8)
        d.text((295, 115), "9+", font=font("extrabold", 34), fill=C_CREAM, anchor="mm")
    save_stk("stk_notif_bell", _notif)

    # 21-27. Comic Speech Bubbles, Starburst SFX, Lightning, Star, Arrow, Confetti
    def _bubble_factory(text_lines: list[str], fill_col, txt_col):
        def _fn(im, d):
            _outlined_round_rect(d, (34, 58, 486, 224), 40, fill_col, width=10)
            d.polygon([(140, 220), (112, 278), (206, 220)], fill=fill_col, outline=C_INK, width=9)
            d.line([(136, 220), (204, 220)], fill=fill_col, width=14)
            if len(text_lines) == 1:
                d.text((260, 141), text_lines[0], font=font("extrabold", 38), fill=txt_col, anchor="mm")
            else:
                d.text((260, 114), text_lines[0], font=font("extrabold", 33), fill=txt_col, anchor="mm")
                d.text((260, 166), text_lines[1], font=font("extrabold", 33), fill=txt_col, anchor="mm")
        return _fn

    save_stk("stk_speech_just_one_more", _bubble_factory(["JUST ONE", "MORE REEL..."], C_CREAM, C_INK), size=(520, 310))
    save_stk("stk_speech_what_time", _bubble_factory(["WAIT... WHAT", "TIME IS IT?"], C_YELLOW, C_INK), size=(520, 310))

    def _sfx_factory(label: str, burst_col, txt_col):
        def _fn(im, d):
            pts = []
            cx, cy = 230, 155
            for i in range(18):
                ang = 2 * math.pi * i / 18.0
                r = 148 if i % 2 == 0 else 98
                pts.append((cx + r * 1.32 * math.cos(ang), cy + r * 0.78 * math.sin(ang)))
            d.polygon(pts, fill=burst_col, outline=C_INK, width=10)
            d.text((cx, cy + 4), label, font=font("comic", 72), fill=txt_col, anchor="mm", stroke_width=5, stroke_fill=C_INK)
        return _fn

    save_stk("stk_sfx_buzz", _sfx_factory("BUZZ!", C_YELLOW, C_PINK), size=(460, 310))
    save_stk("stk_sfx_swipe", _sfx_factory("SWIPE!", C_CORAL, C_CREAM), size=(460, 310))
    save_stk("stk_sfx_whoosh", _sfx_factory("WHOOSH!", C_BLUE, C_YELLOW), size=(460, 310))
    save_stk("stk_sfx_boom", _sfx_factory("BOOM!", C_PINK, C_YELLOW), size=(460, 310))

    def _bolt(im, d):
        pts = [(236, 54), (118, 218), (196, 218), (168, 366), (302, 184), (222, 184)]
        d.polygon(pts, fill=C_YELLOW, outline=C_INK, width=10)
    save_stk("stk_lightning", _bolt)

    def _star(im, d):
        pts = []
        for i in range(10):
            ang = math.radians(-90 + i * 36)
            r = 142 if i % 2 == 0 else 66
            pts.append((210 + r * math.cos(ang), 210 + r * math.sin(ang)))
        d.polygon(pts, fill=C_YELLOW, outline=C_INK, width=10)
    save_stk("stk_star", _star)

    def _arrow(im, d):
        pts = [(86, 174), (226, 174), (226, 114), (344, 210), (226, 306), (226, 246), (86, 246)]
        d.polygon(pts, fill=C_CORAL, outline=C_INK, width=10)
    save_stk("stk_arrow", _arrow)

    def _confetti(im, d):
        pieces = [
            ([(86, 120), (144, 86), (162, 134), (104, 168)], C_CORAL),
            ([(256, 78), (326, 108), (308, 164), (238, 134)], C_PURPLE),
            ([(118, 258), (178, 242), (196, 304), (136, 320)], C_YELLOW),
            ([(258, 244), (334, 266), (316, 322), (240, 300)], C_PINK),
        ]
        for pts, col in pieces:
            d.polygon(pts, fill=col, outline=C_INK, width=8)
        d.ellipse((194, 174, 236, 216), fill=C_BLUE, outline=C_INK, width=7)
    save_stk("stk_confetti", _confetti)

    # --- 9 Fictional Comic Illustrated Reel Cards (512x860 RGBA, NO Instagram UI copying) ---
    os.makedirs(CARDS_DIR, exist_ok=True)
    reel_specs = [
        ("card_comedy", "COMEDY", "Try Not To Laugh", C_YELLOW, C_PINK, "stk_comedy_emoji"),
        ("card_gaming", "GAMING", "Boss Fight Speedrun", C_BLUE, C_YELLOW, "stk_controller"),
        ("card_fitness", "FITNESS", "6AM Heavy Set", C_CORAL, C_CREAM, "stk_dumbbell"),
        ("card_tech", "TECH", "AI Chips In 30s", C_PURPLE, C_YELLOW, "stk_chip"),
        ("card_travel", "TRAVEL", "Golden Coast Hop", C_CREAM, C_CORAL, "stk_aeroplane"),
        ("card_food", "FOOD", "Extra Cheese Pull", C_CORAL, C_YELLOW, "stk_pizza"),
        ("card_animals", "ANIMALS", "Skateboard Cat", C_PINK, C_CREAM, "stk_cat"),
        ("card_music", "MUSIC", "Midnight Vinyl Mix", C_PURPLE, C_PINK, "stk_headphones"),
        ("card_fashion", "FASHION", "Sneaker Drop Fit", C_BLUE, C_CORAL, "stk_sneaker"),
    ]
    for cid, tag, headline, bg_col, acc_col, stk_key in reel_specs:
        w, h = 512, 860
        im = Image.new("RGBA", (w, h), bg_col)
        d = ImageDraw.Draw(im)
        # Diagonal comic halftone band
        draw_halftone_overlay(im, (23, 23, 23, 38), spacing=18, max_r=4.6, vertical_fade=True)
        # Bold comic speed burst behind focal sticker
        cx, cy = w // 2, 375
        for ray in range(12):
            a0 = math.radians(ray * 30 - 6)
            a1 = math.radians(ray * 30 + 6)
            d.polygon([(cx, cy), (cx + 420 * math.cos(a0), cy + 420 * math.sin(a0)), (cx + 420 * math.cos(a1), cy + 420 * math.sin(a1))], fill=acc_col)
        # Outer thick comic ink frame + white inner rim
        d.rounded_rectangle((12, 12, w - 12, h - 12), radius=42, outline=C_INK, width=14)
        d.rounded_rectangle((28, 28, w - 28, h - 28), radius=30, outline=C_CREAM, width=5)

        # Paste crisp centered die-cut category sticker!
        stk = Image.open(registry[stk_key]).convert("RGBA").resize((320, 320), Image.Resampling.LANCZOS)
        im.alpha_composite(stk, (cx - 160, cy - 160))

        # Top pill tag & bottom comic caption bar
        _outlined_round_rect(d, (46, 52, 224, 108), 24, C_INK, outline=C_CREAM, width=4)
        d.text((135, 80), tag, font=font("extrabold", 24), fill=C_YELLOW, anchor="mm")
        _outlined_round_rect(d, (42, h - 166, w - 42, h - 46), 24, C_CREAM, outline=C_INK, width=8)
        d.text((68, h - 122), headline, font=font("extrabold", 30), fill=C_INK)
        d.text((68, h - 78), "FICTIONAL SCROLLVERSE REEL", font=font("bold", 16), fill=C_PURPLE)

        cpath = os.path.join(CARDS_DIR, f"{cid}.png")
        im.save(cpath)
        registry[cid] = cpath

    # --- 3 Distinct Wrapped Example Cards (Weekly / Monthly / Yearly) ---
    wrap_specs = [
        ("wrap_weekly", "WEEKLY WRAPPED", "312 Reels", "2h 06m est.", "Top: Comedy", C_YELLOW, C_PURPLE, C_CORAL, ("stk_comedy_emoji", "stk_star")),
        ("wrap_monthly", "MONTHLY WRAPPED", "1,247 Reels", "8h 24m est.", "Comedy · Peak 11 PM", C_CREAM, C_CORAL, C_PINK, ("stk_alarm_clock", "stk_confetti")),
        ("wrap_yearly", "YEARLY WRAPPED", "14,820 Reels", "98h est.", "Scroll DNA Era", C_PURPLE, C_YELLOW, C_BLUE, ("stk_folded_w", "stk_lightning")),
    ]
    for wid, wtitle, metric, sub1, sub2, wbg, wacc, wbar, (badge_a, badge_b) in wrap_specs:
        w, h = 560, 880
        im = Image.new("RGBA", (w, h), wbg)
        d = ImageDraw.Draw(im)
        draw_halftone_overlay(im, (23, 23, 23, 35), spacing=18, max_r=4.2)
        d.rounded_rectangle((14, 14, w - 14, h - 14), radius=42, outline=C_INK, width=14)
        ink_text = C_CREAM if wbg == C_PURPLE else C_INK
        d.text((48, 62), "wrappiZ.  EXAMPLE DATA", font=font("extrabold", 22), fill=wacc)
        d.text((48, 108), wtitle, font=font("extrabold", 34), fill=ink_text)
        d.text((48, 224), metric, font=font("extrabold", 76), fill=ink_text)
        d.text((48, 316), sub1, font=font("bold", 32), fill=wacc)
        # Mini rising bar graph
        for bi, bh in enumerate((90, 148, 118, 210, 158, 184)):
            bx0 = 54 + bi * 78
            _outlined_round_rect(d, (bx0, 620 - bh, bx0 + 54, 624), 12, wacc if bi == 3 else wbar, width=6)
        _outlined_round_rect(d, (46, 668, w - 46, 774), 24, C_CREAM, width=8)
        d.text((70, 721), sub2, font=font("extrabold", 28), fill=C_INK, anchor="lm")
        d.text((w // 2, 822), "ILLUSTRATIVE EXAMPLE · NO LIVE INFERENCE", font=font("bold", 14), fill=ink_text, anchor="mm")
        # Unique corner sticker composition per period
        sa = Image.open(registry[badge_a]).convert("RGBA").resize((132, 132), Image.Resampling.LANCZOS).rotate(-10, expand=True)
        sb = Image.open(registry[badge_b]).convert("RGBA").resize((112, 112), Image.Resampling.LANCZOS).rotate(14, expand=True)
        im.alpha_composite(sa, (w - 154, 24))
        im.alpha_composite(sb, (w - 134, 650))
        wpath = os.path.join(CARDS_DIR, f"{wid}.png")
        im.save(wpath)
        registry[wid] = wpath

    # --- Shared Comic Environment Textures (Checkerboard, Halftone, Torn Paper) ---
    os.makedirs(TEX_DIR, exist_ok=True)
    # Distorted purple/cream halftone checkerboard for Scrollverse Tunnel walls
    chk = Image.new("RGBA", (1024, 1024), C_CREAM)
    cd = ImageDraw.Draw(chk)
    tile = 128
    for r in range(8):
        for col in range(8):
            if (r + col) % 2 == 0:
                fill = C_PURPLE if ((r + col * 3) % 4 == 0) else (36, 24, 68, 255)
            else:
                fill = C_YELLOW if ((r * 2 + col) % 6 == 0) else C_CORAL
            cd.rectangle((col * tile, r * tile, (col + 1) * tile, (r + 1) * tile), fill=fill, outline=C_INK, width=6)
    draw_halftone_overlay(chk, (23, 23, 23, 52), spacing=20, max_r=4.8, vertical_fade=False)
    chk_path = os.path.join(TEX_DIR, "comic_tunnel_checker.png")
    chk.save(chk_path)
    registry["tex_comic_checker"] = chk_path

    # Cream/Yellow Halftone Comic Wall Backdrop
    hlf = Image.new("RGBA", (1024, 1024), C_CREAM)
    draw_halftone_overlay(hlf, (113, 56, 232, 48), spacing=22, max_r=5.2, vertical_fade=True)
    hlf_path = os.path.join(TEX_DIR, "comic_halftone_cream.png")
    hlf.save(hlf_path)
    registry["tex_comic_halftone"] = hlf_path

    # Manifest JSON for asset traceability
    manifest_path = os.path.join(ASSETS_DIR, "sticker_manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as fp:
        json.dump(registry, fp, indent=2)
    return registry


if __name__ == "__main__":
    out = _build_all_stickers()
    print(f"STICKER_LIBRARY_BUILT count={len(out)}")
