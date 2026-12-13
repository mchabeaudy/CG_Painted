import sys
from html.parser import HTMLParser
import re
BASE='https://raw.githubusercontent.com/mchabeaudy/CG_Painted/main/statement-assets/'
VOID={'br','img','hr','input','meta','link'}
class P(HTMLParser):
    def __init__(s): super().__init__(); s.stack=[]; s.err=[]
    def handle_starttag(s,t,a):
        if t not in VOID: s.stack.append((t,s.getpos()))
    def handle_endtag(s,t):
        if t in VOID: return
        if not s.stack or s.stack[-1][0]!=t: s.err.append('unexpected </%s> at %s, open %s'%(t,s.getpos(),s.stack[-1] if s.stack else None)); return
        s.stack.pop()
for f in sys.argv[1:]:
    p=P(); p.feed(open(f,encoding='utf-8').read()); p.close()
    txt=open(f,encoding='utf-8').read()
    p.err+=['bad image src %s'%u for u in re.findall(r'<img[^>]*?src="([^"]*)"',txt) if '/' in u and not u.startswith(BASE)]
    print(f.split('config/')[-1], 'OK' if not p.err and not p.stack else (p.err[:3], p.stack[:3]))
