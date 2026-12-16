"""Build the Aircraft victory-celebration scene and render it with Blender.

A vertical 1080 x 1920, 30 fps, 8 s (240 frame) celebration: the player's jet
(default airframe jet_plane_2) fires firework shells at the final boss, the boss
overloads and bursts, and a full finale of peonies, willows, a star, a ring,
a heart and crackle shells fills the sky around the victory title.

All artwork comes from the shipped game sprites in
app/src/main/res/drawable. The scene is procedural, so it can be rebuilt after
an art change with one command. Shared Blender helpers are imported from
build_promo.py beside this file.

Timeline
--------
   1- 18  starfield, nebula and glints fade in; camera settles
   1- 30  boss descends into the upper sky, red under-glow rises
   1- 54  jet climbs in from the lower left, engine and strobes on
  30- 85  five shells arc from the jet's wings to the boss; each hit bursts
  78- 93  boss core overloads, sprite flashes, shakes and swells
  93-104  white-out flash, boss explodes: gold mega burst, rose, cyan, green,
          two shockwave rings, 28 debris shards, screen shake
 97-208  jet launches the finale: red, cyan, pink, gold willow, green star,
          violet ring, rose, amber willow, teal, gold mega, magenta, heart, sky
 158-212  scrim, CONGRATS badge, MISSION COMPLETE, VICTORY, Chinese title
          and meta lines reveal in sequence

Usage (Blender 4.2+ / 5.x, checked on 5.3.1, from the repository root)
--------------------------------------------------------------------------
  blender -b --python docs/promo/build_victory.py -- --save
  blender -b --python docs/promo/build_victory.py -- --poster 228
  blender -b --python docs/promo/build_victory.py -- --mp4
  blender -b --python docs/promo/build_victory.py -- --preview --checks 95,112,228
"""

import argparse
import math
import random
import sys
from pathlib import Path

import bpy

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))
import build_promo as bp

ROOT = bp.ROOT
SPRITES = bp.SPRITES
OUT = HERE / "out"

# --------------------------------------------------------------------------- #
# Frame layout: 1 blender unit = 100 px, so the portrait frame is 10.8 x 19.2
# --------------------------------------------------------------------------- #
FPS = 30
FRAME_START = 1
FRAME_END = 240
FRAME_W = 10.8
FRAME_H = 19.2
HALF_W = FRAME_W / 2.0
HALF_H = FRAME_H / 2.0

POSTER_FRAME = 228
BG_IN_END = 18
TITLE_START = 158
BOSS_DEATH = 94
FLASH_PEAK = 95
HIT_FRAMES = (44, 54, 64, 74, 85)

# Palette (linear RGB)
TINT = {
    "WHITE": (1.0, 1.0, 1.0),
    "WARM_WHITE": (1.0, 0.94, 0.84),
    "ICE": (0.66, 0.86, 1.0),
    "GOLD": (1.0, 0.62, 0.14),
    "AMBER": (1.0, 0.46, 0.08),
    "YELLOW": (1.0, 0.84, 0.22),
    "RED": (1.0, 0.15, 0.16),
    "ROSE": (1.0, 0.36, 0.48),
    "PINK": (1.0, 0.26, 0.60),
    "MAGENTA": (0.95, 0.18, 0.86),
    "VIOLET": (0.56, 0.30, 1.0),
    "PURPLE": (0.42, 0.20, 0.86),
    "CYAN": (0.16, 0.78, 1.0),
    "TEAL": (0.08, 0.92, 0.82),
    "GREEN": (0.24, 1.0, 0.36),
    "LIME": (0.60, 1.0, 0.30),
    "ORANGE": (1.0, 0.36, 0.06),
    "SKY": (0.34, 0.60, 1.0),
    "BOSS_GREEN": (0.20, 0.82, 0.42),
    "BOSS_PURPLE": (0.50, 0.26, 0.80),
    "BOSS_BLUE": (0.24, 0.42, 0.88),
    "BOSS_YELLOW": (1.0, 0.78, 0.24),
    "NEBULA_PURPLE": (0.28, 0.13, 0.80),
    "NEBULA_BLUE": (0.09, 0.27, 0.80),
    "NEBULA_TEAL": (0.05, 0.50, 0.52),
    "NEBULA_GOLD": (0.48, 0.21, 0.05),
    "TITLE_SHADOW": (0.012, 0.018, 0.055),
}

RNG = random.Random(20261215)

# Jet flight path: climb, sweep right, loop at the top, settle right of the title.
JET_X = [
    (1, -4.9), (18, -4.25), (36, -3.05), (54, -1.25), (72, 0.9), (90, 2.8),
    (106, 3.5), (124, 3.0), (142, 2.1), (160, 1.65), (180, 2.35),
    (204, 3.45), (224, 3.45), (240, 3.18),
]
JET_Y = [
    (1, -11.2), (18, -7.5), (36, -4.2), (54, -1.9), (72, -0.35), (90, 0.9),
    (106, 2.0), (124, 2.75), (142, 2.25), (160, 1.35), (180, 0.85),
    (204, 0.95), (224, 0.55), (240, 0.42),
]
# Rotation in degrees (negative = banked clockwise / climbing to the right).
JET_ROT = [
    (1, -18.0), (18, -22.0), (36, -18.0), (54, -8.0), (72, 8.0), (90, 16.0),
    (106, 10.0), (124, -12.0), (142, -10.0), (160, 4.0), (180, 12.0),
    (204, 2.0), (224, -6.0), (240, -4.0),
]

# --------------------------------------------------------------------------- #
# Burst schedule
# --------------------------------------------------------------------------- #
# "shell": True means the jet fires a shell travel frames earlier from a wing.
BOSS_HITS = [
    dict(name="hit0", frame=44, x=-1.50, y=5.95, radius=1.05, outer="RED", inner="GOLD",
         rays=18, inner_rays=6, life=22, gravity=1.1, z=4.5, samples=9, travel=14, shell=True,
         head_scale=0.92, strength=0.95, ring=""),
    dict(name="hit1", frame=54, x=1.50, y=5.10, radius=1.15, outer="GOLD", inner="WHITE",
         rays=20, inner_rays=6, life=22, gravity=1.1, z=4.5, samples=9, travel=14, shell=True,
         head_scale=0.92, strength=1.0, ring=""),
    dict(name="hit2", frame=64, x=-0.95, y=4.55, radius=1.15, outer="CYAN", inner="WHITE",
         rays=20, inner_rays=6, life=22, gravity=1.1, z=4.5, samples=9, travel=13, shell=True,
         head_scale=0.92, strength=1.0, ring=""),
    dict(name="hit3", frame=74, x=1.10, y=6.35, radius=1.25, outer="PINK", inner="GOLD",
         rays=22, inner_rays=7, life=24, gravity=1.1, z=4.5, samples=10, travel=13, shell=True,
         head_scale=0.92, strength=1.0, ring=""),
    dict(name="hit4", frame=85, x=0.10, y=5.80, radius=1.55, outer="GOLD", inner="WHITE",
         rays=24, inner_rays=8, life=26, gravity=1.15, z=4.7, samples=10, travel=12, shell=True,
         head_scale=0.95, strength=1.05, ring="soft", ring_color="WARM_WHITE",
         crackle="WARM_WHITE", crackle_count=12, crackle_life=18),
]

BOSS_DEATH_BURSTS = [
    dict(name="mega", frame=BOSS_DEATH, x=0.20, y=5.72, radius=4.9, outer="GOLD", inner="WHITE",
         rays=42, inner_rays=14, inner_scale=0.52, life=46, gravity=1.45, tau=0.21, z=5.4,
         samples=16, shell=False, head_scale=1.05, trail_scale=1.1, strength=1.08,
         halo_strength=2.6, ring="both", ring_color="GOLD", ring_color2="WARM_WHITE",
         crackle="WARM_WHITE", crackle_count=24, crackle_life=28, crackle_delay=8),
    dict(name="deathRose", frame=96, x=-1.35, y=5.15, radius=3.0, outer="ROSE", inner="GOLD",
         rays=26, inner_rays=8, life=38, gravity=1.55, tau=0.22, z=5.1, samples=13,
         shell=False, head_scale=0.98, strength=0.98, ring="", inner_scale=0.5),
    dict(name="deathCyan", frame=99, x=1.75, y=6.35, radius=3.1, outer="CYAN", inner="ICE",
         rays=26, inner_rays=8, life=38, gravity=1.45, tau=0.22, z=5.0, samples=13,
         shell=False, head_scale=0.98, strength=0.98, ring="", inner_scale=0.5),
    dict(name="deathGreen", frame=102, x=0.35, y=4.75, radius=2.35, outer="GREEN", inner="WHITE",
         rays=22, inner_rays=7, life=32, gravity=1.3, tau=0.21, z=5.2, samples=12,
         shell=False, head_scale=0.95, strength=0.92, ring="", inner_scale=0.5),
]

FINALE = [
    dict(name="fwRed", frame=112, x=-3.00, y=6.45, radius=2.75, outer="RED", inner="GOLD",
         rays=28, inner_rays=9, life=42, gravity=1.8, z=5.0, samples=13, travel=15, shell=True,
         ring="", inner_scale=0.48),
    dict(name="fwCyan", frame=122, x=2.85, y=7.15, radius=2.75, outer="CYAN", inner="WARM_WHITE",
         rays=30, inner_rays=9, life=42, gravity=1.7, z=5.0, samples=13, travel=15, shell=True,
         ring="", inner_scale=0.48),
    dict(name="fwPink", frame=133, x=-2.55, y=2.55, radius=2.15, outer="PINK", inner="GOLD",
         rays=26, inner_rays=8, life=36, gravity=1.5, z=5.1, samples=12, travel=13, shell=True,
         ring="", inner_scale=0.48),
    dict(name="fwWillow", frame=143, x=2.85, y=4.45, radius=2.55, outer="GOLD", inner="WARM_WHITE",
         shape="willow", rays=28, inner_rays=8, life=48, gravity=2.7, tau=0.26, z=5.0,
         samples=15, travel=14, shell=True, ring="", head_scale=0.9, inner_scale=0.45,
         head_strength=3.4, trail_strength=2.3),
    dict(name="fwStar", frame=153, x=0.15, y=7.25, radius=2.30, outer="GREEN", inner="CYAN",
         shape="star", rays=44, inner_rays=16, life=40, gravity=0.35, tau=0.20, z=5.2,
         samples=14, travel=14, shell=True, ring="", head_scale=0.88, inner_scale=0.5,
         rotation=0.0),
    dict(name="fwViolet", frame=163, x=-3.65, y=5.20, radius=2.35, outer="VIOLET", inner="PINK",
         shape="ring", rays=32, inner_rays=10, inner_scale=0.44, squash=0.74, rotation=-0.28,
         life=36, gravity=0.85, tau=0.21, z=5.0, samples=14, travel=14, shell=True,
         ring="", head_scale=0.95),
    dict(name="fwRose", frame=173, x=2.25, y=7.15, radius=2.55, outer="PINK", inner="GOLD",
         rays=28, inner_rays=9, inner_scale=0.48, life=38, gravity=1.7, z=5.0, samples=13,
         travel=14, shell=True, ring=""),
    dict(name="fwAmber", frame=183, x=-3.15, y=7.95, radius=2.35, outer="ORANGE", inner="WARM_WHITE",
         shape="willow", rays=26, inner_rays=8, inner_scale=0.45, life=44, gravity=2.5, tau=0.26,
         z=5.0, samples=14, travel=14, shell=True, ring="", head_scale=0.9,
         head_strength=3.4, trail_strength=2.3),
    dict(name="fwTeal", frame=193, x=-0.25, y=6.90, radius=2.0, outer="TEAL", inner="GOLD",
         rays=24, inner_rays=8, inner_scale=0.48, life=34, gravity=1.4, z=5.1, samples=12,
         travel=13, shell=True, ring=""),
    dict(name="fwFinal", frame=203, x=0.25, y=5.45, radius=2.90, outer="GOLD", inner="WARM_WHITE",
         rays=44, inner_rays=16, inner_scale=0.5, life=46, gravity=1.5, tau=0.21, z=5.5,
         samples=16, travel=14, shell=True, ring="sharp", ring_color="GOLD",
         ring_color2="WARM_WHITE", halo_strength=0.9, head_scale=1.06, trail_scale=1.1, strength=1.06,
         crackle="WARM_WHITE", crackle_count=22, crackle_life=26, crackle_delay=6),
    dict(name="fwMagenta", frame=208, x=-0.90, y=2.95, radius=1.45, outer="MAGENTA", inner="GOLD",
         rays=22, inner_rays=7, inner_scale=0.48, life=32, gravity=1.15, z=5.2, samples=12,
         travel=13, shell=True, ring=""),
    dict(name="fwHeart", frame=213, x=-2.95, y=4.45, radius=1.95, outer="PINK", inner="WARM_WHITE",
         shape="heart", rays=38, inner_rays=14, inner_scale=0.5, life=34, gravity=0.35,
         tau=0.18, z=5.3, samples=14, travel=13, shell=True, ring="", head_scale=0.9,
         head_strength=3.8, trail_strength=2.0),
    dict(name="fwSky", frame=219, x=3.35, y=4.95, radius=1.80, outer="SKY", inner="ICE",
         rays=26, inner_rays=8, inner_scale=0.48, life=28, gravity=1.3, z=5.2, samples=12,
         travel=12, shell=True, ring=""),
]


# --------------------------------------------------------------------------- #
# Math helpers
# --------------------------------------------------------------------------- #

def clamp(value, low=0.0, high=1.0):
    return max(low, min(high, value))


def lerp(a, b, t):
    return a + (b - a) * t


def smoothstep(t):
    t = clamp(t)
    return t * t * (3.0 - 2.0 * t)


def smooth_value(keys, frame):
    """Cubic Hermite lookup through (frame, value) keys, clamped at both ends."""
    if frame <= keys[0][0]:
        return keys[0][1]
    if frame >= keys[-1][0]:
        return keys[-1][1]
    index = 0
    for i in range(len(keys) - 1):
        if keys[i][0] <= frame <= keys[i + 1][0]:
            index = i
            break
    f0, v0 = keys[index]
    f1, v1 = keys[index + 1]
    span = f1 - f0

    def slope(i):
        if i == 0:
            return (keys[1][1] - keys[0][1]) / (keys[1][0] - keys[0][0])
        if i == len(keys) - 1:
            return (keys[-1][1] - keys[-2][1]) / (keys[-1][0] - keys[-2][0])
        (fa, va), (fb, vb) = keys[i - 1], keys[i + 1]
        return (vb - va) / (fb - fa)

    t = (frame - f0) / span
    m0 = slope(index) * span
    m1 = slope(index + 1) * span
    t2, t3 = t * t, t * t * t
    return ((2 * t3 - 3 * t2 + 1) * v0 + (t3 - 2 * t2 + t) * m0 +
            (-2 * t3 + 3 * t2) * v1 + (t3 - t2) * m1)


def clean_keys(keys):
    table = {}
    for frame, value in keys:
        table[int(round(frame))] = value
    return sorted(table.items())


def key_socket_value(socket, keys):
    for frame, value in clean_keys(keys):
        socket.default_value = value
        socket.keyframe_insert("default_value", frame=frame)


def key_tree_output(material, node_name, keys, interp=None):
    node = material.node_tree.nodes[node_name]
    socket = node.outputs[0]
    key_socket_value(socket, keys)
    if interp:
        bp._set_interp(material.node_tree, 'nodes["%s"]' % node_name, interp)


def key_tree_input(material, node_name, socket_name, keys, interp=None):
    node = material.node_tree.nodes[node_name]
    socket = node.inputs[socket_name]
    key_socket_value(socket, keys)
    if interp:
        bp._set_interp(material.node_tree, 'nodes["%s"]' % node_name, interp)


# --------------------------------------------------------------------------- #
# Jet path sampling
# --------------------------------------------------------------------------- #

def jet_x(frame):
    return smooth_value(JET_X, frame)


def jet_y(frame):
    return smooth_value(JET_Y, frame)


def jet_rot(frame):
    return smooth_value(JET_ROT, frame) + 1.2 * math.sin(frame / 6.5)


def wing_point(frame, side):
    """World position of a wing hardpoint at a given frame."""
    x, y = jet_x(frame), jet_y(frame)
    rot = math.radians(jet_rot(frame))
    lx, ly = side * 0.56, 0.72
    return (x + lx * math.cos(rot) - ly * math.sin(rot),
            y + lx * math.sin(rot) + ly * math.cos(rot))


# --------------------------------------------------------------------------- #
# Procedural images (all packed into the .blend)
# --------------------------------------------------------------------------- #

def glow_image_for(color, size=64, power=2.6, ring=None):
    tint = TINT[color]
    name = "vfx.glow.%s.%d.%s.%s" % (color, size, power, ring)
    return bp.glow_image(name, tint, size=size, power=power, ring=ring)


def sparkle_image_for(color, size=96):
    """Four-point star glint with a hot core and short diagonal rays."""
    name = "vfx.sparkle.%s.%d" % (color, size)
    cached = bpy.data.images.get(name)
    if cached is not None:
        return cached
    tint = TINT[color]
    img = bpy.data.images.new(name, size, size, alpha=True)
    buf = [0.0] * (size * size * 4)
    half = (size - 1) / 2.0
    for y in range(size):
        dy = (y - half) / half
        for x in range(size):
            dx = (x - half) / half
            r = math.hypot(dx, dy)
            core = math.exp(-((r / 0.105) ** 2))
            h_ray = math.exp(-((dy / 0.050) ** 2)) * math.exp(-((abs(dx) / 0.36) ** 1.7))
            v_ray = math.exp(-((dx / 0.050) ** 2)) * math.exp(-((abs(dy) / 0.36) ** 1.7))
            diag_u = (dx + dy) * 0.7071
            diag_v = (dx - dy) * 0.7071
            diag1 = (math.exp(-((diag_u / 0.040) ** 2)) * math.exp(-((abs(diag_v) / 0.21) ** 1.7)) +
                     math.exp(-((diag_v / 0.040) ** 2)) * math.exp(-((abs(diag_u) / 0.21) ** 1.7)))
            a = min(1.0, core + 0.78 * (h_ray + v_ray) + 0.18 * diag1)
            a *= max(0.0, 1.0 - r ** 8)
            a = round(a * 255.0) / 255.0
            i = (y * size + x) * 4
            buf[i] = tint[0] * a
            buf[i + 1] = tint[1] * a
            buf[i + 2] = tint[2] * a
            buf[i + 3] = 1.0
    img.pixels.foreach_set(buf)
    img.update()
    img.pack()
    return img


# Fraction of the comet quad where its brightest point sits (+X is the head).
COMET_PEAK = 0.74


def comet_image_for(color, size=128):
    """Comet streak: bright white-hot tip at +X, long tail fading toward -X.

    Used by both firework rays and rising shells, so every moving trail is one
    smooth tapered stroke instead of a chain of round beads.
    """
    name = "vfx.comet.%s.%d" % (color, size)
    cached = bpy.data.images.get(name)
    if cached is not None:
        return cached
    tint = TINT[color]
    img = bpy.data.images.new(name, size, size, alpha=True)
    buf = [0.0] * (size * size * 4)
    half = (size - 1) / 2.0
    for y in range(size):
        yn = (y - half) / half
        across = math.exp(-((yn / 0.32) ** 2)) * max(0.0, 1.0 - yn ** 6)
        core_across = math.exp(-((yn / 0.15) ** 2))
        for x in range(size):
            xn = (x - half) / half
            t = (xn + 1.0) * 0.5
            if t <= COMET_PEAK:
                along = (t / COMET_PEAK) ** 1.55
            else:
                along = 1.0 - smoothstep((t - COMET_PEAK) / (1.0 - COMET_PEAK))
            a = across * along
            if a <= 0.0:
                continue
            # Leading tip burns white-hot along its centreline; the tail keeps
            # the burst tint, giving each streak a readable colour and a hot head.
            hot = clamp((along ** 3) * (0.28 + 0.72 * core_across), 0.0, 0.82)
            r = tint[0] * (1.0 - hot) + hot
            g = tint[1] * (1.0 - hot) + hot
            b = tint[2] * (1.0 - hot) + hot
            i = (y * size + x) * 4
            buf[i] = r * a
            buf[i + 1] = g * a
            buf[i + 2] = b * a
            buf[i + 3] = 1.0
    img.pixels.foreach_set(buf)
    img.update()
    img.pack()
    return img


def dark_vignette_image(name, size=192, power=1.35):
    """Soft black-alpha vignette used as a legibility scrim behind the title."""
    cached = bpy.data.images.get(name)
    if cached is not None:
        return cached
    img = bpy.data.images.new(name, size, size, alpha=True)
    buf = [0.0] * (size * size * 4)
    half = (size - 1) / 2.0
    for y in range(size):
        dy = (y - half) / half
        for x in range(size):
            dx = (x - half) / half
            r = min(1.0, math.hypot(dx, dy))
            a = (max(0.0, 1.0 - r) ** power) * max(0.0, 1.0 - r ** 4)
            a = round(a * 255.0) / 255.0
            i = (y * size + x) * 4
            buf[i] = 0.0
            buf[i + 1] = 0.0
            buf[i + 2] = 0.0
            buf[i + 3] = a
    img.pixels.foreach_set(buf)
    img.update()
    img.pack()
    return img


# --------------------------------------------------------------------------- #
# Materials and geometry helpers
# --------------------------------------------------------------------------- #

def add_gradient_text(name, body, font, size, loc, stops, strength, tracking, col):
    """Font object with a vertical emission gradient and a keyable Cover factor."""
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
    col.objects.link(obj)
    obj.location = loc
    obj.visible_shadow = False

    mat, tree = bp._new_material(name + ".mat")
    nodes, links = tree.nodes, tree.links
    out = nodes.new("ShaderNodeOutputMaterial")
    mix = nodes.new("ShaderNodeMixShader")
    emit = nodes.new("ShaderNodeEmission")
    emit.name = "Emission"
    clear = nodes.new("ShaderNodeBsdfTransparent")
    cover = nodes.new("ShaderNodeValue")
    cover.name = "Cover"
    cover.outputs[0].default_value = 0.0
    coord = nodes.new("ShaderNodeTexCoord")
    sep = nodes.new("ShaderNodeSeparateXYZ")
    ramp = nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.interpolation = "EASE"
    elements = ramp.color_ramp.elements
    elements[0].position = stops[0][0]
    elements[0].color = (stops[0][1][0], stops[0][1][1], stops[0][1][2], 1.0)
    elements[1].position = stops[-1][0]
    elements[1].color = (stops[-1][1][0], stops[-1][1][1], stops[-1][1][2], 1.0)
    for position, color in stops[1:-1]:
        element = elements.new(position)
        element.color = (color[0], color[1], color[2], 1.0)
    emit.inputs["Strength"].default_value = 0.0
    links.new(coord.outputs["Generated"], sep.inputs[0])
    links.new(sep.outputs["Y"], ramp.inputs["Fac"])
    links.new(ramp.outputs["Color"], emit.inputs["Color"])
    links.new(clear.outputs["BSDF"], mix.inputs[1])
    links.new(emit.outputs["Emission"], mix.inputs[2])
    links.new(cover.outputs[0], mix.inputs[0])
    links.new(mix.outputs["Shader"], out.inputs["Surface"])
    obj.data.materials.append(mat)
    return obj, mat


def add_shard(name, loc, angle, size, color, col, z):
    """Flat triangular boss fragment."""
    mesh = bpy.data.meshes.new(name)
    verts = [(0.0, size * 0.55), (-size * 0.42, -size * 0.35), (size * 0.48, -size * 0.12)]
    mesh.from_pydata([(v[0], v[1], 0.0) for v in verts], [], [(0, 1, 2)])
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    col.objects.link(obj)
    obj.location = (loc[0], loc[1], z)
    obj.rotation_euler = (0.0, 0.0, angle)
    obj.visible_shadow = False
    mat, fac, _emit = bp.flat_material(name + ".mat", color, 1.35)
    obj.data.materials.append(mat)
    return obj, fac


# --------------------------------------------------------------------------- #
# Firework ray shapes
# --------------------------------------------------------------------------- #

def resolve_shape(shape, count, rng, squash=1.0, rotation=0.0, base_angle=0.0):
    """Return (direction angle, radial extent) for each ray at full expansion.

    Position at time t is direction * radius * extent * (1 - exp(-t / tau))
    plus gravity, so the extents trace the chosen outline at full expansion.
    """
    if shape in ("peony", "willow"):
        points = []
        for j in range(count):
            ang = base_angle + rotation + math.tau * (j + 0.5) / count + rng.uniform(-0.035, 0.035)
            if shape == "peony":
                extent = rng.uniform(0.86, 1.07)
            else:
                extent = rng.uniform(0.72, 1.12)
            points.append((ang, extent))
        return points
    if shape == "ring":
        points = []
        for j in range(count):
            a = base_angle + math.tau * j / count
            vx, vy = math.cos(a), math.sin(a) * squash
            rx = vx * math.cos(rotation) - vy * math.sin(rotation)
            ry = vx * math.sin(rotation) + vy * math.cos(rotation)
            points.append((math.atan2(ry, rx), math.hypot(rx, ry) * (1.0 + rng.uniform(-0.02, 0.02))))
        return points
    if shape == "heart":
        points = []
        for j in range(count):
            t = base_angle + math.tau * (j + 0.5) / count + rng.uniform(-0.012, 0.012)
            x = 16.0 * math.sin(t) ** 3 / 16.0
            y = (13.0 * math.cos(t) - 5.0 * math.cos(2.0 * t) - 2.0 * math.cos(3.0 * t) -
                 math.cos(4.0 * t)) / 16.0 + 0.08
            rx = x * math.cos(rotation) - y * math.sin(rotation)
            ry = x * math.sin(rotation) + y * math.cos(rotation)
            points.append((math.atan2(ry, rx), math.hypot(rx, ry)))
        return points
    if shape == "star":
        vertices = []
        for k in range(10):
            a = math.pi / 2.0 + math.tau * k / 10.0 + rotation
            rad = 1.0 if k % 2 == 0 else 0.46
            vertices.append((rad * math.cos(a), rad * math.sin(a)))
        boundary = []
        for k in range(10):
            x0, y0 = vertices[k]
            x1, y1 = vertices[(k + 1) % 10]
            for s in range(12):
                t = s / 12.0
                boundary.append((lerp(x0, x1, t), lerp(y0, y1, t)))
        boundary.append(boundary[0])
        cumulative = [0.0]
        for (xa, ya), (xb, yb) in zip(boundary, boundary[1:]):
            cumulative.append(cumulative[-1] + math.hypot(xb - xa, yb - ya))
        total = cumulative[-1]
        points = []
        for j in range(count):
            target = total * (j + base_angle) / count
            k = 0
            while k < len(cumulative) - 2 and cumulative[k + 1] < target:
                k += 1
            seg = cumulative[k + 1] - cumulative[k]
            t = (target - cumulative[k]) / seg if seg > 0 else 0.0
            xa, ya = boundary[k]
            xb, yb = boundary[k + 1]
            x, y = lerp(xa, xb, t), lerp(ya, yb, t)
            points.append((math.atan2(y, x) + rng.uniform(-0.012, 0.012),
                           math.hypot(x, y) * (1.0 + rng.uniform(-0.02, 0.02))))
        return points
    raise ValueError("unknown firework shape: %s" % shape)


# --------------------------------------------------------------------------- #
# Particle rays
# --------------------------------------------------------------------------- #

def fade_after(u, hold):
    """Full brightness until hold, then a long smooth fade ending at zero at u=1."""
    return 1.0 - smoothstep((u - hold) / (1.0 - hold))


def add_particle_ray(name, cx, cy, angle, extent, radius, color, burst_frame, life, gravity, tau,
                     z, col, head_d, head_strength, trail_strength, samples, phase, trail_reach=0.78):
    """One firework ray: a hot round head plus a tapered comet trail.

    The trail uses the comet texture (white-hot peak near +X, tinted tail to
    -X) so each ray reads as one continuous stroke pointing outward instead of
    a pill. It holds full brightness through the opening of the burst and then
    fades slowly to exactly zero on its final key, so nothing lingers.
    """
    head_img = glow_image_for(color, 64, 2.2)
    trail_img = comet_image_for(color, 128)
    frames = sorted({int(round(burst_frame + life * i / (samples - 1))) for i in range(samples)})
    frames[0] = burst_frame
    frames[-1] = burst_frame + life

    dir_x, dir_y = math.cos(angle), math.sin(angle)

    def position(frame):
        ts = max(0.0, (frame - burst_frame) / FPS)
        reach = radius * extent * (1.0 - math.exp(-ts / tau))
        return (cx + dir_x * reach, cy + dir_y * reach - 0.5 * gravity * ts * ts, reach)

    head = None
    trail = None
    prev_pos = None
    head_x, head_y, head_s, head_e = [], [], [], []
    trail_x, trail_y, trail_rot, trail_sx, trail_sy, trail_e = [], [], [], [], [], []
    count = len(frames)
    peak_offset = COMET_PEAK - 0.5
    for index, frame in enumerate(frames):
        u = (frame - burst_frame) / max(life, 1)
        px, py, reach_here = position(frame)
        point = (px, py)
        prev = point if prev_pos is None else prev_pos
        if head is None:
            head, _socket = bp.add_glow(name + ".h", head_img, 1.0, point, strength=0.0, z=z + 0.03, col=col)
            trail, _socket = bp.add_glow(name + ".t", trail_img, 1.0, point, strength=0.0, z=z, col=col)

        # Head: shrinks and dims gently after the burst has opened.
        head_x.append((frame, point[0]))
        head_y.append((frame, point[1]))
        wobble = 0.94 + 0.08 * math.sin(phase + frame * 0.9)
        head_d_here = head_d * (1.0 - 0.46 * u) * wobble
        head_s.append((frame, 0.02 if index == 0 else head_d_here))
        if index in (0, count - 1):
            head_e.append((frame, 0.0))
        else:
            twinkle = 0.86 + 0.20 * math.sin(phase * 1.7 + frame * 0.85)
            head_e.append((frame, head_strength * fade_after(u, 0.20) * max(0.45, twinkle)))

        # Trail: one comet quad whose hottest point sits on the head. Its tail
        # stretches back along the ray by trail_reach of the current radius,
        # so the burst reads as long vivid strokes rather than short dashes.
        dx, dy = point[0] - prev[0], point[1] - prev[1]
        seg_len = math.hypot(dx, dy)
        if index == 0 or seg_len <= 1e-6:
            tan_x, tan_y = dir_x, dir_y
        else:
            tan_x, tan_y = dx / seg_len, dy / seg_len
        thick = head_d * 1.22 * (1.0 - 0.34 * u) * (0.96 + 0.06 * math.sin(phase + frame * 0.9))
        if index == 0:
            length = 0.02
        else:
            length = (reach_here * trail_reach + head_d_here * 1.55) * (0.62 + 0.38 * (1.0 - u))
        trail_x.append((frame, point[0] - tan_x * length * peak_offset))
        trail_y.append((frame, point[1] - tan_y * length * peak_offset))
        trail_rot.append((frame, math.atan2(tan_y, tan_x)))
        trail_sx.append((frame, length))
        trail_sy.append((frame, 0.02 if index == 0 else max(0.02, thick)))
        if index in (0, count - 1):
            trail_e.append((frame, 0.0))
        else:
            twinkle = 0.88 + 0.18 * math.sin(phase * 1.3 + frame * 0.7)
            trail_e.append((frame, trail_strength * fade_after(u, 0.12) * max(0.45, twinkle)))
        prev_pos = point

    bp.anim(head, "location", head_x, index=0, interp="LINEAR")
    bp.anim(head, "location", head_y, index=1, interp="LINEAR")
    bp.anim(head, "scale", head_s, index=0, interp="LINEAR")
    bp.anim(head, "scale", head_s, index=1, interp="LINEAR")
    bp.key_socket(head, "Emission", 1, [(1, 0.0)] + head_e, interp="LINEAR")

    bp.anim(trail, "location", trail_x, index=0, interp="LINEAR")
    bp.anim(trail, "location", trail_y, index=1, interp="LINEAR")
    bp.anim(trail, "rotation_euler", trail_rot, index=2, interp="LINEAR")
    bp.anim(trail, "scale", trail_sx, index=0, interp="LINEAR")
    bp.anim(trail, "scale", trail_sy, index=1, interp="LINEAR")
    bp.key_socket(trail, "Emission", 1, [(1, 0.0)] + trail_e, interp="LINEAR")


def add_crackle(name, frame, cx, cy, radius, color, count, life, z, col):
    """Poppy strobe stars that pop in around a burst and drift down."""
    img = sparkle_image_for(color, 96)
    for index in range(count):
        ang = RNG.uniform(0.0, math.tau)
        dist = radius * RNG.uniform(0.35, 0.92)
        x0 = cx + math.cos(ang) * dist
        y0 = cy + math.sin(ang) * dist
        delay = RNG.randint(0, max(1, int(life * 0.42)))
        duration = RNG.randint(max(6, life // 4), max(9, life // 2))
        start = frame + delay
        star, _emit = bp.add_glow(name + ".s%02d" % index, img, RNG.uniform(0.18, 0.34),
                                  (x0, y0), strength=0.0, z=z + 0.18, col=col)
        dx = RNG.uniform(-0.35, 0.35)
        dy = -RNG.uniform(0.25, 0.8)
        bp.anim(star, "location", [(start, x0), (start + duration, x0 + dx)], index=0, interp="LINEAR")
        bp.anim(star, "location", [(start, y0), (start + duration, y0 + dy)], index=1, interp="LINEAR")
        peak = RNG.uniform(1.3, 2.6)
        lead = max(1, duration // 3)
        bp.key_socket(star, "Emission", 1,
                      [(1, 0.0), (start, 0.0), (start + lead, peak),
                       (start + 2 * lead, peak * 0.25), (start + duration, 0.0)],
                      interp="LINEAR")


def add_embers(name, frame, cx, cy, radius, color, count, life, z, col):
    """Tiny star embers that peel off a burst and drift down while it fades."""
    img = sparkle_image_for(color, 96)
    for index in range(count):
        ang = RNG.uniform(0.0, math.tau)
        dist = radius * RNG.uniform(0.50, 0.92)
        x0 = cx + math.cos(ang) * dist
        y0 = cy + math.sin(ang) * dist
        start = frame + RNG.randint(4, max(5, life // 3))
        duration = RNG.randint(max(14, int(life * 0.60)), max(18, int(life * 0.95)))
        star, _emit = bp.add_glow(name + ".e%02d" % index, img, RNG.uniform(0.12, 0.24),
                                  (x0, y0), strength=0.0, z=z + 0.16, col=col)
        dx = RNG.uniform(-0.7, 0.7)
        dy = -RNG.uniform(0.9, 2.2)
        mid = start + int(duration * 0.45)
        bp.anim(star, "location", [(start, x0), (start + duration, x0 + dx)], index=0, interp="LINEAR")
        # Three samples make the vertical fall speed up like a gravity-dropped spark.
        bp.anim(star, "location", [(start, y0), (mid, y0 + dy * 0.30),
                                   (start + duration, y0 + dy)], index=1, interp="LINEAR")
        peak = RNG.uniform(1.3, 2.5)
        bp.key_socket(star, "Emission", 1,
                      [(1, 0.0), (start, 0.0), (start + 3, peak), (mid, peak * 0.62),
                       (start + int(duration * 0.75), peak * 0.24), (start + duration, 0.0)],
                      interp="LINEAR")


# --------------------------------------------------------------------------- #
# Fireworks: core, rays, shells
# --------------------------------------------------------------------------- #

def add_burst_core(spec, col):
    name = spec["name"]
    frame = spec["frame"]
    cx, cy, radius = spec["x"], spec["y"], spec["radius"]
    z = spec.get("z", 5.0)
    strength_scale = spec.get("strength", 1.0)
    ring = spec.get("ring", "")
    if not spec.get("core", True):
        return

    hot_img = glow_image_for("WHITE", 128, 2.2)
    halo_img = glow_image_for(spec.get("halo_tint", spec["outer"]), 160, 3.0)
    halo_strength = spec.get("halo_strength", 1.5)

    core, _ = bp.add_glow(name + ".core", hot_img, radius * 0.62, (cx, cy), strength=0.0,
                          z=z + 0.35, col=col)
    bp.key_socket(core, "Emission", 1,
                  [(1, 0.0), (frame, 0.0), (frame + 1, 11.0 * strength_scale),
                   (frame + 3, 15.0 * strength_scale), (frame + 8, 0.0)], interp="BEZIER")
    for axis in (0, 1):
        bp.anim(core, "scale", [(frame, 0.15), (frame + 3, 1.0), (frame + 9, 1.22)],
                index=axis, interp="BEZIER")

    halo, _ = bp.add_glow(name + ".halo", halo_img, radius * 2.45, (cx, cy), strength=0.0,
                          z=z + 0.12, col=col)
    bp.key_socket(halo, "Emission", 1,
                  [(1, 0.0), (frame, 0.0), (frame + 2, halo_strength * strength_scale),
                   (frame + 6, halo_strength * 0.56 * strength_scale),
                   (frame + 12, halo_strength * 0.18 * strength_scale), (frame + 18, 0.0)],
                  interp="BEZIER")
    for axis in (0, 1):
        bp.anim(halo, "scale", [(frame, 0.32), (frame + 6, 0.88), (frame + 18, 1.22)],
                index=axis, interp="BEZIER")

    if "soft" in ring or "both" in ring:
        ring_img = glow_image_for(spec.get("ring_color", spec["outer"]), 192, 2.6, ring=(0.68, 0.16))
        soft, _ = bp.add_glow(name + ".ringsoft", ring_img, radius * 2.9, (cx, cy), strength=0.0,
                              z=z + 0.08, col=col)
        bp.key_socket(soft, "Emission", 1,
                      [(1, 0.0), (frame, 0.0), (frame + 2, 1.7 * strength_scale),
                       (frame + 8, 0.85 * strength_scale), (frame + 16, 0.30 * strength_scale),
                       (frame + 24, 0.0)], interp="BEZIER")
        for axis in (0, 1):
            bp.anim(soft, "scale", [(frame, 0.16), (frame + 8, 0.80), (frame + 24, 1.32)],
                    index=axis, interp="BEZIER")
    if "sharp" in ring or "both" in ring:
        ring_img = glow_image_for(spec.get("ring_color2", "WARM_WHITE"), 192, 2.8, ring=(0.82, 0.06))
        sharp, _ = bp.add_glow(name + ".ringsharp", ring_img, radius * 2.6, (cx, cy), strength=0.0,
                               z=z + 0.10, col=col)
        bp.key_socket(sharp, "Emission", 1,
                      [(1, 0.0), (frame, 0.0), (frame + 1, 2.8 * strength_scale),
                       (frame + 5, 1.4 * strength_scale), (frame + 12, 0.50 * strength_scale),
                       (frame + 20, 0.0)], interp="BEZIER")
        for axis in (0, 1):
            bp.anim(sharp, "scale", [(frame, 0.16), (frame + 7, 0.85), (frame + 20, 1.32)],
                    index=axis, interp="BEZIER")


def add_firework(spec, col):
    name = spec["name"]
    frame = spec["frame"]
    cx, cy, radius = spec["x"], spec["y"], spec["radius"]
    life = spec["life"]
    gravity = spec.get("gravity", 1.6)
    tau = spec.get("tau", 0.22)
    shape = spec.get("shape", "peony")
    squash = spec.get("squash", 1.0)
    rotation = spec.get("rotation", 0.0)
    z = spec.get("z", 5.0)
    samples = spec.get("samples", 13)
    strength_scale = spec.get("strength", 1.0)

    add_burst_core(spec, col)

    head_d = clamp(radius * 0.064, 0.10, 0.26) * spec.get("head_scale", 1.0)
    head_strength = spec.get("head_strength", 4.2) * strength_scale
    trail_strength = spec.get("trail_strength", 2.6) * spec.get("trail_scale", 1.0) * strength_scale
    if "trail_reach" in spec:
        trail_reach = spec["trail_reach"]
    elif shape in ("heart", "star", "ring"):
        trail_reach = 0.62
    elif shape == "willow":
        trail_reach = 0.70
    else:
        trail_reach = 0.78

    outer_rays = resolve_shape(shape, spec.get("rays", 28), RNG, squash, rotation)
    for index, (angle, extent) in enumerate(outer_rays):
        add_particle_ray("%s.o%02d" % (name, index), cx, cy, angle, extent, radius, spec["outer"],
                         frame, life, gravity, tau, z, col, head_d, head_strength, trail_strength,
                         samples, RNG.uniform(0.0, math.tau), trail_reach=trail_reach)

    inner = spec.get("inner")
    inner_rays = spec.get("inner_rays", 0)
    if inner and inner_rays:
        inner_scale = spec.get("inner_scale", 0.5)
        points = resolve_shape(shape, inner_rays, RNG, squash, rotation, base_angle=0.5)
        for index, (angle, extent) in enumerate(points):
            add_particle_ray("%s.i%02d" % (name, index), cx, cy, angle, extent * inner_scale, radius,
                             inner, frame, life, gravity * 0.8, tau * 0.9, z + 0.05, col,
                             head_d * 0.72, head_strength * 0.95, trail_strength * 0.92,
                             max(8, samples - 2), RNG.uniform(0.0, math.tau), trail_reach=trail_reach * 0.9)

    if spec.get("crackle"):
        add_crackle(name + ".crackle", frame + spec.get("crackle_delay", 6), cx, cy, radius,
                    spec["crackle"], spec.get("crackle_count", 18), spec.get("crackle_life", 26),
                    z, col)

    # Every burst sheds a few star embers that outlive the main rays, so the
    # firework keeps drifting and twinkling while it fades out.
    if spec.get("embers", True):
        ember_count = spec.get("ember_count", 5 if radius < 1.6 else (8 if radius < 2.6 else 11))
        ember_life = spec.get("ember_life", max(26, min(44, int(life * 0.95))))
        ember_color = spec.get("ember_color", spec.get("inner") or spec["outer"])
        add_embers(name + ".embers", frame, cx, cy, radius, ember_color, ember_count, ember_life, z, col)


def bezier2(p0, p1, p2, t):
    t = clamp(t)
    a, b, c = (1.0 - t) ** 2, 2.0 * (1.0 - t) * t, t * t
    return (a * p0[0] + b * p1[0] + c * p2[0], a * p0[1] + b * p1[1] + c * p2[1])


def add_shell(spec, col):
    """A comet-like firework shell that arcs from the jet's wing to the burst point.

    The tail is one tapered comet quad aligned to the Bezier tangent instead of
    a row of overlapping round glows, so it reads as a single smooth streak.
    Every shell object keys its emission to exactly zero on the arrival frame,
    so nothing can stay frozen in the sky after the burst has opened.
    """
    name = spec["name"]
    arrival = spec["frame"]
    travel = spec["travel"]
    launch = arrival - travel
    target = (spec["x"], spec["y"])

    side = 1 if target[0] >= jet_x(launch) else -1
    start = wing_point(launch, side)
    control = ((start[0] + target[0]) * 0.5 + side * 0.85, (start[1] + target[1]) * 0.5 + 0.35)
    tint = spec["outer"]
    tail_img = comet_image_for(tint, 128)
    hot_img = comet_image_for("WARM_WHITE", 128)
    core_glow_img = glow_image_for("WHITE", 64, 2.2)
    halo_glow_img = glow_image_for(tint, 64, 2.35)

    z = 3.1
    frames = list(range(launch, arrival + 1))
    peak_offset = COMET_PEAK - 0.5
    tail_len, tail_width = 2.35, 0.42
    core_len, core_width = 0.90, 0.115

    streak, _ = bp.add_glow(name + ".shell.streak", tail_img, 1.0, start, strength=0.0, z=z, col=col)
    streak.scale = (tail_len, tail_width, 1.0)
    hot, _ = bp.add_glow(name + ".shell.hot", hot_img, 1.0, start, strength=0.0, z=z + 0.02, col=col)
    hot.scale = (core_len, core_width, 1.0)
    core, _ = bp.add_glow(name + ".shell.core", core_glow_img, 0.18, start, strength=0.0,
                          z=z + 0.07, col=col)
    halo, _ = bp.add_glow(name + ".shell.halo", halo_glow_img, 0.50, start, strength=0.0,
                          z=z + 0.04, col=col)

    streak_x, streak_y, streak_rot, streak_e = [], [], [], []
    hot_x, hot_y, hot_rot, hot_e = [], [], [], []
    core_x, core_y, core_e = [], [], []
    halo_x, halo_y, halo_e = [], [], []
    for frame in frames:
        u = (frame - launch) / float(travel)
        px, py = bezier2(start, control, target, u)
        # Analytic Bezier tangent, normalized: the comet axis follows the arc.
        tx = 2.0 * (1.0 - u) * (control[0] - start[0]) + 2.0 * u * (target[0] - control[0])
        ty = 2.0 * (1.0 - u) * (control[1] - start[1]) + 2.0 * u * (target[1] - control[1])
        tlen = math.hypot(tx, ty)
        if tlen <= 1e-6:
            tx, ty = target[0] - start[0], target[1] - start[1]
            tlen = max(1e-6, math.hypot(tx, ty))
        tx, ty = tx / tlen, ty / tlen
        angle = math.atan2(ty, tx)
        # Fast fade-in off the wing, gentle fade-out over the last 28% of flight;
        # env is exactly zero on the launch and arrival frames.
        env = smoothstep(u / 0.10) * (1.0 - smoothstep((u - 0.72) / 0.28))
        if frame in (launch, arrival):
            env = 0.0
        streak_x.append((frame, px - tx * tail_len * peak_offset))
        streak_y.append((frame, py - ty * tail_len * peak_offset))
        streak_rot.append((frame, angle))
        streak_e.append((frame, 3.4 * env))
        hot_x.append((frame, px - tx * core_len * peak_offset))
        hot_y.append((frame, py - ty * core_len * peak_offset))
        hot_rot.append((frame, angle))
        hot_e.append((frame, 4.2 * env))
        core_x.append((frame, px))
        core_y.append((frame, py))
        core_e.append((frame, 7.0 * env))
        halo_x.append((frame, px))
        halo_y.append((frame, py))
        halo_e.append((frame, 3.8 * env))

    for obj, xs, ys, rots, emits in (
        (streak, streak_x, streak_y, streak_rot, streak_e),
        (hot, hot_x, hot_y, hot_rot, hot_e),
        (core, core_x, core_y, None, core_e),
        (halo, halo_x, halo_y, None, halo_e),
    ):
        bp.anim(obj, "location", xs, index=0, interp="LINEAR")
        bp.anim(obj, "location", ys, index=1, interp="LINEAR")
        if rots is not None:
            bp.anim(obj, "rotation_euler", rots, index=2, interp="LINEAR")
        bp.key_socket(obj, "Emission", 1, [(1, 0.0)] + emits, interp="LINEAR")

    # Muzzle flash at the wing hardpoint.
    flash, _ = bp.add_glow(name + ".muzzle", glow_image_for("WARM_WHITE", 96, 2.4), 0.9, start,
                           strength=0.0, z=2.95, col=col)
    bp.key_socket(flash, "Emission", 1,
                  [(1, 0.0), (launch, 0.0), (launch + 1, 8.0), (launch + 4, 0.0)], interp="LINEAR")
    for axis in (0, 1):
        bp.anim(flash, "scale", [(launch, 0.45), (launch + 3, 1.25)], index=axis, interp="BEZIER")


# --------------------------------------------------------------------------- #
# Scene pieces: backdrop, jet, boss, flash, title
# --------------------------------------------------------------------------- #

def build_backdrop(scene):
    col = bp.collection("BG")
    background = bp.load_sprite("background_1.jpg")
    width = FRAME_W * 1.20
    scroll = FRAME_H * 0.62

    for index in range(2):
        mat, fac, _emit = bp.sprite_material("victory.bg%d.mat" % index, background, 1.0)
        obj = bp.add_quad("victory.bg%d" % index, width, FRAME_H, (0.0, index * FRAME_H),
                          material=mat, col=col, z=-8.0 + index * 0.01)
        bp.anim(obj, "location", [(1, index * FRAME_H), (FRAME_END, index * FRAME_H - scroll)],
                index=1, interp="LINEAR")
        # Background is already faintly present at frame 1 and reaches full
        # brightness quickly, so the opening never sits on a black card.
        bp.key_socket(obj, "Cover", 1, [(1, 0.35), (BG_IN_END, 1.0)], interp="BEZIER",
                      hold_first=False)

    # Coloured nebula blooms behind the stars.
    for name, tint, width_here, x, y, target, squash, z in (
        ("bg.nebula.purple", "NEBULA_PURPLE", 12.5, -3.4, 6.6, 0.66, 1.1, -8.35),
        ("bg.nebula.blue", "NEBULA_BLUE", 12.0, 3.8, 2.6, 0.56, 1.15, -8.30),
        ("bg.nebula.teal", "NEBULA_TEAL", 10.0, -3.8, -2.8, 0.26, 1.0, -8.25),
        ("bg.nebula.gold", "NEBULA_GOLD", 9.5, 0.5, -8.4, 0.32, 0.62, -8.20),
    ):
        obj, _emit = bp.add_glow(name, glow_image_for(tint, 256, 2.3), width_here, (x, y), strength=0.0,
                                 z=z, squash=squash, col=col)
        bp.key_socket(obj, "Emission", 1,
                      [(1, target * 0.30), (BG_IN_END, target * 0.85), (120, target),
                       (FRAME_END, target * 1.06)], interp="BEZIER", hold_first=False)

    # Ambient star glints, twinkling on a soft sine phase.
    tints = ["WHITE", "ICE", "GOLD", "CYAN", "PINK", "WARM_WHITE"]
    for index in range(34):
        color = tints[index % len(tints)]
        x = RNG.uniform(-5.05, 5.05)
        y = RNG.uniform(-9.0, 9.2)
        width_here = RNG.uniform(0.12, 0.34)
        star, _emit = bp.add_glow("bg.glint%02d" % index, sparkle_image_for(color, 96), width_here,
                                  (x, y), strength=0.0, z=-5.8 + RNG.uniform(0.0, 0.5), col=col)
        peak = RNG.uniform(1.1, 3.0)
        phase = RNG.uniform(0.0, math.tau)
        speed = RNG.uniform(2.0, 4.2)
        keys = [(1, 0.0), (BG_IN_END, 0.0)]
        for frame in range(BG_IN_END + 6, FRAME_END, 6):
            pulse = 0.24 + 0.76 * (math.sin(phase + frame * speed * 0.06) ** 2)
            keys.append((frame, peak * pulse))
        keys.append((FRAME_END, peak * (0.30 + 0.70 * math.sin(phase + FRAME_END * speed * 0.06) ** 2)))
        bp.key_socket(star, "Emission", 1, keys, interp="LINEAR")
        # Barely perceptible drift keeps the sky alive without reading as motion.
        dx = RNG.uniform(-0.35, 0.35)
        dy = RNG.uniform(-0.55, 0.15)
        bp.anim(star, "location", [(1, x), (FRAME_END, x + dx)], index=0, interp="LINEAR")
        bp.anim(star, "location", [(1, y), (FRAME_END, y + dy)], index=1, interp="LINEAR")
    return col


def build_jet(scene):
    col = bp.collection("Hero")
    jet, _fac, _emit = bp.add_sprite("jet", "jet_plane_2.png", 2.52, (jet_x(1), jet_y(1)),
                                     z=2.4, strength=1.28, col=col)
    frames = list(range(FRAME_START, FRAME_END + 1, 2))
    if frames[-1] != FRAME_END:
        frames.append(FRAME_END)
    bp.anim(jet, "location", [(f, jet_x(f)) for f in frames], index=0, interp="LINEAR")
    bp.anim(jet, "location", [(f, jet_y(f)) for f in frames], index=1, interp="LINEAR")
    bp.anim(jet, "rotation_euler", [(f, math.radians(jet_rot(f))) for f in frames], index=2, interp="LINEAR")
    for axis in (0, 1):
        bp.anim(jet, "scale", [(1, 0.84), (22, 1.0), (FRAME_END, 1.0)], index=axis, interp="BEZIER")

    # Engine flame and halo, parented so they follow the flight path.
    engine_specs = (
        ("jet.flame", glow_image_for("AMBER", 128, 2.2), 0.78, -0.86, 1.40, 3.6, 31),
        ("jet.halo", glow_image_for("GOLD", 128, 3.0), 1.28, -0.94, 1.25, 1.25, 47),
    )
    for name, image, width_here, offset, squash, base, seed in engine_specs:
        obj, _socket = bp.add_glow(name, image, width_here, (0.0, offset), strength=base, z=1.6,
                                   squash=squash, col=col)
        obj.parent = jet
        obj.location = (0.0, offset, -0.45)
        flicker = random.Random(seed)
        keys = [(frame, base * flicker.uniform(0.72, 1.28)) for frame in range(1, FRAME_END + 1, 2)]
        keys.append((FRAME_END, base * flicker.uniform(0.85, 1.15)))
        bp.key_socket(obj, "Emission", 1, keys, interp="LINEAR", hold_first=False)

    # Wing-tip strobes (left ice, right rose), parented to the jet.
    for name, color, local_x, period, phase in (
        ("jet.strobeL", "ICE", -1.03, 26, 0),
        ("jet.strobeR", "ROSE", 1.03, 26, 13),
    ):
        obj, _socket = bp.add_glow(name, glow_image_for(color, 64, 2.8), 0.46, (0.0, 0.0),
                                   strength=0.0, z=1.6, col=col)
        obj.parent = jet
        obj.location = (local_x, 0.06, -0.35)
        keys = []
        for frame in range(1, FRAME_END + 1, 2):
            on = ((frame + phase) % period) < 4
            keys.append((frame, 2.6 if on else 0.22))
        bp.key_socket(obj, "Emission", 1, keys, interp="LINEAR", hold_first=False)

    # Magical exhaust dust left behind along the flight path.
    dust_tints = ["GOLD", "ICE", "PINK", "CYAN", "WARM_WHITE"]
    rng = random.Random(771)
    for index, spawn in enumerate(range(28, 232, 8)):
        rot = math.radians(jet_rot(spawn))
        local_x = rng.uniform(-0.28, 0.28)
        x0 = jet_x(spawn) + local_x * math.cos(rot) + 1.25 * math.sin(rot)
        y0 = jet_y(spawn) + local_x * math.sin(rot) - 1.25 * math.cos(rot)
        color = dust_tints[index % len(dust_tints)]
        life = rng.randint(16, 26)
        star, _emit = bp.add_glow("jet.dust%02d" % index, sparkle_image_for(color, 96),
                                  rng.uniform(0.16, 0.30), (x0, y0), strength=0.0, z=2.1, col=col)
        dx = rng.uniform(-0.35, 0.35)
        dy = -rng.uniform(0.7, 1.5)
        peak = rng.uniform(1.2, 2.3)
        bp.anim(star, "location", [(spawn, x0), (spawn + life, x0 + dx)], index=0, interp="LINEAR")
        bp.anim(star, "location", [(spawn, y0), (spawn + life, y0 + dy)], index=1, interp="LINEAR")
        bp.key_socket(star, "Emission", 1,
                      [(1, 0.0), (spawn, 0.0), (spawn + 2, peak), (spawn + life // 2, peak * 0.45),
                       (spawn + life, 0.0)], interp="BEZIER")
    return jet


def boss_pose(frame):
    """Boss sprite centre per frame: descends, hovers, trembles before overload."""
    if frame <= 30:
        t = smoothstep((frame - 1) / 29.0)
        x = lerp(0.55, 0.20, t)
        y = lerp(10.65, 5.62, t)
    else:
        x = 0.20 + 0.16 * math.sin((frame - 30) / 17.0)
        y = 5.62 + 0.10 * math.sin((frame - 30) / 13.0)
        if frame >= 74:
            amp = min(1.0, (frame - 74) / 12.0) * 0.085
            x += amp * math.sin(frame * 2.9 + 0.4)
            y += amp * 0.85 * math.sin(frame * 3.7 + 1.1)
    return x, y


def boss_tilt(frame):
    angle = 0.022 * math.sin(frame / 15.0)
    for index, hit in enumerate(HIT_FRAMES):
        if frame >= hit:
            age = frame - hit
            angle += (-1.0 if index % 2 == 0 else 1.0) * 0.055 * math.exp(-age / 7.0) * math.sin(age * 0.9 + 0.4)
    if frame >= 78:
        angle += 0.038 * math.sin(frame * 2.3 + 0.7) * min(1.0, (frame - 78) / 8.0)
    return angle


def boss_emission(frame):
    strength = 1.05
    for hit in HIT_FRAMES:
        if frame >= hit:
            strength += 1.65 * math.exp(-(frame - hit) / 3.2)
    if frame >= 84:
        strength += 0.9 * clamp((frame - 84) / 10.0) ** 1.6
    return strength


def boss_scale(frame):
    scale = 1.0 + 0.015 * math.sin(frame / 9.0)
    for hit in HIT_FRAMES:
        if frame >= hit:
            scale += 0.024 * math.exp(-(frame - hit) / 4.0)
    if frame >= 90:
        scale += 0.115 * clamp((frame - 90) / 7.0) ** 1.4
    return scale


def build_boss(scene):
    col = bp.collection("Boss")
    bx0, by0 = boss_pose(1)

    # Red under-glow that tracks the boss.
    under_img = glow_image_for("RED", 192, 2.4)
    under, _emit = bp.add_glow("boss.glow", under_img, 8.8, (bx0, by0 - 0.55), strength=0.0,
                               z=0.4, squash=0.78, col=col)
    glow_frames = list(range(1, 99, 2))
    if glow_frames[-1] != 98:
        glow_frames.append(98)
    bp.anim(under, "location", [(f, boss_pose(f)[0] - 0.05) for f in glow_frames], index=0, interp="LINEAR")
    bp.anim(under, "location", [(f, boss_pose(f)[1] - 0.55) for f in glow_frames], index=1, interp="LINEAR")
    bp.key_socket(under, "Emission", 1,
                  [(1, 0.0), (12, 0.7), (30, 1.6), (60, 1.85), (80, 2.95), (92, 4.2),
                   (BOSS_DEATH, 5.2), (BOSS_DEATH + 4, 0.0)], interp="BEZIER", hold_first=False)

    boss, boss_fac, boss_emit = bp.add_sprite("boss", "boss_7.png", 6.0, (bx0, by0),
                                              z=1.2, strength=1.05, col=col)
    bp.key_socket(boss, "Cover", 1, [(1, 1.0), (BOSS_DEATH, 1.0), (BOSS_DEATH + 4, 0.0)],
                  interp="LINEAR")
    boss_frames = list(range(1, 99))
    bp.anim(boss, "location", [(f, boss_pose(f)[0]) for f in boss_frames], index=0, interp="LINEAR")
    bp.anim(boss, "location", [(f, boss_pose(f)[1]) for f in boss_frames], index=1, interp="LINEAR")
    bp.anim(boss, "rotation_euler", [(f, boss_tilt(f)) for f in boss_frames], index=2, interp="LINEAR")
    scale_keys = [(f, boss_scale(f)) for f in boss_frames]
    for axis in (0, 1):
        bp.anim(boss, "scale", scale_keys, index=axis, interp="LINEAR")
    bp.key_socket(boss, "Emission", 1, [(1, boss_emission(1))] +
                  [(f, boss_emission(f)) for f in boss_frames[1:]], interp="LINEAR",
                  hold_first=False)

    # Overload core: swells and strobes from frame 78 to the explosion.
    core_img = glow_image_for("WARM_WHITE", 128, 2.2)
    halo_img = glow_image_for("RED", 160, 2.8)
    charge_core, _ = bp.add_glow("boss.charge.core", core_img, 1.15, (bx0, by0), strength=0.0,
                                 z=2.95, col=col)
    charge_halo, _ = bp.add_glow("boss.charge.halo", halo_img, 2.6, (bx0, by0), strength=0.0,
                                 z=2.85, col=col)
    char_frames = list(range(78, 99))
    scale_keys, loc_x, loc_y, core_keys, halo_keys = [], [], [], [], []
    for frame in char_frames:
        u = clamp((frame - 78) / 16.0)
        if frame <= BOSS_DEATH:
            grow = 0.05 + 2.1 * (u ** 2.4)
            core_val = 16.0 * (u ** 2.2) * (0.86 + 0.14 * math.sin(frame * 2.1))
            halo_val = 9.0 * (u ** 1.8)
        else:
            fade = max(0.0, 1.0 - (frame - BOSS_DEATH) / 4.0)
            grow = 2.2 + (frame - BOSS_DEATH) * 0.2
            core_val = 22.0 * fade
            halo_val = 12.0 * fade
        scale_keys.append((frame, grow))
        px, py = boss_pose(frame)
        loc_x.append((frame, px))
        loc_y.append((frame, py))
        core_keys.append((frame, core_val))
        halo_keys.append((frame, halo_val))
    for obj, keys in ((charge_core, core_keys), (charge_halo, halo_keys)):
        bp.anim(obj, "location", loc_x, index=0, interp="LINEAR")
        bp.anim(obj, "location", loc_y, index=1, interp="LINEAR")
        for axis in (0, 1):
            bp.anim(obj, "scale", scale_keys, index=axis, interp="LINEAR")
        bp.key_socket(obj, "Emission", 1, [(1, 0.0)] + keys, interp="LINEAR")

    # Boss debris shards thrown out on detonation.
    rng = random.Random(941)
    debris_col = bp.collection("Fireworks")
    shard_colors = [TINT["BOSS_GREEN"], TINT["BOSS_PURPLE"], TINT["BOSS_BLUE"], TINT["BOSS_YELLOW"],
                    TINT["WARM_WHITE"], TINT["BOSS_PURPLE"], TINT["BOSS_GREEN"]]
    cx, cy = 0.20, 5.72
    for index in range(28):
        spawn = BOSS_DEATH + rng.randint(0, 3)
        life = rng.randint(42, 56)
        ang = rng.uniform(0.0, math.tau)
        speed = rng.uniform(3.6, 8.4)
        r0 = rng.uniform(0.15, 0.7)
        x0 = cx + math.cos(ang) * r0
        y0 = cy + math.sin(ang) * r0
        vx = math.cos(ang) * speed
        vy = math.sin(ang) * speed + rng.uniform(-0.5, 0.8)
        size = rng.uniform(0.22, 0.60)
        rot0 = rng.uniform(0.0, math.tau)
        spin = rng.uniform(-8.0, 8.0)
        shard, fac = add_shard("boss.debris%02d" % index, (x0, y0), rot0, size,
                               shard_colors[index % len(shard_colors)], debris_col, z=5.85)
        kx, ky, krot, kscale = [], [], [], []
        steps = 8
        for step in range(steps + 1):
            f = spawn + life * step / float(steps)
            ts = (f - spawn) / FPS
            kx.append((f, x0 + vx * ts))
            ky.append((f, y0 + vy * ts - 0.5 * 3.6 * ts * ts))
            krot.append((f, rot0 + spin * ts))
            kscale.append((f, 1.0 - 0.38 * step / float(steps)))
        bp.anim(shard, "location", kx, index=0, interp="LINEAR")
        bp.anim(shard, "location", ky, index=1, interp="LINEAR")
        bp.anim(shard, "rotation_euler", krot, index=2, interp="LINEAR")
        for axis in (0, 1):
            bp.anim(shard, "scale", kscale, index=axis, interp="LINEAR")
        key_socket_value(fac, [(1, 0.0), (spawn, 0.0), (spawn + 1, 1.0),
                               (spawn + life - 12, 1.0), (spawn + life, 0.0)])
    return boss


def build_flash(scene):
    col = bp.collection("FX")
    mat, fac, emit = bp.flat_material("flash.mat", (1.0, 0.96, 0.86), 2.6)
    bp.add_quad("flash", FRAME_W * 1.4, FRAME_H * 1.2, (0.0, 0.0), material=mat, col=col, z=12.0)
    key_socket_value(fac, [(1, 0.0), (92, 0.0), (93, 0.10), (94, 0.46), (FLASH_PEAK, 0.93),
                           (96, 0.55), (98, 0.18), (101, 0.0)])
    key_socket_value(emit, [(1, 0.0), (92, 0.0), (FLASH_PEAK, 3.0), (98, 0.8), (101, 0.0)])


def build_camera(scene):
    data = bpy.data.cameras.new("VictoryCam")
    data.type = "ORTHO"
    data.ortho_scale = FRAME_H
    cam = bpy.data.objects.new("VictoryCam", data)
    scene.collection.objects.link(cam)
    cam.location = (0.0, 0.0, 24.0)
    scene.camera = cam
    bp.anim(cam.data, "ortho_scale",
            [(1, FRAME_H * 1.075), (80, FRAME_H * 1.012), (BOSS_DEATH, FRAME_H * 1.035),
             (118, FRAME_H), (170, FRAME_H * 0.992), (FRAME_END, FRAME_H * 0.972)], interp="BEZIER")

    # Shake: explicit zero keys around a decaying random jitter on detonation.
    shake_rng = random.Random(195)
    key_x, key_y = [(1, 0.0), (86, 0.0)], [(1, 0.0), (86, 0.0)]
    for index, frame in enumerate(range(88, 113, 2)):
        decay = (1.0 - index / 13.0) ** 1.4
        amp = 0.11 * decay
        key_x.append((frame, shake_rng.uniform(-amp, amp)))
        key_y.append((frame, shake_rng.uniform(-amp, amp)))
    key_x.append((114, 0.0))
    key_y.append((114, 0.0))
    bp.anim(cam, "location", key_x, index=0, interp="LINEAR")
    bp.anim(cam, "location", key_y, index=1, interp="LINEAR")
    return cam


def add_flat_reveal_text(col, name, body, font, size, pos, color, strength, tracking, start,
                         duration, slide=0.28, pop=False):
    obj, fac, emit = bp.add_text(name, body, font, size, (pos[0], pos[1], pos[2]), color,
                                 strength=strength, tracking=tracking, col=col)
    key_socket_value(fac, [(1, 0.0), (start, 0.0), (start + duration, 1.0)])
    key_socket_value(emit, [(1, 0.0), (start, 0.0), (start + duration, strength)])
    bp.anim(obj, "location", [(start, pos[1] - slide), (start + duration, pos[1])],
            index=1, interp="BEZIER")
    if pop:
        for axis in (0, 1):
            bp.anim(obj, "scale", [(start, 0.86), (start + duration * 0.6, 1.035),
                                   (start + duration, 1.0)], index=axis, interp="BEZIER")
    return obj


def build_title(scene):
    col = bp.collection("Title")
    bold = bp.load_font("/System/Library/Fonts/Supplemental/Arial Black.ttf")
    cjk = bp.load_font("/System/Library/Fonts/Supplemental/Arial Unicode.ttf")
    start = TITLE_START

    # Dark scrim behind the title block keeps the type legible over the starfield.
    scrim_mat, scrim_fac, _scrim_emit = bp.sprite_material("title.scrim.mat",
                                                          dark_vignette_image("vfx.dark.scrim", 192, 1.15), 1.0)
    scrim_obj = bp.add_quad("title.scrim", 11.4, 11.6, (0.0, -4.30), material=scrim_mat, col=col, z=8.45)
    bp.key_socket(scrim_obj, "Cover", 1,
                  [(1, 0.0), (start - 6, 0.0), (start + 18, 0.88), (FRAME_END, 0.95)], interp="BEZIER")

    # CONGRATS badge with warm halo, pop-in, then gentle float and rock.
    badge_y = -1.72
    badge, badge_fac, _badge_emit = bp.add_sprite("title.badge", "congrats.png", 1.46, (0.0, badge_y),
                                                 z=10.20, strength=1.15, col=col)
    bp.key_socket(badge, "Cover", 1, [(1, 0.0), (start, 0.0), (start + 8, 1.0)], interp="BEZIER")
    for axis in (0, 1):
        bp.anim(badge, "scale", [(start, 0.25), (start + 6, 1.08), (start + 12, 1.0)],
                index=axis, interp="BEZIER")
    badge_y_keys = [(start, badge_y - 0.36), (start + 12, badge_y)]
    badge_rot_keys = [(start, 0.0), (start + 12, 0.0)]
    for frame in range(start + 12, FRAME_END + 1, 6):
        phase = (frame - (start + 12)) / 46.0 * math.tau
        badge_y_keys.append((frame, badge_y + 0.055 * math.sin(phase)))
        badge_rot_keys.append((frame, math.radians(2.4) * math.sin(phase * 0.75 + 0.4)))
    bp.anim(badge, "location", badge_y_keys, index=1, interp="BEZIER")
    bp.anim(badge, "rotation_euler", badge_rot_keys, index=2, interp="BEZIER")

    badge_halo, _ = bp.add_glow("title.badge.halo", glow_image_for("GOLD", 160, 2.6), 3.3,
                                (0.0, badge_y), strength=0.0, z=9.80, squash=0.92, col=col)
    bp.key_socket(badge_halo, "Emission", 1,
                  [(1, 0.0), (start, 0.0), (start + 14, 1.15), (start + 40, 0.88),
                   (FRAME_END, 1.05)], interp="BEZIER")
    for axis in (0, 1):
        bp.anim(badge_halo, "scale", [(start, 0.55), (start + 18, 1.0)], index=axis, interp="BEZIER")

    # Kicker above the wordmark.
    add_flat_reveal_text(col, "title.kicker", "MISSION COMPLETE", bold, 0.275,
                         (0.0, -2.72, 10.5), (0.60, 0.88, 1.0), 1.85, 1.36, start + 8, 14,
                         slide=0.14)

    # VICTORY: gradient gold wordmark with a dark offset shadow copy.
    word_y, word_z = -3.88, 10.58
    start_word, dur_word = start + 12, 16
    shadow, shadow_mat = add_gradient_text(
        "title.word.shadow", "VICTORY", bold, 1.62, (0.07, word_y - 0.085, word_z - 0.06),
        [(0.0, TINT["TITLE_SHADOW"]), (1.0, TINT["TITLE_SHADOW"])], 0.42, 1.08, col)
    word, word_mat = add_gradient_text(
        "title.word", "VICTORY", bold, 1.62, (0.0, word_y, word_z),
        [(0.0, (1.0, 0.36, 0.05)), (0.46, (1.0, 0.64, 0.14)), (0.78, (1.0, 0.88, 0.46)),
         (1.0, (1.0, 0.97, 0.84))], 2.45, 1.08, col)
    for obj, mat, base_y, strength, cover_max in (
        (shadow, shadow_mat, word_y - 0.085, 0.42, 0.92),
        (word, word_mat, word_y, 2.45, 1.0),
    ):
        key_tree_output(mat, "Cover", [(1, 0.0), (start_word, 0.0), (start_word + dur_word, cover_max)],
                        interp="LINEAR")
        key_tree_input(mat, "Emission", "Strength",
                       [(1, 0.0), (start_word, 0.0), (start_word + 7, strength * 1.18),
                        (start_word + 20, strength), (FRAME_END, strength * 1.05)], interp="BEZIER")
        bp.anim(obj, "location", [(start_word, base_y - 0.36), (start_word + dur_word, base_y)],
                index=1, interp="BEZIER")
        for axis in (0, 1):
            bp.anim(obj, "scale", [(start_word, 0.86), (start_word + 10, 1.04),
                                   (start_word + dur_word, 1.0)], index=axis, interp="BEZIER")

    word_halo, _ = bp.add_glow("title.word.halo", glow_image_for("GOLD", 256, 2.3), 7.8,
                               (0.0, word_y), strength=0.0, z=9.95, squash=0.35, col=col)
    bp.key_socket(word_halo, "Emission", 1,
                  [(1, 0.0), (start_word + 2, 0.0), (start_word + 20, 1.5),
                   (start_word + 40, 1.12), (FRAME_END, 1.32)], interp="BEZIER")
    for axis in (0, 1):
        bp.anim(word_halo, "scale", [(start_word, 0.60), (start_word + 22, 1.0)],
                index=axis, interp="BEZIER")

    # Chinese headline, divider and meta lines.
    cjk_headline = "\u4f20 \u5947 \u901a \u5173"  # 传奇通关
    add_flat_reveal_text(col, "title.zh", cjk_headline, cjk if cjk else bold, 0.64,
                         (0.0, -5.20, 10.5), (1.0, 0.93, 0.82), 2.05, 1.18, start + 22, 14,
                         slide=0.24)

    line_mat, line_fac, line_emit = bp.flat_material("title.divider.mat", (0.62, 0.84, 1.0), 1.15)
    line = bp.add_quad("title.divider", 4.6, 0.028, (0.0, -5.74), material=line_mat, col=col, z=10.4)
    key_socket_value(line_fac, [(1, 0.0), (start + 30, 0.0), (start + 44, 1.0)])
    key_socket_value(line_emit, [(1, 0.0), (start + 30, 0.0), (start + 44, 1.15)])
    bp.anim(line, "scale", [(start + 30, 0.04), (start + 44, 1.0)], index=0, interp="BEZIER")

    add_flat_reveal_text(col, "title.meta.en", "10 LEVELS CLEARED  \u00b7  HALL OF HEROES", bold, 0.265,
                         (0.0, -6.14, 10.5), (0.68, 0.82, 1.0), 1.55, 1.10, start + 34, 14,
                         slide=0.16)
    meta_zh = "\u5341\u5173\u5168\u6e05 \u00b7 \u82f1\u96c4\u6bbf\u5802"  # 十关全清 · 英雄殿堂
    add_flat_reveal_text(col, "title.meta.zh", meta_zh, cjk if cjk else bold, 0.30,
                         (0.0, -6.64, 10.5), (0.72, 0.80, 0.92), 1.25, 1.12, start + 41, 14,
                         slide=0.14)
    return word


def build_fireworks():
    col = bp.collection("Fireworks")
    for spec in BOSS_HITS + BOSS_DEATH_BURSTS + FINALE:
        add_firework(spec, col)
        if spec.get("shell"):
            add_shell(spec, col)


# --------------------------------------------------------------------------- #
# Scene / render setup
# --------------------------------------------------------------------------- #

def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = "AircraftVictory"
    world = bpy.data.worlds.new("VictoryWorld")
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


def configure_render(scene, percentage=100, samples=None):
    render = scene.render
    render.resolution_x = 1080
    render.resolution_y = 1920
    render.resolution_percentage = percentage
    render.fps = FPS
    render.fps_base = 1.0
    scene.frame_start = FRAME_START
    scene.frame_end = FRAME_END
    render.film_transparent = False
    scene.view_settings.view_transform = "Standard"
    try:
        scene.view_settings.look = "None"
    except Exception:
        pass
    try:
        scene.view_settings.exposure = 0.0
        scene.view_settings.gamma = 1.0
    except Exception:
        pass
    name = bp.choose_engine(scene, "eevee")
    print("engine: %s" % name)
    if name.startswith("BLENDER_EEVEE"):
        for attr in ("taa_render_samples", "taa_samples"):
            try:
                setattr(scene.eevee, attr, samples or 32)
            except Exception:
                continue
    return name


def render_frames_png(scene, frames, folder, percentage=100):
    """Render an explicit list of frames to PNG for QA contact sheets."""
    folder.mkdir(parents=True, exist_ok=True)
    settings = scene.render.image_settings
    try:
        settings.media_type = "IMAGE"
    except Exception:
        pass
    settings.file_format = "PNG"
    settings.color_mode = "RGB"
    scene.render.resolution_percentage = percentage
    for frame in frames:
        scene.frame_set(frame)
        scene.render.filepath = str(folder / ("frame_%04d.png" % frame))
        bpy.ops.render.render(write_still=True)
        print("check: %s" % scene.render.filepath)


def parse_args():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    parser = argparse.ArgumentParser(prog="build_victory")
    parser.add_argument("--save", action="store_true", help="write out/victory_celebration.blend")
    parser.add_argument("--mp4", action="store_true", help="render the H.264 video")
    parser.add_argument("--png", action="store_true", help="render a PNG frame sequence")
    parser.add_argument("--poster", nargs="?", type=int, const=POSTER_FRAME, default=None,
                        metavar="FRAME", help="render one still (default frame %d)" % POSTER_FRAME)
    parser.add_argument("--checks", default=None, metavar="LIST",
                        help="comma-separated frames to render into out/victory_checks/")
    parser.add_argument("--preview", action="store_true", help="halve the resolution")
    parser.add_argument("--samples", type=int, default=None)
    parser.add_argument("--no-bloom", action="store_true")
    return parser.parse_args(argv)


def main():
    args = parse_args()
    if not SPRITES.exists():
        raise SystemExit("sprite folder not found: %s" % SPRITES)

    scene = reset_scene()
    percentage = 50 if args.preview else 100
    configure_render(scene, percentage, args.samples)
    if not args.no_bloom:
        bp.add_bloom(scene)

    build_camera(scene)
    build_backdrop(scene)
    build_jet(scene)
    build_boss(scene)
    build_fireworks()
    build_flash(scene)
    build_title(scene)

    scene.frame_set(POSTER_FRAME)
    print("objects: %d  frames: %d-%d  fps: %d  poster: %d" %
          (len(bpy.data.objects), FRAME_START, FRAME_END, FPS, POSTER_FRAME))

    OUT.mkdir(parents=True, exist_ok=True)
    if args.checks:
        frames = [int(part.strip()) for part in args.checks.split(",") if part.strip()]
        render_frames_png(scene, frames, OUT / "victory_checks", percentage)
    if args.poster is not None:
        bp.render_still(scene, args.poster, OUT / "victory_poster.png")
        print("poster: %s" % (OUT / "victory_poster.png"))
    if args.png:
        bp.render_png_sequence(scene, OUT / "victory_frames", percentage)
    if args.mp4:
        bp.render_mp4(scene, OUT / "victory_celebration.mp4", percentage)
        print("video: %s" % (OUT / "victory_celebration.mp4"))
    if args.save or not (args.mp4 or args.png or args.poster is not None or args.checks):
        path = OUT / "victory_celebration.blend"
        bpy.ops.wm.save_as_mainfile(filepath=str(path))
        print("scene: %s" % path)


if __name__ == "__main__":
    main()
