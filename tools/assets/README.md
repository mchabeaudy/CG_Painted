# Viewer assets

`make_assets.py` draws the procedural PNG sprites of the viewer with Pillow: paint, ground, wall, shadow,
splash, ring, glow, pixel, burst, brush, fist, spikes, streak, stroke, stun, swirl, bomb and gloss.

```
pip install pillow
python3 tools/assets/make_assets.py src/main/resources/view/assets
```

The other files of `src/main/resources/view/assets` are not generated: `background.png`, `logo.png`, the
robot sprites `robot-01-*` / `robot-08-*`, the portals `tp-01.png` / `tp-02.png` and the bitmap font
`font/americanCaptain.*`. `config/level2/wall.png` and `tp.png` are the images of the league 2 welcome page.
