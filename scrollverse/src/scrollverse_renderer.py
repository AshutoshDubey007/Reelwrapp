"""WrappiZ: Lost in the Scrollverse — Comic Book x Sticker Universe Preview Renderer.

Combines Blender 5.3 BLENDER_EEVEE (2.5D comic panel geometry, curved tunnel corridors,
true camera plunge, stepped sticker motion, and cel shading) with Pillow 2D Spider-Verse
halftone/kinetic typography, selective RGB separation, and FFmpeg 30fps H.264 output.

Checkpoint Deliverables produced under scrollverse/renders/checkpoint/:
  01_visual_style_board.png        (Palette, textures, typography, and motion rules)
  02_sticker_asset_sheet.png       (Complete 36+ original sticker & card sheet)
  03_storyboard_frames_sheet.png   (6 rendered 9:16 storyboard scenes + standalone frames)
  04_scrollverse_tunnel_preview.mp4 (6.0s / 180f @ 30fps real 3D camera tunnel plunge)
  05_sticker_to_stats_preview.mp4   (4.0s / 120f @ 30fps sticker-to-40/25/20/15% transform)
  06_logo_reveal_preview.mp4        (4.0s / 120f @ 30fps sticker convergence -> Folded-W)
"""

from __future__ import annotations

import json
import math
import os
import shutil
import subprocess
import sys
import time
import bmesh
import bpy

SRC_DIR = os.path.dirname(os.path.abspath(__file__))
if SRC_DIR not in sys.path:
    sys.path.insert(0, SRC_DIR)

ROOT_DIR = os.path.abspath(os.path.join(SRC_DIR, ".."))
ASSETS_DIR = os.path.join(ROOT_DIR, "assets")
OUT_DIR = os.path.join(ROOT_DIR, "renders", "checkpoint")
FRAMES_BASE = os.path.join(OUT_DIR, "_frames")

# Compositing runs via system Python (sticker_library / comic_compositor)

# Also support invoking Blender's bundled python vs system python cleanly for Pillow compositing
STICKER_LIB_PY = os.path.join(SRC_DIR, "sticker_library.py")
COMPOSITOR_PY = os.path.join(SRC_DIR, "comic_compositor.py")


def _sys_python() -> str:
    return shutil.which("python") or r"C:\Users\Ashutosh\AppData\Local\Programs\Python\Python312\python.exe"


def _ffmpeg_path() -> str:
    found = shutil.which("ffmpeg")
    if found:
        return found
    candidate = os.path.expandvars(
        r"%LOCALAPPDATA%\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.1-full_build\bin\ffmpeg.exe"
    )
    if os.path.exists(candidate):
        return candidate
    raise RuntimeError("ffmpeg executable not found")


def _hex_rgba(hex_str: str, alpha: float = 1.0) -> tuple[float, float, float, float]:
    h = hex_str.lstrip("#")
    r = int(h[0:2], 16) / 255.0
    g = int(h[2:4], 16) / 255.0
    b = int(h[4:6], 16) / 255.0
    return (pow(r, 2.2), pow(g, 2.2), pow(b, 2.2), alpha)


def _clear_eevee_scene(samples: int = 16) -> None:
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "BLENDER_EEVEE"
    scene.eevee.taa_render_samples = samples
    scene.eevee.use_raytracing = False
    scene.eevee.use_shadows = True
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
    if scene.world is None:
        scene.world = bpy.data.worlds.new("ComicWorld")
    scene.world.use_nodes = True


def _set_world_solid_or_grad(hex_top: str, hex_bot: str, strength: float = 1.0) -> None:
    world = bpy.context.scene.world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    bg.inputs["Strength"].default_value = strength
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.25
    ramp.color_ramp.elements[0].color = _hex_rgba(hex_bot, 1.0)
    ramp.color_ramp.elements[1].position = 0.80
    ramp.color_ramp.elements[1].color = _hex_rgba(hex_top, 1.0)
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])


def _make_cel_material(name: str, hex_color: str, emit: float = 0.35) -> bpy.types.Material:
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = _hex_rgba(hex_color, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.90
    bsdf.inputs["Specular IOR Level"].default_value = 0.05
    if emit > 0.0:
        bsdf.inputs["Emission Color"].default_value = _hex_rgba(hex_color, 1.0)
        bsdf.inputs["Emission Strength"].default_value = emit
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def _make_textured_plane_mat(name: str, img_path: str, alpha_cutout: bool = False, emit_strength: float = 0.72) -> bpy.types.Material:
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 0.88
    bsdf.inputs["Specular IOR Level"].default_value = 0.04
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(img_path, check_existing=True)
    tex.extension = "REPEAT" if not alpha_cutout else "EXTEND"

    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
    bsdf.inputs["Emission Strength"].default_value = emit_strength
    if alpha_cutout:
        nt.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return mat


def _create_uv_quad(
    name: str,
    loc: tuple[float, float, float],
    rot_deg: tuple[float, float, float],
    width: float,
    height: float,
    mat: bpy.types.Material,
    uv_scale: tuple[float, float] = (1.0, 1.0),
) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.verify()
    hw, hh = width * 0.5, height * 0.5
    v0 = bm.verts.new((-hw, -hh, 0.0))
    v1 = bm.verts.new((hw, -hh, 0.0))
    v2 = bm.verts.new((hw, hh, 0.0))
    v3 = bm.verts.new((-hw, hh, 0.0))
    f = bm.faces.new((v0, v1, v2, v3))
    su, sv = uv_scale
    for lp, uv in zip(f.loops, [(0.0, 0.0), (su, 0.0), (su, sv), (0.0, sv)]):
        lp[uv_layer].uv = uv
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.location = loc
    obj.rotation_euler = tuple(math.radians(a) for a in rot_deg)
    obj.data.materials.append(mat)
    return obj


def _create_box(name: str, loc, scale, mat, rot_deg=(0.0, 0.0, 0.0)) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.location = loc
    obj.scale = scale
    obj.rotation_euler = tuple(math.radians(a) for a in rot_deg)
    obj.data.materials.append(mat)
    return obj


def _create_camera(name: str, loc, target, lens_mm: float = 28.0) -> bpy.types.Object:
    cdata = bpy.data.cameras.new(name)
    cdata.lens = lens_mm
    cdata.clip_start = 0.05
    cdata.clip_end = 200.0
    cobj = bpy.data.objects.new(name, cdata)
    bpy.context.collection.objects.link(cobj)
    cobj.location = loc

    tgt = bpy.data.objects.new(f"{name}_Target", None)
    bpy.context.collection.objects.link(tgt)
    tgt.location = target
    tr = cobj.constraints.new("TRACK_TO")
    tr.target = tgt
    tr.track_axis = "TRACK_NEGATIVE_Z"
    tr.up_axis = "UP_Y"
    bpy.context.scene.camera = cobj
    return cobj


def _add_area_light(name: str, loc, energy: float, hex_col: str, rot_deg=(0, 0, 0), size=4.0):
    ld = bpy.data.lights.new(name, "AREA")
    ld.energy = energy
    ld.color = _hex_rgba(hex_col)[:3]
    ld.size = size
    lo = bpy.data.objects.new(name, ld)
    bpy.context.collection.objects.link(lo)
    lo.location = loc
    lo.rotation_euler = tuple(math.radians(a) for a in rot_deg)
    return lo


def _configure_out(w: int, h: int, path: str) -> None:
    s = bpy.context.scene
    s.render.resolution_x = w
    s.render.resolution_y = h
    s.render.resolution_percentage = 100
    s.render.image_settings.file_format = "PNG"
    s.render.filepath = path


def _load_manifest() -> dict[str, str]:
    subprocess.run([_sys_python(), STICKER_LIB_PY], check=True)
    with open(os.path.join(ASSETS_DIR, "sticker_manifest.json"), "r", encoding="utf-8") as fp:
        return json.load(fp)


def _run_compositor(args: list[str]) -> None:
    subprocess.run([_sys_python(), COMPOSITOR_PY] + args, check=True)


# ---------------------------------------------------------------------------
# Render Individual 9:16 Scene Stills (for 6-Panel Storyboard Sheet + Inspection)
# ---------------------------------------------------------------------------
def render_scene1_still(manifest: dict[str, str], out_path: str) -> None:
    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.95)
    _create_uv_quad("S1Page", (0.0, 2.2, 0.0), (90, 0, 0), 7.0, 12.0, _make_textured_plane_mat("S1Bg", manifest["tex_comic_halftone"], alpha_cutout=False, emit_strength=0.45), uv_scale=(2.0, 3.0))

    # Stepped angled smartphone center + comic sticker cloud orbiting in 2.5D depth
    ph_mat = _make_textured_plane_mat("PhoneS", manifest["stk_smartphone"], alpha_cutout=True, emit_strength=0.82)
    _create_uv_quad("HeroPhone", (0.0, 0.20, -0.05), (90, -8, 0), 1.55, 1.55, ph_mat)

    orbit = [
        ("stk_notif_bell", (-0.95, 0.45, 1.25), (90, -14, 0), 0.72),
        ("stk_heart", (0.98, 0.35, 1.15), (90, 16, 0), 0.70),
        ("stk_play_btn", (-0.92, 0.30, -0.82), (90, 12, 0), 0.68),
        ("stk_clock_day", (0.96, 0.40, -0.95), (90, -12, 0), 0.72),
        ("stk_sfx_buzz", (-0.78, -0.25, 0.55), (90, -10, 0), 0.92),
        ("stk_sfx_swipe", (0.78, -0.30, -0.35), (90, 8, 0), 0.95),
        ("stk_sfx_whoosh", (0.02, -0.20, -1.35), (90, -4, 0), 1.05),
        ("stk_speech_just_one_more", (0.0, -0.15, 1.72), (90, 3, 0), 1.85),
    ]
    for key, loc, rot, sc in orbit:
        aspect = 1.67 if "speech" in key or "sfx" in key else 1.0
        h_s = sc / aspect
        _create_uv_quad(f"S1_{key}", loc, rot, sc, h_s, _make_textured_plane_mat(f"M_{key}", manifest[key], alpha_cutout=True, emit_strength=0.82))

    # Comic speed strips radiating behind phone
    ink_m = _make_cel_material("InkLine", "#171717", emit=0.1)
    for i in range(14):
        ang = i * (2 * math.pi / 14.0)
        _create_box(f"Ray_{i}", (2.2 * math.cos(ang), 1.6, 2.2 * math.sin(ang)), (1.4, 0.02, 0.035), ink_m, rot_deg=(0, math.degrees(-ang), 0))

    _add_area_light("S1Key", (0.0, -3.5, 2.2), 180.0, "#FFF8F3", rot_deg=(65, 0, 0))
    _create_camera("CamS1", (0.0, -4.3, 0.05), (0.0, 0.5, 0.0), lens_mm=34.0)
    _configure_out(720, 1280, out_path)
    bpy.ops.render.render(write_still=True)


def render_scene3_time_jump(manifest: dict[str, str], out_path: str) -> None:
    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#24154F", "#7138E8", strength=0.85)
    # Split comic panels: upper butter yellow day vs lower electric purple midnight!
    _create_uv_quad("DayPanel", (-0.55, 2.0, 1.45), (90, 8, 0), 5.0, 3.6, _make_cel_material("DayY", "#FFE66D", emit=0.65))
    _create_uv_quad("SplitLine", (0.0, 1.92, 0.15), (90, 8, 0), 6.2, 0.10, _make_cel_material("SplitInk", "#171717", emit=0.1))
    _create_uv_quad("NightPanel", (0.15, 2.1, -1.25), (90, 8, 0), 6.0, 4.0, _make_textured_plane_mat("NightChk", manifest["tex_comic_checker"], emit_strength=0.45), uv_scale=(2.0, 2.0))

    items = [
        ("stk_clock_day", (-0.06, -0.35, 0.08), (90, -14, 0), 1.48, 1.48),
        ("stk_alarm_clock", (0.94, -0.25, -0.78), (90, 14, 0), 0.84, 0.84),
        ("stk_calendar_page", (-0.96, 0.15, 0.42), (90, -18, 0), 0.78, 0.78),
        ("stk_crescent_moon", (0.98, 0.25, 0.56), (90, 10, 0), 0.74, 0.74),
        ("stk_coffee_cup", (-0.90, -0.15, -0.82), (90, -12, 0), 0.80, 0.80),
        ("stk_speech_what_time", (0.0, -0.45, 1.18), (90, 2, 0), 1.75, 1.04),
        ("stk_chart_bars", (0.02, -0.30, -0.98), (90, 0, 0), 0.86, 0.86),
    ]
    for k, loc, rot, w, h in items:
        _create_uv_quad(f"S3_{k}", loc, rot, w, h, _make_textured_plane_mat(f"M3_{k}", manifest[k], alpha_cutout=True, emit_strength=0.82))

    _add_area_light("S3Light", (0.0, -3.6, 1.6), 200.0, "#FFF8F3", rot_deg=(70, 0, 0))
    _create_camera("CamS3", (0.0, -4.4, 0.0), (0.0, 0.4, 0.0), lens_mm=34.0)
    _configure_out(720, 1280, out_path)
    bpy.ops.render.render(write_still=True)
    _run_compositor(["--scene3-time", out_path])


def render_scene5_wrapped_cards(manifest: dict[str, str], out_path: str) -> None:
    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#FFE66D", "#FF623E", strength=0.88)
    _create_uv_quad("S5Bg", (0.0, 2.3, 0.0), (90, 0, 0), 7.5, 13.0, _make_textured_plane_mat("S5Hlf", manifest["tex_comic_halftone"], emit_strength=0.58), uv_scale=(2.2, 3.4))

    # Weekly, Monthly, Yearly 2.5D stacked comic cards with elastic fan angle!
    cards = [
        ("wrap_weekly", (-0.82, 0.65, 0.25), (90, 16, 10), 1.32, 2.08),
        ("wrap_yearly", (0.82, 0.55, 0.15), (90, -16, -10), 1.32, 2.08),
        ("wrap_monthly", (0.0, -0.15, 0.05), (90, -2, 0), 1.56, 2.45),
    ]
    for ck, loc, rot, w, h in cards:
        _create_uv_quad(f"S5_{ck}", loc, rot, w, h, _make_textured_plane_mat(f"M5_{ck}", manifest[ck], emit_strength=0.80))

    decos = [
        ("stk_confetti", (-1.05, -0.35, 1.45), (90, -18, 0), 0.85),
        ("stk_star", (1.05, -0.35, 1.35), (90, 18, 0), 0.70),
        ("stk_sfx_boom", (0.92, -0.55, -1.20), (90, 12, 0), 0.95),
    ]
    for dk, loc, rot, sc in decos:
        h_s = sc / 1.48 if "sfx" in dk else sc
        _create_uv_quad(f"S5_{dk}", loc, rot, sc, h_s, _make_textured_plane_mat(f"M5_{dk}", manifest[dk], alpha_cutout=True, emit_strength=0.85))

    _add_area_light("S5Key", (0.0, -3.5, 2.0), 180.0, "#FFF8F3", rot_deg=(65, 0, 0))
    _create_camera("CamS5", (0.0, -4.3, 0.0), (0.0, 0.4, 0.0), lens_mm=34.0)
    _configure_out(720, 1280, out_path)
    bpy.ops.render.render(write_still=True)
    _run_compositor(["--scene5-wrapped", out_path])


# ---------------------------------------------------------------------------
# Animated Deliverable 4: Scrollverse Comic Tunnel Preview (6s / 180f @ 30fps)
# ---------------------------------------------------------------------------
def _build_comic_tunnel(manifest: dict[str, str]):
    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#171717", "#7138E8", strength=0.72)

    # Angular 8-sided Comic Panel Corridor (NO circular wireframe/neon rings!) running 48m along -Z
    corridor_mesh = bpy.data.meshes.new("ComicCorridor")
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.verify()
    sides = 8
    z_steps = 36
    z0, z1 = 6.0, -42.0
    verts_ring = []
    for iz in range(z_steps):
        tz = iz / float(z_steps - 1)
        z = z0 + tz * (z1 - z0)
        cx = 0.55 * math.sin(tz * 4.5)
        cy = 0.40 * math.cos(tz * 3.8)
        twist = tz * 0.85
        r_base = 3.9 - tz * 1.1
        row = []
        for iside in range(sides):
            ang = twist + 2.0 * math.pi * iside / sides
            row.append(bm.verts.new((cx + r_base * math.cos(ang), cy + r_base * math.sin(ang), z)))
        verts_ring.append((tz, row))

    for iz in range(z_steps - 1):
        tz0, r0 = verts_ring[iz]
        tz1, r1 = verts_ring[iz + 1]
        for iside in range(sides):
            ns = (iside + 1) % sides
            f = bm.faces.new((r0[iside], r0[ns], r1[ns], r1[iside]))
            u0, u1 = iside / float(sides) * 2.0, (iside + 1) / float(sides) * 2.0
            v0, v1 = tz0 * 6.0, tz1 * 6.0
            for lp, uv in zip(f.loops, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]):
                lp[uv_layer].uv = uv
    bm.to_mesh(corridor_mesh)
    bm.free()
    corridor = bpy.data.objects.new("ComicCorridor", corridor_mesh)
    bpy.context.collection.objects.link(corridor)
    corridor.data.materials.append(_make_textured_plane_mat("ComicCheckerMat", manifest["tex_comic_checker"], emit_strength=0.52))

    # Torn-paper / solid comic accent rib frames along corridor seams (angular comic panel borders!)
    ink_mat = _make_cel_material("PanelInk", "#171717", emit=0.05)
    cream_mat = _make_cel_material("TornPaper", "#FFF8F3", emit=0.65)
    yellow_mat = _make_cel_material("SpeedYellow", "#FFE66D", emit=0.85)
    coral_mat = _make_cel_material("SpeedCoral", "#FF623E", emit=0.85)
    pink_mat = _make_cel_material("SpeedPink", "#FF4F9A", emit=0.85)

    # 9 Fictional Illustrated Reel Cards sweeping close past camera and behind it!
    card_keys = [
        "card_comedy", "card_gaming", "card_fitness", "card_tech", "card_travel",
        "card_food", "card_animals", "card_music", "card_fashion",
    ]
    float_cards: list[tuple[bpy.types.Object, tuple, tuple, int]] = []
    for idx in range(27):
        ck = card_keys[idx % 9]
        ang = idx * 1.12 + 0.35
        layer = idx % 3  # 0=close edge swoop, 1=midground, 2=deep center stream
        rad = [1.85, 1.32, 0.85][layer]
        z = 1.5 - idx * 1.55
        tz = (z0 - z) / (z0 - z1)
        cx = 0.55 * math.sin(tz * 4.5)
        cy = 0.40 * math.cos(tz * 3.8)
        sc = [1.18, 0.92, 0.68][layer]
        mat = _make_textured_plane_mat(f"TunnelCardMat_{idx}", manifest[ck], emit_strength=0.80)
        q = _create_uv_quad(
            f"ReelCard_{idx}",
            (cx + rad * math.cos(ang), cy + rad * math.sin(ang), z),
            (18 - (idx % 3) * 14, -22 + (idx % 4) * 14, idx * 24),
            0.68 * sc,
            1.14 * sc,
            mat,
        )
        float_cards.append((q, (cx + rad * math.cos(ang), cy + rad * math.sin(ang), z), (18, -22, idx * 24), idx))

    # Die-Cut Stickers & Arrows orbiting with stepped Spider-Verse motion
    stk_keys = [
        "stk_comedy_emoji", "stk_controller", "stk_dumbbell", "stk_pizza", "stk_headphones",
        "stk_sneaker", "stk_lightning", "stk_star", "stk_arrow", "stk_sfx_swipe",
    ]
    float_stickers: list[tuple[bpy.types.Object, tuple, float]] = []
    for sidx in range(30):
        sk = stk_keys[sidx % len(stk_keys)]
        ang = sidx * 1.58 + 0.8
        rad = 1.15 + (sidx % 4) * 0.42
        z = 0.5 - sidx * 1.35
        tz = (z0 - z) / (z0 - z1)
        cx = 0.55 * math.sin(tz * 4.5)
        cy = 0.40 * math.cos(tz * 3.8)
        asp = 1.48 if "sfx" in sk else 1.0
        sc = 0.62 + (sidx % 3) * 0.14
        mat = _make_textured_plane_mat(f"TStk_{sidx}", manifest[sk], alpha_cutout=True, emit_strength=0.85)
        obj = _create_uv_quad(f"FloatStk_{sidx}", (cx + rad * math.cos(ang), cy + rad * math.sin(ang), z), (0, 0, sidx * 19), sc, sc / asp, mat)
        float_stickers.append((obj, (cx + rad * math.cos(ang), cy + rad * math.sin(ang), z), sidx * 0.7))

    # Comic Speed Lines & Torn-Paper Rectangular Strips streaking forward around the rim
    speed_strips = []
    strip_mats = [cream_mat, yellow_mat, coral_mat, pink_mat, ink_mat]
    for p in range(42):
        ang = p * 1.42
        rad = 2.0 + (p % 3) * 0.38
        z = 2.0 - p * 0.95
        tz = (z0 - z) / (z0 - z1)
        cx = 0.55 * math.sin(tz * 4.5)
        cy = 0.40 * math.cos(tz * 3.8)
        box = _create_box(f"ComicStreak_{p}", (cx + rad * math.cos(ang), cy + rad * math.sin(ang), z), (0.045, 0.045, 0.75), strip_mats[p % 5])
        speed_strips.append(box)

    cam = _create_camera("CamTunnel", (0.55 * math.sin(0.5), 0.40 * math.cos(0.4), 3.6), (0.0, 0.0, -8.0), lens_mm=24.0)
    return cam, float_cards, float_stickers


def render_tunnel_preview(manifest: dict[str, str], force_frames: bool = False) -> tuple[str, str]:
    raw_dir = os.path.join(FRAMES_BASE, "tunnel_raw")
    comp_dir = os.path.join(FRAMES_BASE, "tunnel_comp")
    os.makedirs(raw_dir, exist_ok=True)
    os.makedirs(comp_dir, exist_ok=True)

    cam, float_cards, float_stickers = _build_comic_tunnel(manifest)
    cam_tgt = bpy.data.objects.get("CamTunnel_Target")
    total_frames = 180  # 6.0s @ 30 FPS

    for f in range(total_frames):
        raw_p = os.path.join(raw_dir, f"frame_{f:04d}.png")
        comp_p = os.path.join(comp_dir, f"frame_{f:04d}.png")
        if not force_frames and os.path.exists(raw_p) and os.path.getsize(raw_p) > 6144:
            shutil.copy2(raw_p, comp_p)
            continue

        u = f / float(total_frames - 1)
        # Smooth camera plunge along the winding comic tunnel!
        cam_z = 3.2 - u * 29.0
        tz = (6.0 - cam_z) / 48.0
        cx = 0.55 * math.sin(tz * 4.5)
        cy = 0.40 * math.cos(tz * 3.8)
        cam.location = (cx + 0.14 * math.sin(u * 9.0), cy + 0.12 * math.cos(u * 8.0), cam_z)
        cam.data.lens = 24.5 - 2.0 * math.sin(u * math.pi)
        if cam_tgt is not None:
            tz_t = (6.0 - (cam_z - 9.0)) / 48.0
            cam_tgt.location = (0.55 * math.sin(tz_t * 4.5), 0.40 * math.cos(tz_t * 3.8), cam_z - 9.0)

        # Stepped Spider-Verse 12fps animation cadence for stickers & cards while camera glides smoothly at 30fps!
        stepped_u = math.floor(u * 72.0) / 72.0
        for obj, base_loc, base_rot, idx in float_cards:
            obj.rotation_euler = tuple(
                math.radians(a) for a in (
                    base_rot[0] + 10.0 * math.sin(stepped_u * 10.0 + idx),
                    base_rot[1] + 14.0 * math.cos(stepped_u * 8.0 + idx),
                    base_rot[2] + stepped_u * 42.0,
                )
            )
        for obj, base_loc, phase in float_stickers:
            bob = 0.12 * math.sin(stepped_u * 12.0 + phase)
            obj.location = (base_loc[0], base_loc[1] + bob, base_loc[2])
            obj.rotation_euler = (0.0, 0.0, math.radians(18.0 * math.sin(stepped_u * 9.0 + phase)))

        _configure_out(720, 1280, raw_p)
        bpy.ops.render.render(write_still=True)
        shutil.copy2(raw_p, comp_p)

    # Batch-apply kinetic typography ("ONE MORE...", "AND ANOTHER...", 12->47->128->247, torn edges + RGB flash!)
    _run_compositor(["--tunnel-batch", comp_dir, str(total_frames)])

    # Extract Scene 2 storyboard frame (frame_0096) for sheet!
    s2_still = os.path.join(OUT_DIR, "scene_2_scrollverse.png")
    shutil.copy2(os.path.join(comp_dir, "frame_0096.png"), s2_still)

    mp4_out = os.path.join(OUT_DIR, "04_scrollverse_tunnel_preview.mp4")
    subprocess.run(
        [
            _ffmpeg_path(), "-y", "-framerate", "30", "-i", os.path.join(comp_dir, "frame_%04d.png"),
            "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p", "-movflags", "+faststart", mp4_out,
        ],
        check=True,
    )
    return mp4_out, s2_still


# ---------------------------------------------------------------------------
# Animated Deliverable 5: Sticker-to-Statistics Preview (4s / 120f @ 30fps)
# ---------------------------------------------------------------------------
def render_sticker_to_stats_preview(manifest: dict[str, str], force_frames: bool = False) -> tuple[str, str]:
    raw_dir = os.path.join(FRAMES_BASE, "stats_raw")
    comp_dir = os.path.join(FRAMES_BASE, "stats_comp")
    os.makedirs(raw_dir, exist_ok=True)
    os.makedirs(comp_dir, exist_ok=True)

    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.92)
    _create_uv_quad("StatsBg", (0.0, 2.5, 0.0), (90, 0, 0), 7.5, 13.0, _make_textured_plane_mat("StBgM", manifest["tex_comic_halftone"], emit_strength=0.60), uv_scale=(2.2, 3.2))

    # 8 floating category stickers that bounce around space, then snap onto left column of chart rows!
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
    for k, start_loc, end_loc, sc in specs:
        m = _make_textured_plane_mat(f"S4M_{k}", manifest[k], alpha_cutout=True, emit_strength=0.84)
        o = _create_uv_quad(f"S4O_{k}", start_loc, (90, 0, 0), sc, sc, m)
        objs.append((o, start_loc, end_loc, sc))

    _add_area_light("S4Key", (0.0, -3.5, 1.8), 180.0, "#FFF8F3", rot_deg=(68, 0, 0))
    cam = _create_camera("CamS4", (0.0, -4.4, 0.0), (0.0, 0.3, 0.0), lens_mm=34.0)
    total_frames = 120  # 4.0s @ 30 FPS

    for f in range(total_frames):
        raw_p = os.path.join(raw_dir, f"frame_{f:04d}.png")
        comp_p = os.path.join(comp_dir, f"frame_{f:04d}.png")
        if not force_frames and os.path.exists(raw_p) and os.path.getsize(raw_p) > 6144:
            shutil.copy2(raw_p, comp_p)
            continue

        u = f / float(total_frames - 1)
        # 0.0..0.42: playful bouncing orbit; 0.42..0.72: smooth snap into chart docks; 0.72..1.0: hold & grow bars!
        snap_t = max(0.0, min(1.0, (u - 0.36) / 0.34))
        ease = 1.0 - (1.0 - snap_t) ** 3.0
        step_u = math.floor(u * 48.0) / 48.0

        for idx, (o, s_loc, e_loc, sc) in enumerate(objs):
            orbit_x = 0.25 * math.cos(step_u * 8.0 + idx) * (1.0 - ease)
            orbit_z = 0.22 * math.sin(step_u * 7.0 + idx) * (1.0 - ease)
            x = s_loc[0] * (1.0 - ease) + e_loc[0] * ease + orbit_x
            y = s_loc[1] * (1.0 - ease) + e_loc[1] * ease
            z = s_loc[2] * (1.0 - ease) + e_loc[2] * ease + orbit_z
            o.location = (x, y, z)
            scale_mul = 1.0 - 0.38 * ease if idx < 4 else (1.0 - 0.15 * ease)
            o.scale = (scale_mul, scale_mul, scale_mul)
            tilt = (14.0 * math.sin(step_u * 9.0 + idx)) * (1.0 - ease)
            o.rotation_euler = (math.radians(90), math.radians(tilt), 0.0)

        cam.location = (0.0, -4.4 + 0.18 * math.sin(u * math.pi), 0.0)
        _configure_out(720, 1280, raw_p)
        bpy.ops.render.render(write_still=True)
        shutil.copy2(raw_p, comp_p)

    _run_compositor(["--stats-batch", comp_dir, str(total_frames)])
    s4_still = os.path.join(OUT_DIR, "scene_4_scroll_dna.png")
    shutil.copy2(os.path.join(comp_dir, "frame_0110.png"), s4_still)

    mp4_out = os.path.join(OUT_DIR, "05_sticker_to_stats_preview.mp4")
    subprocess.run(
        [
            _ffmpeg_path(), "-y", "-framerate", "30", "-i", os.path.join(comp_dir, "frame_%04d.png"),
            "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p", "-movflags", "+faststart", mp4_out,
        ],
        check=True,
    )
    return mp4_out, s4_still


# ---------------------------------------------------------------------------
# Animated Deliverable 6: WrappiZ Logo Reveal Preview (4s / 120f @ 30fps)
# ---------------------------------------------------------------------------
def render_logo_reveal_preview(manifest: dict[str, str], force_frames: bool = False) -> tuple[str, str]:
    raw_dir = os.path.join(FRAMES_BASE, "logo_raw")
    comp_dir = os.path.join(FRAMES_BASE, "logo_comp")
    os.makedirs(raw_dir, exist_ok=True)
    os.makedirs(comp_dir, exist_ok=True)

    _clear_eevee_scene(samples=16)
    _set_world_solid_or_grad("#FFF8F3", "#FFE66D", strength=0.95)
    _create_uv_quad("LogoBg", (0.0, 2.5, 0.0), (90, 0, 0), 7.5, 13.0, _make_textured_plane_mat("LgBgM", manifest["tex_comic_halftone"], emit_strength=0.65), uv_scale=(2.0, 3.0))

    # Converging stickers & Reel cards that spiral rapidly into center -> impact flash -> burst into stars + Folded W!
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
        m = _make_textured_plane_mat(f"LgM_{k}", manifest[k], alpha_cutout=not k.startswith("card_") and not k.startswith("wrap_"), emit_strength=0.84)
        o = _create_uv_quad(f"LgO_{k}", sl, (90, 0, 0), w, h, m)
        conv_objs.append((o, sl))

    w_mat = _make_textured_plane_mat("FoldedWHeroM", manifest["stk_folded_w"], alpha_cutout=True, emit_strength=0.90)
    w_obj = _create_uv_quad("HeroFoldedW", (0.0, -0.35, 0.42), (90, 0, 0), 1.55, 1.55, w_mat)

    bursts = []
    for bi in range(10):
        ang = 2 * math.pi * bi / 10.0
        bk = "stk_star" if bi % 2 == 0 else "stk_confetti"
        m = _make_textured_plane_mat(f"BurstM_{bi}", manifest[bk], alpha_cutout=True, emit_strength=0.88)
        o = _create_uv_quad(f"Burst_{bi}", (0.0, -0.2, 0.42), (90, 0, 0), 0.48, 0.48, m)
        bursts.append((o, ang))

    _add_area_light("S6Key", (0.0, -3.5, 2.0), 185.0, "#FFF8F3", rot_deg=(65, 0, 0))
    cam = _create_camera("CamS6", (0.0, -4.4, 0.0), (0.0, 0.3, 0.0), lens_mm=34.0)
    total_frames = 120  # 4.0s @ 30 FPS

    for f in range(total_frames):
        raw_p = os.path.join(raw_dir, f"frame_{f:04d}.png")
        comp_p = os.path.join(comp_dir, f"frame_{f:04d}.png")
        if not force_frames and os.path.exists(raw_p) and os.path.getsize(raw_p) > 6144:
            shutil.copy2(raw_p, comp_p)
            continue

        u = f / float(total_frames - 1)
        # 0.0..0.42: Converge rapidly to center (0, -0.3, 0.42); 0.42..1.0: reveal Folded-W + radial confetti burst!
        if u < 0.42:
            t = (u / 0.42) ** 2.2
            for idx, (o, sl) in enumerate(conv_objs):
                o.location = (sl[0] * (1.0 - t), sl[1] * (1.0 - t), sl[2] * (1.0 - t) + 0.42 * t)
                sc = 1.0 - 0.72 * t
                o.scale = (sc, sc, sc)
                o.rotation_euler = (math.radians(90), math.radians(t * 280.0 * (1 if idx % 2 == 0 else -1)), 0.0)
            w_obj.scale = (0.001, 0.001, 0.001)
            for b, _ in bursts:
                b.scale = (0.001, 0.001, 0.001)
        else:
            for o, _ in conv_objs:
                o.scale = (0.001, 0.001, 0.001)
            p = min(1.0, (u - 0.42) / 0.25)
            # Elastic pop settle for Folded-W emblem
            pop = 1.0 + 0.22 * math.sin(p * math.pi) * (1.0 - p)
            w_sc = (0.2 + 0.8 * min(1.0, p * 1.4)) * pop
            w_obj.scale = (w_sc, w_sc, w_sc)
            w_obj.location = (0.0, -0.35, 0.50)
            step_p = math.floor(u * 36.0) / 36.0
            for idx, (b, ang) in enumerate(bursts):
                rad = 0.55 + 1.05 * min(1.0, (u - 0.42) / 0.35)
                b.location = (rad * math.cos(ang), -0.25, 0.50 + rad * math.sin(ang))
                b_sc = max(0.35, 0.95 - 0.25 * (u - 0.42))
                b.scale = (b_sc, b_sc, b_sc)
                b.rotation_euler = (math.radians(90), math.radians(step_p * 180.0 + idx * 32.0), 0.0)

        cam.location = (0.0, -4.4 + (0.35 if u >= 0.40 and u < 0.46 else 0.0), 0.0)
        _configure_out(720, 1280, raw_p)
        bpy.ops.render.render(write_still=True)
        shutil.copy2(raw_p, comp_p)

    _run_compositor(["--logo-batch", comp_dir, str(total_frames)])
    s6_still = os.path.join(OUT_DIR, "scene_6_wrappiz_reveal.png")
    shutil.copy2(os.path.join(comp_dir, "frame_0115.png"), s6_still)

    mp4_out = os.path.join(OUT_DIR, "06_logo_reveal_preview.mp4")
    subprocess.run(
        [
            _ffmpeg_path(), "-y", "-framerate", "30", "-i", os.path.join(comp_dir, "frame_%04d.png"),
            "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p", "-movflags", "+faststart", mp4_out,
        ],
        check=True,
    )
    return mp4_out, s6_still


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    only: set[str] | None = None
    if "--only" in sys.argv:
        idx = sys.argv.index("--only")
        if idx + 1 < len(sys.argv):
            only = {s.strip() for s in sys.argv[idx + 1].split(",") if s.strip()}
    force_frames = "--force-frames" in sys.argv

    manifest = _load_manifest()
    t0 = time.perf_counter()

    # Stills 1 & 2 (Visual Style Board & Sticker Asset Sheet via Compositor)
    if only is None or "1" in only:
        _run_compositor(["--style-board", os.path.join(OUT_DIR, "01_visual_style_board.png")])
    if only is None or "2" in only:
        _run_compositor(["--sticker-sheet", os.path.join(OUT_DIR, "02_sticker_asset_sheet.png")])

    # Scene 1, 3, 5 Stills + Animated 4, 5, 6 (which produce Scene 2, 4, 6 frames!)
    s1 = os.path.join(OUT_DIR, "scene_1_just_one_more.png")
    s2 = os.path.join(OUT_DIR, "scene_2_scrollverse.png")
    s3 = os.path.join(OUT_DIR, "scene_3_time_jump.png")
    s4 = os.path.join(OUT_DIR, "scene_4_scroll_dna.png")
    s5 = os.path.join(OUT_DIR, "scene_5_wrapped.png")
    s6 = os.path.join(OUT_DIR, "scene_6_wrappiz_reveal.png")

    if only is None or "3" in only or "all" in only:
        render_scene1_still(manifest, s1)
        render_scene3_time_jump(manifest, s3)
        render_scene5_wrapped_cards(manifest, s5)

    if only is None or "4" in only:
        render_tunnel_preview(manifest, force_frames=force_frames)
    if only is None or "5" in only:
        render_sticker_to_stats_preview(manifest, force_frames=force_frames)
    if only is None or "6" in only:
        render_logo_reveal_preview(manifest, force_frames=force_frames)

    if only is None or "sheet" in only or "3" in only or "6" in only:
        if all(os.path.exists(p) for p in (s1, s2, s3, s4, s5, s6)):
            _run_compositor(["--storyboard-sheet", os.path.join(OUT_DIR, "03_storyboard_frames_sheet.png"), s1, s2, s3, s4, s5, s6])

    print(f"SCROLLVERSE_CHECKPOINT_COMPLETE | elapsed={time.perf_counter() - t0:.2f}s")


if __name__ == "__main__":
    main()
