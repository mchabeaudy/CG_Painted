#!/usr/bin/env python3
"""Regenerate config/level2 and config/level3 Boss.java from the league 4 master.

The three bosses share one engine; only the tuning constants at the top and the
doc header differ. Edit config/level4/Boss.java, then run from the repo root:

    python3 tools/bosses/gen_bosses.py
"""
import os, re

HERE = os.path.dirname(os.path.abspath(__file__))
PARAMS = {
    2: "BEAM=1 DEPTH=1 SPLIT=true DODGE=false CAREFUL_CAPTURES=false GAMMA=0.92 "
       "FAR_BONUS=0.0 GUARD_WEIGHT=0.0 ORDER_BY_VALUE=false",
    3: "BEAM=3 DEPTH=2 SPLIT=false DODGE=false CAREFUL_CAPTURES=false GAMMA=0.92 "
       "FAR_BONUS=0.0 GUARD_WEIGHT=0.0 ORDER_BY_VALUE=false",
}

for lvl, conf in PARAMS.items():
    s = open('config/level4/Boss.java').read()
    for kv in ('LEAGUE=%d ' % lvl + conf).split():
        k, v = kv.split('=', 1)
        s, c = re.subn(r'(static final \w+ %s = )[^;]+;' % k,
                       lambda m: m.group(1) + v + ';', s, count=1)
        assert c == 1, k
    head, end = s.index('/**'), s.index('class Player')
    s = s[:head] + open(os.path.join(HERE, 'header%d.txt' % lvl)).read() + s[end:]
    open('config/level%d/Boss.java' % lvl, 'w').write(s)
    print('wrote config/level%d/Boss.java' % lvl)
