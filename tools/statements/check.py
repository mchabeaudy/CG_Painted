"""Checks the generated statements and welcome pages (python3 tools/statements/check.py config/level*/*.html).

- balanced tags, every <img> with a path uses the assets base URL;
- CodinGame conventions asked by the reviewers: leagues are named Wood 3/2/1 (Bois in French), commands use
  <action> (never <b>), protocol lines start with a statement-lineno span without a bullet before it, and
  statements have the Expert rules (icon-expertrules) and Game Protocol (icon-protocol) sections and the rule
  sub-sections that other sections link to by name;
- every cross-reference "see / in <i>X</i>", "voir / dans / de <i>X</i>" names a heading of the same document exactly (a <h1>, a
  <h3> or the title of a block);
- EN/FR structural parity: a statement and its translation have the same sequence of <action>, <const> and <var>
  contents (checked when both files are on the command line).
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


HEADING = re.compile(r'<h1[^>]*>.*?<span>(.*?)</span></h1>|<h3[^>]*>(.*?)</h3>|<div class="title">(.*?)</div>', re.S)
TOKENS = re.compile(r'<(action|const|var)>(.*?)</\1>', re.S)


def plain(html):
    return re.sub(r'<[^>]+>', '', html).replace('&nbsp;', ' ').replace('\u2019', "'").strip()


def headings(txt):
    return {plain(next(g for g in m.groups() if g is not None)) for m in HEADING.finditer(txt)}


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
        titles = headings(txt)
        for ref in re.findall(r'\b(?:see|voir|in|dans|de) <i>(.*?)</i>', txt):
            if plain(ref) not in titles:
                p.err.append('reference to a missing heading: %r' % plain(ref))
        other = f[:-len('_en.html')] + '_fr.html' if en else None
        if other and other in sys.argv[1:]:
            mine = TOKENS.findall(txt)
            theirs = TOKENS.findall(open(other, encoding='utf-8').read())
            if mine != theirs:
                diff = next((i for i, (a, b) in enumerate(zip(mine, theirs)) if a != b), min(len(mine), len(theirs)))
                p.err.append('EN/FR token sequences differ at token %d: %s vs %s'
                             % (diff, mine[diff:diff + 3], theirs[diff:diff + 3]))
    ok = not p.err and not p.stack
    failed |= not ok
    print(f.split('config/')[-1], 'OK' if ok else (p.err[:3], p.stack[:3]))
sys.exit(1 if failed else 0)
