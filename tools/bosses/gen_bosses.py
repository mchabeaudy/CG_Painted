#!/usr/bin/env python3
"""Regenerates config/level{1,2,3}/Boss.java from tools/bosses/Boss.template.java.

The three bosses share one engine; LEVEL switches its features on (see the flags at the top of
the template). The engine is a placeholder for the roles rules (painter / attacker), ported from the
lab's RoleBot. Run from the repository root:

    python3 tools/bosses/gen_bosses.py
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))

HEADERS = {
    1: """ * Boss of league 1 (2 vs 2, one robot per player, painters and attackers with DASH only).""",
    2: """ * Boss of league 2 (2 vs 2, one robot per player, attackers also BOMB and SWAP).""",
    3: """ * Boss of league 3 (2 vs 2, two robots per player).""",
}

template = open(os.path.join(HERE, 'Boss.template.java'), encoding='utf-8').read()
for level, header in HEADERS.items():
    src = template.replace('@HEADER@', header).replace('@LEVEL@', str(level))
    path = os.path.join(ROOT, 'config', 'level%d' % level, 'Boss.java')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(src)
    print('wrote', path)
