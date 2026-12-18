"""Build the Aircraft new-player tutorial video and render it with Blender.

A vertical 1080 x 1920, 30 fps, 12 s (360 frame) onboarding film that teaches
the three core beats of the game over the live starfield, built from the shipped
sprites in app/src/main/res/drawable:

   1- 20  starfield settles, jet climbs in from below
  20-128  01 CONTROLS: the jet follows a glowing touch ring, guns auto-fire and
          two enemies burst
 128-238  02 POWER-UPS: heart, shield, AOE rocket and time freeze drop to the
          jet one by one; each pickup flashes and its name is captioned
 238-330  03 MISSIONS: enemy pair bursts under the bullet stream, the final boss
          descends, a rocket volley detonates it
 330-360  final card: READY, PILOT! / 准备出击 over the hovering jet

The scene is procedural, so it can be rebuilt after an art change with one
command. Shared Blender helpers are imported from build_promo.py and
build_victory.py beside this file.

Usage (Blender 4.2+ / 5.x, checked on 5.3.1, from the repository root)
--------------------------------------------------------------------------
  blender -b --python docs/promo/build_tutorial.py -- --save
  blender -b --python docs/promo/build_tutorial.py -- --poster 72
  blender -b --python docs/promo/build_tutorial.py -- --mp4
  blender -b --python docs/promo/build_tutorial.py -- --preview --checks 12,72,160,200,270,345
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
import build_victory as bv

ROOT = bp.ROOT
SPRITES = bp.SPRITES
OUT = HERE / "out"

# --------------------------------------------------------------------------- #
# Frame layout: 1 blender unit = 100 px, so the portrait frame is 10.8 x 19.2
# --------------------------------------------------------------------------- #
FPS = 30
FRAME_START = 1
FRAME_END = 360
FRAME_W = 10.8
FRAME_H = 19.2
HALF_W = FRAME_W / 2.0
HALF_H = FRAME_H / 2.0

POSTER_FRAME = 72
CH1_START, CH1_END = 20, 128
CH2_START, CH2_END = 128, 238
CH3_START, CH3_END = 238, 330
FINAL_START = 330
BOSS_ENTER = 286
BOSS_HOVER = 312
BOSS_HIT = 318

ACCENT = (0.24, 1.0, 0.64)
WHITE = (1.0, 0.97, 0.92)
WARM = (1.0, 0.86, 0.62)
ICE = (0.72, 0.90, 1.0)
SOFT = (0.80, 0.86, 0.94)

PICKUPS = (
    dict(name="heart", sprite="red_heart_1.png", en="RED HEART · +HP", zh="红心 · 恢复生命",
         outer="ROSE", inner="WARM_WHITE"),
    dict(name="shield", sprite="shield_1.png", en="SHIELD · INVINCIBLE", zh="护盾 · 无敌",
         outer="CYAN", inner="ICE"),
    dict(name="box", sprite="red_box_1.png", en="AOE ROCKET", zh="范围爆破",
         outer="GOLD", inner="ORANGE"),
    dict(name="timer", sprite="timer_1.png", en="TIME FREEZE", zh="时间冻结",
         outer="TEAL", inner="VIOLET"),
)

RNG = random.Random(20261216)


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


def jet_x(frame):
    return jet_pose(frame)[0]


def jet_y(frame):
    return jet_pose(frame)[1]


def ch1_x(frame):
    u = (frame - CH1_START) / float(CH1_END - CH1_START)
    return 1.95 * math.sin(u * 3.0 * math.pi)


def ch1_y(frame):
    u = (frame - CH1_START) / float(CH1_END - CH1_START)
    return 0.45 + 0.85 * math.sin(u * 4.0 * math.pi + 0.6)


CH3_MOVE_START = CH3_START + 14


def ch3_x(frame):
    u = (frame - CH3_MOVE_START) / float(CH3_END - CH3_MOVE_START)
    return 1.05 * math.sin(u * 2.5 * math.pi)


def ch3_y(frame):
    u = (frame - CH3_MOVE_START) / float(CH3_END - CH3_MOVE_START)
    return 0.85 + 0.45 * math.sin(u * 3.5 * math.pi)


def jet_pose(frame):
    f = clamp(frame, FRAME_START, FRAME_END)
    if f <= CH1_START:
        t = smoothstep((f - FRAME_START) / float(CH1_START - FRAME_START))
        return 0.0, lerp(-8.6, ch1_y(CH1_START), t)
    if f <= CH1_END:
        return ch1_x(f), ch1_y(f)
    if f <= CH2_START + 18:
        t = smoothstep((f - CH1_END) / 18.0)
        return lerp(ch1_x(CH1_END), 0.0, t), lerp(ch1_y(CH1_END), -4.3, t)
    if f <= CH2_END:
        u = (f - (CH2_START + 18)) / float(CH2_END - (CH2_START + 18))
        return 0.14 * math.sin(u * 3.0 * math.pi), -4.3 + 0.12 * math.sin(u * 5.0 * math.pi)
    if f <= CH3_MOVE_START:
        t = smoothstep((f - CH2_END) / float(CH3_MOVE_START - CH2_END))
        x0 = 0.14 * math.sin(3.0 * math.pi)
        y0 = -4.3 + 0.12 * math.sin(5.0 * math.pi)
        return lerp(x0, ch3_x(CH3_MOVE_START), t), lerp(y0, ch3_y(CH3_MOVE_START), t)
    if f <= CH3_END:
        return ch3_x(f), ch3_y(f)
    if f <= FINAL_START + 20:
        t = smoothstep((f - CH3_END) / 20.0)
        return lerp(ch3_x(CH3_END), 0.0, t), lerp(ch3_y(CH3_END), -4.7, t)
    u = f - (FINAL_START + 20)
    return 0.10 * math.sin(u * 0.10), -4.7 + 0.10 * math.sin(u * 0.14)


def jet_rot(frame):
    dx = jet_x(frame + 1) - jet_x(frame - 1)
    return clamp(-dx * 1.15, -0.34, 0.34) + 0.02 * math.sin(frame / 7.0)


def boss_pose(frame):
    if frame <= BOSS_ENTER:
        return 0.0, 11.8
    if frame < BOSS_HOVER:
        t = smoothstep((frame - BOSS_ENTER) / float(BOSS_HOVER - BOSS_ENTER))
        return 0.0, lerp(11.8, 4.2, t)
    return 0.12 * math.sin((frame - BOSS_HOVER) / 9.0), 4.2 + 0.08 * math.sin((frame - BOSS_HOVER) / 8.0)


def boss_scale(frame):
    if frame < BOSS_HOVER:
        return 1.0
    grow = 0.015 * math.sin((frame - BOSS_HOVER) / 4.0)
    if frame >= BOSS_HOVER + 3:
        grow += 0.13 * clamp((frame - (BOSS_HOVER + 3)) / 3.0) ** 1.2
    return 1.0 + grow


# --------------------------------------------------------------------------- #
# Image helpers
# --------------------------------------------------------------------------- #

def scrim_image(name, top_alpha=0.92, size=128, from_top=True):
    """Black alpha ramp used as a legibility scrim under HUD text."""
    cached = bpy.data.images.get(name)
    if cached is not None:
        return cached
    img = bpy.data.images.new(name, size, size, alpha=True)
    buf = [0.0] * (size * size * 4)
    for y in range(size):
        t = y / float(size - 1)
        ramp = t if from_top else (1.0 - t)
        a = round(top_alpha * (ramp ** 1.5) * 255.0) / 255.0
        for x in range(size):
            i = (y * size + x) * 4
            buf[i] = 0.0
            buf[i + 1] = 0.0
            buf[i + 2] = 0.0
            buf[i + 3] = a
    img.pixels.foreach_set(buf)
    img.update()
    img.pack()
    return img


def key_socket(owner, node_name, socket_index, keys, interp="BEZIER"):
    bp.key_socket(owner, node_name, socket_index, keys, interp=interp, hold_first=False)


# --------------------------------------------------------------------------- #
# Text helpers
# --------------------------------------------------------------------------- #

def add_reveal_text(col, name, body, font, size, x, y, color, strength, tracking,
                    start, end=None, slide=0.22, fade_in=8, fade_out=8, z=10.0, pop=False):
    obj, fac, emit = bp.add_text(name, body, font, size, (x, y, z), color,
                                 strength=strength, tracking=tracking, col=col)
    if end is None:
        fac_keys = [(1, 0.0), (start, 0.0), (start + fade_in, 1.0), (FRAME_END, 1.0)]
        emit_keys = [(1, 0.0), (start, 0.0), (start + fade_in, strength), (FRAME_END, strength)]
        loc_keys = [(start, y - slide), (start + fade_in, y)]
    else:
        fac_keys = [(1, 0.0), (start, 0.0), (start + fade_in, 1.0),
                    (end - fade_out, 1.0), (end, 0.0)]
        emit_keys = [(1, 0.0), (start, 0.0), (start + fade_in, strength),
                     (end - fade_out, strength), (end, 0.0)]
        loc_keys = [(start, y - slide), (start + fade_in, y),
                    (end - fade_out, y), (end, y + slide * 0.5)]
    bv.key_socket_value(fac, fac_keys)
    bv.key_socket_value(emit, emit_keys)
    bp.anim(obj, "location", loc_keys, index=1, interp="BEZIER")
    if pop:
        for axis in (0, 1):
            bp.anim(obj, "scale", [(start, 0.86), (start + fade_in, 1.03),
                                   (start + fade_in + 6, 1.0)], index=axis, interp="BEZIER")
    return obj


def add_chapter_banner(col, number, kicker, en, zh, start, end, bold, cjk):
    add_reveal_text(col, "ch%d.kicker" % number, kicker, bold, 0.27, 0.0, 9.02,
                    ACCENT, 1.9, 1.35, start, end, slide=0.12)
    add_reveal_text(col, "ch%d.title" % number, en, bold, 0.80, 0.0, 8.16,
                    WHITE, 2.35, 1.06, start + 2, end, slide=0.28, pop=True)
    add_reveal_text(col, "ch%d.zh" % number, zh, cjk if cjk else bold, 0.46, 0.0, 7.40,
                    WARM, 1.9, 1.15, start + 5, end, slide=0.20)


def add_caption(col, name, en, zh, start, end, bold, cjk, en_color=WHITE, size=0.40):
    add_reveal_text(col, name + ".en", en, bold, size, 0.0, -8.22,
                    en_color, 1.85, 1.04, start, end, slide=0.16, fade_in=7, fade_out=7)
    add_reveal_text(col, name + ".zh", zh, cjk if cjk else bold, 0.34, 0.0, -8.92,
                    SOFT, 1.55, 1.10, start + 2, end, slide=0.12, fade_in=7, fade_out=7)


# --------------------------------------------------------------------------- #
# Scene pieces
# --------------------------------------------------------------------------- #

def build_camera(scene):
    data = bpy.data.cameras.new("TutorialCam")
    data.type = "ORTHO"
    data.ortho_scale = 19.4
    cam = bpy.data.objects.new("TutorialCam", data)
    scene.collection.objects.link(cam)
    cam.location = (0.0, 0.0, 24.0)
    scene.camera = cam
    bp.anim(data, "ortho_scale", [(1, 19.7), (CH1_START, 19.4),
                                  (CH2_START, 19.15), (CH3_START, 18.9),
                                  (FRAME_END, 18.6)], interp="BEZIER")
    return cam


def build_scrims(scene):
    col = bp.collection("Scrim")
    # Top and bottom HUD scrims.
    for name, image, width, height, y, z in (
        ("scrim.top", scrim_image("tut.scrim.top", 0.94, 128, True), 13.0, 6.2, 7.35, 8.8),
        ("scrim.bottom", scrim_image("tut.scrim.bottom", 0.92, 128, False), 13.0, 4.2, -8.0, 8.8),
    ):
        mat, fac, _emit = bp.sprite_material(name + ".mat", image, 1.0)
        bp.add_quad(name, width, height, (0.0, y), material=mat, col=col, z=z)

    # Centered vignette behind the final card reveals only at the end.
    final_mat, final_fac, _final_emit = bp.sprite_material(
        "scrim.final.mat", bv.dark_vignette_image("tut.scrim.final", 192, 1.25), 1.0)
    bp.add_quad("scrim.final", 11.8, 8.2, (0.0, 2.1), material=final_mat, col=col, z=8.85)
    bv.key_socket_value(final_fac, [(1, 0.0), (FINAL_START - 6, 0.0),
                                    (FINAL_START + 10, 1.0), (FRAME_END, 1.0)])
    return col


def build_backdrop(scene):
    col = bp.collection("BG")
    background = bp.load_sprite("background_1.jpg")
    img_w, img_h = background.size
    width = FRAME_W * 1.25
    height = width * img_h / max(img_w, 1)
    mat, _fac, _emit = bp.sprite_material("tut.bg.mat", background, 0.68)
    bg = bp.add_quad("tut.bg", width, height, (0.0, 0.0), material=mat, col=col, z=-8.0)
    bp.anim(bg, "location", [(1, 0.9), (FRAME_END, -0.9)], index=1, interp="LINEAR")
    bv.key_socket_value(_fac, [(1, 0.0), (10, 1.0), (FRAME_END, 1.0)])

    # Soft coloured nebulae behind the field.
    for name, color, width, x, y, target, squash, z in (
        ("bg.nebula.purple", "NEBULA_PURPLE", 12.5, -3.4, 6.2, 0.84, 1.10, -8.35),
        ("bg.nebula.blue", "NEBULA_BLUE", 12.0, 3.6, 1.8, 0.68, 1.15, -8.30),
        ("bg.nebula.teal", "NEBULA_TEAL", 10.0, -3.6, -3.4, 0.36, 1.00, -8.25),
        ("bg.nebula.gold", "NEBULA_GOLD", 9.5, 0.4, -8.2, 0.38, 0.62, -8.20),
    ):
        obj, emit = bp.add_glow(name, bv.glow_image_for(color, 256, 2.3), width, (x, y),
                                strength=0.0, z=z, squash=squash, col=col)
        bv.key_socket_value(emit, [(1, 0.0), (12, target * 0.65), (90, target),
                                   (FRAME_END, target * 1.05)])

    # Twinkling star glints.
    tints = ["WHITE", "ICE", "GOLD", "CYAN", "PINK", "WARM_WHITE"]
    for index in range(16):
        color = tints[index % len(tints)]
        x = RNG.uniform(-5.0, 5.0)
        y = RNG.uniform(-8.6, 8.8)
        width_here = RNG.uniform(0.14, 0.32)
        star, emit = bp.add_glow("bg.glint%02d" % index, bv.sparkle_image_for(color, 96),
                                 width_here, (x, y), strength=0.0,
                                 z=-5.8 + RNG.uniform(0.0, 0.5), col=col)
        peak = RNG.uniform(0.70, 1.8)
        phase = RNG.uniform(0.0, math.tau)
        speed = RNG.uniform(2.0, 4.2)
        keys = [(1, 0.0), (12, 0.0)]
        for frame in range(16, FRAME_END, 6):
            pulse = 0.24 + 0.76 * (math.sin(phase + frame * speed * 0.06) ** 2)
            keys.append((frame, peak * pulse))
        keys.append((FRAME_END, peak * 0.8))
        bv.key_socket_value(emit, keys)
        dx = RNG.uniform(-0.30, 0.30)
        dy = RNG.uniform(-0.5, 0.15)
        bp.anim(star, "location", [(1, x), (FRAME_END, x + dx)], index=0, interp="LINEAR")
        bp.anim(star, "location", [(1, y), (FRAME_END, y + dy)], index=1, interp="LINEAR")
    return col


def build_jet(scene):
    col = bp.collection("Hero")
    jet = bp.add_3d_jet("jet", col, z=2.2)
    jet.location = (jet_x(1), jet_y(1), 0.0)
    frames = range(FRAME_START, FRAME_END + 1)
    bp.anim(jet, "location", [(f, jet_x(f)) for f in frames], index=0, interp="LINEAR")
    bp.anim(jet, "location", [(f, jet_y(f)) for f in frames], index=1, interp="LINEAR")
    bp.anim(jet, "rotation_euler", [(f, jet_rot(f)) for f in frames], index=2, interp="LINEAR")
    for axis in (0, 1):
        bp.anim(jet, "scale", [(1, 0.01), (5, 0.72), (CH1_START, 1.0), (FRAME_END, 1.0)],
                index=axis, interp="BEZIER")

    engine_specs = (
        ("jet.flame", bv.glow_image_for("AMBER", 128, 2.2), 0.74, -0.86, 1.38, 3.4, 31),
        ("jet.halo", bv.glow_image_for("GOLD", 128, 3.0), 1.24, -0.92, 1.22, 1.15, 47),
    )
    for name, image, width_here, offset, squash, base, seed in engine_specs:
        obj, socket = bp.add_glow(name, image, width_here, (0.0, offset), strength=base,
                                  z=1.6, squash=squash, col=col)
        obj.parent = jet
        obj.location = (0.0, offset, -0.45)
        flicker = random.Random(seed)
        keys = [(f, base * flicker.uniform(0.72, 1.28)) for f in range(1, FRAME_END + 1, 3)]
        keys.append((FRAME_END, base))
        bv.key_socket_value(socket, keys)
    return jet


def build_touch_ring(scene):
    col = bp.collection("Guide")
    start, end = 22, 124
    ring, ring_emit = bp.add_glow("guide.touch.ring", bv.glow_image_for("CYAN", 192, 2.4, ring=(0.68, 0.14)),
                                  3.6, (jet_x(start), jet_y(start)), strength=0.0, z=4.2, col=col)
    dot, dot_emit = bp.add_glow("guide.touch.dot", bv.glow_image_for("WARM_WHITE", 64, 2.6),
                                0.44, (jet_x(start), jet_y(start)), strength=0.0, z=4.35, col=col)
    bv.key_socket_value(ring_emit, [(1, 0.0), (22, 0.0), (30, 2.3), (78, 2.3), (112, 1.8), (122, 0.0)])
    bv.key_socket_value(dot_emit, [(1, 0.0), (22, 0.0), (30, 3.0), (78, 2.6), (112, 2.2), (122, 0.0)])
    frames = range(start, end + 1)
    bp.anim(ring, "location", [(f, jet_x(f)) for f in frames], index=0, interp="LINEAR")
    bp.anim(ring, "location", [(f, jet_y(f)) for f in frames], index=1, interp="LINEAR")
    bp.anim(dot, "location", [(f, jet_x(f) + 0.72) for f in frames], index=0, interp="LINEAR")
    bp.anim(dot, "location", [(f, jet_y(f) - 0.62) for f in frames], index=1, interp="LINEAR")
    # Gentle pulse on the ring so it reads as a live touch indicator.
    scale_keys = [(f, 1.0 + 0.05 * math.sin((f - 22) / 6.0)) for f in range(22, end + 1, 4)]
    scale_keys.append((end, 1.0))
    for axis in (0, 1):
        bp.anim(ring, "scale", scale_keys, index=axis, interp="BEZIER")
    return ring


def add_burst(col, name, x, y, frame, outer, inner, size=1.7, life=14, z=4.6,
              rings=1, sparks=6, seed=0):
    rng = random.Random(seed + int(frame) * 31 + len(name))
    core, core_emit = bp.add_glow(name + ".core", bv.glow_image_for(inner, 128, 2.2),
                                  size * 0.55, (x, y), strength=0.0, z=z + 0.25, col=col)
    bv.key_socket_value(core_emit, [(1, 0.0), (frame - 1, 0.0), (frame + 1, 7.5),
                                    (frame + 4, 3.0), (frame + life, 0.0)])
    for axis in (0, 1):
        bp.anim(core, "scale", [(frame - 1, 0.2), (frame + 2, 1.0), (frame + life, 0.55)],
                index=axis, interp="BEZIER")

    halo, halo_emit = bp.add_glow(name + ".halo", bv.glow_image_for(outer, 160, 2.6),
                                  size * 2.1, (x, y), strength=0.0, z=z, col=col)
    bv.key_socket_value(halo_emit, [(1, 0.0), (frame - 1, 0.0), (frame + 2, 4.6),
                                    (frame + life, 0.0)])
    for axis in (0, 1):
        bp.anim(halo, "scale", [(frame - 1, 0.25), (frame + life, 1.25)], index=axis, interp="BEZIER")

    ring_specs = [(outer, 1.0, 0.0)]
    if rings > 1:
        ring_specs.append((inner, 0.72, 2.0))
    for index, (color, speed, delay) in enumerate(ring_specs):
        ring_img = bv.glow_image_for(color, 192, 2.4, ring=(0.68, 0.15))
        ring_obj, ring_emit = bp.add_glow(name + ".ring%d" % index, ring_img, size * 1.15 * speed,
                                          (x, y), strength=0.0, z=z + 0.1, col=col)
        bv.key_socket_value(ring_emit, [(1, 0.0), (frame - 1 + delay, 0.0),
                                        (frame + 1 + delay, 2.6), (frame + life, 0.0)])
        for axis in (0, 1):
            bp.anim(ring_obj, "scale", [(frame - 1 + delay, 0.25), (frame + life + 2, 1.8 + index * 0.25)],
                    index=axis, interp="BEZIER")

    for index in range(sparks):
        angle = math.tau * index / max(sparks, 1) + rng.uniform(-0.3, 0.3)
        dist = size * rng.uniform(0.55, 1.05)
        spark, spark_emit = bp.add_glow(name + ".spark%d" % index,
                                        bv.glow_image_for(inner, 64, 2.6), 0.17,
                                        (x, y), strength=0.0, z=z + 0.15, col=col)
        bp.anim(spark, "location", [(frame, x), (frame + life, x + math.cos(angle) * dist)],
                index=0, interp="BEZIER")
        bp.anim(spark, "location", [(frame, y), (frame + life, y + math.sin(angle) * dist)],
                index=1, interp="BEZIER")
        bv.key_socket_value(spark_emit, [(1, 0.0), (frame - 1, 0.0), (frame + 1, 3.2),
                                         (frame + life * 0.55, 1.5), (frame + life, 0.0)])


def add_enemy(col, name, sprite, x, y, appear, hit, outer, inner, width=1.35):
    obj, fac, _emit = bp.add_sprite(name, sprite, width, (x, y + 1.8), z=1.8, strength=1.12, col=col)
    bv.key_socket_value(fac, [(1, 0.0), (appear - 2, 0.0), (appear + 2, 1.0),
                              (hit - 1, 1.0), (hit + 2, 0.0)])
    bob = [(hit - 1, y + 0.06 * math.sin((hit - appear) / 5.0)), (hit + 2, y - 0.25)]
    y_keys = [(appear - 2, y + 1.9), (appear + 6, y)]
    for frame in range(appear + 10, hit - 1, 4):
        y_keys.append((frame, y + 0.08 * math.sin((frame - appear) / 5.0)))
    y_keys.extend(bob)
    bp.anim(obj, "location", y_keys, index=1, interp="BEZIER")
    for axis in (0, 1):
        bp.anim(obj, "scale", [(appear - 2, 0.55), (appear + 4, 1.06), (appear + 8, 1.0),
                               (hit - 1, 1.0), (hit + 2, 0.55)], index=axis, interp="BEZIER")
    add_burst(col, name + ".burst", x, y, hit, outer, inner, size=1.55, life=14,
              z=4.5, sparks=6, seed=7)
    return obj


def add_bullets(col, start, end, step, offset_x=0.0):
    """Auto-fire stream from the jet's twin cannons, straight upward."""
    image = bv.glow_image_for("GOLD", 64, 2.4)
    count = 0
    for frame in range(start, end + 1, step):
        side = 1.0 if count % 2 == 0 else -1.0
        x0 = jet_x(frame) + side * 0.28 + offset_x
        y0 = jet_y(frame) + 1.02
        life = 10
        travel = 4.8
        obj, emit = bp.add_glow("bullet%03d" % count, image, 0.16, (x0, y0),
                                strength=0.0, z=3.2, squash=2.6, col=col)
        bp.anim(obj, "location", [(frame, y0), (frame + life, y0 + travel)],
                index=1, interp="LINEAR")
        bv.key_socket_value(emit, [(1, 0.0), (frame - 1, 0.0), (frame, 2.8),
                                   (frame + life - 3, 2.0), (frame + life, 0.0)])
        count += 1
    return count


def add_item(col, index, spec, bold, cjk):
    start = CH2_START + 8 + index * 24
    pickup = start + 14
    label_start = pickup - 5
    label_end = (pickup + 24 - 5) if index < len(PICKUPS) - 1 else CH2_END
    outer, inner = spec["outer"], spec["inner"]

    # Halo behind the falling pickup.
    halo, halo_emit = bp.add_glow("pickup%d.halo" % index, bv.glow_image_for(outer, 160, 2.5),
                                  2.9, (0.0, 3.5), strength=0.0, z=2.7, col=col)
    bv.key_socket_value(halo_emit, [(1, 0.0), (start - 2, 0.0), (start + 3, 1.15),
                                    (pickup, 0.85), (pickup + 4, 0.0)])

    item, fac, _emit = bp.add_sprite("pickup%d" % index, spec["sprite"], 1.7, (0.0, 3.5),
                                     z=3.2, strength=1.18, col=col)
    bv.key_socket_value(fac, [(1, 0.0), (start - 2, 0.0), (start + 2, 1.0),
                              (pickup + 1, 1.0), (pickup + 4, 0.0)])
    y_keys, x_keys, halo_y_keys, halo_x_keys, rot_keys = [], [], [], [], []
    for frame in range(start - 2, pickup + 5, 2):
        u = clamp((frame - (start - 2)) / float(pickup - (start - 2)))
        # Accelerates gently as it is pulled toward the jet.
        t = u ** 1.25
        x = 0.22 * math.sin(u * math.tau + index * 0.7)
        y = lerp(3.5, -2.75, t)
        y_keys.append((frame, y))
        x_keys.append((frame, x))
        halo_y_keys.append((frame, y))
        halo_x_keys.append((frame, x))
        rot_keys.append((frame, 0.16 * math.sin(u * math.tau * 1.5 + index)))
    bp.anim(item, "location", x_keys, index=0, interp="LINEAR")
    bp.anim(item, "location", y_keys, index=1, interp="LINEAR")
    bp.anim(item, "rotation_euler", rot_keys, index=2, interp="LINEAR")
    bp.anim(halo, "location", halo_x_keys, index=0, interp="LINEAR")
    bp.anim(halo, "location", halo_y_keys, index=1, interp="LINEAR")
    for axis in (0, 1):
        bp.anim(item, "scale", [(start - 2, 0.25), (start + 2, 1.05),
                                (start + 6, 1.0), (pickup, 1.02), (pickup + 4, 0.35)],
                index=axis, interp="BEZIER")

    add_burst(col, "pickup%d.burst" % index, 0.0, -2.75, pickup, outer, inner,
              size=1.45, life=12, z=4.4, sparks=5, seed=20 + index)

    add_reveal_text(col, "pickup%d.label.en" % index, spec["en"], bold, 0.44, 0.0, -8.20,
                    WHITE, 1.85, 1.05, label_start, label_end, slide=0.14, fade_in=5, fade_out=5)
    add_reveal_text(col, "pickup%d.label.zh" % index, spec["zh"], cjk if cjk else bold,
                    0.34, 0.0, -8.92, SOFT, 1.55, 1.10, label_start + 1, label_end,
                    slide=0.10, fade_in=5, fade_out=5)


def build_pickups(col, bold, cjk):
    for index, spec in enumerate(PICKUPS):
        add_item(col, index, spec, bold, cjk)


def build_boss(scene):
    col = bp.collection("Boss")
    # Red under-glow follows the descending boss.
    under, under_emit = bp.add_glow("boss.under", bv.glow_image_for("RED", 192, 2.4), 6.8,
                                    (0.0, 10.8), strength=0.0, z=0.5, squash=0.82, col=col)
    bv.key_socket_value(under_emit, [(1, 0.0), (BOSS_ENTER - 2, 0.0), (BOSS_ENTER + 10, 1.5),
                                     (BOSS_HOVER, 2.2), (BOSS_HIT, 3.0), (BOSS_HIT + 4, 0.0)])
    frames = range(BOSS_ENTER - 2, BOSS_HIT + 5)
    bp.anim(under, "location", [(f, boss_pose(f)[0]) for f in frames], index=0, interp="LINEAR")
    bp.anim(under, "location", [(f, boss_pose(f)[1] - 0.5) for f in frames], index=1, interp="LINEAR")

    boss, fac, _emit = bp.add_sprite("boss", "boss_7.png", 4.4, (0.0, 11.8),
                                     z=1.4, strength=1.1, col=col)
    bv.key_socket_value(fac, [(1, 0.0), (BOSS_ENTER - 1, 0.0), (BOSS_ENTER + 2, 1.0),
                              (BOSS_HIT, 1.0), (BOSS_HIT + 4, 0.0)])
    bframes = list(range(BOSS_ENTER, BOSS_HIT + 5))
    bp.anim(boss, "location", [(f, boss_pose(f)[0]) for f in bframes], index=0, interp="LINEAR")
    bp.anim(boss, "location", [(f, boss_pose(f)[1]) for f in bframes], index=1, interp="LINEAR")
    bp.anim(boss, "rotation_euler", [(f, 0.03 * math.sin((f - BOSS_ENTER) / 8.0)) for f in bframes],
            index=2, interp="LINEAR")
    for axis in (0, 1):
        bp.anim(boss, "scale", [(f, boss_scale(f)) for f in bframes], index=axis, interp="LINEAR")
    return boss


def build_mission_burst(col, bold, cjk):
    # Two escorts burst before the boss arrives.
    add_enemy(col, "enemy.right", "enemy_2.png", 1.0, 4.4, 246, 268,
              "ROSE", "WARM_WHITE", width=1.30)
    add_enemy(col, "enemy.left", "enemy_5.png", -1.0, 4.25, 258, 290,
              "GOLD", "WARM_WHITE", width=1.30)

    # Rocket volley: an arcing sprite from the jet to the boss.
    volley, fac, _emit = bp.add_sprite("rocket.volley", "missile_1.png", 2.0, (0.0, 0.0),
                                       z=3.6, strength=1.25, col=col)
    launch, impact = 298, BOSS_HIT - 2
    bv.key_socket_value(fac, [(1, 0.0), (launch - 1, 0.0), (launch + 1, 1.0),
                              (impact, 1.0), (impact + 2, 0.0)])
    x_keys, y_keys, rot_keys = [], [], []
    for frame in range(launch, impact + 3):
        u = clamp((frame - launch) / float(impact - launch))
        x0, y0 = jet_x(launch), jet_y(launch) + 1.0
        x1, y1 = 0.0, 4.3
        # Slight outward bow so the volley reads as an arc, not a straight rail.
        x_keys.append((frame, lerp(x0, x1, u) - 0.35 * math.sin(u * math.pi)))
        y_keys.append((frame, lerp(y0, y1, u)))
        rot_keys.append((frame, lerp(-0.22, 0.05, u)))
    bp.anim(volley, "location", x_keys, index=0, interp="LINEAR")
    bp.anim(volley, "location", y_keys, index=1, interp="LINEAR")
    bp.anim(volley, "rotation_euler", rot_keys, index=2, interp="LINEAR")

    # Boss detonation: large double-ring burst with lots of hot sparks.
    bx, by = boss_pose(BOSS_HIT)
    add_burst(col, "boss.burst", bx, by, BOSS_HIT, "GOLD", "WARM_WHITE",
              size=4.4, life=22, z=5.2, rings=2, sparks=14, seed=91)
    add_burst(col, "boss.burst.rose", bx - 0.9, by + 0.5, BOSS_HIT + 2, "ROSE", "GOLD",
              size=2.2, life=16, z=5.0, rings=0, sparks=5, seed=92)
    add_burst(col, "boss.burst.cyan", bx + 1.0, by - 0.3, BOSS_HIT + 4, "CYAN", "ICE",
              size=1.9, life=15, z=4.9, rings=0, sparks=4, seed=93)


def build_final_card(col, bold, cjk):
    start = FINAL_START
    add_reveal_text(col, "final.kicker", "TUTORIAL COMPLETE", bold, 0.28, 0.0, 3.78,
                    ACCENT, 1.9, 1.35, start, None, slide=0.14, fade_in=6)
    add_reveal_text(col, "final.title", "READY, PILOT!", bold, 0.90, 0.0, 2.82,
                    WHITE, 2.45, 1.05, start + 2, None, slide=0.30, fade_in=6, pop=True)
    add_reveal_text(col, "final.zh", "准备出击", cjk if cjk else bold, 0.62, 0.0, 1.58,
                    WARM, 2.05, 1.16, start + 6, None, slide=0.24, fade_in=6)
    add_reveal_text(col, "final.meta.en", "FLY  ·  COLLECT  ·  SURVIVE", bold, 0.29, 0.0, 0.48,
                    WHITE, 2.6, 1.14, start + 12, None, slide=0.12, fade_in=6)
    add_reveal_text(col, "final.meta.zh", "飞行 · 收集 · 生存", cjk if cjk else bold, 0.28,
                    0.0, -0.08, WHITE, 2.2, 1.15, start + 15, None, slide=0.10, fade_in=6)

    # Divider line grows from the center under the Chinese headline.
    mat, fac, emit = bp.flat_material("final.divider.mat", (0.55, 0.95, 0.82), 1.35)
    line = bp.add_quad("final.divider", 3.4, 0.028, (0.0, 0.95), material=mat,
                       col=bp.collection("Title"), z=10.1)
    bv.key_socket_value(fac, [(1, 0.0), (start + 12, 0.0), (start + 24, 1.0), (FRAME_END, 1.0)])
    bv.key_socket_value(emit, [(1, 0.0), (start + 12, 0.0), (start + 24, 1.35), (FRAME_END, 1.35)])
    bp.anim(line, "scale", [(start + 12, 0.04), (start + 24, 1.0)], index=0, interp="BEZIER")


def build_titles(col, bold, cjk):
    add_chapter_banner(col, 1, "01 / CONTROLS", "DRAG TO MOVE", "拖动操控",
                       CH1_START, CH1_END, bold, cjk)
    add_caption(col, "ch1.caption", "Drag anywhere to steer. Guns fire automatically.",
                "拖动屏幕操控战机，子弹自动发射", CH1_START + 6, CH1_END - 4, bold, cjk)

    add_chapter_banner(col, 2, "02 / POWER-UPS", "COLLECT SUPPLIES", "拾取补给道具",
                       CH2_START, CH2_END, bold, cjk)

    add_chapter_banner(col, 3, "03 / MISSIONS", "CLEAR 10 LEVELS", "十关战役 · 每关首领",
                       CH3_START, CH3_END - 2, bold, cjk)
    add_caption(col, "ch3.caption", "A boss guards every level", "每关末尾都有首领，击败它才能过关",
                CH3_START + 8, CH3_END - 8, bold, cjk)


# --------------------------------------------------------------------------- #
# Scene / render setup
# --------------------------------------------------------------------------- #

def reset_scene():
    scene = bp.reset_scene()
    scene.name = "AircraftTutorial"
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
                setattr(scene.eevee, attr, samples or 24)
            except Exception:
                continue
    return name


def render_frames_png(scene, frames, folder, percentage=100):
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
    parser = argparse.ArgumentParser(prog="build_tutorial")
    parser.add_argument("--save", action="store_true", help="write out/tutorial_guide.blend")
    parser.add_argument("--mp4", action="store_true", help="render the H.264 video")
    parser.add_argument("--png", action="store_true", help="render a PNG frame sequence")
    parser.add_argument("--poster", nargs="?", type=int, const=POSTER_FRAME, default=None,
                        metavar="FRAME", help="render one still (default frame %d)" % POSTER_FRAME)
    parser.add_argument("--checks", default=None, metavar="LIST",
                        help="comma-separated frames to render into out/tutorial_checks/")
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

    bold = bp.load_font("/System/Library/Fonts/Supplemental/Arial Black.ttf")
    cjk = bp.load_font("/System/Library/Fonts/Supplemental/Arial Unicode.ttf")
    if bold is None:
        raise SystemExit("Arial Black font not found")

    cam = build_camera(scene)
    build_scrims(scene)
    build_backdrop(scene)
    build_jet(scene)
    build_touch_ring(scene)
    build_titles(bp.collection("Title"), bold, cjk)

    guides = bp.collection("Guide")
    add_bullets(guides, CH1_START + 8, CH1_END - 16, 4)
    add_enemy(guides, "ch1.enemy0", "enemy_1.png", -1.75, 4.75, 26, 62,
              "GOLD", "WARM_WHITE", width=1.35)
    add_enemy(guides, "ch1.enemy1", "enemy_4.png", 1.75, 4.45, 34, 98,
              "ROSE", "WARM_WHITE", width=1.25)
    build_pickups(guides, bold, cjk)
    add_bullets(guides, CH3_MOVE_START + 2, BOSS_HIT - 10, 4)
    build_boss(scene)
    build_mission_burst(guides, bold, cjk)
    build_final_card(bp.collection("Title"), bold, cjk)

    # Camera shake on the boss detonation.
    bp.anim(cam, "location", [(1, 0.0), (BOSS_HIT - 2, 0.0), (BOSS_HIT, 0.10),
                              (BOSS_HIT + 2, -0.09), (BOSS_HIT + 4, 0.06),
                              (BOSS_HIT + 6, -0.03), (BOSS_HIT + 8, 0.0),
                              (FRAME_END, 0.0)], index=0, interp="LINEAR")
    bp.anim(cam, "location", [(1, 0.0), (BOSS_HIT - 2, 0.0), (BOSS_HIT, 0.12),
                              (BOSS_HIT + 2, 0.08), (BOSS_HIT + 4, -0.07),
                              (BOSS_HIT + 6, 0.04), (BOSS_HIT + 8, 0.0),
                              (FRAME_END, 0.0)], index=1, interp="LINEAR")

    scene.frame_set(POSTER_FRAME)
    print("objects: %d  frames: %d-%d  fps: %d  poster: %d" %
          (len(bpy.data.objects), FRAME_START, FRAME_END, FPS, POSTER_FRAME))

    OUT.mkdir(parents=True, exist_ok=True)
    if args.checks:
        frames = [int(part.strip()) for part in args.checks.split(",") if part.strip()]
        render_frames_png(scene, frames, OUT / "tutorial_checks", percentage)
    if args.poster is not None:
        bp.render_still(scene, args.poster, OUT / "tutorial_poster.png")
        print("poster: %s" % (OUT / "tutorial_poster.png"))
    if args.png:
        bp.render_png_sequence(scene, OUT / "tutorial_frames", percentage)
    if args.mp4:
        bp.render_mp4(scene, OUT / "tutorial_guide.mp4", percentage)
        print("video: %s" % (OUT / "tutorial_guide.mp4"))
    if args.save or not (args.mp4 or args.png or args.poster is not None or args.checks):
        path = OUT / "tutorial_guide.blend"
        bpy.ops.wm.save_as_mainfile(filepath=str(path))
        print("scene: %s" % path)


if __name__ == "__main__":
    main()
