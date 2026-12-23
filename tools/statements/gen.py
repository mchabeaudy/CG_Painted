#!/usr/bin/env python3
"""Generates config/levelN/{statement,welcome}_{en,fr}.html, the stubs and statement-assets/*.png.

Source of truth for the rules: docs/DESIGN.md. Usage (from the repository root, needs Pillow):

    python3 tools/statements/gen.py .

Layout of this file, top to bottom:
  - league constants (keep them equal to League.java and Rules.java) and small HTML helpers;
  - diagrams and legend (PNG images composed from the viewer art, see make_legend.py);
  - the statement sections: top (league alert, goal), roles, rules, victory, expert rules, protocol;
  - welcome pages and stubs, French typography, and main().

Every text is written once as t(english, french). The sections read two module globals set by
main(): `L`, the league being generated, and `lang`, the language. `new(league, html)` marks a
block as new in the given league.
"""
import os
import re
import sys

from PIL import Image, ImageDraw

ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'

LEAGUES = (1, 2, 3)
ROBOTS = {1: 1, 2: 1, 3: 2}                        # robots per player
WIDTHS = {1: (11, 13), 2: (13, 15), 3: (17, 21)}   # odd widths
HEIGHTS = {1: (7, 9), 2: (8, 10), 3: (12, 14)}
DASH_COOLDOWN = 2                               # Rules.DASH_COOLDOWN (docs/lab/exp6)
PAINTER_DASH_COOLDOWN = 7                       # Rules.PAINTER_DASH_COOLDOWN (docs/lab/README.md, 8)
PAINTER_DASH_RANGE = 2                          # Rules.PAINTER_DASH_RANGE
BOMB_COOLDOWN = 8                               # Rules.BOMB_COOLDOWN (docs/lab/exp6)

PAINTER_COLOR = '#2bb3a3'
ATTACKER_COLOR = '#ee5a5a'
H3 = ('<h3 style="font-size: 16px; font-weight: 700; padding-top: 18px; color: #838891; '
      'padding-bottom: 10px;">%s</h3>')

lang = 'en'
L = 1


def t(en, fr):
    return en if lang == 'en' else fr


def c(v):
    return '<const>%s</const>' % v


def ul(items):
    return '<ul>\n%s\n</ul>' % '\n'.join('<li>%s</li>' % i for i in items)


def new(intro, html):
    """Highlights what is new in this league (not in league 1: everything is new there). `intro` is the
    league, or the tuple of leagues, where the block is new or changes."""
    if L > 1 and L in (intro if isinstance(intro, tuple) else (intro,)):
        return '<div class="statement-new-league-rule">\n%s\n</div>' % html
    return html


def act(s):
    return '<action>%s</action>' % s


# ---------------------------------------------------------------- diagrams

# Cells are the images drawn by make_legend.py, composed into the PNGs of statement-assets/: the
# viewer art, so that diagrams and legend look like the game.
CELLS = {
    '.': 'neutral', '#': 'wall',
    'b': 'paint-0', 'o': 'paint-1',
    'P': 'painter-0',            # your painter on your paint
    'A': 'attacker-0',           # your attacker
    'p': 'painter-1',            # enemy painter
    'a': 'attacker-1',           # enemy attacker
    'K': 'bomb', '>': 'trail',                 # rolling bomb (pointing right)
    'X': 'impact',               # impact square of an explosion
    'S': 'attacker-n',           # robot standing on a neutral square
    'n': 'painter-n',
}


_IMGS = None
ASSETS_URL = 'https://raw.githubusercontent.com/mchabeaudy/CG_Painted/main/statement-assets/'
ASSETS_DIR = os.path.join(ROOT, 'statement-assets')
FONT_DIR = '/usr/share/fonts/truetype/liberation/'     # Liberation Sans (Arial metrics)
_written = set()


def sprites():
    global _IMGS
    if _IMGS is None:
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        import make_legend
        _IMGS = make_legend.make()
    return _IMGS


def asset(im, name, alt, margin='8px 0 2px 0'):
    """Saves the 2x image under statement-assets/ (quantized) and returns the <img> displayed at 1x."""
    os.makedirs(ASSETS_DIR, exist_ok=True)
    im.quantize(colors=96, method=Image.FASTOCTREE).save(os.path.join(ASSETS_DIR, name + '.png'), 'PNG',
                                                         optimize=True)
    _written.add(name + '.png')
    return '<img src="%s%s.png" width="%d" height="%d" alt="%s">' % (ASSETS_URL, name, im.width // 2, im.height // 2,
                                                                     alt)


def diagram_image(before, after, size):
    """One single image: before grid, big arrow, after grid. Nothing can wrap or be restyled.
    Drawn at 2x for retina screens: `size` is the displayed tile size."""
    size *= 2
    imgs = sprites()
    tile = {k: v.resize((size, size), Image.LANCZOS) for k, v in imgs.items()}
    gap = size * 3 // 4

    def draw_grid(rows):
        w, h = len(rows[0]) * size, len(rows) * size
        im = Image.new('RGBA', (w + 4, h + 4), (0, 0, 0, 0))
        ImageDraw.Draw(im).rectangle([0, 0, w + 3, h + 3], fill=(0, 0, 0, 150))
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                im.alpha_composite(tile[CELLS[ch]], (2 + x * size, 2 + y * size))
        return im

    a, b = draw_grid(before), draw_grid(after)
    H = max(a.height, b.height)
    out = Image.new('RGBA', (a.width + gap + b.width, H), (0, 0, 0, 0))
    out.alpha_composite(a, (0, (H - a.height) // 2))
    out.alpha_composite(b, (a.width + gap, (H - b.height) // 2))
    d = ImageDraw.Draw(out)
    cx, cy, s = a.width + gap // 2, H // 2, size // 4
    d.polygon([(cx - s - 8, cy - 8), (cx, cy - 8), (cx, cy - s - 8), (cx + s + 8, cy), (cx, cy + s + 8), (cx, cy + 8),
               (cx - s - 8, cy + 8)], fill=(215, 219, 226, 255))
    return out


def example(name, before, after, caption, size=38):
    im = diagram_image(before, after, size)
    return ('<div style="text-align: center">%s<div style="font-size: 12px; font-style: italic;">%s</div></div>'
            % (asset(im, 'diagram_' + name, name.upper().replace('_', ' ') + ' diagram'), caption))


def legend():
    from PIL import ImageFont
    f = ImageFont.truetype(FONT_DIR + 'LiberationSans-Regular.ttf', 24)
    fi = ImageFont.truetype(FONT_DIR + 'LiberationSans-Italic.ttf', 22)
    rows = [
        [('painter-n', t('your painter', 'votre peintre')),
         ('attacker-n', t('your attacker', 'votre attaquant')),
         ('painter-en', t('enemy painter', 'peintre ennemi')),
         ('attacker-en', t('enemy attacker', 'attaquant ennemi'))],
        [('paint-0', t('your paint', 'votre peinture')),
         ('paint-1', t('enemy paint', 'peinture ennemie')),
         ('neutral', t('neutral', 'neutre')),
         ('wall', t('wall', 'mur'))]]
    if L >= 2:
        rows.append([('portal', t('portal', 'portail')),
                     ('bomb', t('bomb (arrow = direction)', 'bombe (flèche = direction)'))])
    notes = [t('Spiked ring = attacker, plain disc = painter.', 'Anneau à pointes = attaquant, disque simple = peintre.'),
             t('Allies wear a close shade of the team colour.',
               'Les alliés ont une teinte proche de la couleur de leur équipe.')]
    W, ICON, ROW = 1200, 72, 88          # 2x pixels: displayed 600 wide
    H = 20 + len(rows) * ROW + 16 + len(notes) * 32 + 8
    im = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([1, 1, W - 2, H - 2], radius=16, fill=(0, 0, 0, 60), outline=(131, 136, 145, 150), width=2)
    sp = sprites()
    for r, items in enumerate(rows):
        col = (W - 20) // 4 if len(items) == 4 else (W - 20) // 2
        y = 14 + r * ROW
        for k, (n, label) in enumerate(items):
            x = 22 + k * col
            im.alpha_composite(sp[n].resize((ICON, ICON), Image.LANCZOS), (x, y))
            d.text((x + ICON + 12, y + ICON // 2), label, font=f, fill=(215, 219, 226, 255), anchor='lm')
    y = 20 + len(rows) * ROW + 12
    for line in notes:
        d.text((W // 2, y + 12), line, font=fi, fill=(154, 160, 170, 255), anchor='mm')
        y += 32
    return '<div style="text-align: center">%s</div>' % asset(
        im, 'legend_l%d_%s' % (1 if L == 1 else 2, lang), t('Legend of the images', 'Légende des images'))


# ---------------------------------------------------------------- top of the statement

WOOD = {1: 3, 2: 2, 3: 1}                       # level N is shown to players as Wood WOOD[N]


def wood(level):
    return t('Wood %d', 'Bois %d') % WOOD[level]


def league_alert():
    base = {
        1: t('<b>%s.</b> One robot per player on a small arena. The painter paints and moves; the attacker '
             'moves and can %s. Bombs, %s, a %s for painters, portals and more map styles come in %s, a second robot '
             'per player in %s.' % (wood(1), act('DASH'), act('SWAP'), act('DASH'), wood(2), wood(3)),
             '<b>%s.</b> Un robot par joueur sur une petite arène. Le peintre peint et se déplace ; '
             'l\'attaquant se déplace et peut utiliser %s. Bombes, %s, %s pour les peintres, portails et nouveaux '
             'styles de carte arrivent en %s ; un deuxième robot par joueur en %s.'
             % (wood(1), act('DASH'), act('SWAP'), act('DASH'), wood(2), wood(3))),
        2: t('<b>New in %s.</b> The attacker gets %s and %s, the painter a short %s that can jump over a wall. '
             'All map styles, <b>portals</b> and bigger maps.' % (wood(2), act('BOMB'), act('SWAP'), act('DASH')),
             '<b>Nouveau en %s.</b> L\'attaquant obtient %s et %s, le peintre un %s court qui peut sauter par-dessus un mur. Tous les styles '
             'de carte, des <b>portails</b> et des cartes plus grandes.' % (wood(2), act('BOMB'), act('SWAP'),
                                                                            act('DASH'))),
        3: t('<b>New in %s.</b> Every player controls <b>2 robots</b> (8 on the map), on even bigger maps.' % wood(3),
             '<b>Nouveau en %s.</b> Chaque joueur contrôle <b>2 robots</b> (8 sur la carte), sur des cartes '
             'encore plus grandes.' % wood(3)),
    }[L]
    intro = ''
    if L == 1:
        intro = '<p style="text-align: center; font-weight: 700; margin-bottom: 6px;">%s</p>\n%s\n' % (
            t('This is a <b>league based</b> game.', 'Ce jeu se déroule en <b>ligues</b>.'),
            t('New rules unlock each time you beat a league boss.',
              'De nouvelles règles se débloquent chaque fois que vous battez le boss d\'une ligue.'))
    return '''<!-- LEAGUE ALERT -->
<div style="color: #7cc576; background-color: rgba(124, 197, 118, .1); padding: 14px 20px; margin: 0 15px 10px 15px; text-align: left;">
%s<span class="statement-league-alert-content">
%s
</span>
</div>
''' % (intro, base)

def goal():
    return '''<!-- GOAL -->
<div class="statement-section statement-goal">
<h1><span class="icon icon-goal">&nbsp;</span> <span>%s</span></h1>
<div class="statement-goal-content">
%s
</div>
</div>
''' % (t('Goal', 'Objectif'),
       t('Two teams of two fight to cover the map with paint. In each team one player is a <b>painter</b> and the '
         'other an <b>attacker</b>. After %s turns, the team with the <b>most painted squares</b> wins.' % c(100),
         'Deux équipes de deux se battent pour recouvrir la carte de peinture. Dans chaque équipe, un joueur est '
         '<b>peintre</b> et l\'autre <b>attaquant</b>. Après %s tours, l\'équipe qui a le <b>plus de cases '
         'peintes</b> gagne.' % c(100)))


# ---------------------------------------------------------------- roles

def role_box(color, title, role_code, who, objective, commands, diagram):
    return '''<div style="flex: 1 1 300px; min-width: 0; margin: 6px; padding: 10px 14px 6px 14px; border: 2px solid %s; border-radius: 8px; background: rgba(%s, .10);">
<div style="font-size: 20px; font-weight: 700; color: %s; letter-spacing: 1px;">%s <span style="font-size: 12px; font-weight: 400; letter-spacing: 0;">(<var>myRole</var> = %s)</span></div>
<div style="font-size: 12px; margin-bottom: 6px;">%s</div>
<p style="margin: 4px 0;">%s</p>
%s
%s
</div>''' % (color, hex_rgb(color), color, title, role_code, who, objective, ul(commands), diagram)


def hex_rgb(h):
    return '%d, %d, %d' % (int(h[1:3], 16), int(h[3:5], 16), int(h[5:7], 16))


def roles_section():
    k = ROBOTS[L]
    painter_cmds = [
        '%s &mdash; %s' % (act('WAIT'), t('do nothing', 'ne rien faire')),
        '%s &mdash; %s' % ('%s <var>dir</var>' % act('MOVE'),
                           t('one step %s, %s, %s or %s' % (act('UP'), act('DOWN'), act('LEFT'), act('RIGHT')),
                             'un pas %s, %s, %s ou %s' % (act('UP'), act('DOWN'), act('LEFT'), act('RIGHT')))),
        '%s &mdash; %s' % ('%s <var>x</var> <var>y</var>' % act('MOVE'),
                           t('one step towards square (<var>x</var>, <var>y</var>) by the shortest path',
                             'un pas vers la case (<var>x</var>, <var>y</var>) par le plus court chemin')),
    ]
    if L >= 2:
        painter_cmds.append(new(2, '%s &mdash; %s' % ('%s <var>dir</var>' % act('DASH'),
                                                      t('slide up to %s squares, painting each one (no tackle), or jump over an adjacent wall'
                                                        % c(PAINTER_DASH_RANGE),
                                                        'glisser jusqu\'à %s cases en les peignant (pas de plaquage), ou sauter par-dessus un mur voisin'
                                                        % c(PAINTER_DASH_RANGE)))))
    attacker_cmds = list(painter_cmds[:3])
    attacker_cmds.append('%s &mdash; %s' % ('%s <var>dir</var>' % act('DASH'),
                                           t('slide up to %s squares and tackle an enemy' % c(4),
                                             'glisser jusqu\'à %s cases et plaquer un ennemi' % c(4))))
    if L >= 2:
        attacker_cmds.append(new(2, '%s &mdash; %s' % (
            '%s <var>dir</var> [<var>fuse</var>]' % act('BOMB'),
            t('launch a rolling bomb; the optional <var>fuse</var> is a positive integer',
              'lancer une bombe roulante ; la mèche <var>fuse</var>, optionnelle, est un entier positif'))))
        attacker_cmds.append(new(2, '%s &mdash; %s' % (
            '%s <var>robotId</var>' % act('SWAP'),
            t('swap places with the ally painter that has this id',
              'échanger sa place avec le peintre allié qui a cet id'))))
    painter = role_box(
        PAINTER_COLOR, t('PAINTER', 'PEINTRE'), 0,
        t('players %s and %s.' % (c(0), c(1)), 'joueurs %s et %s.' % (c(0), c(1))),
        t('<b>Paints automatically</b> the square it stands on, every turn. Just walk: every square it steps on '
          'becomes its owner\'s. Cover as much ground as possible and stay away from enemy attackers.',
          '<b>Peint automatiquement</b> la case où il se trouve, à chaque tour. Il suffit de marcher : chaque case '
          'où il pose le pied passe à la couleur de son propriétaire. Couvrez un maximum de terrain et tenez-vous '
          'à l\'écart des attaquants ennemis.'),
        painter_cmds,
        example('move', ['bP..'], ['bbP.'], t('%s: the new square is painted' % act('MOVE RIGHT'),
                                              '%s : la nouvelle case est peinte' % act('MOVE RIGHT'))))
    attacker = role_box(
        ATTACKER_COLOR, t('ATTACKER', 'ATTAQUANT'), 1,
        t('players %s and %s.' % (c(2), c(3)), 'joueurs %s et %s.' % (c(2), c(3))),
        t('<b>Never paints.</b> Hunts the enemy painter to stop its painting%s.'
          % (', splashes the map with bombs and can rescue an ally painter' if L >= 2 else ''),
          '<b>Ne peint jamais.</b> Chasse le peintre ennemi pour l\'empêcher de peindre%s.'
          % (', arrose la carte de bombes et peut secourir un peintre allié' if L >= 2 else '')),
        attacker_cmds,
        example('dash', ['S..p'], ['..Sp'], t('%s: tackles the enemy painter!' % act('DASH RIGHT'),
                                              '%s : plaque le peintre ennemi !' % act('DASH RIGHT'))))
    return '''<!-- ROLES -->
<div class="statement-section statement-rules">
<h1><span class="icon icon-rules">&nbsp;</span> <span>%s</span></h1>
<div class="statement-rules-content">
<p>%s</p>
<div style="display: flex; flex-wrap: wrap; margin: 6px -6px;">
%s
%s
</div>
%s
</div>
</div>
''' % (t('Two roles', 'Deux rôles'),
       t('You are player <var>myId</var>. Players %s and %s are <b>painters</b>, players %s and %s are '
         '<b>attackers</b>, so every team has one of each and <b>your ally always has the other role</b>. '
         'Your role is given in the input (<var>myRole</var>); only the commands of your role are accepted.%s'
         % (c(0), c(1), c(2), c(3), ' The robots you control have the same role.' if L == 3 else ''),
         'Vous êtes le joueur <var>myId</var>. Les joueurs %s et %s sont <b>peintres</b>, les joueurs %s et %s '
         'sont <b>attaquants</b> : chaque équipe a donc un joueur de chaque rôle et <b>votre allié a toujours l\'autre '
         'rôle</b>. Votre rôle est donné en entrée (<var>myRole</var>) ; seules les commandes de votre rôle sont '
         'acceptées.%s' % (c(0), c(1), c(2), c(3), ' Les robots que vous contrôlez ont tous le même rôle.'
                           if L == 3 else '')),
       painter, attacker, legend())

# ---------------------------------------------------------------- rules

def _rules_map():
    """Rules sub-section: The map. Returns the HTML blocks."""
    w1, w2 = WIDTHS[L]
    h1, h2 = HEIGHTS[L]
    out = []
    out.append(H3 % t('The map', 'La carte'))
    items = [
        new((2, 3), t('A grid of %s&ndash;%s columns (odd) by %s&ndash;%s rows. (%s,%s) is the <b>top-left</b> square: '
          '<var>x</var> grows to the right, <var>y</var> grows <b>downwards</b>.'
          % (c(w1), c(w2), c(h1), c(h2), c(0), c(0)),
          'Une grille de %s&ndash;%s colonnes (nombre impair) sur %s&ndash;%s lignes. (%s,%s) est la case en <b>haut à '
          'gauche</b> : <var>x</var> augmente vers la droite, <var>y</var> augmente <b>vers le bas</b>.'
          % (c(w1), c(w2), c(h1), c(h2), c(0), c(0)))),
        t('Squares are <b>walls</b>, neutral, or painted by a team. The starting square of '
          'every robot, attackers included, is already painted in its team\'s colour.',
          'Les cases sont des <b>murs</b>, neutres, ou peintes par une équipe. La case de départ de chaque '
          'robot, attaquants compris, est déjà peinte de la couleur de son équipe.'),
        t('The map is <b>symmetric</b> (reflectional or rotational): team %s starts on the left, team %s on the '
          'right.' % (c(0), c(1)),
          'La carte est <b>symétrique</b> (par réflexion ou par rotation) : l\'équipe %s démarre à gauche, '
          'l\'équipe %s à droite.' % (c(0), c(1))),
    ]
    if L == 1:
        items.append(t('Map style: Arena.', 'Style de carte : Arena (arène).'))
    if L > 1:
        items.append(new(2, t('Map styles: Arena, Maze, Caves, Rooms, Lanes, Islands. There is always a long straight '
                              'corridor for bombs.',
                              'Styles de carte : Arena (arène), Maze (labyrinthe), Caves (grottes), Rooms (salles), '
                              'Lanes (voies), Islands (îlots). Il y a toujours un long couloir droit pour les '
                              'bombes.')))
    out.append(ul(items))
    return out


def _rules_portals():
    """Rules sub-section: Portals (league 2 and later). Returns the HTML blocks."""
    if L < 2:
        return []
    positions = (c(2), c(3), c(10), c(3), c(1), c(3), act('MOVE RIGHT'), c(10), c(3), c(11), c(3), act('MOVE LEFT'),
                 c(2), c(3))
    return [new(2, H3 % t('Portals', 'Portails') + '\n' + ul([
        t('About half of the maps have portals. They come in linked pairs and work <b>in both directions</b>.',
          'Environ une carte sur deux a des portails. Ils sont liés par paires et fonctionnent <b>dans les deux '
          'sens</b>.'),
        t('A robot that <b>walks</b> onto a portal square with %s is teleported to the other portal of the pair in '
          'the same turn, unless a robot stands on that exit once all moves resolve. In that case, it stays on the '
          'entrance. A robot that leaves the exit with %s or %s still blocks teleportation, because moves are '
          'resolved first.' % (act('MOVE'), act('DASH'), act('SWAP')),
          'Un robot qui <b>marche</b> sur un portail avec %s est téléporté sur l\'autre portail de la paire dans le '
          'même tour, sauf si un robot se trouve sur cette sortie une fois tous les déplacements résolus. Dans ce '
          'cas, il reste sur l\'entrée. Un robot qui quitte la sortie avec %s ou %s bloque quand même la '
          'téléportation, car les déplacements sont résolus en premier.' % (act('MOVE'), act('DASH'), act('SWAP'))),
        t('Arriving on a portal does not teleport the robot again: to go back, it must step off and walk onto it '
          'again.',
          'Arriver sur un portail ne téléporte pas le robot une nouvelle fois : pour revenir, il doit en sortir puis '
          'marcher de nouveau dessus.'),
        t('A %s or a %s never teleports.' % (act('DASH'), act('SWAP')),
          'Un %s ou un %s ne téléporte jamais.' % (act('DASH'), act('SWAP'))),
        t('A painter that walks onto a portal paints only the <b>exit</b> square, where it ends its turn, not the '
          'entrance. It paints the entrance only if it stays there because the exit is occupied.',
          'Un peintre qui marche sur un portail ne peint que la case de <b>sortie</b>, où il finit son tour, et non '
          'l\'entrée. Il ne peint l\'entrée que s\'il y reste parce que la sortie est occupée.'),
        t('<i>Example</i>: with portals on (%s,%s) and (%s,%s), a robot on (%s,%s) that sends %s ends its turn on '
          '(%s,%s), and a robot on (%s,%s) that sends %s ends its turn on (%s,%s).' % positions,
          '<i>Exemple</i> : avec des portails en (%s,%s) et (%s,%s), un robot en (%s,%s) qui envoie %s finit son '
          'tour en (%s,%s), et un robot en (%s,%s) qui envoie %s finit son tour en (%s,%s).' % positions),
    ]))]


def _rules_movement():
    """Rules sub-section: Movement and collisions. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('Movement and collisions', 'Déplacements et collisions'))
    out.append('<p>%s</p>' % t(
        'Every turn, every robot gets one command and <b>all commands are resolved simultaneously</b>, '
        + ('with moves first, then dashes: a dasher sees the other robots where their moves took them. Painters '
           'paint at the end of the turn.' if L == 1 else
           'phase by phase in the order given in <i>Turn order</i>: moves first, then dashes, swaps and bombs.'),
        'À chaque tour, chaque robot reçoit une commande et <b>toutes les commandes sont résolues '
        'simultanément</b>, ' + ('les déplacements d\'abord, puis les dashs : un robot qui dashe voit les autres '
                                 'robots là où leurs déplacements les ont menés. Les peintres peignent à la fin du '
                                 'tour.' if L == 1 else
                                 'phase par phase dans l\'ordre donné dans <i>Ordre de résolution d\'un tour</i> : les déplacements '
                                 'd\'abord, puis les dashs, les échanges et les bombes.')))
    out.append(ul([
        t('%s <var>x</var> <var>y</var>: one step along a shortest path to (<var>x</var>, <var>y</var>): walls '
          'block, robots are ignored%s. No move if the target is a wall, outside the map, unreachable or the '
          'robot\'s own square.' % (act('MOVE'), ', portals are used' if L >= 2 else ''),
          '%s <var>x</var> <var>y</var> : un pas le long d\'un plus court chemin vers (<var>x</var>, <var>y</var>) '
          '(les murs bloquent, les robots sont ignorés%s). Pas de déplacement si la cible est un mur, hors de la '
          'carte, inaccessible ou la case où se trouve déjà le robot.' % (act('MOVE'), ', les portails sont utilisés' if L >= 2 else '')),
        t('When using %s <var>x</var> <var>y</var>, ties between paths follow a fixed neighbour order: %s, %s, %s, '
          '%s for team %s, mirrored for team %s (%s, %s, %s, %s on a reflectional map, %s, %s, %s, %s on a '
          'rotational map).'
          % (act('MOVE'), act('LEFT'), act('RIGHT'), act('UP'), act('DOWN'), c(0), c(1),
             act('RIGHT'), act('LEFT'), act('UP'), act('DOWN'), act('RIGHT'), act('LEFT'), act('DOWN'), act('UP')),
          'Avec %s <var>x</var> <var>y</var>, les égalités entre chemins sont départagées par un ordre fixe des '
          'voisins : %s, %s, '
          '%s, %s pour l\'équipe %s, en miroir pour l\'équipe %s (%s, %s, %s, %s sur une carte symétrique par '
          'réflexion, %s, %s, %s, %s sur une carte symétrique par rotation).'
          % (act('MOVE'), act('LEFT'), act('RIGHT'), act('UP'), act('DOWN'), c(0), c(1),
             act('RIGHT'), act('LEFT'), act('UP'), act('DOWN'), act('RIGHT'), act('LEFT'), act('DOWN'), act('UP'))),
    ]))
    out.append('<p>%s</p>' % t('A move fails (the robot stays) when:',
                               'Un déplacement échoue (le robot reste sur place) si :'))
    out.append(ul([
        t('the target is a wall or outside the map;', 'la cible est un mur ou hors de la carte ;'),
        t('two robots want the <b>same square</b>: neither moves;',
          'deux robots veulent la <b>même case</b> : aucun ne bouge ;'),
        t('two robots want to <b>swap squares</b>: neither moves;',
          'deux robots veulent <b>prendre chacun la case de l\'autre</b> : aucun ne bouge ;'),
        t('the target holds a robot that stays. Following a robot that leaves with %s works. A robot that leaves '
          'its square with %s still blocks that square, because moves are resolved first.'
          % (act('MOVE'), act('DASH') if L == 1 else '%s or %s' % (act('DASH'), act('SWAP'))),
          'la cible est occupée par un robot qui reste sur place. Suivre un robot qui s\'en va avec %s fonctionne. '
          'Un robot qui quitte sa case avec %s bloque quand même cette case, car les déplacements sont résolus en premier.'
          % (act('MOVE'), act('DASH') if L == 1 else '%s ou %s' % (act('DASH'), act('SWAP')))),
    ] + ([new(2, t('Bombs are not obstacles: robots can walk onto them (see <i>BOMB (attacker)</i>).',
                   'Les bombes ne sont pas des obstacles : les robots peuvent marcher dessus (voir <i>BOMB (attaquant)</i>).'))]
         if L >= 2 else [])))
    return out


def _rules_paint():
    """Rules sub-section: Paint and score. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('Paint and score', 'Peinture et score'))
    paint = [
        new(2, t('Every painter claims the square it stands on <b>at the end of the turn</b>%s. A new claim replaces any '
          'previous paint, enemy or allied.' % (', and the squares it dashed across' if L >= 2 else ''),
          'Chaque peintre prend la case où il se trouve <b>à la fin du tour</b>%s. Une nouvelle prise remplace '
          'toute peinture précédente, ennemie ou alliée.' % (', ainsi que les cases traversées par son dash'
                                                              if L >= 2 else ''))),
    ]
    if L >= 2:     # in Wood 3 two painters never claim the same square
        paint.append(new(2, t('If both teams claim the same square on the same turn, it <b>keeps its colour</b>.',
                              'Si les deux équipes prennent la même case au même tour, elle <b>garde sa '
                              'couleur</b>.')))
    if L >= 2:
        paint.append(new(2, t(
            'Explosion cones are claims too, applied at the same time as the painters\' claims. So a painter '
            'standing on, or moving onto, a square of an <b>enemy</b> cone of the same turn does not get it, and '
            'neither does the enemy: the square keeps its colour. With an <b>ally</b> bomb the square becomes '
            'your team\'s. A painter on the impact square is hit and claims nothing. On the next turns, a painter '
            'claims a bomb-painted square like any other.',
            'Les cônes d\'explosion sont aussi des prises, appliquées en même temps que celles des peintres. Un '
            'peintre qui se trouve, ou arrive, sur une case d\'un cône <b>ennemi</b> du même tour ne la prend donc '
            'pas, et l\'ennemi non plus : la case garde sa couleur. Avec une bombe <b>alliée</b>, la case devient '
            'celle de votre équipe. Un peintre sur la case d\'impact est touché et ne prend rien. Aux tours '
            'suivants, un peintre prend une case peinte par une bombe comme n\'importe quelle autre.')))
    paint.append(t('<b>Score</b> = number of squares painted by your team (both players). Equal score = draw.',
                   '<b>Score</b> = nombre de cases peintes par votre équipe (par ses deux joueurs). Score égal = match '
                   'nul.'))
    out.append(ul(paint))
    return out


def _rules_dash():
    """Rules sub-section: DASH and tackle. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('DASH and tackle', 'DASH et plaquage'))
    attacker = L >= 2      # from Wood 2 painters dash too, and a painter's dash never tackles
    dash = [
        t('%s slides the robot in a straight line, up to %s squares, one square at a time. It stops before a wall%s, '
          'the map edge or a robot (see below). Cooldown: %s turns.'
          % (act('DASH') + ' <var>dir</var>', c(4), ' (only a painter can jump over one, see below)' if attacker else '',
             c(DASH_COOLDOWN)),
          '%s fait glisser le robot en ligne droite, jusqu\'à %s cases, une case à la fois. Il s\'arrête avant un mur%s, '
          'le bord de la carte ou un robot (voir plus bas). Recharge : %s tours.'
          % (act('DASH') + ' <var>dir</var>', c(4), ' (seul un peintre peut sauter par-dessus, voir plus bas)' if attacker
             else '', c(DASH_COOLDOWN))),
        t('All dashers slide at the same time, one square per sub-step.',
          'Tous les robots qui dashent glissent en même temps, une case par sous-étape.'),
        t('A dasher cannot enter a square occupied at the start of the sub-step, even if its occupant is also '
          'dashing during that sub-step, with one exception: if the occupant is dashing <b>in the same direction</b> '
          'and leaves the square during that sub-step, the dasher follows it (robots dashing in single file advance '
          'together). Otherwise the dasher stops, and the occupant is <b>tackled</b> if it is an enemy%s.'
          % (' and the dasher is an attacker' if attacker else ''),
          'Un robot qui dashe ne peut pas entrer sur une case occupée au début de la sous-étape, même si son '
          'occupant dashe lui aussi pendant cette sous-étape, à une exception près : si l\'occupant dashe <b>dans '
          'la même direction</b> et quitte la case pendant cette sous-étape, le robot qui dashe le suit (des robots '
          'qui dashent en file indienne avancent ensemble). Sinon, le robot qui dashe s\'arrête, et l\'occupant est '
          '<b>plaqué</b> si c\'est un ennemi%s.' % (' et que le robot qui dashe est un attaquant' if attacker else '')),
        t('Dashers trying to enter the same empty square all stop in front of it, and none of them tackles '
          'anyone.',
          'Des robots qui dashent vers la même case vide s\'arrêtent tous devant elle, et aucun d\'eux ne plaque '
          'personne.'),
        t('For example, two enemy attackers dashing towards each other along a clear line, with %s empty squares '
          'between them, become adjacent after one sub-step and tackle each other in the next one; with %s empty '
          'squares between them, they both stop one square apart. In general, they tackle each other when an '
          'even number of empty squares (at most %s) separates them, and both stop one square apart when that '
          'number is odd (at most %s).' % (c(2), c(3), c(6), c(7)),
          'Par exemple, deux attaquants ennemis qui dashent l\'un vers l\'autre sur une ligne dégagée, avec %s '
          'cases vides entre eux, deviennent adjacents après une sous-étape et se plaquent mutuellement à la '
          'suivante ; avec %s cases vides entre eux, ils s\'arrêtent tous les deux à une case l\'un de l\'autre. De '
          'manière générale, ils se plaquent quand un nombre pair de cases vides (%s au plus) les sépare, et s\'arrêtent '
          'tous les deux à une case l\'un de l\'autre quand ce nombre est impair (%s au plus).'
          % (c(2), c(3), c(6), c(7))),
        t('A tackled enemy is <b>knocked out</b> for the rest of the turn (if it was dashing, it stops at once) and '
          '<b>stunned</b> next turn (see <i>Knocked out and stunned</i>).',
          'Un ennemi plaqué est <b>mis K.O.</b> pour le reste du tour (s\'il dashait, il s\'arrête aussitôt) et '
          '<b>étourdi</b> au tour suivant (voir <i>K.O. et étourdi</i>).'),
    ]
    if L >= 2:
        dash.append(new(2, t(
            'A dash ignores portals and bombs: the robot slides over them without any effect. Only the square '
            'where it stops matters (see <i>BOMB (attacker)</i>).',
            'Un dash ignore les portails et les bombes : le robot glisse dessus sans effet. Seule la case où il '
            's\'arrête compte (voir <i>BOMB (attaquant)</i>).')))
        dash.append(new(2, t(
            'A <b>painter</b>\'s %s works the same way but slides up to %s squares, never tackles (an enemy is just an '
            'obstacle) and <b>paints every square it crosses</b>, the arrival square included. Cooldown: %s turns.'
            % (act('DASH'), c(PAINTER_DASH_RANGE), c(PAINTER_DASH_COOLDOWN)),
            'Le %s d\'un <b>peintre</b> fonctionne de la même façon mais glisse jusqu\'à %s cases, ne plaque jamais (un '
            'ennemi est un simple obstacle) et <b>peint toutes les cases traversées</b>, case d\'arrivée comprise. '
            'Recharge : %s tours.' % (act('DASH'), c(PAINTER_DASH_RANGE), c(PAINTER_DASH_COOLDOWN)))))
        dash.append(new(2, t(
            '<b>Only a painter can dash over a wall</b>, an attacker never can. If the square next to the painter in '
            'the direction of its %s is a wall, the painter <b>jumps over it</b> in the first sub-step and its dash '
            'ends on the square just behind the wall:' % act('DASH'),
            '<b>Seul un peintre peut dasher par-dessus un mur</b>, un attaquant ne le peut jamais. Si la case voisine '
            'du peintre dans la direction de son %s est un mur, le peintre <b>saute par-dessus</b> dès la première '
            'sous-étape et son dash se termine sur la case juste derrière le mur :' % act('DASH')) + ul([
                t('the wall is not painted;', 'le mur n\'est pas peint ;'),
                t('the painter stays in place if the square behind the wall is another wall or outside the map;',
                  'le peintre reste sur place si la case derrière le mur est un autre mur ou se trouve hors de la '
                  'carte ;'),
                t('if that square is occupied, or if another dasher tries to enter it in the same sub-step, the rules '
                  'above apply to it as to any other square;',
                  'si cette case est occupée, ou si un autre robot qui dashe veut y entrer à la même sous-étape, les '
                  'règles ci-dessus s\'y appliquent comme pour toute autre case ;'),
                t('a wall two squares away is not jumped over: the painter slides one square and stops in front of it.',
                  'un mur situé à deux cases n\'est pas sauté : le peintre glisse d\'une case et s\'arrête devant.'),
            ])))
    out.append(ul(dash))
    if L >= 2:
        out.append(new(2, example('jump', ['P#.'], ['b#P'],
                                  t('Painter only, %s: it jumps over the wall' % act('DASH RIGHT'),
                                    'Peintre uniquement, %s : il saute par-dessus le mur' % act('DASH RIGHT')))))
    return out


def _rules_bomb():
    """Rules sub-section: BOMB, stun and SWAP (league 2 and later). Returns the HTML blocks."""
    k = ROBOTS[L]
    out = []
    if L < 2:
        return out
    bomb = []
    bomb.append(H3 % t('BOMB (attacker)', 'BOMB (attaquant)'))
    bomb.append(ul([
        t('%s puts a bomb on the robot\'s square (the robot does not move). The bomb starts rolling on the '
          '<b>next</b> turn, %s squares per turn (one per sub-step), in a straight line. Cooldown: %s turns.'
          % (act('BOMB') + ' <var>dir</var>', c(2), c(BOMB_COOLDOWN)),
          '%s pose une bombe sur la case du robot (le robot ne bouge pas). La bombe commence à rouler au tour '
          '<b>suivant</b>, à raison de %s cases par tour (une par sous-étape), en ligne droite. Recharge : %s tours.'
          % (act('BOMB') + ' <var>dir</var>', c(2), c(BOMB_COOLDOWN))),
        t('Optional <var>fuse</var>, a positive integer: the bomb explodes after rolling that many squares. The '
          'first word after <var>dir</var> is treated as <var>fuse</var> if it is a positive integer; otherwise '
          'it is treated as part of the text to display above the robot.',
          'Mèche <var>fuse</var> optionnelle, un entier positif : la bombe explose après avoir roulé ce nombre '
          'de cases. Le premier mot après <var>dir</var> est la mèche <var>fuse</var> s\'il s\'agit d\'un entier '
          'positif ; sinon, il fait partie du texte affiché au-dessus du robot.'),
        t('A bomb <b>explodes</b> on the last traversable square against a wall or the map edge, on <b>any robot</b> '
          'it reaches (regardless of ownership), against another bomb, or when its fuse runs out. The square '
          'where it explodes is the <b>impact square</b>.',
          'Une bombe <b>explose</b> sur la dernière case praticable contre un mur ou le bord de la carte, sur '
          '<b>n\'importe quel robot</b> qu\'elle atteint (quel que soit son propriétaire), contre une autre bombe, '
          'ou quand sa mèche est épuisée. La case où elle explose est la <b>case d\'impact</b>.'),
        t('<b>Traps</b>: before the bombs roll:' + ul([
            'A bomb immediately explodes if an <b>enemy</b> robot (belonging to the team opposite to the bomb\'s '
            'owner) occupies its square when the trap phase begins.',
            'A bomb is not triggered by an <b>ally</b> robot (belonging to the bomb owner\'s team) occupying its '
            'square. However, it can still explode there if it is blocked by a wall, the map edge or another bomb '
            'when following the normal rolling rules.']),
          '<b>Pièges</b> : avant que les bombes ne roulent :' + ul([
            'Une bombe explose immédiatement si un robot <b>ennemi</b> (de l\'équipe opposée à celle du '
            'propriétaire de la bombe) occupe sa case au début de la phase des pièges.',
            'Une bombe n\'est pas déclenchée par un robot <b>allié</b> (de l\'équipe du propriétaire de la bombe) '
            'qui occupe sa case. Elle peut toutefois exploser sur place si elle est bloquée par un mur, le bord '
            'de la carte ou une autre bombe en suivant les règles normales de roulement.'])),
        t('A rolling bomb entering a portal square comes out of the linked portal in the same direction, in the '
          'same sub-step (it counts as one square). A robot standing on the entrance portal is not hit: the bomb '
          'goes straight through. A robot standing on the <b>exit</b> portal is hit: the bomb explodes on the exit '
          'square, which is its impact square.',
          'Une bombe roulante qui entre sur une case portail ressort par le portail lié, dans la même direction et '
          'dans la même sous-étape (cela compte pour une case). Un robot posé sur le portail d\'entrée n\'est pas '
          'touché : la bombe passe tout droit. Un robot posé sur le portail de <b>sortie</b> est touché : la bombe '
          'explose sur la case de sortie, qui est sa case d\'impact.'),
        t('Explosion: a <b>T-shaped cone</b>, made of the impact square, the square directly behind it and the '
          'two squares on either side of that one (seen from the bomb\'s direction; walls and squares outside '
          'the map are skipped), is painted in the bomb owner\'s colour, and a robot on the impact square is '
          '<b>knocked out</b> for the rest of the turn and <b>stunned for %s turns</b> (see <i>Knocked out and '
          'stunned</i>).' % c(3),
          'Explosion : un <b>cône en T</b>, formé de la case d\'impact, de la case juste derrière elle et des '
          'deux cases de part et d\'autre de celle-ci (par rapport au sens de déplacement de la bombe ; les murs '
          'et les cases hors de la carte sont ignorés), est peint de la couleur du propriétaire de la bombe, et '
          'un robot sur la case d\'impact est <b>mis K.O.</b> pour le reste du tour et <b>étourdi pendant %s '
          'tours</b> (voir <i>K.O. et étourdi</i>).' % c(3)),
    ]))
    bomb.append(example('bomb', ['....#', 'K>>>#', '....#'], ['..b.#', '..bX#', '..b.#'],
                        t('The bomb rolls right (its path is marked) and hits the wall. It explodes on the '
                          'last square (yellow star = impact): that square, the square behind it and the two '
                          'squares beside that one, a T, are painted in the bomb owner\'s colour.',
                          'La bombe roule vers la droite (son chemin est marqué) et atteint le mur. Elle '
                          'explose sur la dernière case (étoile jaune = impact) : cette case, la case derrière '
                          'elle et les deux cases voisines de celle-ci, en T, sont peintes de la couleur du '
                          'propriétaire de la bombe.'), 44))
    bomb.append(H3 % t('SWAP (attacker)', 'SWAP (attaquant)'))
    bomb.append(ul([
        t('%s: the attacker and the ally painter whose id is <var>robotId</var> exchange places, wherever they are '
          '(distance and walls do not matter). Cooldown: %s turns.' % (act('SWAP') + ' <var>robotId</var>', c(6)),
          '%s : l\'attaquant et le peintre allié dont l\'id est <var>robotId</var> échangent leurs places, où qu\'ils '
          'soient (ni la distance ni les murs ne comptent). Recharge : %s tours.'
          % (act('SWAP') + ' <var>robotId</var>', c(6))),
        new(3, t('<var>robotId</var> is the id given in the input, on a line whose <var>owner</var> is %s%s.'
          % (c(1), ' (your ally): choose either of its two painters' if k > 1 else
             ' (your ally). In this league, your ally has only one robot'),
          '<var>robotId</var> est l\'id donné en entrée, sur une ligne où <var>owner</var> vaut %s%s.'
          % (c(1), ' (votre allié) : choisissez l\'un ou l\'autre de ses deux peintres' if k > 1 else
             ' (votre allié). Dans cette ligue, votre allié n\'a qu\'un seul robot'))),
        t('If no ally painter on the map has this id, nobody moves but the cooldown is used.',
          'Si aucun peintre allié présent sur la carte n\'a cet id, personne ne bouge mais la recharge est utilisée.'),
        t('Use it to pull a stunned painter out of a bomb\'s path, or to send it to a fresh area.',
          'Utilisez-le pour sortir un peintre étourdi du chemin d\'une bombe, ou pour l\'envoyer vers une zone '
          'encore vierge.'),
    ]))
    bomb.append(example('swap', ['P..A'], ['A..P'], t('The painter paints its new square (unless it is stunned or '
                                                      'knocked out).',
                                                      'Le peintre peint sa nouvelle case (sauf s\'il est étourdi ou '
                                                      'K.O.).'), 44))
    out.append(new(2, '\n'.join(bomb)))
    return out


TABLE_CELL = 'border: 1px solid rgba(131, 136, 145, .6); padding: 3px 14px; text-align: center;'


def knocked_out_table():
    """Wood 2 and Wood 1: what a knocked-out robot keeps, by cause."""
    yes, no = '&#9989;', '&#10060;'
    rows = [(act('MOVE'), yes, yes), (act('DASH'), yes, yes), (act('SWAP'), no, yes), (act('BOMB'), no, no),
            (t('Paint', 'Peinture'), no, no)]
    head = (t('Action', 'Action'), t('Tackled robot', 'Robot plaqué'), t('Hit robot', 'Robot touché'))
    th = ''.join('<th style="%s font-weight: 700;">%s</th>' % (TABLE_CELL, h) for h in head)
    body = '\n'.join('<tr>%s</tr>' % ''.join('<td style="%s">%s</td>' % (TABLE_CELL, v) for v in r) for r in rows)
    return ('<table style="border-collapse: collapse; margin: 6px auto 4px auto;">\n<tr>%s</tr>\n%s\n</table>\n'
            '<div style="text-align: center; font-size: 12px;">%s<br>%s</div>'
            % (th, body, t('%s: stands (if performed)' % yes, '%s : reste acquis (si effectué)' % yes),
               t('%s: cannot be performed' % no, '%s : ne peut pas être effectué' % no)))


def _rules_stun():
    """Rules sub-section: Knocked out and stunned. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('Knocked out and stunned', 'K.O. et étourdi'))
    if L >= 2:
        out.append(ul([
            new(2, t('<b>Knocked out</b>: a robot tackled by a dasher or hit by an explosion (standing on an impact '
              'square) during the turn is knocked out for the rest of that turn. Actions completed before it was knocked out stand. A robot tackled '
              'during its own dash stops at once. It cannot perform any further actions, and is stunned from the '
              'next turn. The table below summarises the effects on a robot\'s actions when it is knocked out:'
              + knocked_out_table(),
              '<b>K.O.</b> : un robot plaqué par un robot qui dashe ou touché par une explosion (parce qu\'il se '
              'trouve sur une case d\'impact) pendant le tour est mis K.O. pour le reste de ce tour. Les actions effectuées avant sa mise K.O. restent acquises. Un robot '
              'plaqué pendant son propre dash s\'arrête aussitôt. Il ne peut plus effectuer aucune action, et il '
              'est étourdi à partir du tour suivant. Le tableau ci-dessous résume les effets d\'une mise K.O. sur '
              'les actions d\'un robot :' + knocked_out_table())),
            new(2, t('A tackled painter can still be moved by its ally\'s %s (swaps are resolved after dashes), but it '
              'paints nothing this turn.' % act('SWAP'),
              'Un peintre plaqué peut encore être déplacé par le %s de son allié (les échanges sont résolus après '
              'les dashs), mais il ne peint rien ce tour-ci.' % act('SWAP'))),
            new(2, t('<b>Stunned</b> (<var>stun</var> &gt; %s in the input): the robot <b>ignores its whole command</b> '
              'this turn (no %s, %s, %s or %s) and, if it is a painter, <b>does not paint</b>. Stun lasts %s '
              'turns after a bomb, %s turn after a tackle.'
              % (c(0), act('MOVE'), act('DASH'), act('BOMB'), act('SWAP'), c(3), c(1)),
              '<b>Étourdi</b> (<var>stun</var> &gt; %s en entrée) : le robot <b>ignore toute sa commande</b> ce '
              'tour-ci (ni %s, ni %s, ni %s, ni %s) et, si c\'est un peintre, <b>ne peint pas</b>. '
              'L\'étourdissement dure %s tours après une bombe, %s tour après un plaquage.'
              % (c(0), act('MOVE'), act('DASH'), act('BOMB'), act('SWAP'), c(3), c(1)))),
            new(2, t('Stuns <b>do not add up</b>. A robot hit by an explosion gets a stun of exactly %s, even if it was '
              'already stunned, is hit by several bombs, or is tackled and hit in the same turn. A tackled robot '
              'gets a stun of %s, unless its remaining stun is longer.' % (c(3), c(1)),
              'Les étourdissements <b>ne se cumulent pas</b>. Un robot touché par une explosion reçoit un '
              'étourdissement d\'exactement %s, même s\'il était déjà étourdi, s\'il est touché par plusieurs '
              'bombes, ou s\'il est plaqué et touché au même tour. Un robot plaqué reçoit un étourdissement de %s, '
              'sauf si son étourdissement restant est plus long.' % (c(3), c(1)))),
        ]))
    else:
        out.append(ul([
            t('<b>Knocked out</b>: a robot tackled by a dasher during the turn is knocked out for the rest of that '
              'turn. Actions completed before it was knocked out stand: its move, and the part of its own dash '
              'already done (it stops at once). It cannot perform any further actions, and '
              'is stunned from the next turn.',
              '<b>K.O.</b> : un robot plaqué par un robot qui dashe pendant le tour est mis K.O. pour le reste de ce '
              'tour. Les actions effectuées avant sa mise K.O. restent acquises : son déplacement, et la partie de '
              'son propre dash déjà effectuée (il s\'arrête aussitôt). Il ne peut plus effectuer aucune action, et '
              'il est étourdi à partir du tour suivant.'),
            t('A tackled painter paints nothing this turn.', 'Un peintre plaqué ne peint rien ce tour-ci.'),
            t('<b>Stunned</b> (<var>stun</var> &gt; %s in the input): the robot <b>ignores its whole command</b> '
              'this turn and, if it is a painter, <b>does not paint</b>. Stun lasts %s turn after a tackle.'
              % (c(0), c(1)),
              '<b>Étourdi</b> (<var>stun</var> &gt; %s en entrée) : le robot <b>ignore toute sa commande</b> ce '
              'tour-ci et, si c\'est un peintre, <b>ne peint pas</b>. L\'étourdissement dure %s tour après un '
              'plaquage.' % (c(0), c(1))),
            t('Stuns <b>do not add up</b>: a tackled robot gets a stun of %s.' % c(1),
              'Les étourdissements <b>ne se cumulent pas</b> : un robot plaqué reçoit un étourdissement de %s.'
              % c(1)),
        ]))
    return out


def _rules_cooldowns():
    """Rules sub-section: Cooldowns. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('Cooldowns', 'Recharges'))
    out.append(ul([
        t('Cooldowns are given in the input: an action is ready when its cooldown is %s. Using it sets its '
          'cooldown; every cooldown goes down by %s at the end of each turn otherwise. A cooldown %s means its '
          'action can be used every %s+1 turns. For example, a cooldown %s set on turn <var>t</var> means its '
          'action can be used again on turn <var>t</var>+%s+1.'
          % (c(0), c(1), '<var>c</var>', '<var>c</var>', '<var>c</var>', '<var>c</var>'),
          'Les recharges sont données en entrée : une action est prête quand sa recharge vaut %s. L\'utiliser '
          'fixe sa recharge ; sinon chaque recharge baisse de %s à la fin de chaque tour. Une recharge %s signifie '
          'que son action peut être utilisée tous les %s+1 tours. Par exemple, avec une recharge %s fixée au tour '
          '<var>t</var>, l\'action peut de nouveau être utilisée au tour <var>t</var>+%s+1.'
          % (c(0), c(1), '<var>c</var>', '<var>c</var>', '<var>c</var>', '<var>c</var>')),
        t('A command on cooldown is valid and does nothing.',
          'Une commande en recharge est valide et ne fait rien.'),
        (t('A %s uses its cooldown even if the robot cannot move or is tackled at once.' % act('DASH'),
           'Un %s utilise sa recharge même si le robot ne peut pas bouger ou est plaqué aussitôt.'
           % act('DASH')) if L == 1 else
         new(2, t('An action that cannot be performed because the robot is knocked out (see the table in '
           '<i>Knocked out and stunned</i>) does not use its cooldown. A %s uses its cooldown even if the '
           'robot cannot move or is tackled at once, and so does a %s whose id is not that of an ally painter on the map.'
           % (act('DASH'), act('SWAP')),
           'Une action qui ne peut pas être effectuée parce que le robot est K.O. (voir le tableau de '
           '<i>K.O. et étourdi</i>) n\'utilise pas sa recharge. Un %s utilise sa recharge même si le '
           'robot ne peut pas bouger ou est plaqué aussitôt, de même qu\'un %s dont l\'id n\'est pas celui '
           'd\'un peintre allié présent sur la carte.' % (act('DASH'), act('SWAP'))))),
    ]))
    return out


def _rules_invalid():
    """Rules sub-section: Invalid and ignored commands. Returns the HTML blocks."""
    out = []
    out.append(H3 % t('Invalid and ignored commands', 'Commandes invalides et ignorées'))
    out.append(ul([
        t('An <b>invalid command</b> includes an unknown keyword, a missing or invalid direction/coordinates, %s.'
          % ('or a command not available to your role in this league (e.g. a painter sending %s)' % act('DASH')
             if L == 1 else
             'a missing or invalid robot id for %s, a fuse, id or coordinates that do not fit into a 32-bit integer, or a command from the other role (e.g. a '
             'painter sending %s)' % (act('SWAP'), act('BOMB'))),
          'Une <b>commande invalide</b> peut être un mot-clé inconnu, une direction ou des coordonnées manquantes ou '
          'invalides, %s.'
          % ('ou une commande non disponible pour votre rôle dans cette ligue (par ex. un peintre qui envoie %s)'
             % act('DASH') if L == 1 else
             'un id de robot manquant ou invalide pour %s, une mèche, un id ou des coordonnées qui ne tiennent pas dans un entier 32 bits, ou une commande de l\'autre '
             'rôle (par ex. un peintre qui envoie %s)' % (act('SWAP'), act('BOMB')))),
        t('An invalid command or timeout causes a <b>crash</b>: your robots disappear (they stop being obstacles), '
          'your paint stays and counts for your team%s. The game continues. If both players of a team crash, the '
          'game ends and that team scores %s.' % (', your rolling bombs keep rolling' if L >= 2 else '', c(-1)),
          'Une commande invalide ou un dépassement du temps imparti provoque un <b>plantage</b> : vos robots '
          'disparaissent (ils ne sont plus des obstacles), votre peinture reste et compte pour votre équipe%s. La '
          'partie continue. Si les deux joueurs d\'une équipe plantent, la partie s\'arrête et cette équipe obtient '
          'un score de %s.' % (', vos bombes continuent de rouler' if L >= 2 else '', c(-1))),
        t('A command on cooldown, or sent by a stunned robot, is valid and simply does nothing.',
          'Une commande en recharge, ou envoyée par un robot étourdi, est valide et ne fait simplement rien.'),
    ]))
    return out


def rules_section():
    out = []
    for part in (_rules_map, _rules_portals, _rules_movement, _rules_paint, _rules_dash, _rules_bomb, _rules_stun,
                 _rules_cooldowns, _rules_invalid):
        out.extend(part())
    return '''<!-- RULES -->
<div class="statement-section statement-rules">
<h1><span class="icon icon-rules">&nbsp;</span> <span>%s</span></h1>
<div class="statement-rules-content">
%s
</div>
</div>
''' % (t('Rules', 'Règles'), '\n'.join(out))

def victory():
    return '''<!-- VICTORY -->
<div class="statement-victory-conditions">
<div class="icon victory"></div>
<div class="blk">
<div class="title">%s</div>
<div class="text">%s</div>
</div>
</div>
<div class="statement-lose-conditions">
<div class="icon lose"></div>
<div class="blk">
<div class="title">%s</div>
<div class="text">%s</div>
</div>
</div>
''' % (t('Victory Conditions', 'Conditions de victoire'),
       t('After %s turns, your team has painted <b>more squares</b> than the enemy team.'
         % c(100),
         'Après %s tours, votre équipe a peint <b>plus de cases</b> que l\'équipe ennemie.' % c(100)),
       t('Loss Conditions', 'Conditions de défaite'),
       t('Your program times out or outputs an invalid command (see <i>Invalid and ignored commands</i>), or the '
         'enemy team has more squares.',
         'Votre programme dépasse le temps imparti ou envoie une commande invalide (voir <i>Commandes invalides et '
         'ignorées</i>), ou l\'équipe ennemie a plus de cases peintes.'))


# ---------------------------------------------------------------- expert rules and protocol

REFEREE_URL = 'https://github.com/mchabeaudy/CG_Painted/tree/main/src/main/java'


def lineno(text):
    return '<span class="statement-lineno">%s</span>' % text


def line(label, html):
    """One line of the protocol: no bullet before the line number."""
    return '<div style="margin: 6px 0 2px 0;">%s %s</div>' % (lineno(label), html)


def expert():
    k = ROBOTS[L]
    order = [
        t('Stunned robots ignore their command.', 'Les robots étourdis ignorent leur commande.'),
        t('<b>Movements</b>, all at once (see <i>Movement and collisions</i>).',
          '<b>Déplacements</b>, tous en même temps (voir <i>Déplacements et collisions</i>).'),
        t('<b>Portals</b>: robots that walked onto one are teleported.',
          '<b>Portails</b> : les robots qui ont marché sur l\'un d\'eux sont téléportés.'),
        t('<b>Dashes</b> of all robots, painters and attackers: all dashers slide at the same time, one square '
          'per sub-step; tackles (see <i>DASH and tackle</i>).',
          '<b>Dash</b> de tous les robots, peintres et attaquants : tous les robots qui dashent glissent en même temps, '
          'une case par sous-étape ; plaquages (voir <i>DASH et plaquage</i>).'),
        t('<b>Swaps</b>, except by tackled attackers.', '<b>Échanges</b>, sauf ceux des attaquants plaqués.')
        if k == 1 else
        new(3, t('<b>Swaps</b>, except by tackled attackers, one after the other in increasing attacker id order. If '
                 'both attackers of a team name the same painter, it is moved twice: the second attacker swaps with it '
                 'on the square where the first swap put it.',
                 '<b>Échanges</b>, sauf ceux des attaquants plaqués, l\'un après l\'autre par id d\'attaquant croissant. '
                 'Si les deux attaquants d\'une équipe désignent le même peintre, il est déplacé deux fois : le second '
                 'attaquant échange avec lui sur la case où le premier échange l\'a mis.')),
        t('<b>Bombs</b>, in three steps:<ol type="a">'
          '<li><i>traps</i>: a bomb explodes if an enemy robot occupies its square when the trap phase begins;</li>'
          '<li><i>rolling</i>, two sub-steps of one square each. In each sub-step, in this order:<ul>'
          '<li>a bomb whose next square is a wall or outside the map explodes where it is;</li>'
          '<li>two bombs crossing each other both explode, each on its own square;</li>'
          '<li>a bomb entering the same square as another bomb, or the square of a bomb exploding in place, '
          'explodes on that square;</li>'
          '<li>the other bombs move one square, through a portal if they enter one, and the fuse goes down by 1;</li>'
          '<li>a bomb that entered a robot\'s square explodes there;</li>'
          '<li>a bomb whose fuse reaches %s explodes on its new square;</li></ul></li>'
          '<li><i>launches</i>: every attacker that executes %s and was not knocked out puts a new bomb on its '
          'square.</li>'
          '</ol>' % (c(0), act('BOMB')),
          '<b>Bombes</b>, en trois étapes :<ol type="a">'
          '<li><i>pièges</i> : une bombe explose si un robot ennemi occupe sa case au début de la phase des '
          'pièges ;</li>'
          '<li><i>roulement</i>, deux sous-étapes d\'une case chacune. À chaque sous-étape, dans cet ordre :<ul>'
          '<li>une bombe dont la case suivante est un mur ou hors de la carte explose sur place ;</li>'
          '<li>deux bombes qui se croisent explosent toutes les deux, chacune sur sa case ;</li>'
          '<li>une bombe qui entre sur la même case qu\'une autre bombe, ou sur la case d\'une bombe qui explose '
          'sur place, explose sur cette case ;</li>'
          '<li>les autres bombes avancent d\'une case, en passant par un portail si elles y entrent, et leur mèche '
          'baisse de 1 ;</li>'
          '<li>une bombe entrée sur la case d\'un robot y explose ;</li>'
          '<li>une bombe dont la mèche atteint %s explose sur sa nouvelle case ;</li></ul></li>'
          '<li><i>lancers</i> : chaque attaquant qui exécute %s et n\'est pas K.O. pose une nouvelle bombe sur sa '
          'case.</li></ol>' % (c(0), act('BOMB'))),
        t('<b>Painters</b> that are neither stunned nor knocked out claim their square and the squares they dashed '
          'across. These claims and the explosion cones are applied at once. A square claimed by both teams keeps '
          'its colour.',
          '<b>Les peintres</b> ni étourdis ni K.O. prennent leur case et les cases traversées par leur dash. Ces '
          'prises et les cônes d\'explosion sont appliqués en une fois. Une case prise par les deux équipes garde '
          'sa couleur.'),
        t('<b>Timers</b>: cooldowns and stuns go down by 1; cooldowns of used actions are set, new stuns applied.',
          '<b>Compteurs</b> : recharges et étourdissements baissent de 1 ; les recharges des actions utilisées '
          'sont fixées, les nouveaux étourdissements appliqués.'),
    ]
    blocks = []
    if L >= 2:    # the detailed turn order is only shown from Wood 2
        blocks.append('''<!-- Expert rules block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
<ol>
%s
</ol>
</div>
</div>''' % (t('Turn order', 'Ordre de résolution d\'un tour'), '\n'.join('<li>%s</li>' % o for o in order)))
    blocks.append('''<div class="blk">
<div class="title">%s</div>
<div class="text">
<p>%s</p>
</div>
</div>''' % (t('Referee', 'Arbitre'),
             t('The source code of the referee is available on GitHub: <a href="%s" target="_blank" '
               'rel="noopener">%s</a>' % (REFEREE_URL, REFEREE_URL.replace('https://', '')),
               'Le code source de l\'arbitre est disponible sur GitHub : <a href="%s" target="_blank" '
               'rel="noopener">%s</a>' % (REFEREE_URL, REFEREE_URL.replace('https://', '')))))
    return '''<!-- EXPERT RULES -->
<div class="statement-section statement-expertrules">
<h1><span class="icon icon-expertrules">&nbsp;</span> <span>%s</span></h1>
<div class="statement-expert-rules-content">
%s
</div>
</div>
''' % (t('Technical details', 'Détails techniques'), '\n'.join(blocks))


def protocol():
    k = ROBOTS[L]
    zero = ' (%s)' % t('always %s in this league' % c(0), 'toujours %s dans cette ligue' % c(0))
    one_int = t('one integer', 'un entier')

    def ints(n):
        return t('%d space-separated integers' % n, '%d entiers' % n)

    init = [
        line(t('Line 1:', 'Ligne 1 :'),
             t('%s <var>myId</var>: your player id (%s to %s). Your team is <var>myId</var> mod %s, your ally is '
               'player <var>myId</var> xor %s.' % (one_int, c(0), c(3), c(2), c(2)),
               '%s <var>myId</var> : votre identifiant de joueur (%s à %s). Votre équipe est <var>myId</var> mod %s, '
               'votre allié est le joueur <var>myId</var> xor %s.' % (one_int, c(0), c(3), c(2), c(2)))),
        line(t('Line 2:', 'Ligne 2 :'),
             t('%s <var>myRole</var>: %s if you are a <b>painter</b> (players %s, %s), %s if you are an '
               '<b>attacker</b> (players %s, %s).' % (one_int, c(0), c(0), c(1), c(1), c(2), c(3)),
               '%s <var>myRole</var> : %s si vous êtes <b>peintre</b> (joueurs %s, %s), %s si vous êtes '
               '<b>attaquant</b> (joueurs %s, %s).' % (one_int, c(0), c(0), c(1), c(1), c(2), c(3)))),
        line(t('Line 3:', 'Ligne 3 :'),
             t('%s <var>width</var> and <var>height</var>: the number of columns and the number of rows of the map.'
               % ints(2),
               '%s <var>width</var> et <var>height</var>, séparés par un espace : le nombre de colonnes et le nombre de lignes de la carte.'
               % ints(2))),
        line(t('Line 4:', 'Ligne 4 :'),
             t('%s <var>robotsPerPlayer</var>: the number of robots controlled by each player (%s in this league).'
               % (one_int, c(k)),
               '%s <var>robotsPerPlayer</var> : le nombre de robots contrôlés par chaque joueur (%s dans cette '
               'ligue).' % (one_int, c(k)))),
        line(t('Line 5:', 'Ligne 5 :'),
             t('%s <var>portalCount</var>: the number of portals%s.' % (one_int, zero if L == 1 else ''),
               '%s <var>portalCount</var> : le nombre de portails%s.' % (one_int, zero if L == 1 else ''))),
    ]
    if L >= 2:
        init.append(line(
            t('Next <var>portalCount</var> lines:', 'Les <var>portalCount</var> lignes suivantes :'),
            t('%s <var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var>: the coordinates of '
              'a portal and those of the portal it leads to.' % ints(4),
              '%s <var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var>, séparés par un '
              'espace : les coordonnées d\'un portail et celles du portail vers lequel il mène.' % ints(4))))

    if L <= 2:
        robot_id = t('<var>robotId</var>: the id of the player who owns the robot.',
                     '<var>robotId</var> : l\'id du joueur à qui appartient le robot.')
    else:
        robot_id = t('<var>robotId</var>: the id of the robot. Player <var>p</var> owns ids '
                     '<var>p</var>&times;<var>robotsPerPlayer</var> to <var>p</var>&times;<var>robotsPerPlayer</var> '
                     '+ <var>robotsPerPlayer</var> &minus; 1.',
                     '<var>robotId</var> : l\'id du robot. Le joueur <var>p</var> possède les ids de '
                     '<var>p</var>&times;<var>robotsPerPlayer</var> à <var>p</var>&times;<var>robotsPerPlayer</var> '
                     '+ <var>robotsPerPlayer</var> &minus; 1.')
    robot_vars = ul([
        robot_id,
        t('<var>owner</var>, <b>relative to you</b>: %s you, %s your ally, %s the enemy with <b>your role</b> '
          '(player <var>myId</var> xor %s), %s the enemy with your ally\'s role. So owners %s and %s have your '
          'role, owners %s and %s the other one.' % (c(0), c(1), c(2), c(1), c(3), c(0), c(2), c(1), c(3)),
          '<var>owner</var>, <b>par rapport à vous</b> : %s vous, %s votre allié, %s l\'ennemi qui a <b>votre rôle</b> '
          '(joueur <var>myId</var> xor %s), %s l\'ennemi qui a le rôle de votre allié. Les propriétaires %s et %s '
          'ont donc votre rôle, %s et %s l\'autre.' % (c(0), c(1), c(2), c(1), c(3), c(0), c(2), c(1), c(3))),
        t('<var>robotX</var>, <var>robotY</var>: the coordinates of the robot.',
          '<var>robotX</var>, <var>robotY</var> : les coordonnées du robot.'),
        t('<var>stun</var>: the number of turns during which the robot still ignores its commands (%s = not '
          'stunned).' % c(0),
          '<var>stun</var> : le nombre de tours pendant lesquels le robot ignore encore ses commandes (%s = pas '
          'étourdi).' % c(0)),
        t('<var>bombCooldown</var>, <var>dashCooldown</var>, <var>swapCooldown</var>: the number of turns before '
          'the action is ready (%s = ready). A cooldown is always %s when the %s does not have the action.'
          % (c(0), c(0), 'role or league' if L == 1 else 'role'),
          '<var>bombCooldown</var>, <var>dashCooldown</var>, <var>swapCooldown</var> : le nombre de tours avant '
          'que l\'action soit prête (%s = prête). Une recharge vaut toujours %s si %s ne dispose pas de cette '
          'action.' % (c(0), c(0), 'le rôle ou la ligue' if L == 1 else 'le rôle')),
    ])
    turn = [
        line(t('Line 1:', 'Ligne 1 :'),
             t('%s <var>turn</var>: the turn number (%s to %s).' % (one_int, c(1), c(100)),
               '%s <var>turn</var> : le numéro du tour (%s à %s).' % (one_int, c(1), c(100)))),
        line(t('Line 2:', 'Ligne 2 :'),
             t('%s <var>myTeamScore</var> and <var>opponentTeamScore</var>: the number of squares painted by your '
               'team and the number of squares painted by the enemy team.' % ints(2),
               '%s <var>myTeamScore</var> et <var>opponentTeamScore</var>, séparés par un espace : le nombre de cases peintes par votre '
               'équipe et le nombre de cases peintes par l\'équipe ennemie.' % ints(2))),
        line(t('Next <var>height</var> lines:', 'Les <var>height</var> lignes suivantes :'),
             t('one string <var>row</var> of <var>width</var> characters per row of the map, from the top row (<var>y</var> = %s): '
               '%s wall, %s neutral, %s painted by your team, %s painted by the enemy team. Robots and bombs are '
               'excluded.' % (c(0), c('#'), c('.'), c(0), c(1)),
               'une chaîne <var>row</var> de <var>width</var> caractères par ligne de la carte, en partant du haut (<var>y</var> = '
               '%s) : %s mur, %s neutre, %s peinte par votre équipe, %s peinte par l\'équipe ennemie. Les robots et '
               'les bombes n\'y figurent pas.' % (c(0), c('#'), c('.'), c(0), c(1)))),
        line(t('Next line:', 'Ligne suivante :'),
             t('%s <var>robotCount</var>: the number of robots on the map (robots of crashed players are removed).'
               % one_int,
               '%s <var>robotCount</var> : le nombre de robots sur la carte (les robots des joueurs qui ont planté sont '
               'retirés).' % one_int)),
        line(t('Next <var>robotCount</var> lines:', 'Les <var>robotCount</var> lignes suivantes :'),
             t('%s <var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> '
               '<var>bombCooldown</var> <var>dashCooldown</var> <var>swapCooldown</var>:' % ints(8),
               '%s <var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> '
               '<var>bombCooldown</var> <var>dashCooldown</var> <var>swapCooldown</var>, séparés par un espace :' % ints(8))),
        robot_vars,
        line(t('Next line:', 'Ligne suivante :'),
             t('%s <var>bombCount</var>: the number of bombs on the map%s.' % (one_int, zero if L == 1 else ''),
               '%s <var>bombCount</var> : le nombre de bombes sur la carte%s.' % (one_int, zero if L == 1 else ''))),
    ]
    if L >= 2:
        turn.append(line(
            t('Next <var>bombCount</var> lines:', 'Les <var>bombCount</var> lignes suivantes :'),
            t('6 space-separated values <var>bombId</var> <var>bombOwner</var> <var>bombX</var> <var>bombY</var> '
              '<var>bombDirection</var> <var>fuse</var>: 4 integers, a character and an integer:',
              '6 valeurs <var>bombId</var> <var>bombOwner</var> <var>bombX</var> <var>bombY</var> '
              '<var>bombDirection</var> <var>fuse</var>, séparées par un espace : 4 entiers, un caractère et un entier :')))
        turn.append(ul([
            t('<var>bombId</var>: the id of the bomb; bombs are numbered in launch order.',
              '<var>bombId</var> : l\'id de la bombe ; les bombes sont numérotées dans l\'ordre de lancement.'),
            t('<var>bombOwner</var>: the owner of the bomb, relative to you like <var>owner</var>.',
              '<var>bombOwner</var> : le propriétaire de la bombe, par rapport à vous, comme <var>owner</var>.'),
            t('<var>bombX</var>, <var>bombY</var>: the coordinates of the bomb. A bomb launched last turn is listed '
              'on its launcher\'s square, before it moves.',
              '<var>bombX</var>, <var>bombY</var> : les coordonnées de la bombe. Une bombe lancée au tour précédent '
              'figure sur la case de son lanceur, avant d\'avoir bougé.'),
            t('<var>bombDirection</var>: %s, %s, %s or %s.' % (c('U'), c('D'), c('L'), c('R')),
              '<var>bombDirection</var> : %s, %s, %s ou %s.' % (c('U'), c('D'), c('L'), c('R'))),
            t('<var>fuse</var>: the number of squares the bomb can still roll before exploding, %s if it has no fuse '
              '<b>or if it belongs to the other team</b> (enemy fuses are hidden).' % c(-1),
              '<var>fuse</var> : le nombre de cases que la bombe peut encore rouler avant d\'exploser, %s si elle '
              'n\'a pas de mèche <b>ou si elle appartient à l\'équipe adverse</b> (la mèche des bombes ennemies est '
              'cachée).' % c(-1)),
        ]))

    if k == 1:
        outputs = t('%s, one command of your robot:' % lineno('1 line'),
                    '%s, une commande pour votre robot :' % lineno('1 ligne'))
    else:
        outputs = t('%s, one command per robot of yours, in increasing robot id order:' % lineno('%d lines' % k),
                    '%s, une commande pour chacun de vos robots, par id de robot croissant :' % lineno('%d lignes' % k))
    commands = [act('WAIT'), '%s <var>dir</var>' % act('MOVE'), '%s <var>x</var> <var>y</var>' % act('MOVE'),
                '%s <var>dir</var>' % act('DASH')]
    if L >= 2:
        commands += ['%s <var>dir</var> [<var>fuse</var>]' % act('BOMB'), '%s <var>robotId</var>' % act('SWAP')]
    out_notes = [
        t('Keywords and directions are case-insensitive.',
          'Les mots-clés et les directions ne sont pas sensibles à la casse.'),
        t('Any text after the command is displayed above the robot (max %s characters).' % c(40),
          'Tout texte après la commande est affiché au-dessus du robot (%s caractères max).' % c(40)),
    ]
    return '''<!-- PROTOCOL -->
<div class="statement-section statement-protocol">
<h1><span class="icon icon-protocol">&nbsp;</span> <span>%s</span></h1>

<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
<p>%s</p>
%s
</div>
</div>

<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>

<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
<p>%s</p>
%s
%s
</div>
</div>

<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>
</div>
''' % (t('Game Protocol', 'Protocole de jeu'),
       t('Initialization Input', 'Entrées d\'initialisation'),
       t('Read once, before the first turn:', 'À lire une fois, avant le premier tour :'),
       '\n'.join(init),
       t('Input for One Game Turn', 'Entrées pour un tour de jeu'),
       '\n'.join(turn),
       t('Output for One Game Turn', 'Sortie pour un tour de jeu'),
       outputs,
       ul(commands),
       ul(out_notes),
       t('Constraints', 'Contraintes'),
       ul([t('Response time: %s ms for the first turn, %s ms for each following turn.' % (c(1000), c(50)),
             'Temps de réponse : %s ms pour le premier tour, %s ms pour chacun des tours suivants.' % (c(1000), c(50))),
           t('%s turns maximum.' % c(100), '%s tours maximum.' % c(100)),
           t('%s players (2 teams of 2).' % c(4), '%s joueurs (2 équipes de 2).' % c(4))]
          + ([t('<var>portalCount</var> is %s, %s or %s.' % (c(0), c(2), c(4)),
                '<var>portalCount</var> vaut %s, %s ou %s.' % (c(0), c(2), c(4)))] if L >= 2 else [])))


def statement():
    return '''<div class="statement-body">
%s
%s
%s
%s
%s
%s
%s
</div>
''' % (league_alert(), goal(), roles_section(), rules_section(), victory(), expert(), protocol())


def welcome():
    if L == 2:
        return '''<div style="text-align: center">
  <h2>%s</h2>
  %s<br>
  %s<br>
  <div class="small"><img src="wall.png" style="width:60px;max-width:100%%"> <img src="tp.png" style="width:60px;max-width:100%%"></div>
  <div class="small">%s</div>
</div>
''' % (t('Welcome to %s!' % wood(2), 'Bienvenue en %s !' % wood(2)),
       t('<b>Attackers</b> now have %s (rolling bombs that paint a T-shaped cone and stun) and %s '
         '(swap places with the ally painter whose id you give).' % (act('BOMB'), act('SWAP')),
         'Les <b>attaquants</b> disposent maintenant de %s (bombes roulantes qui peignent un cône en T et '
         'étourdissent) et de %s (échanger sa place avec le peintre allié dont vous donnez l\'id).' % (act('BOMB'), act('SWAP'))),
       t('Painters get a short %s that can jump over a wall. Maps come in <b>6 styles</b>, are bigger, and <b>portals</b> may teleport your '
         'robots!' % act('DASH'),
         'Les peintres obtiennent un %s court qui peut sauter par-dessus un mur. Les cartes, plus grandes, existent en <b>6 styles</b>, et des '
         '<b>portails</b> peuvent téléporter vos robots !' % act('DASH')),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour plus de détails.'))
    return '''<div style="text-align: center">
  <h2>%s</h2>
  %s<br>
  <div class="small">%s</div>
</div>
''' % (t('Welcome to %s!' % wood(3), 'Bienvenue en %s !' % wood(3)),
       t('Every player now commands <b>2 robots</b>: 8 robots on even bigger maps. Spread them out!',
         'Chaque joueur contrôle maintenant <b>2 robots</b> : 8 robots sur des cartes encore plus grandes. '
         'Répartissez-les !'),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour plus de détails.'))


# ---------------------------------------------------------------- stubs

def stub_text(width, level):
    out_painter = 'WAIT | MOVE UP|DOWN|LEFT|RIGHT | MOVE x y'
    out_attacker = out_painter + ' | DASH UP|DOWN|LEFT|RIGHT'
    if level >= 2:
        out_painter += ' | DASH UP|DOWN|LEFT|RIGHT'
        out_attacker = out_painter
    if level >= 2:
        out_attacker += ' | BOMB UP|DOWN|LEFT|RIGHT [fuse] | SWAP robotId'
    zero = ' (always 0 in this league)' if level == 1 else ''
    if level <= 2:
        robot_id = 'id of the robot, which is the id of the player who owns it'
    else:
        robot_id = 'id of the robot; player p owns ids p*robotsPerPlayer to p*robotsPerPlayer+robotsPerPlayer-1'
    if level == 1:
        bomb_cd = 'always 0 in this league'
        dash_cd = 'number of turns before the robot can dash (0 = ready; always 0 for a PAINTER in this league)'
        swap_cd = 'always 0 in this league'
    else:
        bomb_cd = 'number of turns before the robot can launch a bomb (0 = ready; always 0 for a PAINTER)'
        dash_cd = 'number of turns before the robot can dash (0 = ready)'
        swap_cd = 'number of turns before the robot can swap (0 = ready; always 0 for a PAINTER)'
    return '''read myId:int
read myRole:int
read width:int height:int
read robotsPerPlayer:int
read portalCount:int
loop portalCount read portalX:int portalY:int linkedX:int linkedY:int
gameloop
read turn:int
read myTeamScore:int opponentTeamScore:int
loop height read row:word(%d)
read robotCount:int
loop robotCount read robotId:int owner:int robotX:int robotY:int stun:int bombCooldown:int dashCooldown:int swapCooldown:int
read bombCount:int
loop bombCount read bombId:int bombOwner:int bombX:int bombY:int bombDirection:word(1) fuse:int
loop robotsPerPlayer write WAIT

STATEMENT
Paint more squares than the enemy team in 100 turns! Each team has a PAINTER and an ATTACKER.

INPUT
myId: your player id (0 to 3), your team is myId mod 2 and your ally is player myId xor 2
myRole: 0 if you are a PAINTER (players 0 and 1), 1 if you are an ATTACKER (players 2 and 3)
width: number of columns of the map
height: number of rows of the map
robotsPerPlayer: number of robots each player controls
portalCount: number of portals%s
portalX: x-coordinate of a portal
portalY: y-coordinate of a portal
linkedX: x-coordinate of the portal it leads to
linkedY: y-coordinate of the portal it leads to
turn: turn number (1 to 100)
myTeamScore: number of squares painted by your team
opponentTeamScore: number of squares painted by the enemy team
row: one row of the map, from y=0: '#' wall, '.' neutral, '0' painted by your team, '1' painted by the enemy team
robotCount: number of robots on the map
robotId: %s
owner: 0 you, 1 your ally, 2 the enemy with your role, 3 the enemy with your ally's role
robotX: x-coordinate of the robot (0 is the left column)
robotY: y-coordinate of the robot (0 is the top row)
stun: number of turns the robot still ignores its commands
bombCooldown: %s
dashCooldown: %s
swapCooldown: %s
bombCount: number of bombs on the map%s
bombId: id of the bomb
bombOwner: owner of the bomb (0 you, 1 your ally, 2 the enemy with your role, 3 the enemy with your ally's role)
bombX: x-coordinate of the bomb
bombY: y-coordinate of the bomb
bombDirection: U, D, L or R
fuse: number of squares the bomb can still roll before exploding, -1 if it has no fuse or belongs to the other team

OUTPUT
One line per robot you own, in increasing id. PAINTER: %s. ATTACKER: %s. Text after the command is displayed.
''' % (width, zero, robot_id, bomb_cd, dash_cd, swap_cd, zero, out_painter, out_attacker)


def frtypo(text):
    """French typography on text nodes only: no-break spaces before : ; ! ? and inside guillemets, curly apostrophes."""
    parts = re.split(r'(<[^>]+>)', text)
    for i in range(0, len(parts), 2):
        x = parts[i]
        x = re.sub(r' ([:;!?»])', '&nbsp;\\1', x)
        x = re.sub(r'(?<=[\w)]): ', '&nbsp;: ', x)
        x = re.sub(r'^([:;!?])', '&nbsp;\\1', x)
        x = re.sub(r'« ', '«&nbsp;', x).replace("'", '’')
        parts[i] = x
    return ''.join(parts)


def write(path, text):
    if path.endswith('_fr.html'):
        text = frtypo(text)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text)
    print('wrote', path)


def main():
    global L, lang
    for L in LEAGUES:
        d = os.path.join(ROOT, 'config', 'level%d' % L)
        for lang in ('en', 'fr'):
            write(os.path.join(d, 'statement_%s.html' % lang), statement())
            if L >= 2:
                write(os.path.join(d, 'welcome_%s.html' % lang), welcome())
        write(os.path.join(d, 'stub.txt'), stub_text(WIDTHS[L][1], L))
    write(os.path.join(ROOT, 'config', 'stub.txt'), stub_text(WIDTHS[3][1], 3))

    # the two images of the league 2 welcome page
    for name, cell in (('wall', 'wall'), ('tp', 'portal')):
        sprites()[cell].save(os.path.join(ROOT, 'config', 'level2', name + '.png'), optimize=True)

    # purge assets no longer produced
    if os.path.isdir(ASSETS_DIR):
        for fn in os.listdir(ASSETS_DIR):
            if fn.endswith('.png') and fn not in _written:
                os.remove(os.path.join(ASSETS_DIR, fn))


if __name__ == '__main__':
    main()
