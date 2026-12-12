#!/usr/bin/env python3
"""Regenerates config/level{1,2,3}/Boss.java from tools/bosses/Boss.template.java.

The three bosses share one engine; LEVEL switches its features on (see the flags at the top of
the template). Run from the repository root:

    python3 tools/bosses/gen_bosses.py
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))

HEADERS = {
    1: """ * Boss of league 1 (2 vs 2, one robot per player, no bombs).
 *
 * Every robot paints its square when it is not painted by its team, otherwise it walks (breadth-first
 * search, portals included) to the nearest square that is not painted by its team, leaving the
 * squares that its ally reaches first to its ally.""",
    2: """ * Boss of league 2 (2 vs 2, one robot per player).
 *
 * Chooses the square with the best value per turn, counting the turns needed to walk there:
 * painting is worth 1 (2 on enemy paint), and so is a rolling bomb launched from there along a
 * corridor, with the fuse set so that its cone (4 squares) lands on unpainted or enemy squares.
 * It does not hit teammates, does not repeat a bomb already rolling for its team, does not
 * fight its ally for a square next to both of them, and steps out of the way of any bomb about to
 * reach it (bombs start rolling the turn after their launch).""",
    3: """ * Boss of league 3 (2 vs 2, two robots per player).
 *
 * Same engine as the league 2 boss, plus teamwork: the squares of other robots' regions (the robot of
 * the team that reaches a square first owns it) are only worth 40% (nothing when it is close), so the robots spread out; two teammates
 * standing side by side both paint when the duo paint pays; a teammate bomb about to reach a
 * robot is relayed towards the best lane (BOMB without cooldown) instead of stunning it.""",
}

template = open(os.path.join(HERE, 'Boss.template.java'), encoding='utf-8').read()
for level, header in HEADERS.items():
    src = template.replace('@HEADER@', header).replace('@LEVEL@', str(level))
    path = os.path.join(ROOT, 'config', 'level%d' % level, 'Boss.java')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(src)
    print('wrote', path)
