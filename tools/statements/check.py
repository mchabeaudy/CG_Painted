"""Checks the generated statements and welcome pages (python3 tools/statements/check.py config/level*/*.html).

- balanced tags, every <img> with a path uses the assets base URL;
- CodinGame conventions asked by the reviewers: leagues are named Wood 3/2/1 (Bois in French), commands use
  <action> (never <b>), protocol lines start with a statement-lineno span without a bullet before it, and
  statements have the Expert rules (icon-expertrules) and Game Protocol (icon-protocol) sections and the rule
  sub-sections that other sections link to by name.
"""
import sys
from html.parser import HTMLParser
import re

BASE = 'https://raw.githubusercontent.com/mchabeaudy/CG_Painted/main/statement-assets/'
VOID = {'br', 'img', 'hr', 'input', 'meta', 'link'}
COMMANDS = r'(WAIT|MOVE|DASH|BOMB|SWAP|UP|DOWN|LEFT|RIGHT)'


class P(HTMLParser):
    def __init__(s):
        super().__init__()
        s.stack = []
        s.err = []

    def handle_starttag(s, t, a):
        cls = dict(a).get('class') or ''
        if 'statement-lineno' in cls and s.stack and s.stack[-1][0] == 'li':
            s.err.append('bullet before a line number at %s' % (s.getpos(),))
        if t not in VOID:
            s.stack.append((t, s.getpos()))

    def handle_endtag(s, t):
        if t in VOID:
            return
        if not s.stack or s.stack[-1][0] != t:
            s.err.append('unexpected </%s> at %s, open %s' % (t, s.getpos(), s.stack[-1] if s.stack else None))
            return
        s.stack.pop()


failed = False
for f in sys.argv[1:]:
    txt = open(f, encoding='utf-8').read()
    p = P()
    p.feed(txt)
    p.close()
    p.err += ['bad image src %s' % u for u in re.findall(r'<img[^>]*?src="([^"]*)"', txt)
              if '/' in u and not u.startswith(BASE)]
    text = re.sub(r'<[^>]+>', '', txt)
    p.err += ['league named by number: %r' % m for m in re.findall(r'(?i)\b(?:league|ligue)\s+\d', text)]
    p.err += ['command in <b>: %s' % m for m in re.findall(r'<b>%s</b>' % COMMANDS, txt)]
    if 'statement_' in f:
        en = f.endswith('_en.html')
        linked = (('Knocked out and stunned', 'Invalid and ignored commands', 'DASH and tackle') if en else
                  ('K.O. et étourdi', 'Commandes invalides et ignorées', 'DASH et plaquage'))
        for needed in ('icon-protocol', 'icon-expertrules', 'Wood' if en else 'Bois') + linked:
            if needed not in txt:
                p.err.append('missing %s' % needed)
    ok = not p.err and not p.stack
    failed |= not ok
    print(f.split('config/')[-1], 'OK' if ok else (p.err[:3], p.stack[:3]))
sys.exit(1 if failed else 0)
