# Aircraft Blender renders

Three vertical films built with Blender from the game's own sprites. Nothing is
modelled by hand: all scenes are procedural, so a film can be rebuilt after
an art change with one command.

| Script | Output | Length | Purpose |
|---|---|---|---|
| `build_promo.py` | `out/aircraft_promo.mp4` | 15 s (450 frames) | promo: waves, boss fight, wordmark |
| `build_victory.py` | `out/victory_celebration.mp4` | 8 s (240 frames) | post-clear celebration: the jet fires fireworks, the boss explodes, victory title |
| `build_tutorial.py` | `out/tutorial_guide.mp4` | 12 s (360 frames) | first-run tutorial: drag-to-move controls, power-ups, boss mission warning |

All render at 1080 x 1920 (vertical), 30 fps, EEVEE with the standard view
transform and compositor bloom, from `app/src/main/res/drawable`.
The tutorial and victory films use a procedural low-poly 3D fighter with
metallic surfaces, a glass canopy and emissive engines to preview the planned
3D direction while keeping the existing top-down gameplay framing.

## Tutorial guide

The 12-second onboarding film is shown once when the player first enters level
1 (`MainActivity` owns the skippable Compose overlay; skipping or finishing
persists `tutorial_video_shown` in `SettingsRepository` and resumes the level
timer). It uses the default airframe (`jet_plane_2.png`), enemy sprites
`enemy_1/2/4/5.png`, the final boss (`boss_7.png`), the `missile_1.png`
volley and the four pickup sprites `red_heart_1.png`, `shield_1.png`,
`red_box_1.png` and `timer_1.png` over the `background_1.jpg` starfield.

| | |
|---|---|
| Resolution | 1080 x 1920 (vertical) |
| Frame rate | 30 fps |
| Length | 12 s (360 frames) |
| Poster frame | 72 |
| Source art | `jet_plane_2.png`, `enemy_1/2/4/5.png`, `boss_7.png`, `missile_1.png`, pickup sprites, `background_1.jpg` |

Rebuild (run from the repository root):

    blender -b --python docs/promo/build_tutorial.py -- --save
    blender -b --python docs/promo/build_tutorial.py -- --poster 72
    blender -b --python docs/promo/build_tutorial.py -- --mp4
    blender -b --python docs/promo/build_tutorial.py -- --preview --checks 12,72,160,270,318,358

Outputs land in `docs/promo/out/` (ignored by git): `tutorial_guide.mp4`
(H.264, no audio track), `tutorial_poster.png`, `tutorial_guide.blend`, and
with `--checks`/`--png`, `tutorial_checks/` / `tutorial_frames/`. Copy the
mp4 and poster into `app/src/main/assets/promo/` after rendering.

### Timeline

| Frames | Beat |
|---|---|
| 1-20 | starfield, nebulae and glints fade in; the jet climbs from below |
| 20-128 | 01 CONTROLS: the jet follows a pulsing cyan touch ring with auto-fire bullets; two enemies burst under the stream |
| 128-238 | 02 POWER-UPS: heart, shield, AOE rocket and time freeze descend one at a time into the jet's pickup burst, each with a bilingual caption |
| 238-330 | 03 MISSIONS: two escorts burst, the boss descends with a red under-glow, the rocket volley arcs up and detonates it with camera shake |
| 330-360 | centered scrim and final card: TUTORIAL COMPLETE, READY, PILOT! / 准备出击, FLY · COLLECT · SURVIVE |

### Notes for the next edit

- The script imports `build_promo.py` (scene/material/text/glow helpers) and
  `build_victory.py` (glow/sparkle images, packed scrim image, keyframe value
  helper) beside it. Keep all three files together.
- `jet_pose(frame)`, `boss_pose(frame)` and the chapter frame constants drive
  every moving beat, so shifting a chapter only needs updating the constants
  and the sampled key lists; bullets, the touch ring and the rocket read the jet
  position from those functions.
- Chapter banners and captions go through `add_reveal_text`, which keys both
  the flat-material `Fac` coverage and the emission strength plus a short
  vertical slide; pass `end=None` for final-card text that stays visible.
- Top and bottom legibility scrims use generated black-alpha ramps packed into
  the .blend; keep `img.pack()` for any new generated image.
- The final-card text positions sit inside the centered radial scrim quad;
  keep the divider and meta lines within `y` 1.1..0.0 so they clear the jet
  hovering near `y = -4.7`.

## Victory celebration

The 8-second post-clear scene uses the player's default airframe
(`jet_plane_2.png`), the final boss (`boss_7.png`), the `congrats.png` badge
and the `background_1.jpg` starfield. Ground firework art (glows, streaks,
sparkles, rings, scrim) is generated and packed into the scene at build time.

| | |
|---|---|
| Resolution | 1080 x 1920 (vertical) |
| Frame rate | 30 fps |
| Length | 8 s (240 frames) |
| Poster frame | 228 |
| Source art | `jet_plane_2.png`, `boss_7.png`, `congrats.png`, `background_1.jpg` |

Rebuild (Blender 4.2 or newer, checked against 5.3.1; run from the repository root):

    blender -b --python docs/promo/build_victory.py -- --save             # scene only
    blender -b --python docs/promo/build_victory.py -- --poster 228       # full-res still
    blender -b --python docs/promo/build_victory.py -- --mp4              # 8 s video
    blender -b --python docs/promo/build_victory.py -- --preview --checks 104,160,228

Optional flags: `--preview` (50% resolution), `--samples N`, `--no-bloom`,
`--png` (PNG sequence for a manual encode), `--checks LIST` (comma-separated
frames into `out/victory_checks/`). Outputs land in `docs/promo/out/` (ignored
by git): `victory_celebration.mp4` (H.264, no audio track), `victory_poster.png`,
`victory_celebration.blend`, and with `--png`, `victory_frames/`.

### Timeline

| Frames | Beat |
|---|---|
| 1-18 | starfield, purple/blue nebula and twinkling glints fade in; camera settles |
| 1-30 | boss descends into the upper sky, red under-glow rises |
| 1-54 | jet climbs in from the lower left; engine flame, wing strobes and exhaust dust |
| 30-85 | five shells arc from the jet's wings to the boss; each hit bursts and flashes the sprite |
| 78-93 | boss core overloads, sprite trembles, swells and strobes |
| 93-104 | white flash, boss detonation: gold mega burst, rose/cyan/green bursts, dual shockwave rings, 28 debris shards, camera shake |
| 97-208 | finale shells from the jet: red, cyan, pink, gold willow, green star, violet ring, rose, amber willow, teal, gold mega, magenta, pink heart, sky peony |
| 158-212 | scrim, CONGRATS badge, MISSION COMPLETE, VICTORY wordmark, 传奇通关, divider and meta lines reveal in sequence |

### Notes for the next edit

- `build_victory.py` imports the shared helpers from `build_promo.py` beside it
  (`glow_image`, materials, quads, keyframe helpers, bloom, render writers).
  Keep both files together.
- **Particle rays are head + comet.** Each firework ray owns a circular glow
  head and a tapered comet quad whose white-hot peak sits on the head; its tail
  reaches back `trail_reach` of the current radius. Both are additive quads
  keyed on the same sample frames. Drag (`1 - exp(-t / tau)`) expands the ray,
  gravity bends it down, `fade_after()` holds full brightness briefly and then
  fades slowly to exactly zero on the final sample, and embers/crackle keep
  drifting after the rays are gone. Shapes (`peony`, `willow`, `ring`,
  `heart`, `star`) live in `resolve_shape()`; `rays`/`inner_rays` set the
  outer/inner density. The `shell` entries are fired from
  `wing_point(frame, side)` a `travel` span earlier.
- **Shells are four comet quads, not bead chains.** `add_shell()` keys a tinted
  comet streak, a short white-hot comet core, a round head and a halo along the
  Bezier tangent. Its emission envelope is zero on both the launch and arrival
  frames; any extra shell key past arrival would leave a frozen glow in the
  sky, which is exactly what the older round-tail version did.
- **Fades that ramp from frame 1 must pass `hold_first=False`.** The shared
  `key_socket` helper otherwise makes the first key constant, which holds a
  fade at its start value until the next key and then pops.
- **Title gradient uses `Texture Coordinate > Generated > Y`.** The wordmark and
  its dark shadow copy are FONT objects with an animated `Cover` value and
  `Emission > Strength`. The scrim is a black-alpha radial image blended behind
  them (z 8.45); keep title pieces above z 9.8.
- **Fonts come from environment variables.** Set `AIRCRAFT_BOLD_FONT` to a
  bold font file (for example Arial Black) and `AIRCRAFT_CJK_FONT` to a CJK
  font file (for example Arial Unicode); when unset, Blender's default font is
  used. The tutorial build requires `AIRCRAFT_BOLD_FONT`.
- **Generated images must stay packed.** `glow_image_for`, `comet_image_for`,
  `sparkle_image_for` and `dark_vignette_image` call `img.pack()` so the saved
  `.blend` renders the same in a fresh process.

---

## Promo (15 s)

A 15 second vertical promo built with Blender from the game's own sprites.
The scene is generated by `build_promo.py`.

| | |
|---|---|
| Resolution | 1080 x 1920 (vertical) |
| Frame rate | 30 fps |
| Length | 15 s (450 frames) |
| Engine | EEVEE, standard view transform, compositor bloom |
| Source art | `app/src/main/res/drawable` (jet, enemies, boss, starfield) |

### Rebuild

Blender 4.2 or newer (checked against 5.3.1). Run from the repository root:

    blender -b --python docs/promo/build_promo.py -- --save            # scene only
    blender -b --python docs/promo/build_promo.py -- --poster 415      # one still
    blender -b --python docs/promo/build_promo.py -- --mp4             # 15 s video
    blender -b --python docs/promo/build_promo.py -- --png --preview   # half-res frames

Optional flags: `--engine cycles`, `--samples N`, `--no-bloom`, `--preview` (50% resolution).
Set `AIRCRAFT_BOLD_FONT` / `AIRCRAFT_CJK_FONT` to local `.ttf` files to override the default fonts.
Outputs land in `docs/promo/out/` (ignored by git): `aircraft_promo.mp4`,
`poster.png`, `aircraft_promo.blend` and, with `--png`, `frames/`.

Blender is expected on `PATH`.

### Timeline

| Frames | Beat |
|---|---|
| 1-34 | starfield fades in, slow push-in |
| 18-78 | jet climbs in from the bottom, engine flame on |
| 96-158 | first wave, four enemies, rockets, hits |
| 146-206 | second wave, five enemies |
| 200-252 | third wave, six enemies, denser fire |
| 250-298 | boss descends, red under-glow, camera shake |
| 300-330 | boss volley, near misses, jet evasion |
| 332-352 | boss destroyed, flash |
| 346-368 | veil fades to black |
| 372-450 | title card: wordmark, tagline, slow push-in |

### Notes for the next edit

Five Blender behaviours cost time here; keep them in mind before restructuring
the scene.

- **A socket linked to a texture ignores its own default value.** Sprite
  coverage runs through the `Cover` multiply node so a keyframe can fade it;
  keyframing the mix factor directly does nothing.
- **Keyframes hold the first key backwards.** Every fade list starts at frame 1
  with zero, and `key_socket(hold_first=True)` makes that first key constant, so
  nothing glows before its burst frame.
- **Generated images are not saved in the .blend.** The procedural glow images
  are packed (`img.pack()`) or a later render session reloads them black.
- **A compositing group with no connected output renders black.** Wire the
  whole graph before assigning `scene.compositing_node_group`; 5.x sets the glare
  type through the `Type` socket, not `glare_type`.
- **Ring-shaped gradients must reach zero at the quad edge.** Otherwise the
  square quad shows up as a faint box on the starfield.
