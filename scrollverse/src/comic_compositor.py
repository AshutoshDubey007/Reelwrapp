"""WrappiZ: Lost in the Scrollverse — Comic 2D Compositor, Style Board & Sticker Sheet Generator."""

from __future__ import annotations

import json
import math
import os
import sys

from PIL import Image, ImageChops, ImageDraw

SRC_DIR = os.path.dirname(os.path.abspath(__file__))
if SRC_DIR not in sys.path:
    sys.path.insert(0, SRC_DIR)

from sticker_library import (
    ASSETS_DIR,
    C_BLUE,
    C_CORAL,
    C_CREAM,
    C_INK,
    C_PINK,
    C_PURPLE,
    C_WHITE,
    C_YELLOW,
    draw_folded_w_emblem,
    draw_halftone_overlay,
    font,
)


def _load_manifest() -> dict[str, str]:
    with open(os.path.join(ASSETS_DIR, "sticker_manifest.json"), "r", encoding="utf-8") as fp:
        return json.load(fp)


def _comic_box(d: ImageDraw.ImageDraw, xy, radius: int, fill, shadow_off=(6, 7), ink_w: int = 5):
    x0, y0, x1, y1 = xy
    if shadow_off != (0, 0):
        sx, sy = shadow_off
        d.rounded_rectangle((x0 + sx, y0 + sy, x1 + sx, y1 + sy), radius=radius, fill=C_INK)
    d.rounded_rectangle(xy, radius=radius, fill=fill, outline=C_INK, width=ink_w)


def _comic_text(
    im: Image.Image,
    pos: tuple[int, int],
    txt: str,
    fnt,
    fill,
    stroke_col=C_INK,
    stroke_w: int = 4,
    anchor: str = "la",
    shadow_off: tuple[int, int] = (4, 5),
):
    d = ImageDraw.Draw(im)
    if shadow_off != (0, 0):
        d.text((pos[0] + shadow_off[0], pos[1] + shadow_off[1]), txt, font=fnt, fill=C_INK, anchor=anchor)
    d.text(pos, txt, font=fnt, fill=fill, stroke_width=stroke_w, stroke_fill=stroke_col, anchor=anchor)


def _apply_rgb_split(im: Image.Image, shift_px: int = 7) -> Image.Image:
    """Selective Spider-Verse RGB chromatic aberration flash on high-impact frames."""
    r, g, b, a = im.split()
    r2 = ImageChops.offset(r, shift_px, 0)
    b2 = ImageChops.offset(b, -shift_px, 0)
    return Image.merge("RGBA", (r2, g, b2, a))


def _draw_torn_paper_edges(im: Image.Image) -> None:
    """Crisp cream torn-paper jagged border edges at top & bottom corners for Spider-Verse comic punch."""
    w, h = im.size
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    top_pts = [(0, 0), (w, 0), (w, 26)]
    for i in range(14, -1, -1):
        px = int(w * i / 14.0)
        py = 14 + (16 if i % 2 == 0 else 4)
        top_pts.append((px, py))
    d.polygon(top_pts, fill=C_CREAM, outline=C_INK, width=4)

    bot_pts = [(0, h), (w, h), (w, h - 22)]
    for i in range(14, -1, -1):
        px = int(w * i / 14.0)
        py = h - (14 + (16 if i % 2 == 1 else 4))
        bot_pts.append((px, py))
    d.polygon(bot_pts, fill=C_CREAM, outline=C_INK, width=4)
    im.alpha_composite(layer)


def generate_style_board(out_path: str) -> None:
    manifest = _load_manifest()
    w, h = 1440, 1080
    im = Image.new("RGBA", (w, h), C_CREAM)
    draw_halftone_overlay(im, (113, 56, 232, 34), spacing=22, max_r=4.6, vertical_fade=True)
    d = ImageDraw.Draw(im)

    # Top comic banner
    _comic_box(d, (40, 32, w - 40, 134), 26, C_YELLOW, shadow_off=(7, 8), ink_w=6)
    draw_folded_w_emblem(im, 108, 83, 62, outline_ink=True)
    d.text((168, 60), "wrappiZ.  LOST IN THE SCROLLVERSE", font=font("extrabold", 34), fill=C_INK)
    d.text((168, 102), "COMIC BOOK × STICKER UNIVERSE · VISUAL STYLE BOARD", font=font("bold", 16), fill=C_PURPLE)

    # Panel 1: Official Palette
    _comic_box(d, (40, 166, 474, 710), 26, C_WHITE, shadow_off=(6, 7), ink_w=6)
    d.text((68, 192), "01 · COMIC PALETTE", font=font("extrabold", 22), fill=C_INK)
    swatches = [
        ("Electric Purple", "#7138E8", C_PURPLE, C_CREAM),
        ("Coral Orange", "#FF623E", C_CORAL, C_CREAM),
        ("Butter Yellow", "#FFE66D", C_YELLOW, C_INK),
        ("Hot Pink", "#FF4F9A", C_PINK, C_CREAM),
        ("Electric Blue", "#4263FF", C_BLUE, C_CREAM),
        ("Cream / Ink", "#FFF8F3 · #171717", C_CREAM, C_INK),
    ]
    for idx, (nm, hx, col, tcol) in enumerate(swatches):
        y0 = 236 + idx * 74
        _comic_box(d, (68, y0, 444, y0 + 58), 16, col, shadow_off=(4, 4), ink_w=4)
        d.text((88, y0 + 29), nm, font=font("extrabold", 18), fill=tcol, anchor="lm")
        d.text((424, y0 + 29), hx, font=font("bold", 14), fill=tcol, anchor="rm")

    # Panel 2: Spider-Verse Techniques & Stepped Motion
    _comic_box(d, (498, 166, 956, 710), 26, C_WHITE, shadow_off=(6, 7), ink_w=6)
    d.text((526, 192), "02 · ARTISTIC & MOTION RULES", font=font("extrabold", 22), fill=C_INK)
    rules = [
        ("Ben-Day Halftones + Checker", "Layered cel panels with dot screens", C_YELLOW),
        ("Die-Cut White Borders", "Thick #171717 ink + white peel rim", C_CORAL),
        ("Stepped Stickers (12fps)", "Choppy pop bounce vs 30fps smooth cam", C_BLUE),
        ("Selective RGB Split", "Micro red/blue shift only on beat hits", C_PINK),
        ("Torn-Paper Transitions", "Physical zine rips across scene beats", C_PURPLE),
    ]
    for idx, (title, sub, col) in enumerate(rules):
        y0 = 238 + idx * 88
        _comic_box(d, (526, y0, 926, y0 + 72), 16, C_CREAM, shadow_off=(4, 4), ink_w=4)
        d.ellipse((544, y0 + 18, 580, y0 + 54), fill=col, outline=C_INK, width=4)
        d.text((596, y0 + 22), title, font=font("extrabold", 17), fill=C_INK)
        d.text((596, y0 + 46), sub, font=font("medium", 13), fill=(72, 66, 76, 255))

    # Panel 3: Sample Stickers + Kinetic Type + Strictly Avoid
    _comic_box(d, (980, 166, w - 40, 710), 26, C_WHITE, shadow_off=(6, 7), ink_w=6)
    d.text((1008, 192), "03 · TYPOGRAPHY & STICKERS", font=font("extrabold", 22), fill=C_INK)
    _comic_text(im, (1190, 272), "JUST ONE MORE...", font("comic", 40), C_CORAL, stroke_w=4, anchor="mm")
    _comic_text(im, (1190, 332), "12 → 47 → 128 → 247", font("extrabold", 28), C_YELLOW, stroke_w=4, anchor="mm")
    for idx, sk in enumerate(("stk_sfx_swipe", "stk_comedy_emoji", "stk_controller", "stk_pizza")):
        st = Image.open(manifest[sk]).convert("RGBA").resize((132, 132) if "sfx" not in sk else (175, 118), Image.Resampling.LANCZOS)
        sx = 1004 + (idx % 2) * 185
        sy = 374 + (idx // 2) * 145
        im.alpha_composite(st, (sx, sy))

    # Bottom Strictly Avoid vs Approved Strip
    _comic_box(d, (40, 742, w - 40, h - 34), 26, C_INK, shadow_off=(0, 0), ink_w=6)
    d.text((74, 774), "STRICTLY AVOID", font=font("extrabold", 20), fill=C_PINK)
    d.text(
        (74, 814),
        "× Realistic humans   × Clay 3D models   × Cyberpunk neon grids   × Repetitive glowing tunnel rings   × Generic HUDs   × PowerPoint fades",
        font=font("bold", 18),
        fill=C_CREAM,
    )
    d.text((74, 876), "HYBRID ARCHITECTURE", font=font("extrabold", 20), fill=C_YELLOW)
    d.text(
        (74, 916),
        "Blender 5.3 EEVEE 2.5D Comic Tunnels + Sticker Pack (44 assets) + Bricolage Grotesque 2D Compositing + Android Compose interactive overlays",
        font=font("bold", 17),
        fill=(210, 210, 224, 255),
    )
    d.text((74, 976), "REUSED WRAPPIZ BRAND ASSETS: Approved origami Folded-W logo + bundled Bricolage Grotesque TTF family", font=font("semibold", 15), fill=C_CORAL)

    im.convert("RGB").save(out_path)


def generate_sticker_asset_sheet(out_path: str) -> None:
    manifest = _load_manifest()
    w, h = 1600, 1240
    im = Image.new("RGBA", (w, h), C_CREAM)
    draw_halftone_overlay(im, (255, 98, 62, 32), spacing=20, max_r=4.2)
    d = ImageDraw.Draw(im)

    _comic_box(d, (36, 28, w - 36, 118), 24, C_PURPLE, shadow_off=(6, 7), ink_w=6)
    d.text((66, 73), "wrappiZ.   ORIGINAL COMIC STICKER & CARD LIBRARY (30+ DIE-CUT ASSETS)", font=font("extrabold", 30), fill=C_YELLOW, anchor="lm")

    items = [
        ("stk_smartphone", "Smartphone"),
        ("stk_clock_day", "Clock"),
        ("stk_alarm_clock", "2:00 AM Alarm"),
        ("stk_calendar_page", "Calendar"),
        ("stk_coffee_cup", "Coffee"),
        ("stk_crescent_moon", "Night Moon"),
        ("stk_comedy_emoji", "Comedy"),
        ("stk_controller", "Gaming"),
        ("stk_dumbbell", "Fitness"),
        ("stk_chip", "Tech Chip"),
        ("stk_pizza", "Food"),
        ("stk_aeroplane", "Travel"),
        ("stk_headphones", "Music"),
        ("stk_sneaker", "Fashion"),
        ("stk_cat", "Animals"),
        ("stk_chart_bars", "Chart Bars"),
        ("stk_folded_w", "Folded-W"),
        ("stk_heart", "Heart"),
        ("stk_play_btn", "Play"),
        ("stk_notif_bell", "Notification"),
        ("stk_lightning", "Lightning"),
        ("stk_star", "Star"),
        ("stk_arrow", "Arrow"),
        ("stk_confetti", "Confetti"),
        ("stk_sfx_buzz", "SFX BUZZ!"),
        ("stk_sfx_swipe", "SFX SWIPE!"),
        ("stk_sfx_whoosh", "SFX WHOOSH!"),
        ("stk_sfx_boom", "SFX BOOM!"),
        ("stk_speech_just_one_more", "One More"),
        ("stk_speech_what_time", "What Time?"),
        ("card_comedy", "Reel: Comedy"),
        ("card_gaming", "Reel: Gaming"),
        ("card_food", "Reel: Food"),
        ("wrap_weekly", "Weekly Wrap"),
        ("wrap_monthly", "Monthly Wrap"),
        ("wrap_yearly", "Yearly Wrap"),
    ]

    cols = 6
    cell_w = 244
    cell_h = 172
    start_x = 62
    start_y = 144
    for idx, (k, lbl) in enumerate(items):
        r, c = idx // cols, idx % cols
        x0 = start_x + c * cell_w
        y0 = start_y + r * cell_h
        _comic_box(d, (x0, y0, x0 + cell_w - 16, y0 + cell_h - 14), 18, C_WHITE, shadow_off=(4, 4), ink_w=4)
        asset = Image.open(manifest[k]).convert("RGBA")
        # Fit preserving aspect cleanly inside thumbnail box
        asset.thumbnail((cell_w - 42, cell_h - 52), Image.Resampling.LANCZOS)
        ax = x0 + (cell_w - 16 - asset.width) // 2
        ay = y0 + (cell_h - 44 - asset.height) // 2 + 4
        im.alpha_composite(asset, (ax, ay))
        d.text((x0 + (cell_w - 16) // 2, y0 + cell_h - 28), lbl, font=font("bold", 14), fill=C_INK, anchor="mm")

    im.convert("RGB").save(out_path)


def generate_storyboard_sheet(out_path: str, scene_paths: list[str]) -> None:
    w, h = 1920, 2120
    im = Image.new("RGBA", (w, h), C_INK)
    draw_halftone_overlay(im, (255, 255, 255, 22), spacing=24, max_r=4.0, vertical_fade=False)
    d = ImageDraw.Draw(im)

    _comic_box(d, (40, 32, w - 40, 128), 24, C_YELLOW, shadow_off=(0, 0), ink_w=6)
    draw_folded_w_emblem(im, 108, 80, 58, outline_ink=True)
    d.text((166, 80), "wrappiZ.  LOST IN THE SCROLLVERSE — 6-SCENE STORYBOARD PREVIEW", font=font("extrabold", 34), fill=C_INK, anchor="lm")

    titles = [
        "SCENE 1 · JUST ONE MORE REEL (0-4s)",
        "SCENE 2 · ENTER THE SCROLLVERSE (4-10s)",
        "SCENE 3 · WHERE DID THE TIME GO? (10-15s)",
        "SCENE 4 · DISCOVER YOUR SCROLL DNA (15-21s)",
        "SCENE 5 · YOUR SCROLL, WRAPPED (21-27s)",
        "SCENE 6 · WRAPPIZ BRAND REVEAL (27-32s)",
    ]
    cols = 3
    pw, ph = 560, 880
    gx, gy = 68, 72
    sx, sy = 52, 168
    for idx, sp in enumerate(scene_paths[:6]):
        r, c = idx // cols, idx % cols
        px = sx + c * (pw + gx)
        py = sy + r * (ph + gy)
        _comic_box(d, (px - 10, py - 42, px + pw + 10, py + ph + 10), 22, C_CREAM, shadow_off=(8, 8), ink_w=6)
        d.text((px + 10, py - 22), titles[idx], font=font("extrabold", 19), fill=C_PURPLE, anchor="lm")
        sc_img = Image.open(sp).convert("RGBA").resize((pw, ph), Image.Resampling.LANCZOS)
        im.alpha_composite(sc_img, (px, py))

    im.convert("RGB").save(out_path)


def composite_scene3_time(img_path: str) -> None:
    im = Image.open(img_path).convert("RGBA")
    w, h = im.size
    _draw_torn_paper_edges(im)
    _comic_text(im, (w // 2, 54), "WHERE DID THE TIME GO?", font("comic", 46), C_YELLOW, stroke_w=5, anchor="ma")
    d = ImageDraw.Draw(im)
    _comic_box(d, (56, h - 190, w - 56, h - 76), 24, C_CREAM, shadow_off=(6, 7), ink_w=6)
    d.text((w // 2, h - 148), "10:00 PM  →  11:30 PM  →  2:00 AM", font=font("extrabold", 29), fill=C_CORAL, anchor="mm")
    d.text((w // 2, h - 104), "CLOCKS TRANSFORM INTO YOUR DATA", font=font("bold", 15), fill=C_PURPLE, anchor="mm")
    im.convert("RGB").save(img_path)


def composite_scene5_wrapped(img_path: str) -> None:
    im = Image.open(img_path).convert("RGBA")
    w, h = im.size
    _draw_torn_paper_edges(im)
    _comic_text(im, (w // 2, 78), "EVERY SCROLL", font("comic", 56), C_YELLOW, stroke_w=5, anchor="ma")
    _comic_text(im, (w // 2, 136), "TELLS A STORY.", font("comic", 56), C_CREAM, stroke_w=5, anchor="ma")
    d = ImageDraw.Draw(im)
    _comic_box(d, (54, h - 208, w - 54, h - 76), 24, C_CREAM, shadow_off=(6, 7), ink_w=6)
    d.text((w // 2, h - 166), "WEEKLY · MONTHLY · YEARLY RECAPS", font=font("extrabold", 22), fill=C_INK, anchor="mm")
    d.text((w // 2, h - 130), "1,247 Reels · 8h 24m · Comedy · Peak 11 PM", font=font("bold", 17), fill=C_CORAL, anchor="mm")
    d.text((w // 2, h - 98), "EXAMPLE STATISTICS ONLY", font=font("bold", 13), fill=C_PURPLE, anchor="mm")
    im.convert("RGB").save(img_path)


def composite_tunnel_batch(comp_dir: str, total_frames: int) -> None:
    counts = (12, 47, 128, 247)
    for f in range(total_frames):
        u = f / float(max(1, total_frames - 1))
        path = os.path.join(comp_dir, f"frame_{f:04d}.png")
        im = Image.open(path).convert("RGBA")
        w, h = im.size

        # Selective RGB color split pulse right on count jump beats!
        if abs(u - 0.25) < 0.025 or abs(u - 0.55) < 0.025 or abs(u - 0.84) < 0.025:
            im = _apply_rgb_split(im, shift_px=8)

        _draw_torn_paper_edges(im)

        # Kinetic stepped comic captions top
        if u < 0.34:
            headline, hcol = "ONE MORE...", C_YELLOW
        elif u < 0.67:
            headline, hcol = "AND ANOTHER...", C_PINK
        else:
            headline, hcol = "AND ANOTHER...", C_CORAL
        tilt_step = ((f // 4) % 2) * 3 - 1
        _comic_text(im, (w // 2 + tilt_step * 2, 74), headline, font("comic", 56), hcol, stroke_w=5, anchor="ma")

        # Stepped escalating count box bottom
        val = counts[min(3, int(u * 3.95))]
        d = ImageDraw.Draw(im)
        _comic_box(d, (164, h - 208, w - 164, h - 76), 24, C_CREAM, shadow_off=(7, 8), ink_w=6)
        _comic_text(im, (w // 2, h - 156), f"{val}", font("extrabold", 68), C_CORAL, stroke_w=4, anchor="mm", shadow_off=(3, 4))
        d.text((w // 2, h - 102), "SCROLLVERSE EXAMPLE · SWIPE ↑", font=font("extrabold", 14), fill=C_INK, anchor="mm")

        im.convert("RGB").save(path)


def composite_stats_batch(comp_dir: str, total_frames: int) -> None:
    bars = [
        ("Comedy", 0.40, C_CORAL, 0),
        ("Gaming", 0.25, C_BLUE, 1),
        ("Fitness", 0.20, C_YELLOW, 2),
        ("Other", 0.15, C_PINK, 3),
    ]
    for f in range(total_frames):
        u = f / float(max(1, total_frames - 1))
        path = os.path.join(comp_dir, f"frame_{f:04d}.png")
        im = Image.open(path).convert("RGBA")
        w, h = im.size
        _draw_torn_paper_edges(im)
        _comic_text(im, (w // 2, 68), "YOUR SCROLL HAS", font("comic", 48), C_INK, stroke_col=C_CREAM, stroke_w=5, anchor="ma", shadow_off=(0, 0))
        _comic_text(im, (w // 2, 124), "A PERSONALITY.", font("comic", 54), C_PURPLE, stroke_col=C_CREAM, stroke_w=6, anchor="ma", shadow_off=(3, 4))

        # Bars emerge & grow proportionally after stickers dock at u >= 0.46!
        bar_t = max(0.0, min(1.0, (u - 0.46) / 0.34))
        ease = 1.0 - (1.0 - bar_t) ** 3.0
        if ease > 0.02:
            d = ImageDraw.Draw(im)
            panel_a = int(250 * min(1.0, ease * 2.0))
            panel = Image.new("RGBA", (w, h), (0, 0, 0, 0))
            pd = ImageDraw.Draw(panel)
            x0, y0, x1, y1 = 172, 340, w - 42, 920
            pd.rounded_rectangle((x0 + 6, y0 + 7, x1 + 6, y1 + 7), radius=26, fill=(23, 23, 23, panel_a))
            pd.rounded_rectangle((x0, y0, x1, y1), radius=26, fill=(255, 248, 243, panel_a), outline=(23, 23, 23, panel_a), width=6)
            im.alpha_composite(panel)

            d = ImageDraw.Draw(im)
            bx0 = x0 + 24
            bx1 = x1 - 24
            bmax = bx1 - bx0
            for lbl, pct, col, idx in bars:
                ry = y0 + 44 + idx * 124
                d.text((bx0, ry), lbl, font=font("extrabold", 28), fill=C_INK)
                d.text((bx1, ry), f"{int(round(pct * 100))}%", font=font("extrabold", 28), fill=C_INK, anchor="ra")
                ty0 = ry + 40
                d.rounded_rectangle((bx0, ty0, bx1, ty0 + 34), radius=16, fill=(232, 224, 218, 255), outline=C_INK, width=4)
                for mark in (0.25, 0.50, 0.75):
                    mx = int(bx0 + bmax * mark)
                    d.line([(mx, ty0 + 4), (mx, ty0 + 30)], fill=(23, 23, 23, 45), width=2)
                # Strict mathematically accurate bar width = pct * bmax * growth ease!
                bw = max(24, int(round(bmax * pct * ease)))
                d.rounded_rectangle((bx0, ty0, bx0 + bw, ty0 + 34), radius=16, fill=col, outline=C_INK, width=4)

            d.text(((x0 + x1) // 2, y1 - 28), "EXAMPLE STATISTICS · METADATA ONLY", font=font("extrabold", 14), fill=C_PURPLE, anchor="mm")

        im.convert("RGB").save(path)


def composite_logo_batch(comp_dir: str, total_frames: int) -> None:
    for f in range(total_frames):
        u = f / float(max(1, total_frames - 1))
        path = os.path.join(comp_dir, f"frame_{f:04d}.png")
        im = Image.open(path).convert("RGBA")
        w, h = im.size

        # 2-frame comic book impact flash right at Folded-W assembly (u ~ 0.42..0.46)!
        if 0.41 <= u <= 0.45:
            flash = Image.new("RGBA", (w, h), C_YELLOW if int(u * 100) % 2 == 0 else C_INK)
            draw_folded_w_emblem(flash, w // 2, h // 2 - 40, 290, outline_ink=True)
            _apply_rgb_split(flash, 12).convert("RGB").save(path)
            continue

        _draw_torn_paper_edges(im)
        if u >= 0.46:
            d = ImageDraw.Draw(im)
            # Bold wrappiZ. wordmark & tagline
            f_logo = font("extrabold", 92)
            wp = d.textlength("wrappi", font=f_logo)
            wz = d.textlength("Z.", font=f_logo)
            sx = (w - (wp + wz)) * 0.5
            d.text((sx + 4, 724), "wrappi", font=f_logo, fill=C_INK)
            d.text((sx + wp + 2, 724), "Z.", font=f_logo, fill=C_CORAL)
            d.text((w // 2, 845), "Your Reels. Your habits. Your Wrapped.", font=font("bold", 25), fill=C_INK, anchor="ma")

            # Native interactive button preview anchored at bottom!
            if u >= 0.62:
                _comic_box(d, (88, h - 246, w - 88, h - 166), 38, C_CORAL, shadow_off=(6, 7), ink_w=6)
                d.text((w // 2, h - 206), "Get Started", font=font("extrabold", 26), fill=C_CREAM, anchor="mm")
                _comic_box(d, (88, h - 148, w - 88, h - 78), 34, C_CREAM, shadow_off=(5, 6), ink_w=5)
                d.text((w // 2, h - 113), "Sign In", font=font("extrabold", 22), fill=C_INK, anchor="mm")

        im.convert("RGB").save(path)


def _wipe_torn_transition(prev_im: Image.Image, next_im: Image.Image, t: float) -> Image.Image:
    w, h = prev_im.size
    out = prev_im.copy().convert("RGBA")
    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    sweep_y = int(h * (1.08 - t * 1.24))
    pts = [(0, sweep_y + (26 if x % 80 < 40 else -18)) for x in range(0, w + 80, 40)]
    poly = pts + [(w, h), (0, h)]
    md.polygon(poly, fill=255)
    nxt = next_im.convert("RGBA")
    out.paste(nxt, (0, 0), mask)
    od = ImageDraw.Draw(out)
    od.line(pts, fill=(23, 23, 23, 255), width=12)
    return out


def composite_production_timeline(prod_dir: str, checkpoint_frames_base: str) -> None:
    import shutil

    frames_dir = os.path.join(prod_dir, "_frames")
    timeline_dir = os.path.join(prod_dir, "_timeline")
    os.makedirs(timeline_dir, exist_ok=True)
    s1_raw = os.path.join(frames_dir, "s1_raw")
    s2_comp = os.path.join(checkpoint_frames_base, "tunnel_comp")
    s3_raw = os.path.join(frames_dir, "s3_raw")
    s4_raw = os.path.join(frames_dir, "s4_raw")
    s5_raw = os.path.join(frames_dir, "s5_raw")
    s6_raw = os.path.join(frames_dir, "s6_raw")

    if not os.path.exists(os.path.join(s2_comp, "frame_0179.png")):
        raise RuntimeError("tunnel_comp missing — run checkpoint --only 4 first")

    # Scene 1: 0..119
    for f in range(120):
        u = f / 119.0
        im = Image.open(os.path.join(s1_raw, f"frame_{f:04d}.png")).convert("RGBA")
        w, h = im.size
        if f >= 117:
            flash = Image.new("RGBA", (w, h), C_YELLOW if f % 2 == 0 else C_INK)
            _comic_text(flash, (w // 2, h // 2 - 40), "BOOM!", font("comic", 96), C_CORAL, stroke_w=7, anchor="mm")
            im = _apply_rgb_split(flash, 12)
        else:
            _draw_torn_paper_edges(im)
            if 0.65 <= u < 0.92:
                _comic_text(im, (w // 2, h - 180), "INTO THE SCROLLVERSE...", font("extrabold", 28), C_INK, stroke_col=C_CREAM, stroke_w=5, anchor="mm", shadow_off=(0, 0))
        im.convert("RGB").save(os.path.join(timeline_dir, f"frame_{f:04d}.png"))

    # Scene 2: 120..299 (reuses crisp 180 tunnel_comp frames)
    for f in range(180):
        Image.open(os.path.join(s2_comp, f"frame_{f:04d}.png")).convert("RGB").save(os.path.join(timeline_dir, f"frame_{120 + f:04d}.png"))

    # Scene 3: 300..449
    time_steps = ["10:00 PM", "10:00 PM  →  11:30 PM", "10:00 PM  →  11:30 PM  →  2:00 AM"]
    for f in range(150):
        u = f / 149.0
        im = Image.open(os.path.join(s3_raw, f"frame_{f:04d}.png")).convert("RGBA")
        w, h = im.size
        _draw_torn_paper_edges(im)
        _comic_text(im, (w // 2, 54), "WHERE DID THE TIME GO?", font("comic", 46), C_YELLOW, stroke_w=5, anchor="ma")
        d = ImageDraw.Draw(im)
        _comic_box(d, (56, h - 190, w - 56, h - 76), 24, C_CREAM, shadow_off=(6, 7), ink_w=6)
        tline = time_steps[min(2, int(u * 2.85))]
        d.text((w // 2, h - 148), tline, font=font("extrabold", 29), fill=C_CORAL, anchor="mm")
        d.text((w // 2, h - 104), "CLOCKS TRANSFORM INTO YOUR DATA", font=font("bold", 15), fill=C_PURPLE, anchor="mm")
        if f < 8:
            prev = Image.open(os.path.join(timeline_dir, "frame_0299.png")).convert("RGBA")
            im = _wipe_torn_transition(prev, im, (f + 1) / 8.0)
        im.convert("RGB").save(os.path.join(timeline_dir, f"frame_{300 + f:04d}.png"))

    # Scene 4: 450..629
    s4_comp = os.path.join(frames_dir, "s4_comp_tmp")
    os.makedirs(s4_comp, exist_ok=True)
    for f in range(180):
        shutil.copy2(os.path.join(s4_raw, f"frame_{f:04d}.png"), os.path.join(s4_comp, f"frame_{f:04d}.png"))
    composite_stats_batch(s4_comp, 180)
    for f in range(180):
        im = Image.open(os.path.join(s4_comp, f"frame_{f:04d}.png")).convert("RGBA")
        if f < 8:
            prev = Image.open(os.path.join(timeline_dir, "frame_0449.png")).convert("RGBA")
            im = _wipe_torn_transition(prev, im, (f + 1) / 8.0)
        im.convert("RGB").save(os.path.join(timeline_dir, f"frame_{450 + f:04d}.png"))

    # Scene 5: 630..809
    for f in range(180):
        im = Image.open(os.path.join(s5_raw, f"frame_{f:04d}.png")).convert("RGBA")
        w, h = im.size
        _draw_torn_paper_edges(im)
        _comic_text(im, (w // 2, 78), "EVERY SCROLL", font("comic", 56), C_YELLOW, stroke_w=5, anchor="ma")
        _comic_text(im, (w // 2, 136), "TELLS A STORY.", font("comic", 56), C_CREAM, stroke_w=5, anchor="ma")
        d = ImageDraw.Draw(im)
        _comic_box(d, (54, h - 208, w - 54, h - 76), 24, C_CREAM, shadow_off=(6, 7), ink_w=6)
        d.text((w // 2, h - 166), "WEEKLY · MONTHLY · YEARLY RECAPS", font=font("extrabold", 22), fill=C_INK, anchor="mm")
        d.text((w // 2, h - 130), "1,247 Reels · 8h 24m · Comedy · Peak 11 PM", font=font("bold", 17), fill=C_CORAL, anchor="mm")
        d.text((w // 2, h - 98), "EXAMPLE STATISTICS ONLY", font=font("bold", 13), fill=C_PURPLE, anchor="mm")
        if f < 8:
            prev = Image.open(os.path.join(timeline_dir, "frame_0629.png")).convert("RGBA")
            im = _wipe_torn_transition(prev, im, (f + 1) / 8.0)
        im.convert("RGB").save(os.path.join(timeline_dir, f"frame_{630 + f:04d}.png"))

    # Scene 6: 810..959
    for f in range(150):
        if 44 <= f <= 47:
            w, h = 720, 1280
            flash = Image.new("RGBA", (w, h), C_YELLOW if f % 2 == 0 else C_INK)
            draw_folded_w_emblem(flash, w // 2, h // 2 - 60, 290, outline_ink=True)
            im = _apply_rgb_split(flash, 12)
        else:
            im = Image.open(os.path.join(s6_raw, f"frame_{f:04d}.png")).convert("RGBA")
            w, h = im.size
            _draw_torn_paper_edges(im)
            if f >= 48:
                d = ImageDraw.Draw(im)
                f_logo = font("extrabold", 92)
                wp = d.textlength("wrappi", font=f_logo)
                wz = d.textlength("Z.", font=f_logo)
                sx = (w - (wp + wz)) * 0.5
                d.text((sx + 4, 675), "wrappi", font=f_logo, fill=C_INK)
                d.text((sx + wp + 2, 675), "Z.", font=f_logo, fill=C_CORAL)
                d.text((w // 2, 795), "Your Reels. Your habits. Your Wrapped.", font=font("bold", 25), fill=C_INK, anchor="ma")
        if f < 6:
            prev = Image.open(os.path.join(timeline_dir, "frame_0809.png")).convert("RGBA")
            im = _wipe_torn_transition(prev, im, (f + 1) / 6.0)
        im.convert("RGB").save(os.path.join(timeline_dir, f"frame_{810 + f:04d}.png"))


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "--style-board":
        generate_style_board(sys.argv[2])
    elif cmd == "--sticker-sheet":
        generate_sticker_asset_sheet(sys.argv[2])
    elif cmd == "--storyboard-sheet":
        generate_storyboard_sheet(sys.argv[2], sys.argv[3:])
    elif cmd == "--scene3-time":
        composite_scene3_time(sys.argv[2])
    elif cmd == "--scene5-wrapped":
        composite_scene5_wrapped(sys.argv[2])
    elif cmd == "--tunnel-batch":
        composite_tunnel_batch(sys.argv[2], int(sys.argv[3]))
    elif cmd == "--stats-batch":
        composite_stats_batch(sys.argv[2], int(sys.argv[3]))
    elif cmd == "--logo-batch":
        composite_logo_batch(sys.argv[2], int(sys.argv[3]))
    elif cmd == "--prod-timeline":
        composite_production_timeline(sys.argv[2], sys.argv[3])
