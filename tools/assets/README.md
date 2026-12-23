# Viewer assets

`make_assets.py` draws the procedural PNG sprites of the viewer with Pillow: ground, shadow,
splash, ring, glow, pixel, burst, brush, fist, spikes, streak, stroke, stun, vortex, portals, bomb (in layers: ball, paint, light, spark) and gloss, and the
robots: `robot-painter-{t,r,b,l}.png` (roller robot with a paint can) and `robot-attacker-{t,r,b,l}.png` (armoured
robot with a helmet and a bomb launcher), one image per facing. They are white and grey art, tinted in the viewer
with `Palette.ROBOT` (light metal with a hint of the player colour), so allies and teams share the same eight images.

`make_metal.py` draws the brushed metal: one paint sheet per player (`paint-<player>.png`, 4 x 4 squares whose reflections
are continuous), the walls (`wall-<sides>.png`, one per combination of joined neighbours) and the light wear laid over
some walls (`wear-<n>.png`), and the two side columns of `background.png` (steel plates, painted plates of the scores).

```
pip install pillow numpy
python3 tools/assets/make_assets.py src/main/resources/view/assets
python3 tools/assets/make_metal.py src/main/resources/view/assets
```

The other files of `src/main/resources/view/assets` are not generated: the frame of the board in `background.png`,
`title.png` (title of the end screen) and the bitmap font `font/americanCaptain.*`. `logo.png` is transparent on purpose:
the CodinGame player shows it in the middle of the demo, and reports an error when it is missing.
`config/level2/wall.png` and `tp.png`, the images of the league 2 welcome page, are drawn by
`tools/statements/gen.py` like the images of the statements.

## Covers

`make_cover.py` builds the CodinGame cover `covers/cover_1920x1080.png` (16:9, the recommended size) from `cover_source.jpg`, a board crop of the real viewer (league 3
replay of seed 23, turn 22, Playwright screenshot at deviceScaleFactor 4, HUD cropped). The title and tagline use the
game bitmap font `americanCaptain` over a dark gradient.

```
python3 tools/assets/make_cover.py [output_dir]
```
