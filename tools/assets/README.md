# Viewer assets

`make_assets.py` draws the procedural PNG sprites of the viewer with Pillow: paint, ground, wall, shadow,
splash, ring, glow, pixel, burst, brush, fist, spikes, streak, stroke, stun, swirl, bomb and gloss, and the
robots: `robot-painter-{t,r,b,l}.png` (roller robot with a paint can) and `robot-attacker-{t,r,b,l}.png` (armoured
robot with a helmet and a bomb launcher), one image per facing. They are white and grey art, tinted in the viewer
with `Palette.ROBOT` (the colour of the player), so allies and teams share the same eight images.

```
pip install pillow
python3 tools/assets/make_assets.py src/main/resources/view/assets
```

The other files of `src/main/resources/view/assets` are not generated: `background.png`, `logo.png`, the portals `tp-01.png` / `tp-02.png` and the bitmap font
`font/americanCaptain.*`. `config/level2/wall.png` and `tp.png` are the images of the league 2 welcome page.

## Covers

`make_cover.py` builds the CodinGame cover images into `covers/` (`cover_1920x1080.png` 16:9 main cover,
`banner_1920x480.png`, `thumb_1024x1024.png`) from `cover_source.jpg`, a board crop of the real viewer (league 3
`demo.js` replay, turn 44, Playwright screenshot at deviceScaleFactor 4, HUD cropped). The title and tagline use the
game bitmap font `americanCaptain` over a dark gradient.

```
python3 tools/assets/make_cover.py [output_dir]
```
