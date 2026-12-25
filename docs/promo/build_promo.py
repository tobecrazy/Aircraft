"""Build the Aircraft vertical promo and render it with Blender.

Output: 1080 x 1920 px, 30 fps, 15 s (450 frames), vertical.

All artwork comes from the shipped game sprites in
app/src/main/res/drawable; the scene itself is procedural, so the promo can be
rebuilt after an art change with one command.

Timeline
--------
   1- 42  starfield fades in, slow push-in
  34- 92  jet climbs in from the bottom edge, engine flame on
  96-158  first wave: four enemies, missiles, hits
 146-206  second wave: five enemies, wider spread
 200-250  third wave: six enemies, denser fire
 250-298  boss descends, screen shake, red under-glow
 300-330  boss volley, near-miss explosions, jet evasion
 332-352  boss destroyed, white flash
 346-368  veil fades to black
 372-450  title card: wordmark, tagline, slow push-in

Usage (Blender 4.2+ / 5.x, from the repository root)
---------------------------------------------------
  blender -b --python docs/promo/build_promo.py -- --save
  blender -b --python docs/promo/build_promo.py -- --mp4
  blender -b --python docs/promo/build_promo.py -- --poster 420
  blender -b --python docs/promo/build_promo.py -- --png --preview
  blender -b --python docs/promo/build_promo.py -- --mp4 --engine cycles
"""

import argparse
import math
import os
import random
import sys
from pathlib import Path

import bpy

ROOT = Path(__file__).resolve().parents[2]
SPRITES = ROOT / "app" / "src" / "main" / "res" / "drawable"
HERE = Path(__file__).resolve().parent
OUT = HERE / "out"

# --------------------------------------------------------------------------- #
# Frame layout: 1 blender unit = 100 px, so the portrait frame is 10.8 x 19.2
# --------------------------------------------------------------------------- #
FPS = 30
FRAME_START = 1
FRAME_END = 450
FRAME_W = 10.8
FRAME_H = 19.2
HALF_W = FRAME_W / 2.0
HALF_H = FRAME_H / 2.0

# Story beats (frames)
BG_IN = (1, 34)
JET_IN = (18, 78)
BOSS_IN = (250, 298)
BOSS_CHARGE = 300
BOSS_DEATH = 332
FLASH = 336
VEIL = (346, 368)
TITLE_IN = 372
TITLE_TAG = 396
TITLE_META = 412

# Palette (linear RGB)
AMBER = (1.0, 0.62, 0.15)
WHITE = (1.0, 1.0, 1.0)
RED = (1.0, 0.20, 0.16)
CYAN = (0.55, 0.82, 1.0)

# Jet path, used both for keyframes and for placing missiles
JET_Y = [(18, -12.4), (78, -2.7), (122, -3.2), (238, -2.9), (296, -3.6), (330, -2.2), (372, -2.6)]
JET_X = [(34, 0.5), (100, -0.8), (176, 0.9), (250, -0.9), (296, 1.0), (316, -1.2), (340, 0.1), (372, 0.0)]

# (x_start, x_end, start, arrive, sprite, width)
WAVE_LAYOUT = [
    (-2.7, -2.1, 96, 138, "enemy_1.png", 1.15),
    (1.6, 0.9, 100, 143, "enemy_4.png", 1.05),
    (0.1, -0.5, 108, 150, "enemy_7.png", 1.00),
    (3.1, 2.3, 112, 156, "enemy_10.png", 1.05),
    (-3.0, -1.6, 146, 184, "enemy_2.png", 0.95),
    (2.6, 1.4, 150, 190, "enemy_5.png", 1.10),
    (-1.1, 0.3, 156, 196, "enemy_8.png", 1.00),
    (0.8, 2.0, 162, 200, "enemy_11.png", 1.05),
    (3.0, 2.6, 168, 206, "enemy_13.png", 0.95),
    (-3.1, -2.4, 200, 234, "enemy_3.png", 1.00),
    (-1.4, -0.2, 204, 238, "enemy_6.png", 1.10),
    (1.2, 0.4, 208, 242, "enemy_9.png", 1.00),
    (3.0, 1.8, 212, 246, "enemy_12.png", 1.05),
    (-0.2, 1.0, 216, 250, "enemy_14.png", 0.95),
    (2.0, 2.8, 220, 252, "enemy_15.png", 1.00),
]

RNG = random.Random(7)


# --------------------------------------------------------------------------- #
# Generic helpers
# --------------------------------------------------------------------------- #

def lerp_keys(keys, frame):
    """Piecewise linear lookup over a sorted list of (frame, value) pairs."""
    if frame <= keys[0][0]:
        return keys[0][1]
    if frame >= keys[-1][0]:
        return keys[-1][1]
    for (f0, v0), (f1, v1) in zip(keys, keys[1:]):
        if f0 <= frame <= f1:
            span = f1 - f0
            t = 0.0 if span == 0 else (frame - f0) / span
            return v0 + (v1 - v0) * t
    return keys[-1][1]


def _fcurves(action):
    try:
        return list(action.fcurves)
    except Exception:
        pass
    curves = []
    for layer in getattr(action, "layers", []) or []:
        for strip in getattr(layer, "strips", []) or []:
            for bag in getattr(strip, "channelbags", []) or []:
                try:
                    curves.extend(list(bag.fcurves))
                except Exception:
                    continue
    return curves


def _set_interp(owner, match, interp):
    if interp == "BEZIER":
        return
    ad = getattr(owner, "animation_data", None)
    action = getattr(ad, "action", None) if ad else None
    if not action:
        return
    try:
        for curve in _fcurves(action):
            if match not in curve.data_path:
                continue
            for key in curve.keyframe_points:
                key.interpolation = interp
    except Exception:
        pass


def anim(owner, path, keys, index=-1, interp="LINEAR"):
    for frame, value in keys:
        if index >= 0:
            getattr(owner, path)[index] = value
            owner.keyframe_insert(data_path=path, index=index, frame=frame)
        else:
            setattr(owner, path, value)
            owner.keyframe_insert(data_path=path, frame=frame)
    _set_interp(owner, path, interp)


def anim_socket(material, node, socket_name, keys, interp="LINEAR"):
    socket = node.inputs[socket_name]
    for frame, value in keys:
        socket.default_value = value
        socket.keyframe_insert("default_value", frame=frame)
    _set_interp(material.node_tree, 'nodes["%s"]' % node.name, interp)


def collection(name):
    col = bpy.data.collections.get(name)
    if col is None:
        col = bpy.data.collections.new(name)
        bpy.context.scene.collection.children.link(col)
    return col


# --------------------------------------------------------------------------- #
# Procedural images: soft radial glow and shockwave ring
# --------------------------------------------------------------------------- #

def glow_image(name, tint, size=192, power=2.6, ring=None):
    cached = bpy.data.images.get(name)
    if cached is not None:
        return cached
    img = bpy.data.images.new(name, size, size, alpha=True)
    buf = [0.0] * (size * size * 4)
    half = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x - half) / half
            dy = (y - half) / half
            r = min(1.0, math.hypot(dx, dy))
            if ring is None:
                a = max(0.0, 1.0 - r) ** power
            else:
                a = math.exp(-(((r - ring[0]) / ring[1]) ** 2))
            # Window the falloff to exactly zero at the quad edge: a ring profile
            # that still has a value there paints a visible square on the sky.
            a *= max(0.0, 1.0 - r ** 4)
            a = round(a * 255.0) / 255.0
            i = (y * size + x) * 4
            buf[i] = tint[0] * a
            buf[i + 1] = tint[1] * a
            buf[i + 2] = tint[2] * a
            buf[i + 3] = 1.0
    img.pixels.foreach_set(buf)
    img.update()
    # Generated images are not stored in the .blend, so a later render session
    # would reload them as black unless the buffer is packed.
    img.pack()
    return img


def load_sprite(file_name):
    path = SPRITES / file_name
    if not path.exists():
        raise FileNotFoundError("missing game sprite: %s" % path)
    img = bpy.data.images.load(str(path), check_existing=True)
    img.alpha_mode = "STRAIGHT"
    return img


# --------------------------------------------------------------------------- #
# Materials
# --------------------------------------------------------------------------- #

def _new_material(name):
    mat = bpy.data.materials.new(name)
    try:
        mat.use_nodes = True
    except Exception:
        pass
    try:
        mat.surface_render_method = "BLENDED"
    except Exception:
        try:
            mat.blend_method = "BLEND"
        except Exception:
            pass
    tree = mat.node_tree
    for node in list(tree.nodes):
        tree.nodes.remove(node)
    return mat, tree


def sprite_material(name, image, strength=1.0):
    """Unlit sprite: the texture drives both colour and coverage.

    Coverage goes through a named Cover multiply because a socket that is
    linked to the texture alpha ignores its own default value, so keyframing it
    would not fade anything.
    """
    mat, tree = _new_material(name)
    nodes, links = tree.nodes, tree.links
    out = nodes.new("ShaderNodeOutputMaterial")
    mix = nodes.new("ShaderNodeMixShader")
    emit = nodes.new("ShaderNodeEmission")
    clear = nodes.new("ShaderNodeBsdfTransparent")
    tex = nodes.new("ShaderNodeTexImage")
    cover = nodes.new("ShaderNodeMath")
    cover.name = "Cover"
    cover.operation = "MULTIPLY"
    cover.inputs[1].default_value = 1.0
    tex.image = image
    tex.interpolation = "Linear"
    emit.inputs["Strength"].default_value = strength
    links.new(tex.outputs["Color"], emit.inputs["Color"])
    links.new(tex.outputs["Alpha"], cover.inputs[0])
    links.new(cover.outputs["Value"], mix.inputs["Factor"])
    links.new(clear.outputs["BSDF"], mix.inputs[1])
    links.new(emit.outputs["Emission"], mix.inputs[2])
    links.new(mix.outputs["Shader"], out.inputs["Surface"])
    return mat, cover.inputs[1], emit.inputs["Strength"]


def glow_material(name, image, strength=3.0):
    """Additive glow: transparent plus emission, so overlaps build up."""
    mat, tree = _new_material(name)
    nodes, links = tree.nodes, tree.links
    out = nodes.new("ShaderNodeOutputMaterial")
    add = nodes.new("ShaderNodeAddShader")
    emit = nodes.new("ShaderNodeEmission")
    clear = nodes.new("ShaderNodeBsdfTransparent")
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = image
    tex.interpolation = "Linear"
    emit.inputs["Strength"].default_value = strength
    links.new(tex.outputs["Color"], emit.inputs["Color"])
    links.new(clear.outputs["BSDF"], add.inputs[0])
    links.new(emit.outputs["Emission"], add.inputs[1])
    links.new(add.outputs["Shader"], out.inputs["Surface"])
    return mat, emit.inputs["Strength"]


def flat_material(name, color, strength=1.0):
    """Flat colour with a coverage factor, used by text and the veil."""
    mat, tree = _new_material(name)
    nodes, links = tree.nodes, tree.links
    out = nodes.new("ShaderNodeOutputMaterial")
    mix = nodes.new("ShaderNodeMixShader")
    emit = nodes.new("ShaderNodeEmission")
    clear = nodes.new("ShaderNodeBsdfTransparent")
    emit.inputs["Color"].default_value = (color[0], color[1], color[2], 1.0)
    emit.inputs["Strength"].default_value = strength
    mix.inputs["Fac"].default_value = 1.0
    links.new(clear.outputs["BSDF"], mix.inputs[1])
    links.new(emit.outputs["Emission"], mix.inputs[2])
    links.new(mix.outputs["Shader"], out.inputs["Surface"])
    return mat, mix.inputs["Fac"], emit.inputs["Strength"]


# --------------------------------------------------------------------------- #
# Geometry
# --------------------------------------------------------------------------- #

def add_quad(name, width, height, loc, rot_z=0.0, material=None, col=None, z=0.0):
    mesh = bpy.data.meshes.new(name)
    hw, hh = width / 2.0, height / 2.0
    mesh.from_pydata(
        [(-hw, -hh, 0.0), (hw, -hh, 0.0), (hw, hh, 0.0), (-hw, hh, 0.0)],
        [],
        [(0, 1, 2, 3)],
    )
    mesh.update()
    uv = mesh.uv_layers.new(name="UVMap")
    for index, coord in enumerate(((0.0, 0.0), (1.0, 0.0), (1.0, 1.0), (0.0, 1.0))):
        uv.data[index].uv = coord
    obj = bpy.data.objects.new(name, mesh)
    (col or collection("FX")).objects.link(obj)
    obj.location = (loc[0], loc[1], z)
    obj.rotation_euler = (0.0, 0.0, rot_z)
    obj.visible_shadow = False
    if material:
        obj.data.materials.append(material)
    return obj


def add_3d_jet(name, col, z=0.0):
    """Build a small top-down low-poly fighter for the 3D promo direction."""
    root = bpy.data.objects.new(name, None)
    col.objects.link(root)

    def material(mat_name, color, metallic=0.55, roughness=0.28, emission=0.0):
        mat = bpy.data.materials.new(mat_name)
        mat.diffuse_color = (*color, 1.0)
        mat.use_nodes = True
        shader = mat.node_tree.nodes.get("Principled BSDF")
        shader.inputs["Base Color"].default_value = (*color, 1.0)
        shader.inputs["Metallic"].default_value = metallic
        shader.inputs["Roughness"].default_value = roughness
        if emission:
            socket = shader.inputs.get("Emission Color") or shader.inputs.get("Emission")
            if socket:
                socket.default_value = (*color, 1.0)
            strength = shader.inputs.get("Emission Strength")
            if strength:
                strength.default_value = emission
        return mat

    hull = material(name + ".alloy", (0.26, 0.48, 0.72))
    wing = material(name + ".wing", (0.56, 0.72, 0.86))
    trim = material(name + ".trim", (0.08, 0.20, 0.33), 0.78, 0.22)
    glass = material(name + ".canopy", (0.02, 0.55, 0.78), 0.35, 0.16, 0.45)
    engine = material(name + ".engine", (0.12, 0.65, 1.0), 0.2, 0.2, 1.2)

    light_data = bpy.data.lights.new(name + ".key_light", "AREA")
    light_data.energy = 850
    light_data.shape = "DISK"
    light_data.size = 5.0
    key_light = bpy.data.objects.new(name + ".key_light", light_data)
    col.objects.link(key_light)
    key_light.location = (-2.8, 3.8, z + 7.0)

    def prism(part_name, points, depth, local_z, mat, bevel=0.035):
        count = len(points)
        verts = [(x, y, local_z - depth / 2) for x, y in points]
        verts += [(x, y, local_z + depth / 2) for x, y in points]
        faces = [tuple(reversed(range(count))), tuple(range(count, count * 2))]
        faces += [(i, (i + 1) % count, (i + 1) % count + count, i + count)
                  for i in range(count)]
        mesh = bpy.data.meshes.new(name + "." + part_name + ".mesh")
        mesh.from_pydata(verts, [], faces)
        mesh.materials.append(mat)
        obj = bpy.data.objects.new(name + "." + part_name, mesh)
        col.objects.link(obj)
        obj.parent = root
        obj.location = (0.0, 0.0, 0.0)
        if bevel:
            mod = obj.modifiers.new("Machined edges", "BEVEL")
            mod.width = bevel
            mod.segments = 2
        obj.modifiers.new("Corner normals", "WEIGHTED_NORMAL")
        return obj

    prism("left wing", [(-0.16, 0.46), (-1.30, -0.48), (-0.77, -0.55), (-0.28, -0.94)],
          0.16, z, wing, 0.045)
    prism("right wing", [(0.16, 0.46), (1.30, -0.48), (0.77, -0.55), (0.28, -0.94)],
          0.16, z, wing, 0.045)
    prism("fuselage", [(-0.22, -0.80), (-0.19, 0.68), (0.0, 1.52),
                       (0.19, 0.68), (0.22, -0.80), (0.0, -1.05)],
          0.28, z + 0.12, hull, 0.045)
    prism("spine", [(-0.055, -0.55), (-0.07, 0.72), (0.0, 1.24),
                    (0.07, 0.72), (0.055, -0.55)],
          0.035, z + 0.275, trim, 0.015)
    prism("left stabilizer", [(-0.18, -0.60), (-0.55, -1.00), (-0.20, -0.91)],
          0.12, z + 0.04, trim, 0.025)
    prism("right stabilizer", [(0.18, -0.60), (0.55, -1.00), (0.20, -0.91)],
          0.12, z + 0.04, trim, 0.025)

    bpy.ops.mesh.primitive_uv_sphere_add(segments=16, ring_count=8, radius=1)
    canopy = bpy.context.object
    canopy.name = name + ".canopy"
    canopy.scale = (0.13, 0.35, 0.08)
    canopy.location = (0.0, 0.40, z + 0.34)
    canopy.data.materials.append(glass)
    canopy.parent = root
    for poly in canopy.data.polygons:
        poly.use_smooth = True

    for side in (-1, 1):
        bpy.ops.mesh.primitive_cylinder_add(vertices=16, radius=0.115, depth=0.16)
        nozzle = bpy.context.object
        nozzle.name = name + ".engine%d" % side
        nozzle.location = (side * 0.31, -0.67, z + 0.05)
        nozzle.data.materials.append(trim)
        nozzle.parent = root
        bpy.ops.mesh.primitive_uv_sphere_add(segments=12, ring_count=8, radius=1)
        light = bpy.context.object
        light.name = name + ".engine_light%d" % side
        light.scale = (0.07, 0.11, 0.035)
        light.location = (side * 0.31, -0.70, z + 0.15)
        light.data.materials.append(engine)
        light.parent = root
        for poly in light.data.polygons:
            poly.use_smooth = True

    return root


def add_sprite(name, file_name, width, loc, rot_z=0.0, z=0.0, strength=1.0, col=None):
    image = load_sprite(file_name)
    height = width * image.size[1] / max(image.size[0], 1)
    mat, fac, emit = sprite_material(name + ".mat", image, strength)
    obj = add_quad(name, width, height, loc, rot_z, mat, col, z)
    return obj, fac, emit


def add_glow(name, image, width, loc, strength=3.0, z=1.0, squash=1.0, col=None):
    mat, emit = glow_material(name + ".mat", image, strength)
    obj = add_quad(name, width, width * squash, loc, 0.0, mat, col, z)
    return obj, emit


def add_text(name, body, font, size, loc, color, strength=2.0, tracking=1.0, col=None):
    curve = bpy.data.curves.new(name, type="FONT")
    curve.body = body
    curve.size = size
    curve.align_x = "CENTER"
    curve.align_y = "CENTER"
    curve.space_character = tracking
    curve.resolution_u = 12
    if font is not None:
        curve.font = font
    obj = bpy.data.objects.new(name, curve)
    (col or collection("Title")).objects.link(obj)
    obj.location = (loc[0], loc[1], loc[2] if len(loc) > 2 else 0.0)
    obj.visible_shadow = False
    mat, fac, emit = flat_material(name + ".mat", color, strength)
    obj.data.materials.append(mat)
    return obj, fac, emit


def load_font(path):
    if not path:
        return None
    try:
        return bpy.data.fonts.load(path, check_existing=True)
    except Exception:
        return None


def load_title_fonts():
    return (
        load_font(os.environ.get("AIRCRAFT_BOLD_FONT")),
        load_font(os.environ.get("AIRCRAFT_CJK_FONT")),
    )


# --------------------------------------------------------------------------- #
# Scene construction
# --------------------------------------------------------------------------- #

def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = "AircraftPromo"
    world = bpy.data.worlds.new("PromoWorld")
    try:
        world.use_nodes = True
    except Exception:
        pass
    if world.node_tree:
        background = world.node_tree.nodes.get("Background")
        if background:
            background.inputs[0].default_value = (0.0, 0.0, 0.0, 1.0)
            background.inputs[1].default_value = 1.0
    scene.world = world
    return scene


def make_camera(scene):
    data = bpy.data.cameras.new("PromoCam")
    data.type = "ORTHO"
    data.ortho_scale = FRAME_H
    cam = bpy.data.objects.new("PromoCam", data)
    scene.collection.objects.link(cam)
    cam.location = (0.0, 0.0, 24.0)
    scene.camera = cam
    anim(cam.data, "ortho_scale", [(1, FRAME_H * 1.07), (120, FRAME_H), (368, FRAME_H), (FRAME_END, FRAME_H * 0.95)], interp="BEZIER")
    return cam


def build_backdrop(scene):
    col = collection("BG")
    background = load_sprite("background_1.jpg")

    # Layer 1: exact frame aspect, two copies scrolling one frame height apart
    speed = FRAME_H / (FRAME_END - FRAME_START)
    for index in range(2):
        mat, fac, emit = sprite_material("bg.layer%d.mat" % index, background, 1.0)
        obj = add_quad("bg.layer%d" % index, FRAME_W, FRAME_H, (0.0, index * FRAME_H), material=mat, col=col, z=-8.0 + index * 0.01)
        anim(obj, "location", [(FRAME_START, index * FRAME_H), (FRAME_END, index * FRAME_H - FRAME_H * 0.96)], index=1)
        anim_socket_fac = fac
        for frame, value in ((1, 0.0), (BG_IN[1], 1.0)):
            anim_socket_fac.default_value = value
            anim_socket_fac.keyframe_insert("default_value", frame=frame)

    # Layer 2: slightly larger copy, half the speed, gives depth to the field
    for index in range(2):
        mat, fac, _emit = sprite_material("bg.parallax%d.mat" % index, background, 0.35)
        obj = add_quad("bg.parallax%d" % index, FRAME_W * 1.3, FRAME_H * 1.3,
                       (0.0, index * FRAME_H * 1.3 - 2.0), material=mat, col=col, z=-7.0)
        anim(obj, "location", [(FRAME_START, index * FRAME_H * 1.3 - 2.0), (FRAME_END, index * FRAME_H * 1.3 - 2.0 - FRAME_H * 0.45)], index=1)
        key_socket(obj, "Emission", 1, [(1, 0.0), (BG_IN[1], 0.35)], hold_first=False)

    # Hero stars: a few bright transient points over the scrolling field
    star = glow_image("fx.star", WHITE, size=96, power=3.4)
    for index in range(26):
        x = RNG.uniform(-HALF_W, HALF_W)
        y0 = RNG.uniform(-HALF_H - 2.0, HALF_H + 4.0)
        width = RNG.uniform(0.03, 0.10)
        speed = RNG.uniform(0.06, 0.20)
        life = RNG.randint(70, 150)
        start = RNG.randint(1, FRAME_END - life)
        obj, emit = add_glow("bg.star%02d" % index, star, width, (x, y0), strength=RNG.uniform(0.6, 2.2), z=-5.0, col=col)
        anim(obj, "location", [(start, y0), (start + life, y0 - speed * life)], index=1)
        for frame, value in ((start, 0.0), (start + life * 0.25, 1.6), (start + life * 0.7, 1.2), (start + life, 0.0)):
            emit.default_value = value
            emit.keyframe_insert("default_value", frame=frame)
    return col


def build_jet(scene):
    col = collection("Entities")
    jet, fac, emit = add_sprite("jet", "jet_plane_1.png", 2.75, (0.0, JET_Y[0][1]), z=2.0, col=col)
    anim(jet, "location", JET_X, index=0)
    anim(jet, "location", JET_Y, index=1, interp="BEZIER")
    anim(jet, "rotation_euler", [(18, math.radians(-7)), (58, math.radians(5)), (78, 0.0),
                                 (250, 0.0), (300, math.radians(-12)), (318, math.radians(9)), (330, 0.0)], index=2, interp="BEZIER")
    anim(jet, "scale", [(18, 0.55), (78, 1.0)], index=0, interp="BEZIER")
    anim(jet, "scale", [(18, 0.55), (78, 1.0)], index=1, interp="BEZIER")

    # Engine flame and halo, parented so they follow the flight path
    flame = glow_image("fx.flame", AMBER, size=128, power=2.2)
    halo = glow_image("fx.flame.halo", AMBER, size=128, power=3.0)
    for name, image, width, offset, squash, base in (
        ("jet.flame", flame, 0.85, -0.85, 1.35, 3.4),
        ("jet.halo", halo, 1.35, -0.9, 1.25, 1.1),
    ):
        obj, socket = add_glow(name, image, width, (0.0, offset), strength=base, z=1.6, squash=squash, col=col)
        obj.parent = jet
        obj.location = (0.0, offset, -0.4)
        flicker = random.Random(11)
        keys = [(frame, base * flicker.uniform(0.75, 1.25)) for frame in range(18, FRAME_END, 4)]
        keys.append((FRAME_END, base))
        for frame, value in keys:
            socket.default_value = value
            socket.keyframe_insert("default_value", frame=frame)
    return jet


def key_socket(obj, node_name, socket_index, keys, interp="BEZIER", hold_first=True):
    """Keyframe one node input on the object's own material.

    Every list starts with an explicit frame-1 "off" key. With hold_first the
    first key is constant, so the value stays at zero until the burst frame
    instead of ramping up across the whole shot.
    """
    tree = obj.data.materials[0].node_tree
    node = next(node for node in tree.nodes if node.name == node_name)
    socket = node.inputs[socket_index]
    for frame, value in keys:
        socket.default_value = value
        socket.keyframe_insert("default_value", frame=frame)
    _set_interp(tree, 'nodes["%s"]' % node_name, interp)
    if hold_first:
        path = 'nodes["%s"].inputs[%d].default_value' % (node_name, socket_index)
        action = getattr(tree.animation_data, "action", None)
        if action:
            for curve in _fcurves(action):
                if curve.data_path == path and curve.keyframe_points:
                    curve.keyframe_points[0].interpolation = "CONSTANT"


def add_explosion(name, x, y, frame, size=1.9, warm=True, life=12, z=4.0):
    """Burst: hot core, warm halo, expanding ring and a few sparks.

    Every piece stays at zero until the burst frame and is gone within the life
    span, so overlapping hits read as separate flashes.
    """
    col = collection("FX")
    hot = glow_image("fx.core", WHITE, size=128, power=2.2)
    halo_img = glow_image("fx.halo", AMBER if warm else CYAN, size=160, power=3.0)
    ring_img = glow_image("fx.ring", AMBER if warm else CYAN, size=192, ring=(0.66, 0.3))
    spark_img = glow_image("fx.spark", AMBER if warm else CYAN, size=48, power=3.2)

    core, _core_emit = add_glow(name + ".core", hot, size * 0.75, (x, y), strength=10.0, z=z + 0.2, col=col)
    key_socket(core, "Emission", 1, [(1, 0.0), (frame, 10.0), (frame + 3, 14.0), (frame + life, 0.0)])
    for axis in (0, 1):
        anim(core, "scale", [(1, 0.0), (frame, 0.5), (frame + 3, 1.0), (frame + life, 1.2)], index=axis)

    halo, _halo_emit = add_glow(name + ".halo", halo_img, size * 2.2, (x, y), strength=5.5, z=z, col=col)
    key_socket(halo, "Emission", 1, [(1, 0.0), (frame, 5.5), (frame + 2, 6.5), (frame + life, 0.0)])
    for axis in (0, 1):
        anim(halo, "scale", [(1, 0.0), (frame, 0.4), (frame + life + 2, 1.35)], index=axis)

    ring_obj, _ring_emit = add_glow(name + ".ring", ring_img, size * 1.9, (x, y), strength=1.0, z=z - 0.1, col=col)
    key_socket(ring_obj, "Emission", 1, [(1, 0.0), (frame + 1, 1.0), (frame + 4, 0.6), (frame + life, 0.0)])
    for axis in (0, 1):
        anim(ring_obj, "scale", [(1, 0.0), (frame, 0.3), (frame + life + 2, 1.45)], index=axis)

    for index in range(4):
        angle = math.tau * index / 4.0 + RNG.uniform(-0.3, 0.3)
        dist = size * RNG.uniform(0.5, 0.9)
        spark_obj, _spark_emit = add_glow(name + ".spark%d" % index, spark_img, 0.14, (x, y), strength=5.0, z=z + 0.1, col=col)
        anim(spark_obj, "location", [(frame, x), (frame + life, x + math.cos(angle) * dist)], index=0, interp="BEZIER")
        anim(spark_obj, "location", [(frame, y), (frame + life, y + math.sin(angle) * dist)], index=1, interp="BEZIER")
        key_socket(spark_obj, "Emission", 1, [(1, 0.0), (frame, 5.0), (frame + life * 0.6, 0.0)])


def add_bullet(name, start_frame, x, y, travel=2.4, life=6, width=0.055):
    """Gun fire as a stretched additive streak.

    The shipped bullet sprite is a full-frame illustration, so at on-screen size
    it minifies into noise; a glow quad stays clean at any size.
    """
    col = collection("FX")
    streak = glow_image("fx.bullet", (1.0, 0.86, 0.45), size=64, power=1.8)
    obj, _emit = add_glow(name, streak, width, (x, y), strength=1.3, z=2.6, col=col)
    obj.scale = (1.0, 5.0, 1.0)
    anim(obj, "location", [(start_frame, y), (start_frame + life, y + travel * life)], index=1, interp="LINEAR")
    key_socket(obj, "Emission", 1, [(1, 0.0), (start_frame, 1.3), (start_frame + life, 0.0)], interp="LINEAR")


def build_waves(jet):
    col = collection("Entities")
    hit = {}
    for index, (x0, x1, start, arrive, sprite, width) in enumerate(WAVE_LAYOUT):
        y_hit = RNG.uniform(0.4, 3.4)
        hit[index] = (x1, y_hit)
        enemy, fac, emit = add_sprite("enemy%02d" % index, sprite, width, (x0, 10.6), rot_z=math.pi + RNG.uniform(-0.10, 0.10), z=1.0, col=col)
        anim(enemy, "location", [(start, 10.6), (arrive, y_hit)], index=1, interp="BEZIER")
        anim(enemy, "location", [(start, x0), (arrive, x1)], index=0, interp="BEZIER")
        anim(enemy, "scale", [(start, 0.7), (start + 8, 1.0)], index=0, interp="BEZIER")
        anim(enemy, "scale", [(start, 0.7), (start + 8, 1.0)], index=1, interp="BEZIER")
        anim(enemy, "scale", [(arrive, 1.0), (arrive + 1, 0.0)], index=0, interp="LINEAR")
        anim(enemy, "scale", [(arrive, 1.0), (arrive + 1, 0.0)], index=1, interp="LINEAR")

        # Rockets are expensive on screen, so only every other kill launches one;
        # the rest read as gun hits.
        if index % 2 == 0:
            fire = arrive - 6
            jet_x = lerp_keys(JET_X, fire) + RNG.uniform(-0.25, 0.25)
            jet_y = lerp_keys(JET_Y, fire)
            dx, dy = x1 - jet_x, y_hit - jet_y
            angle = math.atan2(-dx, dy)
            launch_y = jet_y + 1.55
            missile, _m_fac, _m_emit = add_sprite("missile%02d" % index, "bullet_up.png", 0.5, (jet_x, launch_y), rot_z=angle, z=2.7, col=col, strength=1.8)
            anim(missile, "location", [(fire, jet_x), (arrive, x1)], index=0, interp="LINEAR")
            anim(missile, "location", [(fire, launch_y), (arrive, y_hit)], index=1, interp="LINEAR")
            key_socket(missile, "Cover", 1, [(1, 0.0), (fire, 1.0), (arrive, 0.0)], interp="LINEAR")
        add_explosion("boom%02d" % index, x1, y_hit, arrive, size=1.8)

    for index, frame in enumerate(range(96, 336, 4)):
        add_bullet("bullet%02d" % index, frame, lerp_keys(JET_X, frame), lerp_keys(JET_Y, frame) + 1.95)
    return hit


def build_boss(scene):
    col = collection("Entities")
    glow = glow_image("fx.boss.glow", RED, size=192, power=2.4)
    under, under_emit = add_glow("boss.glow", glow, 10.4, (0.0, 4.6), strength=0.0, z=0.3, squash=0.78, col=col)
    boss, boss_fac, _boss_emit = add_sprite("boss", "boss_3.png", 6.0, (0.0, 14.2), z=1.0, col=col)
    key_socket(boss, "Cover", 1, [(1, 1.0), (BOSS_DEATH - 2, 1.0), (BOSS_DEATH + 12, 0.0)])
    for axis in (0, 1):
        anim(boss, "scale", [(BOSS_DEATH - 2, 1.0), (BOSS_DEATH + 12, 1.12)], index=axis)
    anim(boss, "location", [(BOSS_IN[0], 14.2), (BOSS_IN[1], 4.6)], index=1, interp="BEZIER")
    anim(boss, "rotation_euler", [(BOSS_IN[0], 0.0), (BOSS_IN[1], math.radians(4)), (BOSS_DEATH, 0.0)], index=2, interp="BEZIER")
    anim(boss, "location", [(BOSS_IN[1], 0.0), (BOSS_IN[1] + 20, 0.25), (BOSS_DEATH, -0.15)], index=0, interp="BEZIER")

    for frame, value in ((BOSS_IN[0], 0.0), (BOSS_IN[1], 1.6), (BOSS_CHARGE, 2.4), (BOSS_DEATH, 5.0), (BOSS_DEATH + 6, 0.0)):
        under_emit.default_value = value
        under_emit.keyframe_insert("default_value", frame=frame)

    # Charge-up core under the boss, then the volley
    charge, charge_emit = add_glow("boss.charge", glow, 1.0, (0.0, 3.9), strength=0.0, z=3.0, col=col)
    anim(charge, "scale", [(BOSS_CHARGE, 0.2), (BOSS_CHARGE + 8, 1.4), (334, 2.0)], index=0, interp="BEZIER")
    anim(charge, "scale", [(BOSS_CHARGE, 0.2), (BOSS_CHARGE + 8, 1.4), (334, 2.0)], index=1, interp="BEZIER")
    for frame, value in ((BOSS_CHARGE, 0.0), (BOSS_CHARGE + 10, 6.0), (BOSS_DEATH, 8.0), (BOSS_DEATH + 4, 0.0)):
        charge_emit.default_value = value
        charge_emit.keyframe_insert("default_value", frame=frame)

    for index, (frame, target_x) in enumerate(((306, -1.4), (314, 1.6), (322, -0.4))):
        orb, orb_emit = add_glow("boss.orb%d" % index, glow, 0.55, (0.0, 3.9), strength=6.0, z=3.2, col=col)
        anim(orb, "location", [(frame, 3.9), (frame + 7, target_x - 0.6)], index=1, interp="BEZIER")
        anim(orb, "location", [(frame, 0.0), (frame + 7, target_x - 0.6)], index=0, interp="BEZIER")
        key_socket(orb, "Emission", 1, [(1, 0.0), (frame, 6.0), (frame + 7, 9.0), (frame + 8, 0.0)])
        add_explosion("bossmiss%d" % index, target_x, lerp_keys(JET_Y, frame + 7) - 0.4, frame + 7, size=1.3, warm=False, life=9)

    add_explosion("bossDeath", 0.0, 4.6, BOSS_DEATH, size=4.2, life=18)
    add_explosion("bossDeathTail", 1.6, 3.4, BOSS_DEATH + 3, size=2.6, life=14)

    # White flash covering the frame
    flash_mat, flash_fac, flash_emit = flat_material("flash.mat", WHITE, 0.0)
    add_quad("flash", FRAME_W * 1.2, FRAME_H * 1.1, (0.0, 0.0), material=flash_mat, z=7.0)
    flash_fac.default_value = 0.0
    for frame, value in ((FLASH - 1, 0.0), (FLASH + 1, 0.9), (FLASH + 6, 0.0)):
        flash_fac.default_value = value
        flash_fac.keyframe_insert("default_value", frame=frame)
    for frame, value in ((FLASH - 1, 0.0), (FLASH + 1, 1.8), (FLASH + 6, 0.0)):
        flash_emit.default_value = value
        flash_emit.keyframe_insert("default_value", frame=frame)
    return boss


def shake_camera(cam, frames, amplitude=0.05):
    for index, frame in enumerate(frames):
        anim(cam, "location", [(frame, RNG.uniform(-amplitude, amplitude))], index=0, interp="LINEAR")
        anim(cam, "location", [(frame, RNG.uniform(-amplitude, amplitude))], index=1, interp="LINEAR")
    anim(cam, "location", [(frames[-1] + 6, 0.0)], index=0)
    anim(cam, "location", [(frames[-1] + 6, 0.0)], index=1)


def build_veil(scene):
    mat, fac, emit = flat_material("veil.mat", (0.0, 0.0, 0.0), 1.0)
    obj = add_quad("veil", FRAME_W * 1.4, FRAME_H * 1.1, (0.0, 0.0), material=mat, z=8.5)
    for frame, value in ((VEIL[0], 0.0), (VEIL[1], 1.0)):
        fac.default_value = value
        fac.keyframe_insert("default_value", frame=frame)
    return obj


def build_title(scene):
    col = collection("Title")
    bold, cjk = load_title_fonts()
    title_glow = glow_image("fx.title.glow", AMBER, size=256, power=2.2)

    halo, halo_emit = add_glow("title.halo", title_glow, 7.2, (0.0, 1.55), strength=0.0, z=10.0, squash=0.42, col=col)
    anim(halo, "scale", [(TITLE_IN, 0.55), (TITLE_IN + 24, 1.0)], index=0, interp="BEZIER")
    anim(halo, "scale", [(TITLE_IN, 0.55), (TITLE_IN + 24, 1.0)], index=1, interp="BEZIER")
    for frame, value in ((TITLE_IN, 0.0), (TITLE_IN + 20, 2.3), (TITLE_META, 1.7), (FRAME_END, 1.3)):
        halo_emit.default_value = value
        halo_emit.keyframe_insert("default_value", frame=frame)

    word, word_fac, word_emit = add_text("title.word", "AIRCRAFT", bold, 1.05, (0.0, 1.55, 10.5), (1.0, 0.96, 0.90), strength=2.6, tracking=1.12, col=col)
    tagline = "\u4e00\u6307\u64cd\u63a7 \u00b7 \u81ea\u52a8\u5f00\u706b" if cjk else "DRAG TO FLY  ·  AUTO-FIRE"
    tag, tag_fac, tag_emit = add_text("title.tag", tagline, cjk if cjk else bold, 0.40, (0.0, 0.72, 10.5), (0.86, 0.90, 0.95), strength=1.6, tracking=1.06, col=col)
    meta_text = "10 \u5173\u6218\u5f79 \u00b7 \u6bcf\u5173\u4e00\u573a\u9996\u9886\u6218" if cjk else "10 LEVELS  ·  BOSS FIGHT EACH LEVEL"
    meta, meta_fac, meta_emit = add_text("title.meta", meta_text, cjk if cjk else bold, 0.27, (0.0, 0.26, 10.5), (0.60, 0.65, 0.72), strength=1.3, tracking=1.04, col=col)

    for obj, fac, emit_socket, frames, strength in (
        (word, word_fac, word_emit, (TITLE_IN, TITLE_IN + 16), 2.6),
        (tag, tag_fac, tag_emit, (TITLE_TAG, TITLE_TAG + 14), 1.6),
        (meta, meta_fac, meta_emit, (TITLE_META, TITLE_META + 12), 1.3),
    ):
        base_y = obj.location.y
        anim(obj, "location", [(frames[0], base_y - 0.35), (frames[1], base_y)], index=1, interp="BEZIER")
        # Coverage stays at zero until the card starts, otherwise the glyphs
        # block the starfield as opaque black shapes.
        for frame, value in ((1, 0.0), (frames[0], 0.0), (frames[0] + 8, 1.0)):
            fac.default_value = value
            fac.keyframe_insert("default_value", frame=frame)
        for frame, value in ((frames[0], 0.0), (frames[1], strength)):
            emit_socket.default_value = value
            emit_socket.keyframe_insert("default_value", frame=frame)
    return word


# --------------------------------------------------------------------------- #
# Render configuration
# --------------------------------------------------------------------------- #

def choose_engine(scene, want):
    candidates = ["BLENDER_EEVEE_NEXT", "BLENDER_EEVEE"] if want == "eevee" else ["CYCLES"]
    for candidate in candidates:
        try:
            scene.render.engine = candidate
            return candidate
        except Exception:
            continue
    return scene.render.engine


def _wire_glare(tree, glare):
    """Glare node takes its settings from sockets since 5.0 and from properties before."""
    if "Type" in glare.inputs:
        try:
            glare.inputs["Type"].default_value = "Bloom"
        except Exception:
            glare.inputs["Type"].default_value = "Fog Glow"
        for socket, value in (("Threshold", 0.85), ("Strength", 0.35), ("Size", 7)):
            if socket in glare.inputs:
                try:
                    glare.inputs[socket].default_value = value
                except Exception:
                    pass
        return
    options = [item.identifier for item in glare.bl_rna.properties["glare_type"].enum_items]
    glare.glare_type = "BLOOM" if "BLOOM" in options else "FOG_GLOW"
    try:
        glare.quality = "HIGH"
        glare.threshold = 0.85
        glare.mix = -0.2
    except Exception:
        pass


def add_bloom(scene):
    """Bloom through the compositor.

    The graph has to be fully wired before it is attached: a compositing group
    with no connected output makes Blender render a black frame.
    """
    try:
        if hasattr(scene, "compositing_node_group"):
            tree = bpy.data.node_groups.new("PromoComp", "CompositorNodeTree")
            tree.interface.new_socket(name="Image", in_out="OUTPUT", socket_type="NodeSocketColor")
            graph_out = tree.nodes.new("NodeGroupOutput")
        else:
            scene.use_nodes = True
            tree = scene.node_tree
            for node in list(tree.nodes):
                tree.nodes.remove(node)
            graph_out = tree.nodes.new("CompositorNodeComposite")
        layers = tree.nodes.new("CompositorNodeRLayers")
        glare = tree.nodes.new("CompositorNodeGlare")
        _wire_glare(tree, glare)
        tree.links.new(layers.outputs["Image"], glare.inputs["Image"])
        tree.links.new(glare.outputs["Image"], graph_out.inputs[0])
        if hasattr(scene, "compositing_node_group"):
            scene.compositing_node_group = tree
        print("bloom: compositor glare enabled")
    except Exception as exc:
        print("bloom: skipped (%s)" % exc)
        if hasattr(scene, "compositing_node_group"):
            scene.compositing_node_group = None


def configure_render(scene, engine="eevee", percentage=100, samples=None):
    render = scene.render
    render.resolution_x = 1080
    render.resolution_y = 1920
    render.resolution_percentage = percentage
    render.fps = FPS
    scene.frame_start = FRAME_START
    scene.frame_end = FRAME_END
    render.film_transparent = False
    scene.view_settings.view_transform = "Standard"
    try:
        scene.view_settings.look = "None"
    except Exception:
        pass
    name = choose_engine(scene, engine)
    print("engine: %s" % name)
    if name.startswith("BLENDER_EEVEE"):
        for attr in ("taa_render_samples", "taa_samples"):
            try:
                setattr(scene.eevee, attr, samples or 32)
            except Exception:
                continue
    if name == "CYCLES":
        scene.cycles.samples = samples or 64
        scene.cycles.use_denoising = True
    return name


def render_still(scene, frame, path):
    settings = scene.render.image_settings
    try:
        settings.media_type = "IMAGE"
    except Exception:
        pass
    settings.file_format = "PNG"
    settings.color_mode = "RGBA"
    scene.render.filepath = str(path)
    scene.frame_set(frame)
    bpy.ops.render.render(write_still=True)
    print("poster: %s" % path)


def render_png_sequence(scene, folder, percentage=100):
    folder.mkdir(parents=True, exist_ok=True)
    settings = scene.render.image_settings
    try:
        settings.media_type = "IMAGE"
    except Exception:
        pass
    settings.file_format = "PNG"
    settings.color_mode = "RGB"
    scene.render.filepath = str(folder / "f_")
    scene.render.resolution_percentage = percentage
    bpy.ops.render.render(animation=True)
    print("frames: %s" % folder)


def render_mp4(scene, path, percentage=100):
    path.parent.mkdir(parents=True, exist_ok=True)
    settings = scene.render.image_settings
    try:
        settings.media_type = "VIDEO"
    except Exception:
        pass
    settings.file_format = "FFMPEG"
    scene.render.ffmpeg.format = "MPEG4"
    scene.render.ffmpeg.codec = "H264"
    scene.render.ffmpeg.constant_rate_factor = "HIGH"
    try:
        scene.render.ffmpeg.ffmpeg_preset = "GOOD"
    except Exception:
        pass
    scene.render.use_file_extension = True
    scene.render.filepath = str(path)
    scene.render.resolution_percentage = percentage
    bpy.ops.render.render(animation=True)
    print("video: %s" % path)


# --------------------------------------------------------------------------- #
# Entry point
# --------------------------------------------------------------------------- #

def parse_args():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    parser = argparse.ArgumentParser(prog="build_promo")
    parser.add_argument("--save", action="store_true", help="write out/aircraft_promo.blend")
    parser.add_argument("--mp4", action="store_true", help="render the H.264 video")
    parser.add_argument("--png", action="store_true", help="render a PNG frame sequence")
    parser.add_argument("--poster", type=int, default=None, metavar="FRAME", help="render one still")
    parser.add_argument("--preview", action="store_true", help="halve the resolution")
    parser.add_argument("--engine", default="eevee", choices=("eevee", "cycles"))
    parser.add_argument("--samples", type=int, default=None)
    parser.add_argument("--no-bloom", action="store_true")
    return parser.parse_args(argv)


def main():
    args = parse_args()
    if not SPRITES.exists():
        raise SystemExit("sprite folder not found: %s" % SPRITES)

    scene = reset_scene()
    configure_render(scene, args.engine, 50 if args.preview else 100, args.samples)
    if not args.no_bloom:
        add_bloom(scene)

    cam = make_camera(scene)
    build_backdrop(scene)
    jet = build_jet(scene)
    build_waves(jet)
    build_boss(scene)
    build_veil(scene)
    build_title(scene)
    shake_camera(cam, [332, 336, 344, 348], amplitude=0.06)

    scene.frame_set(TITLE_IN + 24)
    print("objects: %d  frames: %d-%d  fps: %d" % (len(bpy.data.objects), FRAME_START, FRAME_END, FPS))

    OUT.mkdir(parents=True, exist_ok=True)
    percentage = 50 if args.preview else 100
    if args.save or not (args.mp4 or args.png or args.poster):
        path = OUT / "aircraft_promo.blend"
        bpy.ops.wm.save_as_mainfile(filepath=str(path))
        print("scene: %s" % path)
    if args.poster:
        render_still(scene, args.poster, OUT / "poster.png")
    if args.png:
        render_png_sequence(scene, OUT / "frames", percentage)
    if args.mp4:
        render_mp4(scene, OUT / "aircraft_promo.mp4", percentage)


if __name__ == "__main__":
    main()
