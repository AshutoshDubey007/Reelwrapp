"""WrappiZ: Lost in the Scrollverse — Full 32s (960f @ 30fps) Production Video + Audio Builder.

Renders animated Blender 5.3 BLENDER_EEVEE sequences across all 6 continuous storyboard
scenes, composites Spider-Verse halftone/torn-paper transitions & Bricolage Grotesque typography,
synthesises the 32.0s stereo comic SFX track, and muxes to a mobile-optimised H.264+AAC MP4.
"""

from __future__ import annotations

import math
import os
import subprocess
import sys
import time
import bpy

SRC_DIR = os.path.dirname(os.path.abspath(__file__))
if SRC_DIR not in sys.path:
    sys.path.insert(0, SRC_DIR)

import scrollverse_renderer as sr  # noqa: E402

PROD_DIR = os.path.join(sr.ROOT_DIR, "renders", "production")
FRAMES_DIR = os.path.join(PROD_DIR, "_frames")
TIMELINE_DIR = os.path.join(PROD_DIR, "_timeline")


def _copy_or_render_loop(raw_dir: str, count: int, render_fn) -> None:
    os.makedirs(raw_dir, exist_ok=True)
    for f in range(count):
        out_p = os.path.join(raw_dir, f"frame_{f:04d}.png")
        if os.path.exists(out_p) and os.path.getsize(out_p) > 6144:
            continue
        render_fn(f, count, out_p)


# ---------------------------------------------------------------------------
# Scene 1 Animated (0-4s / 120 frames): Phone drop + Buzz/Swipe + Portal zoom!
# ---------------------------------------------------------------------------
def render_s1_animated(manifest: dict[str, str]) -> str:
    raw_dir = os.path.join(FRAMES_DIR, "s1_raw")
    os.makedirs(raw_dir, exist_ok=True)
    count = 120
    # Quick skip check
    if all(os.path.exists(os.path.join(raw_dir, f"frame_{i:04d}.png")) and os.path.getsize(os.path.join(raw_dir, f"frame_{i:04d}.png")) > 6144 for i in range(count)):
        return raw_dir

    sr._clear_eevee_scene(samples=12)
    sr._set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.95)
    sr._create_uv_quad("S1Page", (0.0, 2.2, 0.0), (90, 0, 0), 7.5, 13.0, sr._make_textured_plane_mat("S1Bg", manifest["tex_comic_halftone"], emit_strength=0.45), uv_scale=(2.0, 3.0))

    phone = sr._create_uv_quad("HeroPhone", (0.0, 0.20, 4.0), (90, -8, 0), 1.55, 1.55, sr._make_textured_plane_mat("Ph", manifest["stk_smartphone"], alpha_cutout=True, emit_strength=0.84))
    portal = sr._create_uv_quad("Portal", (0.0, 0.14, -0.05), (90, -8, 0), 0.72, 1.10, sr._make_cel_material("PortalMat", "#7138E8", emit=1.15))

    specs = [
        ("stk_notif_bell", (-0.95, 0.45, 1.25), -14.0, 0.72, 0.14),
        ("stk_heart", (0.98, 0.35, 1.15), 16.0, 0.70, 0.18),
        ("stk_play_btn", (-0.92, 0.30, -0.82), 12.0, 0.68, 0.22),
        ("stk_clock_day", (0.96, 0.40, -0.95), -12.0, 0.72, 0.26),
        ("stk_sfx_buzz", (-0.78, -0.25, 0.55), -10.0, 0.92, 0.28),
        ("stk_sfx_swipe", (0.78, -0.30, -0.35), 8.0, 0.95, 0.45),
        ("stk_sfx_whoosh", (0.02, -0.20, -1.35), -4.0, 1.05, 0.60),
        ("stk_speech_just_one_more", (0.0, -0.15, 1.72), 3.0, 1.85, 0.10),
    ]
    stickers = []
    for k, loc, tilt, sc, appear_u in specs:
        aspect = 1.67 if "speech" in k or "sfx" in k else 1.0
        o = sr._create_uv_quad(f"S1_{k}", loc, (90, tilt, 0), sc, sc / aspect, sr._make_textured_plane_mat(f"M1_{k}", manifest[k], alpha_cutout=True, emit_strength=0.84))
        stickers.append((o, loc, tilt, appear_u, "sfx" in k))

    ink_m = sr._make_cel_material("InkLine", "#171717", emit=0.1)
    rays = []
    for i in range(14):
        ang = i * (2 * math.pi / 14.0)
        r = sr._create_box(f"Ray_{i}", (2.2 * math.cos(ang), 1.6, 2.2 * math.sin(ang)), (1.4, 0.02, 0.035), ink_m, rot_deg=(0, math.degrees(-ang), 0))
        rays.append((r, ang))

    sr._add_area_light("S1Key", (0.0, -3.5, 2.2), 180.0, "#FFF8F3", rot_deg=(65, 0, 0))
    cam = sr._create_camera("CamS1", (0.0, -4.3, 0.05), (0.0, 0.5, 0.0), lens_mm=34.0)

    def _draw_f(f: int, total: int, out_p: str) -> None:
        u = f / float(total - 1)
        step_u = math.floor(u * 48.0) / 48.0

        # Phone comic drop with squash & bounce 0..0.24
        if u < 0.24:
            dt = u / 0.24
            drop_z = 3.2 * (1.0 - dt) ** 2.4 - 0.05 + 0.18 * math.sin(dt * math.pi * 2.2) * (1.0 - dt)
            squash_x = 1.0 + 0.16 * math.sin(dt * math.pi * 3.0) * (1.0 - dt)
            squash_z = 1.0 / squash_x
        else:
            drop_z = -0.05
            squash_x, squash_z = 1.0, 1.0

        # BUZZ shake around u=0.28..0.46
        buzz_shake = 0.06 * math.sin(u * 90.0) if 0.27 <= u <= 0.48 else 0.0
        phone.location = (buzz_shake, 0.20, drop_z)
        phone.scale = (squash_x, 1.0, squash_z)

        # Stickers pop in on stepped 12fps grid
        for idx, (o, loc, tilt, app_u, is_sfx) in enumerate(stickers):
            if u < app_u:
                o.scale = (0.001, 0.001, 0.001)
            else:
                pop = min(1.0, (u - app_u) / 0.09)
                overshoot = 1.0 + 0.22 * math.sin(pop * math.pi) * (1.0 - pop)
                bob = 0.04 * math.sin(step_u * 26.0 + idx) if not is_sfx else (0.06 * math.sin(step_u * 42.0))
                o.location = (loc[0] + (buzz_shake * 0.6 if idx == 4 else 0.0), loc[1], loc[2] + bob)
                o.scale = (overshoot, overshoot, overshoot)
                o.rotation_euler = (math.radians(90), math.radians(tilt + 3.0 * math.sin(step_u * 18.0 + idx)), 0.0)

        # Portal pull & camera plunge into screen u=0.68..1.0
        if u >= 0.68:
            pt = (u - 0.68) / 0.32
            pe = pt ** 2.1
            portal.scale = (1.0 + pe * 5.2, 1.0 + pe * 4.8, 1.0)
            cam.location = (0.0, -4.3 + pe * 3.85, 0.05 - pe * 0.10)
            cam.data.lens = 34.0 - pe * 16.0
        else:
            portal.scale = (0.001, 0.001, 0.001)
            cam.location = (0.0, -4.3, 0.05)
            cam.data.lens = 34.0

        for i, (r, ang) in enumerate(rays):
            r.rotation_euler = (0.0, math.radians(math.degrees(-ang)), math.radians(15.0 * u * (1 if i % 2 == 0 else -1)))

        sr._configure_out(720, 1280, out_p)
        bpy.ops.render.render(write_still=True)

    _copy_or_render_loop(raw_dir, count, _draw_f)
    return raw_dir


# ---------------------------------------------------------------------------
# Scene 3 Animated (10-15s / 150 frames): Spinning clock + time jump + chart rise!
# ---------------------------------------------------------------------------
def render_s3_animated(manifest: dict[str, str]) -> str:
    raw_dir = os.path.join(FRAMES_DIR, "s3_raw")
    os.makedirs(raw_dir, exist_ok=True)
    count = 150
    if all(os.path.exists(os.path.join(raw_dir, f"frame_{i:04d}.png")) and os.path.getsize(os.path.join(raw_dir, f"frame_{i:04d}.png")) > 6144 for i in range(count)):
        return raw_dir

    sr._clear_eevee_scene(samples=12)
    sr._set_world_solid_or_grad("#24154F", "#7138E8", strength=0.88)
    day_panel = sr._create_uv_quad("DayPanel", (-0.55, 2.0, 1.45), (90, 8, 0), 5.8, 4.0, sr._make_cel_material("DayY", "#FFE66D", emit=0.65))
    split_line = sr._create_uv_quad("SplitLine", (0.0, 1.92, 0.15), (90, 8, 0), 6.5, 0.10, sr._make_cel_material("SplitInk", "#171717", emit=0.1))
    night_panel = sr._create_uv_quad("NightPanel", (0.15, 2.1, -1.25), (90, 8, 0), 6.4, 4.5, sr._make_textured_plane_mat("NightChk", manifest["tex_comic_checker"], emit_strength=0.45), uv_scale=(2.0, 2.0))

    clock = sr._create_uv_quad("HeroClock", (-0.04, -0.35, 0.08), (90, -14, 0), 1.48, 1.48, sr._make_textured_plane_mat("S3C", manifest["stk_clock_day"], alpha_cutout=True, emit_strength=0.84))
    cal = sr._create_uv_quad("S3Cal", (-0.96, 0.15, 0.42), (90, -18, 0), 0.78, 0.78, sr._make_textured_plane_mat("S3CalM", manifest["stk_calendar_page"], alpha_cutout=True, emit_strength=0.84))
    moon = sr._create_uv_quad("S3Moon", (0.98, 0.25, 0.56), (90, 10, 0), 0.74, 0.74, sr._make_textured_plane_mat("S3MnM", manifest["stk_crescent_moon"], alpha_cutout=True, emit_strength=0.84))
    coffee = sr._create_uv_quad("S3Cof", (-0.90, -0.15, -0.82), (90, -12, 0), 0.80, 0.80, sr._make_textured_plane_mat("S3CfM", manifest["stk_coffee_cup"], alpha_cutout=True, emit_strength=0.84))
    alarm = sr._create_uv_quad("S3Alm", (0.94, -0.25, -0.78), (90, 14, 0), 0.84, 0.84, sr._make_textured_plane_mat("S3AlM", manifest["stk_alarm_clock"], alpha_cutout=True, emit_strength=0.84))
    bubble = sr._create_uv_quad("S3Bub", (0.0, -0.45, 1.18), (90, 2, 0), 1.75, 1.04, sr._make_textured_plane_mat("S3BbM", manifest["stk_speech_what_time"], alpha_cutout=True, emit_strength=0.86))
    chart = sr._create_uv_quad("S3Chart", (0.02, -0.30, -0.98), (90, 0, 0), 0.86, 0.86, sr._make_textured_plane_mat("S3ChM", manifest["stk_chart_bars"], alpha_cutout=True, emit_strength=0.86))

    sr._add_area_light("S3Light", (0.0, -3.6, 1.6), 200.0, "#FFF8F3", rot_deg=(70, 0, 0))
    cam = sr._create_camera("CamS3", (0.0, -4.4, 0.0), (0.0, 0.4, 0.0), lens_mm=34.0)

    def _draw_f(f: int, total: int, out_p: str) -> None:
        u = f / float(total - 1)
        step_u = math.floor(u * 60.0) / 60.0

        # Daylight top shrinks as night rises from u=0.25..0.75
        night_shift = max(0.0, min(1.0, (u - 0.15) / 0.60))
        day_panel.location = (-0.55, 2.0, 1.65 - night_shift * 0.45)
        split_line.location = (0.0, 1.92, 0.35 - night_shift * 0.45)
        night_panel.location = (0.15, 2.1, -1.35 + night_shift * 0.35)

        # Clock flies in fast, spins rapidly, then shrinks/morphs downward as chart pops up at u>0.72!
        spin = u * 720.0
        if u < 0.72:
            c_sc = min(1.0, u / 0.16) * (1.0 + 0.08 * math.sin(step_u * 24.0))
            clock.scale = (c_sc, c_sc, c_sc)
            clock.rotation_euler = (math.radians(90), math.radians(-14 + spin), 0.0)
            chart_sc = 0.001 if u < 0.56 else min(1.0, (u - 0.56) / 0.16)
        else:
            mt = (u - 0.72) / 0.28
            clock.scale = (max(0.001, 1.0 - mt * 0.9), max(0.001, 1.0 - mt * 0.9), max(0.001, 1.0 - mt * 0.9))
            chart_sc = 1.0 + 0.35 * mt
            chart.location = (0.02, -0.30, -0.98 + mt * 0.82)
        chart.scale = (chart_sc, chart_sc, chart_sc)

        for idx, (o, bx, by, bz, app_u) in enumerate([
            (bubble, 0.0, -0.45, 1.18, 0.05),
            (cal, -0.96, 0.15, 0.42, 0.14),
            (moon, 0.98, 0.25, 0.56, 0.28),
            (coffee, -0.90, -0.15, -0.82, 0.42),
            (alarm, 0.94, -0.25, -0.78, 0.52),
        ]):
            if u < app_u:
                o.scale = (0.001, 0.001, 0.001)
            else:
                p = min(1.0, (u - app_u) / 0.12)
                sc = p * (1.0 + 0.18 * math.sin(p * math.pi) * (1.0 - p))
                o.scale = (sc, sc, sc)
                o.location = (bx, by, bz + 0.06 * math.sin(step_u * 18.0 + idx))

        cam.location = (0.0, -4.4 + 0.15 * math.sin(u * math.pi), 0.0)
        sr._configure_out(720, 1280, out_p)
        bpy.ops.render.render(write_still=True)

    _copy_or_render_loop(raw_dir, count, _draw_f)
    return raw_dir


# ---------------------------------------------------------------------------
# Scene 4 Animated (15-21s / 180 frames): Orbit stickers -> Dock + Proportional DNA Bars!
# ---------------------------------------------------------------------------
def render_s4_animated(manifest: dict[str, str]) -> str:
    raw_dir = os.path.join(FRAMES_DIR, "s4_raw")
    os.makedirs(raw_dir, exist_ok=True)
    count = 180
    if all(os.path.exists(os.path.join(raw_dir, f"frame_{i:04d}.png")) and os.path.getsize(os.path.join(raw_dir, f"frame_{i:04d}.png")) > 6144 for i in range(count)):
        return raw_dir

    sr._clear_eevee_scene(samples=12)
    sr._set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.92)
    sr._create_uv_quad("StatsBg", (0.0, 2.5, 0.0), (90, 0, 0), 7.5, 13.0, sr._make_textured_plane_mat("StBgM", manifest["tex_comic_halftone"], emit_strength=0.60), uv_scale=(2.2, 3.2))

    specs = [
        ("stk_comedy_emoji", (-0.85, -0.1, 1.15), (-1.12, 0.0, 0.56), 0.72),
        ("stk_controller", (0.85, 0.2, 1.02), (-1.12, 0.0, 0.00), 0.72),
        ("stk_dumbbell", (-0.95, 0.3, -0.35), (-1.12, 0.0, -0.56), 0.72),
        ("stk_pizza", (0.92, -0.2, -0.75), (-1.12, 0.0, -1.12), 0.68),
        ("stk_chip", (0.20, 0.6, 1.35), (1.30, 0.6, 1.48), 0.56),
        ("stk_aeroplane", (-0.15, 0.5, -1.25), (-1.28, 0.5, 1.48), 0.56),
        ("stk_headphones", (0.65, 0.7, 0.25), (1.35, 0.7, -1.55), 0.54),
        ("stk_sneaker", (-0.55, 0.7, 0.20), (-0.42, 0.7, -1.68), 0.54),
    ]
    objs = []
    for k, s_loc, e_loc, sc in specs:
        m = sr._make_textured_plane_mat(f"S4M_{k}", manifest[k], alpha_cutout=True, emit_strength=0.84)
        o = sr._create_uv_quad(f"S4O_{k}", s_loc, (90, 0, 0), sc, sc, m)
        objs.append((o, s_loc, e_loc))

    sr._add_area_light("S4Key", (0.0, -3.5, 1.8), 180.0, "#FFF8F3", rot_deg=(68, 0, 0))
    cam = sr._create_camera("CamS4", (0.0, -4.4, 0.0), (0.0, 0.3, 0.0), lens_mm=34.0)

    def _draw_f(f: int, total: int, out_p: str) -> None:
        u = f / float(total - 1)
        snap_t = max(0.0, min(1.0, (u - 0.35) / 0.28))
        ease = 1.0 - (1.0 - snap_t) ** 3.0
        step_u = math.floor(u * 72.0) / 72.0

        for idx, (o, s_loc, e_loc) in enumerate(objs):
            orbit_x = 0.28 * math.cos(step_u * 10.0 + idx) * (1.0 - ease)
            orbit_z = 0.25 * math.sin(step_u * 8.0 + idx) * (1.0 - ease)
            o.location = (s_loc[0] * (1.0 - ease) + e_loc[0] * ease + orbit_x, s_loc[1] * (1.0 - ease) + e_loc[1] * ease, s_loc[2] * (1.0 - ease) + e_loc[2] * ease + orbit_z)
            sm = 1.0 - 0.38 * ease if idx < 4 else (1.0 - 0.15 * ease)
            o.scale = (sm, sm, sm)
            tilt = (16.0 * math.sin(step_u * 11.0 + idx)) * (1.0 - ease)
            o.rotation_euler = (math.radians(90), math.radians(tilt), 0.0)

        cam.location = (0.0, -4.4 + 0.18 * math.sin(u * math.pi), 0.0)
        sr._configure_out(720, 1280, out_p)
        bpy.ops.render.render(write_still=True)

    _copy_or_render_loop(raw_dir, count, _draw_f)
    return raw_dir


# ---------------------------------------------------------------------------
# Scene 5 Animated (21-27s / 180 frames): Weekly / Monthly / Yearly Wrapped Stack
# ---------------------------------------------------------------------------
def render_s5_animated(manifest: dict[str, str]) -> str:
    raw_dir = os.path.join(FRAMES_DIR, "s5_raw")
    os.makedirs(raw_dir, exist_ok=True)
    count = 180
    if all(os.path.exists(os.path.join(raw_dir, f"frame_{i:04d}.png")) and os.path.getsize(os.path.join(raw_dir, f"frame_{i:04d}.png")) > 6144 for i in range(count)):
        return raw_dir

    sr._clear_eevee_scene(samples=12)
    sr._set_world_solid_or_grad("#FFE66D", "#FF623E", strength=0.88)
    sr._create_uv_quad("S5Bg", (0.0, 2.3, 0.0), (90, 0, 0), 7.5, 13.0, sr._make_textured_plane_mat("S5Hlf", manifest["tex_comic_halftone"], emit_strength=0.58), uv_scale=(2.2, 3.4))

    wk = sr._create_uv_quad("S5_wk", (0.0, 0.65, -3.5), (90, 0, 0), 1.32, 2.08, sr._make_textured_plane_mat("M5W", manifest["wrap_weekly"], emit_strength=0.82))
    yr = sr._create_uv_quad("S5_yr", (0.0, 0.55, -3.5), (90, 0, 0), 1.32, 2.08, sr._make_textured_plane_mat("M5Y", manifest["wrap_yearly"], emit_strength=0.82))
    mo = sr._create_uv_quad("S5_mo", (0.0, -0.15, -3.5), (90, 0, 0), 1.56, 2.45, sr._make_textured_plane_mat("M5M", manifest["wrap_monthly"], emit_strength=0.84))

    decos = [
        sr._create_uv_quad("S5_conf", (-1.05, -0.35, 1.45), (90, -18, 0), 0.85, 0.85, sr._make_textured_plane_mat("M5C", manifest["stk_confetti"], alpha_cutout=True, emit_strength=0.86)),
        sr._create_uv_quad("S5_star", (1.05, -0.35, 1.35), (90, 18, 0), 0.70, 0.70, sr._make_textured_plane_mat("M5S", manifest["stk_star"], alpha_cutout=True, emit_strength=0.86)),
        sr._create_uv_quad("S5_boom", (0.92, -0.55, -1.20), (90, 12, 0), 0.95, 0.95 / 1.48, sr._make_textured_plane_mat("M5B", manifest["stk_sfx_boom"], alpha_cutout=True, emit_strength=0.86)),
    ]

    sr._add_area_light("S5Key", (0.0, -3.5, 2.0), 180.0, "#FFF8F3", rot_deg=(65, 0, 0))
    cam = sr._create_camera("CamS5", (0.0, -4.3, 0.0), (0.0, 0.4, 0.0), lens_mm=34.0)

    def _draw_f(f: int, total: int, out_p: str) -> None:
        u = f / float(total - 1)
        step_u = math.floor(u * 60.0) / 60.0

        def _slide(t0: float, dt: float) -> float:
            r = max(0.0, min(1.0, (u - t0) / dt))
            return 1.0 - (1.0 - r) ** 3.0

        e_wk = _slide(0.04, 0.22)
        e_yr = _slide(0.18, 0.22)
        e_mo = _slide(0.32, 0.24)
        out_t = max(0.0, min(1.0, (u - 0.86) / 0.14))

        wk.location = (-0.82 * e_wk * (1.0 - out_t * 0.6), 0.65, -3.0 + 3.25 * e_wk)
        wk.rotation_euler = (math.radians(90), math.radians(16 * e_wk), math.radians(10 * e_wk))
        yr.location = (0.82 * e_yr * (1.0 - out_t * 0.6), 0.55, -3.0 + 3.15 * e_yr)
        yr.rotation_euler = (math.radians(90), math.radians(-16 * e_yr), math.radians(-10 * e_yr))
        mo.location = (0.0, -0.15, -3.0 + 3.05 * e_mo + out_t * 0.2)
        mo.rotation_euler = (math.radians(90), math.radians(-2 * e_mo), 0.0)

        for idx, do in enumerate(decos):
            p = _slide(0.45 + idx * 0.08, 0.14)
            sc = max(0.001, p * (1.0 - out_t * 0.4))
            do.scale = (sc, sc, sc)
            if idx == 0:
                do.location = (-1.05, -0.35, 1.45 + 0.06 * math.sin(step_u * 14.0))
            elif idx == 1:
                do.location = (1.05, -0.35, 1.35 + 0.06 * math.cos(step_u * 14.0))

        cam.location = (0.0, -4.3 + 0.12 * math.sin(u * math.pi), 0.0)
        sr._configure_out(720, 1280, out_p)
        bpy.ops.render.render(write_still=True)

    _copy_or_render_loop(raw_dir, count, _draw_f)
    return raw_dir


# ---------------------------------------------------------------------------
# Scene 6 Animated (27-32s / 150 frames): Convergence -> Impact Flash -> Clean Finale Hold
# ---------------------------------------------------------------------------
def render_s6_animated(manifest: dict[str, str]) -> str:
    raw_dir = os.path.join(FRAMES_DIR, "s6_raw")
    os.makedirs(raw_dir, exist_ok=True)
    count = 150
    if all(os.path.exists(os.path.join(raw_dir, f"frame_{i:04d}.png")) and os.path.getsize(os.path.join(raw_dir, f"frame_{i:04d}.png")) > 6144 for i in range(count)):
        return raw_dir

    sr._clear_eevee_scene(samples=12)
    sr._set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.95)
    sr._create_uv_quad("LogoBg", (0.0, 2.5, 0.0), (90, 0, 0), 7.5, 13.0, sr._make_textured_plane_mat("LgBgM", manifest["tex_comic_halftone"], emit_strength=0.65), uv_scale=(2.0, 3.0))

    convergers = [
        ("card_comedy", (-1.35, -0.1, 1.45), 0.72, 1.20),
        ("card_gaming", (1.35, 0.1, 1.30), 0.72, 1.20),
        ("stk_pizza", (-1.20, -0.3, -1.05), 0.72, 0.72),
        ("stk_headphones", (1.20, -0.2, -1.10), 0.72, 0.72),
        ("stk_sneaker", (-0.95, 0.2, -0.10), 0.68, 0.68),
        ("stk_dumbbell", (0.95, 0.2, 0.15), 0.68, 0.68),
        ("wrap_monthly", (0.0, 0.35, 1.65), 0.78, 1.22),
    ]
    conv_objs = []
    for k, sl, w, h in convergers:
        m = sr._make_textured_plane_mat(f"LgM_{k}", manifest[k], alpha_cutout=not k.startswith("card_") and not k.startswith("wrap_"), emit_strength=0.84)
        conv_objs.append((sr._create_uv_quad(f"LgO_{k}", sl, (90, 0, 0), w, h, m), sl))

    w_obj = sr._create_uv_quad("HeroFoldedW", (0.0, -0.35, 0.55), (90, 0, 0), 1.55, 1.55, sr._make_textured_plane_mat("FoldedWHeroM", manifest["stk_folded_w"], alpha_cutout=True, emit_strength=0.90))
    bursts = []
    for bi in range(10):
        ang = 2 * math.pi * bi / 10.0
        bk = "stk_star" if bi % 2 == 0 else "stk_confetti"
        o = sr._create_uv_quad(f"Burst_{bi}", (0.0, -0.2, 0.55), (90, 0, 0), 0.46, 0.46, sr._make_textured_plane_mat(f"BurstM_{bi}", manifest[bk], alpha_cutout=True, emit_strength=0.88))
        bursts.append((o, ang))

    sr._add_area_light("S6Key", (0.0, -3.5, 2.0), 185.0, "#FFF8F3", rot_deg=(65, 0, 0))
    sr._create_camera("CamS6", (0.0, -4.4, 0.0), (0.0, 0.3, 0.0), lens_mm=34.0)

    def _draw_f(f: int, total: int, out_p: str) -> None:
        u = f / float(total - 1)
        if u < 0.30:
            t = (u / 0.30) ** 2.2
            for idx, (o, sl) in enumerate(conv_objs):
                o.location = (sl[0] * (1.0 - t), sl[1] * (1.0 - t), sl[2] * (1.0 - t) + 0.55 * t)
                sc = 1.0 - 0.75 * t
                o.scale = (sc, sc, sc)
                o.rotation_euler = (math.radians(90), math.radians(t * 220.0 * (1 if idx % 2 == 0 else -1)), 0.0)
            w_obj.scale = (0.001, 0.001, 0.001)
            for o, _ in bursts:
                o.scale = (0.001, 0.001, 0.001)
        else:
            for o, _ in conv_objs:
                o.scale = (0.001, 0.001, 0.001)
            rt = min(1.0, (u - 0.30) / 0.16)
            over = math.sin(rt * math.pi) * 0.24 * (1.0 - rt)
            sc = rt + over
            w_obj.location = (0.0, -0.35, 0.55)
            w_obj.scale = (sc, sc, sc)
            w_obj.rotation_euler = (math.radians(90), math.radians(4.0 * math.sin(u * 10.0) * (1.0 - rt)), 0.0)
            bt = min(1.0, (u - 0.31) / 0.45)
            be = 1.0 - (1.0 - max(0.0, bt)) ** 2.6
            for bi, (o, ang) in enumerate(bursts):
                rad = 0.2 + 1.85 * be
                o.location = (rad * math.cos(ang), -0.25, 0.55 + rad * math.sin(ang) * 0.72)
                bsc = max(0.001, 1.0 - 0.25 * be)
                o.scale = (bsc, bsc, bsc)
                o.rotation_euler = (math.radians(90), math.radians(bi * 30 + be * 80), 0.0)

        sr._configure_out(720, 1280, out_p)
        bpy.ops.render.render(write_still=True)

    _copy_or_render_loop(raw_dir, count, _draw_f)
    return raw_dir


def main() -> None:
    os.makedirs(PROD_DIR, exist_ok=True)
    manifest = sr._load_manifest()
    t0 = time.perf_counter()

    render_s1_animated(manifest)
    render_s3_animated(manifest)
    render_s4_animated(manifest)
    render_s5_animated(manifest)
    render_s6_animated(manifest)

    wav_path = os.path.join(PROD_DIR, "scrollverse_sfx.wav")
    subprocess.run([sr._sys_python(), os.path.join(SRC_DIR, "scrollverse_audio.py"), wav_path], check=True)
    sr._run_compositor(["--prod-timeline", PROD_DIR, sr.FRAMES_BASE])

    tl_dir = TIMELINE_DIR

    mp4_out = os.path.join(PROD_DIR, "lost_in_the_scrollverse.mp4")
    # Mobile-optimised CRF 23 + maxrate 1050k guarantees crisp comic linework under <= 4.5 MB!
    subprocess.run(
        [
            sr._ffmpeg_path(), "-y",
            "-framerate", "30", "-i", os.path.join(tl_dir, "frame_%04d.png"),
            "-i", wav_path,
            "-c:v", "libx264", "-preset", "medium", "-crf", "23", "-maxrate", "1050k", "-bufsize", "2100k",
            "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "96k", "-shortest", "-movflags", "+faststart",
            mp4_out,
        ],
        check=True,
    )
    mb = os.path.getsize(mp4_out) / (1024.0 * 1024.0)
    print(f"PRODUCTION_INTRO_COMPLETE | size_mb={mb:.2f} | elapsed={time.perf_counter() - t0:.2f}s | out={mp4_out}")


if __name__ == "__main__":
    main()
