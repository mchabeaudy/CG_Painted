#!/usr/bin/env python3
"""Generates config/levelN/{statement,welcome}_{en,fr}.html and the stubs for Painted (2 vs 2, roles).

Source of truth for the rules: docs/DESIGN.md. Usage: python3 tools/statements/gen.py .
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
PAINTER_DASH_COOLDOWN = 5                       # Rules.PAINTER_DASH_COOLDOWN (docs/lab/exp7)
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
    """Highlights what is new in this league (not in league 1: everything is new there)."""
    if L == intro and L > 1:
        return '<div class="statement-new-league-rule">\n%s\n</div>' % html
    return html


def act(s):
    return '<action>%s</action>' % s


# ---------------------------------------------------------------- diagrams

# Cells are the images drawn by make_legend.py, composed into the PNGs of statement-assets/: the viewer art, so that diagrams and
# legend look like the game.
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
               'Les alliés ont une teinte proche de la couleur d\'équipe.')]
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

def league_alert():
    k = ROBOTS[L]
    base = {
        1: t('<b>League 1.</b> One robot per player on a small arena. The painter paints and moves; the attacker '
             'moves and can <b>DASH</b>. Bombs, <b>SWAP</b>, portals and more map styles come in league 2, '
             'a second robot per player in league 3.',
             '<b>Ligue 1.</b> Un robot par joueur sur une petite arène. Le peintre peint et se déplace ; '
             'l\'attaquant se déplace et peut <b>DASH</b>er. Bombes, <b>SWAP</b>, portails et plus de styles de '
             'carte arrivent en ligue 2, un deuxième robot par joueur en ligue 3.'),
        2: t('<b>New in league 2.</b> The attacker gets <b>BOMB</b> and <b>SWAP</b>, the painter a short <b>DASH</b>. '
             'All map styles, <b>portals</b> and bigger maps.',
             '<b>Nouveau en ligue 2.</b> L\'attaquant dispose de <b>BOMB</b> et <b>SWAP</b>, le peintre d\'un petit '
             '<b>DASH</b>. Tous les styles de carte, des <b>portails</b> et des cartes plus grandes.'),
        3: t('<b>New in league 3.</b> Every player controls <b>2 robots</b> (8 on the map), on even bigger maps.',
             '<b>Nouveau en ligue 3.</b> Chaque joueur contrôle <b>2 robots</b> (8 sur la carte), sur des cartes '
             'encore plus grandes.'),
    }[L]
    intro = ''
    if L == 1:
        intro = '<p style="text-align: center; font-weight: 700; margin-bottom: 6px;">%s</p>\n%s\n' % (
            t('This is a <b>league based</b> game.', 'Ce jeu se déroule en <b>ligues</b>.'),
            t('New rules unlock each time you beat a league boss.',
              'De nouvelles règles se débloquent à chaque boss vaincu.'))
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
                                                      t('slide up to %s squares, painting each one (no tackle)'
                                                        % c(PAINTER_DASH_RANGE),
                                                        'glisser jusqu\'à %s cases en les peignant (pas de plaquage)'
                                                        % c(PAINTER_DASH_RANGE)))))
    attacker_cmds = list(painter_cmds[:3])
    attacker_cmds.append('%s &mdash; %s' % ('%s <var>dir</var>' % act('DASH'),
                                           t('slide up to %s squares and tackle an enemy' % c(4),
                                             'glisser jusqu\'à %s cases et plaquer un ennemi' % c(4))))
    if L >= 2:
        attacker_cmds.append(new(2, '%s &mdash; %s' % (
            '%s <var>dir</var> [<var>fuse</var>]' % act('BOMB'),
            t('launch a rolling bomb', 'lancer une bombe roulante'))))
        attacker_cmds.append(new(2, '%s &mdash; %s' % (
            act('SWAP'), t('swap places with your painter', 'échanger sa place avec votre peintre'))))
    robots = t('Each of your robots has this role.', 'Tous vos robots ont ce rôle.') if k > 1 else ''
    painter = role_box(
        PAINTER_COLOR, t('PAINTER', 'PEINTRE'), 0,
        t('players %s and %s. %s' % (c(0), c(1), robots), 'joueurs %s et %s. %s' % (c(0), c(1), robots)),
        t('<b>Paints automatically</b> the square it stands on, every turn. Just walk: every square you step on '
          'becomes yours. Cover as much ground as possible and stay away from enemy attackers.',
          '<b>Peint automatiquement</b> la case où il se trouve, à chaque tour. Il suffit de marcher : chaque case '
          'sur laquelle vous passez devient la vôtre. Couvrez un maximum de terrain et fuyez les attaquants '
          'ennemis.'),
        painter_cmds,
        example('move', ['bP..'], ['bbP.'], t('%s: the new square is painted' % ('MOVE RIGHT'),
                                      '%s : la nouvelle case est peinte' % 'MOVE RIGHT')))
    attacker = role_box(
        ATTACKER_COLOR, t('ATTACKER', 'ATTAQUANT'), 1,
        t('players %s and %s. %s' % (c(2), c(3), robots), 'joueurs %s et %s. %s' % (c(2), c(3), robots)),
        t('<b>Never paints.</b> Hunts the enemy painter to stop its painting%s.'
          % (', splashes the map with bombs and can rescue your painter' if L >= 2 else ''),
          '<b>Ne peint jamais.</b> Chasse le peintre ennemi pour l\'empêcher de peindre%s.'
          % (', arrose la carte de bombes et peut secourir votre peintre' if L >= 2 else '')),
        attacker_cmds,
        example('dash', ['S..p'], ['..Sp'], t('DASH RIGHT: tackles the enemy painter!', 'DASH RIGHT : plaque le peintre '
                                                                              'ennemi !')))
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
         'Your role is given in the input (<var>myRole</var>); only the commands of your role are accepted.'
         % (c(0), c(1), c(2), c(3)),
         'Vous êtes le joueur <var>myId</var>. Les joueurs %s et %s sont <b>peintres</b>, les joueurs %s et %s '
         'sont <b>attaquants</b> : chaque équipe a donc un de chaque et <b>votre allié a toujours l\'autre '
         'rôle</b>. Votre rôle est donné en entrée (<var>myRole</var>) ; seules les commandes de votre rôle sont '
         'acceptées.' % (c(0), c(1), c(2), c(3))),
       painter, attacker, legend())


# ---------------------------------------------------------------- rules

def rules_section():
    w1, w2 = WIDTHS[L]
    h1, h2 = HEIGHTS[L]
    k = ROBOTS[L]
    out = []

    # The map
    out.append(H3 % t('The map', 'La carte'))
    items = [
        t('A grid of %s&ndash;%s columns (odd) by %s&ndash;%s rows. (%s,%s) is the <b>top-left</b> square: '
          '<var>x</var> grows to the right, <var>y</var> grows <b>downwards</b> (%s = <var>y</var> &minus; 1).'
          % (c(w1), c(w2), c(h1), c(h2), c(0), c(0), act('UP')),
          'Une grille de %s&ndash;%s colonnes (impair) sur %s&ndash;%s lignes. (%s,%s) est la case en <b>haut à '
          'gauche</b> : <var>x</var> augmente vers la droite, <var>y</var> augmente <b>vers le bas</b> '
          '(%s = <var>y</var> &minus; 1).' % (c(w1), c(w2), c(h1), c(h2), c(0), c(0), act('UP'))),
        t('Squares are <b>walls</b> (nothing crosses them, nor the map edge), neutral, or painted by a team. '
          'The squares where your robots start are already painted.',
          'Les cases sont des <b>murs</b> (rien ne les traverse, ni le bord de la carte), neutres, ou peintes par '
          'une équipe. Les cases de départ de vos robots sont déjà peintes.'),
        t('The map is <b>symmetric</b> (mirror or half-turn): team %s starts on the left, team %s on the right.'
          % (c(0), c(1)),
          'La carte est <b>symétrique</b> (miroir ou demi-tour) : l\'équipe %s démarre à gauche, l\'équipe %s à '
          'droite.' % (c(0), c(1))),
    ]
    if L > 1:
        items.append(new(2, t('Map styles: Arena, Maze, Caves, Rooms, Lanes, Islands. There is always a long straight '
                              'corridor for bombs.',
                              'Styles de carte : Arène, Labyrinthe, Grottes, Salles, Couloirs, Îlots. Il y a '
                              'toujours un long couloir droit pour les bombes.')))
        items.append(new(2, t('<b>Portals</b> (about half of the maps): stepping on a portal teleports the robot to '
                              'its linked portal, once (no jump on arrival). If the exit is taken, the robot stays '
                              'put. Rolling bombs use portals too (a jump counts as one square); dashes ignore them.',
                              '<b>Portails</b> (environ une carte sur deux) : marcher sur un portail téléporte le '
                              'robot sur le portail lié, une seule fois (pas de nouveau saut à l\'arrivée). Si la '
                              'sortie est occupée, le robot reste sur place. Les bombes roulantes les utilisent aussi (un saut compte pour '
                              'une case) ; les dashes les ignorent.')))
    out.append(ul(items))

    # Turn, movement, collisions
    out.append(H3 % t('Movement and collisions', 'Déplacements et collisions'))
    out.append('<p>%s</p>' % t(
        'Every turn, every robot gets one command and <b>all commands are resolved simultaneously</b>. '
        'A move fails (the robot stays) when:',
        'À chaque tour, chaque robot reçoit une commande et <b>toutes les commandes sont résolues '
        'simultanément</b>. Un déplacement échoue (le robot reste sur place) quand :'))
    out.append(ul([
        t('the target is a wall or outside the map;', 'la cible est un mur ou hors de la carte ;'),
        t('two robots want the <b>same square</b>: neither moves;',
          'deux robots veulent la <b>même case</b> : aucun ne bouge ;'),
        t('two robots want to <b>swap squares</b>: neither moves;',
          'deux robots veulent <b>échanger leurs cases</b> : aucun ne bouge ;'),
        t('the target holds a robot that stays. Following a robot that leaves works.',
          'la cible contient un robot qui reste. Suivre un robot qui part fonctionne.'),
    ]))

    # Paint
    out.append(H3 % t('Paint and score', 'Peinture et score'))
    out.append(ul([
        t('Every painter claims the square it stands on <b>after all movements</b>. A new claim replaces any '
          'previous paint, enemy or allied.',
          'Chaque peintre prend la case où il se trouve <b>après tous les déplacements</b>. Une nouvelle prise '
          'remplace toute peinture précédente, ennemie ou alliée.'),
        t('If both teams claim the same square on the same turn, it <b>keeps its colour</b>.',
          'Si les deux équipes prennent la même case au même tour, elle <b>garde sa couleur</b>.'),
        t('<b>Score</b> = number of squares painted by your team (both players). Equal score = draw.',
          '<b>Score</b> = nombre de cases peintes par votre équipe (les deux joueurs). Score égal = match nul.'),
    ]))

    # Dash
    out.append(H3 % t('DASH and tackle', 'DASH et plaquage'))
    out.append(ul([
        t('%s slides the robot in a straight line, up to %s squares, one square at a time. It stops before a '
          'wall, the map edge or <b>any robot</b>.' % (act('DASH') + ' <var>dir</var>', c(4)),
          '%s fait glisser le robot en ligne droite, jusqu\'à %s cases, une case à la fois. Il s\'arrête avant un '
          'mur, le bord de la carte ou <b>n\'importe quel robot</b>.' % (act('DASH') + ' <var>dir</var>', c(4))),
        t('If the robot it stops against is an <b>enemy</b>, it is <b>tackled</b>%s and <b>stunned for %s turn</b>.'
          % (': <i>knocked out</i> this turn (see below)' if L >= 2 else '', c(1)),
          'Si le robot contre lequel il s\'arrête est un <b>ennemi</b>, celui-ci est <b>plaqué</b>%s et '
          '<b>étourdi pendant %s tour</b>.' % (' : <i>mis K.O.</i> ce tour-ci (voir plus bas)' if L >= 2 else '',
                                               c(1))),
        t('A tackled painter does not paint on the turn of the tackle <b>and</b> loses its next turn: a tackle costs '
          'it two squares of paint. Cooldown: %s turns (one dash every %s turns).' % (c(DASH_COOLDOWN), c(DASH_COOLDOWN + 1)),
          'Un peintre plaqué ne peint pas le tour du plaquage <b>et</b> perd son tour suivant : un plaquage lui '
          'coûte deux cases de peinture. Recharge : %s tours (un dash tous les %s tours).' % (c(DASH_COOLDOWN), c(DASH_COOLDOWN + 1))),
    ] + ([new(2, t('A <b>painter</b>\'s %s works the same way but slides up to %s squares, never tackles (an enemy is just an '
                   'obstacle) and <b>paints every square it crosses</b>, the arrival square included. Cooldown: %s turns '
                   '(one dash every %s turns). A painter that is tackled or hit during the turn paints nothing.'
                   % (act('DASH'), c(PAINTER_DASH_RANGE), c(PAINTER_DASH_COOLDOWN), c(PAINTER_DASH_COOLDOWN + 1)),
                   'Le %s d\'un <b>peintre</b> fonctionne pareil mais glisse jusqu\'à %s cases, ne plaque jamais (un '
                   'ennemi est un simple obstacle) et <b>peint toutes les cases traversées</b>, arrivée comprise. '
                   'Recharge : %s tours (un dash tous les %s tours). Un peintre plaqué ou touché pendant le tour ne '
                   'peint rien.' % (act('DASH'), c(PAINTER_DASH_RANGE), c(PAINTER_DASH_COOLDOWN),
                                    c(PAINTER_DASH_COOLDOWN + 1))))] if L >= 2 else [])))
    if L >= 2:
        bomb = []
        bomb.append(H3 % t('BOMB and stun (attacker)', 'BOMB et étourdissement (attaquant)'))
        bomb.append(ul([
            t('%s puts a bomb on the robot\'s square (the robot does not move). The bomb starts rolling on the '
              '<b>next</b> turn, %s squares per turn, in a straight line. Cooldown: %s turns (one bomb every %s turns).'
              % (act('BOMB') + ' <var>dir</var>', c(2), c(BOMB_COOLDOWN), c(BOMB_COOLDOWN + 1)),
              '%s pose une bombe sur la case du robot (le robot ne bouge pas). La bombe commence à rouler au tour '
              '<b>suivant</b>, de %s cases par tour, en ligne droite. Recharge : %s tours (une bombe tous les %s tours).'
              % (act('BOMB') + ' <var>dir</var>', c(2), c(BOMB_COOLDOWN), c(BOMB_COOLDOWN + 1))),
            t('Optional <var>fuse</var> (integer &ge; %s): the bomb explodes after rolling that many squares.' % c(1),
              '<var>fuse</var> (mèche) optionnelle (entier &ge; %s) : la bombe explose après avoir roulé ce nombre '
              'de cases.' % c(1)),
            t('It <b>explodes</b> against a wall or the edge, on <b>any robot</b> it reaches (even yours), '
              'against another bomb, or when its fuse runs out. An <b>enemy</b> walking onto it also sets it off.',
              'Elle <b>explose</b> contre un mur ou le bord, sur <b>n\'importe quel robot</b> qu\'elle atteint '
              '(même le vôtre), contre une autre bombe, ou quand sa mèche est épuisée. Un <b>ennemi</b> qui marche '
              'dessus la déclenche aussi.'),
            t('Explosion: a <b>T-shaped cone</b> pointing back towards the thrower is painted in the bomb '
              'owner\'s colour, and robots on the impact square are <b>stunned for %s turns</b>.' % c(3),
              'Explosion : un <b>cône en T</b> pointant vers le lanceur est peint à la couleur du propriétaire de '
              'la bombe, et les robots sur la case d\'impact sont <b>étourdis pendant %s tours</b>.' % c(3)),
        ]))
        bomb.append(example('bomb', ['....#', 'K>>>#', '....#'], ['..b.#', '..bX#', '..b.#'],
                            t('The bomb rolls right (its path is marked) and hits the wall. It explodes on the '
                              'last square (yellow star = impact): that square and the 3 squares behind it, '
                              'a T, are painted in your colour.',
                              'La bombe roule vers la droite (son chemin est marqué) et touche le mur. Elle '
                              'explose sur la dernière case (étoile jaune = impact) : cette case et les 3 cases '
                              'derrière elle, en T, sont peintes à votre couleur.'), 44))
        bomb.append(H3 % t('SWAP (attacker)', 'SWAP (attaquant)'))
        bomb.append(ul([
            t('%s: your attacker and %s exchange places, wherever they are (walls do not matter). Cooldown: %s '
              'turns.' % (act('SWAP'), 'your closest painter robot' if k > 1 else 'your painter', c(6)),
              '%s : votre attaquant et %s échangent leurs places, où qu\'ils soient (les murs ne comptent pas). '
              'Recharge : %s tours.' % (act('SWAP'), 'votre robot peintre le plus proche' if k > 1 else
                                         'votre peintre', c(6))),
            t('Use it to pull a stunned painter out of a bomb\'s path, or to send it to a fresh area.',
              'Utile pour sortir un peintre étourdi du chemin d\'une bombe, ou l\'envoyer vers une zone vierge.'),
        ]))
        bomb.append(example('swap', ['P..A'], ['A..P'], t('The painter paints its new square.',
                                                  'Le peintre peint sa nouvelle case.'), 44))
        out.append(new(2, '\n'.join(bomb)))

    # Stun, knocked out
    out.append(H3 % (t('Stunned and knocked out', 'Étourdi et K.O.') if L >= 2 else t('Stunned', 'Étourdi')))
    stun = [
        t('<b>Stunned</b> (<var>stun</var> &gt; %s in the input): the robot <b>ignores its command</b> and, if it is a '
          'painter, <b>does not paint</b>. Stun lasts %s turns after a bomb, %s turn after a tackle.'
          % (c(0), c(3), c(1)) if L >= 2 else
          '<b>Stunned</b> (<var>stun</var> &gt; %s in the input): the robot <b>ignores its command</b> and, if it is a '
          'painter, <b>does not paint</b>.' % c(0),
          '<b>Étourdi</b> (<var>stun</var> &gt; %s en entrée) : le robot <b>ignore sa commande</b> et, si c\'est un '
          'peintre, <b>ne peint pas</b>. L\'étourdissement dure %s tours après une bombe, %s tour après un '
          'plaquage.' % (c(0), c(3), c(1)) if L >= 2 else
          '<b>Étourdi</b> (<var>stun</var> &gt; %s en entrée) : le robot <b>ignore sa commande</b> et, si c\'est un '
          'peintre, <b>ne peint pas</b>.' % c(0)),
    ]
    if L >= 2:
        stun += [
        t('<b>Knocked out</b>: a robot tackled%s <i>this</i> turn can no longer paint%s this turn.'
          % (' or hit by an explosion' if L >= 2 else '', ', swap or launch a bomb' if L >= 2 else ''),
          '<b>K.O.</b> : un robot plaqué%s <i>pendant ce tour</i> ne peut plus peindre%s ce tour-ci.'
          % (' ou touché par une explosion' if L >= 2 else '',
             ', échanger ni lancer de bombe' if L >= 2 else '')),
        t('<b>Cooldowns</b> are given in the input: an action is ready when its cooldown is %s. A command on '
          'cooldown is valid and does nothing.' % c(0),
          'Les <b>recharges</b> sont données en entrée : une action est prête quand sa recharge vaut %s. Une '
          'commande en recharge est valide et ne fait rien.' % c(0)),
        ]
    out.append(ul(stun))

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
       t('Your program times out or outputs an invalid command, or the enemy team has more squares.',
         'Votre programme dépasse le temps imparti ou envoie une commande invalide, ou l\'équipe ennemie a plus '
         'de cases.'))


# ---------------------------------------------------------------- technical details

def lineno(text):
    return '<span class="statement-lineno">%s</span>' % text


def technical():
    k = ROBOTS[L]
    order = [
        t('Stunned robots ignore their command.', 'Les robots étourdis ignorent leur commande.'),
        t('<b>Movements</b>, all at once (see collisions).', '<b>Déplacements</b>, tous en même temps (voir '
                                                           'collisions).'),
    ]
    if L >= 2:
        order.append(t('<b>Portals</b>: robots that stepped on one are teleported.',
                       '<b>Portails</b> : les robots qui ont marché sur l\'un d\'eux sont téléportés.'))
    order.append(t('<b>Dashes</b>: all dashers slide at the same time, one square per sub-step; tackles.',
                   '<b>Dashes</b> : tous les dasheurs glissent en même temps, une case par sous-étape ; plaquages.'))
    if L >= 2:
        order.append(t('<b>Swaps.</b> With several attackers the lowest robot id picks first (closest painter, '
                       'ties: lowest id).' if k > 1 else '<b>Swaps.</b>',
                       '<b>Swaps.</b> S\'il y a plusieurs attaquants, l\'id de robot le plus bas choisit d\'abord '
                       '(peintre le plus proche, égalité : id le plus bas).' if k > 1 else '<b>Swaps.</b>'))
        order.append(t('<b>Bombs</b>: traps (an enemy on a bomb), two rolling sub-steps (collisions, moves, '
                       'explosions), then new launches.',
                       '<b>Bombes</b> : pièges (un ennemi sur une bombe), deux sous-étapes de roulement (collisions, '
                       'déplacements, explosions), puis nouveaux lancers.'))
    order.append(t('<b>Painters</b> claim their square, and the squares they dashed across (unless stunned or knocked out), '
                   'then all paint is applied at once.',
                   '<b>Les peintres</b> prennent leur case et les cases traversées par leur dash (sauf s\'ils sont '
                   'étourdis ou K.O.), puis toute la peinture est appliquée en une fois.'))
    order.append(t('<b>Timers</b>: cooldowns and stuns go down by 1; cooldowns of used actions are set, new stuns '
                   'applied.', '<b>Compteurs</b> : recharges et étourdissements baissent de 1 ; les recharges des '
                               'actions utilisées sont fixées, les nouveaux étourdissements appliqués.'))

    init = [
        '%s <var>myId</var>: %s' % (lineno(t('Line 1:', 'Ligne 1 :')),
                                    t('your player id (%s to %s). Your team is <var>myId</var> %% 2, your ally is '
                                      'player <var>myId</var> xor %s.' % (c(0), c(3), c(2)),
                                      'votre identifiant (%s à %s). Votre équipe est <var>myId</var> %% 2, votre '
                                      'allié est le joueur <var>myId</var> xor %s.' % (c(0), c(3), c(2)))),
        '%s <var>myRole</var>: %s' % (lineno(t('Line 2:', 'Ligne 2 :')),
                                      t('%s if you are a <b>painter</b> (players %s, %s), %s if you are an '
                                        '<b>attacker</b> (players %s, %s).' % (c(0), c(0), c(1), c(1), c(2), c(3)),
                                        '%s si vous êtes <b>peintre</b> (joueurs %s, %s), %s si vous êtes '
                                        '<b>attaquant</b> (joueurs %s, %s).' % (c(0), c(0), c(1), c(1), c(2),
                                                                               c(3)))),
        '%s <var>width</var> <var>height</var>: %s' % (lineno(t('Line 3:', 'Ligne 3 :')),
                                                        t('columns and rows of the map.',
                                                          'colonnes et lignes de la carte.')),
        '%s <var>robotsPerPlayer</var>: %s' % (lineno(t('Line 4:', 'Ligne 4 :')),
                                               t('robots controlled by each player (%s in this league).' % c(k),
                                                 'robots contrôlés par chaque joueur (%s dans cette ligue).' % c(k))),
        '%s <var>portalCount</var>: %s' % (lineno(t('Line 5:', 'Ligne 5 :')),
                                           t('number of portals%s.' % (
                                               ' (always %s in this league)' % c(0) if L == 1 else ''),
                                             'nombre de portails%s.' % (
                                                 ' (toujours %s dans cette ligue)' % c(0) if L == 1 else ''))),
        '%s <var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var>: %s' % (
            lineno(t('Next <var>portalCount</var> lines:', 'Les <var>portalCount</var> lignes suivantes :')),
            t('a portal and the portal it leads to (each pair is listed twice).',
              'un portail et celui vers lequel il mène (chaque paire apparaît deux fois).')),
    ]
    zero = ' (%s)' % t('always %s in this league' % c(0), 'toujours %s dans cette ligue' % c(0))
    turn = [
        '%s <var>turn</var>: %s' % (lineno(t('Line 1:', 'Ligne 1 :')),
                                    t('the turn number (%s to %s).' % (c(1), c(100)),
                                      'le numéro du tour (%s à %s).' % (c(1), c(100)))),
        '%s <var>myTeamScore</var> <var>opponentTeamScore</var>: %s' % (
            lineno(t('Line 2:', 'Ligne 2 :')),
            t('squares painted by your team and by the enemy team.',
              'cases peintes par votre équipe et par l\'équipe ennemie.')),
        '%s <var>height</var> %s: %s' % (
            lineno(t('Next', 'Les')), t('lines', 'lignes suivantes'),
            t('rows of <var>width</var> characters: <b>#</b> wall, <b>.</b> neutral, <b>0</b> painted by your team, '
              '<b>1</b> painted by the enemy team. Robots and bombs are not drawn here.',
              'lignes de <var>width</var> caractères : <b>#</b> mur, <b>.</b> neutre, <b>0</b> peinte par votre '
              'équipe, <b>1</b> peinte par l\'équipe ennemie. Les robots et bombes n\'y figurent pas.')),
        '%s <var>robotCount</var>: %s' % (lineno(t('Next line:', 'Ligne suivante :')),
                                          t('robots on the map (robots of crashed players are removed).',
                                            'robots sur la carte (les robots des joueurs plantés sont retirés).')),
        '%s <var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> '
        '<var>bombCooldown</var> <var>dashCooldown</var> <var>swapCooldown</var>' % (
            lineno(t('Next <var>robotCount</var> lines:', 'Les <var>robotCount</var> lignes suivantes :'))),
        '%s <var>bombCount</var>: %s' % (lineno(t('Next line:', 'Ligne suivante :')),
                                         t('bombs rolling on the map%s.' % (zero if L == 1 else ''),
                                           'bombes qui roulent sur la carte%s.' % (
                                               zero if L == 1 else ''))),
        '%s <var>bombId</var> <var>bombOwner</var> <var>bombX</var> <var>bombY</var> <var>bombDirection</var> '
        '<var>fuse</var>' % lineno(t('Next <var>bombCount</var> lines:', 'Les <var>bombCount</var> lignes '
                                                                          'suivantes :')),
    ]
    details = [
        t('<var>owner</var> and <var>bombOwner</var> are <b>relative to you</b>: %s you, %s your ally, %s the enemy '
          'with <b>your role</b> (player <var>myId</var> xor %s), %s the enemy with your ally\'s role. '
          'So owners %s and %s have your role, owners %s and %s the other one.'
          % (c(0), c(1), c(2), c(1), c(3), c(0), c(2), c(1), c(3)),
          '<var>owner</var> et <var>bombOwner</var> sont <b>relatifs à vous</b> : %s vous, %s votre allié, %s '
          'l\'ennemi qui a <b>votre rôle</b> (joueur <var>myId</var> xor %s), %s l\'ennemi qui a le rôle de '
          'votre allié. Les propriétaires %s et %s ont donc votre rôle, %s et %s l\'autre.'
          % (c(0), c(1), c(2), c(1), c(3), c(0), c(2), c(1), c(3))),
        t('<var>robotId</var>: player <var>p</var> owns ids <var>p</var>&times;<var>robotsPerPlayer</var> to '
          '<var>p</var>&times;<var>robotsPerPlayer</var> + <var>robotsPerPlayer</var> &minus; 1. '
          'Output one line per robot of yours, in increasing id.',
          '<var>robotId</var> : le joueur <var>p</var> possède les ids de <var>p</var>&times;'
          '<var>robotsPerPlayer</var> à <var>p</var>&times;<var>robotsPerPlayer</var> + <var>robotsPerPlayer</var> '
          '&minus; 1. Écrivez une ligne par robot à vous, par id croissant.'),
        t('<var>stun</var>: turns the robot still ignores its commands. <var>bombCooldown</var>, '
          '<var>dashCooldown</var>, <var>swapCooldown</var>: turns before the action is ready (%s = ready). '
          'A cooldown is always %s when the role or league does not have the action.' % (c(0), c(0)),
          '<var>stun</var> : tours pendant lesquels le robot ignore encore ses commandes. <var>bombCooldown</var>, '
          '<var>dashCooldown</var>, <var>swapCooldown</var> : tours avant que l\'action soit prête (%s = prête). '
          'Une recharge vaut toujours %s si le rôle ou la ligue n\'a pas l\'action.' % (c(0), c(0))),
    ]
    if L >= 2:
        details.append(t('<var>bombId</var>: bombs are numbered in launch order. <var>bombDirection</var>: <b>U</b>, '
                         '<b>D</b>, <b>L</b> or <b>R</b>. <var>fuse</var>: squares left to roll, %s if none '
                         '<b>or if the bomb belongs to the other team</b> (enemy fuses are hidden). A bomb '
                         'launched last turn is listed on its launcher\'s square, before it moves.' % c(-1),
                         '<var>bombId</var> : les bombes sont numérotées dans l\'ordre de lancement. '
                         '<var>bombDirection</var> : <b>U</b>, <b>D</b>, <b>L</b> ou <b>R</b>. <var>fuse</var> : '
                         'cases restant à rouler, %s si aucune <b>ou si la bombe appartient à l\'équipe adverse</b> '
                         '(la mèche des bombes ennemies est cachée). Une bombe lancée au tour précédent est listée sur '
                         'la case de son lanceur, avant qu\'elle ne bouge.' % c(-1)))

    if L == 1:    # no portals, no bombs and one robot per player: the shortest form of the format
        init = init[:-1]
        turn = turn[:-1]
        details[1] = t('<var>robotId</var>: the id of the player who owns the robot (one robot per player). '
                       'Output one line.',
                       '<var>robotId</var> : l\'id du joueur qui possède le robot (un robot par joueur). '
                       'Écrivez une ligne.')

    cmd_lines = [
        t('%s or %s <var>dir</var> or %s <var>x</var> <var>y</var> (everyone)'
          % (act('WAIT'), act('MOVE'), act('MOVE')),
          '%s ou %s <var>dir</var> ou %s <var>x</var> <var>y</var> (tout le monde)'
          % (act('WAIT'), act('MOVE'), act('MOVE'))),
        t('%s <var>dir</var> (attacker%s)' % (act('DASH'), ', painter too' if L >= 2 else ''),
          '%s <var>dir</var> (attaquant%s)' % (act('DASH'), ', peintre aussi' if L >= 2 else '')),
    ]
    if L >= 2:
        cmd_lines.append(t('%s <var>dir</var> [<var>fuse</var>] and %s (attacker)' % (act('BOMB'), act('SWAP')),
                           '%s <var>dir</var> [<var>fuse</var>] et %s (attaquant)' % (act('BOMB'), act('SWAP'))))
    outputs = t('<b>%s line%s</b>, one command per robot of yours, in increasing robot id order:',
                '<b>%s ligne%s</b>, une commande par robot à vous, par id de robot croissant :') % (
        k, 's' if k > 1 else '')
    tie_en = tie_fr = ''
    if L >= 2:
        tie_en = (' Ties between paths follow a fixed neighbour order (LEFT, RIGHT, UP, DOWN for team %s, '
                  'mirrored for team %s).' % (c(0), c(1)))
        tie_fr = (' Les égalités entre chemins suivent un ordre de voisins fixe (LEFT, RIGHT, UP, DOWN pour '
                  'l\'équipe %s, en miroir pour l\'équipe %s).' % (c(0), c(1)))
    if L == 1:
        outputs = t('<b>1 line</b>: the command of your robot (see the roles).',
                    '<b>1 ligne</b> : la commande de votre robot (voir les rôles).')
    out_notes = [
        t('<var>dir</var> is %s, %s, %s or %s (%s decreases <var>y</var>). Keywords are case-insensitive.'
          % (act('UP'), act('DOWN'), act('LEFT'), act('RIGHT'), act('UP')),
          '<var>dir</var> vaut %s, %s, %s ou %s (%s diminue <var>y</var>). Les mots-clés ne sont pas sensibles '
          'à la casse.' % (act('UP'), act('DOWN'), act('LEFT'), act('RIGHT'), act('UP'))),
        t('%s <var>x</var> <var>y</var>: one step on a shortest path (walls block, robots are ignored, portals are '
          'used). No move if the target is a wall, outside the map, unreachable or your own square.%s'
          % (act('MOVE'), tie_en),
          '%s <var>x</var> <var>y</var> : un pas sur un plus court chemin (les murs bloquent, les robots sont '
          'ignorés, les portails sont utilisés). Pas de déplacement si la cible est un mur, hors de la carte, '
          'inaccessible ou votre propre case.%s' % (act('MOVE'), tie_fr)),
        t('Any text after the command is shown above the robot (max %s characters).' % c(40),
          'Tout texte après la commande est affiché au-dessus du robot (%s caractères max).' % c(40)),
    ]
    if L >= 2:
        out_notes.insert(2, t('%s: the fuse is the third word if it starts with a digit (or %s/%s and a digit); it '
                              'must be an integer &ge; %s. Otherwise the third word is a message.'
                              % (act('BOMB'), '+', '&minus;', c(1)),
                              '%s : la mèche est le troisième mot s\'il commence par un chiffre (ou %s/%s et un '
                              'chiffre) ; c\'est alors un entier &ge; %s. Sinon le troisième mot est un message.'
                              % (act('BOMB'), '+', '&minus;', c(1))))
    if L == 1:
        crash = (t('<b>Crash</b> (invalid command or timeout): your robots disappear, your paint stays and counts '
                   'for your team. If both players of a team crash, the game ends and that team scores '
                   '&minus;1.',
                   '<b>Plantage</b> (commande invalide ou temps dépassé) : vos robots disparaissent, votre '
                   'peinture reste et compte pour votre équipe. Si les deux joueurs d\'une équipe plantent, la '
                   'partie s\'arrête et cette équipe obtient &minus;1.'))
    errors = [
        t('Invalid command: <b>crash</b>. Unknown keyword, missing or invalid direction/coordinates/fuse, a '
          'command from the other role (e.g. a painter sending %s)%s.'
          % (act('DASH' if L == 1 else 'BOMB'), ', a command not yet available in this league' if L < 3 else ''),
          'Commande invalide : <b>plantage</b>. Mot-clé inconnu, direction/coordonnées/mèche manquante ou '
          'invalide, commande de l\'autre rôle (par ex. un peintre qui envoie %s)%s.'
          % (act('DASH' if L == 1 else 'BOMB'), ', commande pas encore disponible dans cette ligue' if L < 3 else '')),
        t('A command on cooldown, or sent by a stunned robot, is valid and simply does nothing.',
          'Une commande en recharge, ou envoyée par un robot étourdi, est valide et ne fait rien.'),
        t('<b>Crash</b> (invalid command or timeout): your robots disappear (they stop being obstacles), your paint '
          'stays and counts for your team, your rolling bombs keep rolling. The game continues. If both players of '
          'a team crash, the game ends and that team scores &minus;1.' if L >= 2 else
          '<b>Crash</b> (invalid command or timeout): your robots disappear (they stop being obstacles), your paint '
          'stays and counts for your team. The game continues. If both players of a team crash, the game ends and '
          'that team scores &minus;1.',
          '<b>Plantage</b> (commande invalide ou temps dépassé) : vos robots disparaissent (ils ne sont plus des '
          'obstacles), votre peinture reste et compte pour votre équipe, vos bombes en train de rouler continuent. '
          'La partie continue. Si les deux joueurs d\'une équipe plantent, la partie s\'arrête et cette équipe '
          'obtient &minus;1.' if L >= 2 else
          '<b>Plantage</b> (commande invalide ou temps dépassé) : vos robots disparaissent (ils ne sont plus des '
          'obstacles), votre peinture reste et compte pour votre équipe. La partie continue. Si les deux joueurs '
          'd\'une équipe plantent, la partie s\'arrête et cette équipe obtient &minus;1.'),
    ]
    if L == 1:
        errors[2] = crash
    order_block = ''
    if L >= 2:    # the detailed turn order is only shown from league 2
        order_block = '''
<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
<ol>
%s
</ol>
</div>
</div>
''' % (t('Turn order', 'Ordre d\'un tour'), '\n'.join('<li>%s</li>' % o for o in order))
    return '''<!-- TECHNICAL DETAILS -->
<div class="statement-section statement-protocol">
<h1><span class="icon icon-protocol">&nbsp;</span> <span>%s</span></h1>
%s
<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
<p>%s</p>
%s
<p>%s</p>
%s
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
</div>
''' % (t('Technical details', 'Détails techniques'),
       order_block,
       t('Initialization Input', 'Entrée d\'initialisation'),
       t('Read once, before the first turn:', 'Lue une fois, avant le premier tour :'),
       ul(init),
       t('Input for One Game Turn', 'Entrée pour un tour de jeu'),
       ul(turn),
       ul(details),
       t('Output for One Game Turn', 'Sortie pour un tour de jeu'),
       outputs,
       ul(cmd_lines) if L >= 2 else '',
       ul(out_notes),
       t('Errors:', 'Erreurs :'),
       ul(errors),
       t('Constraints', 'Contraintes'),
       ul([t('Response time: %s ms for the first turn, %s ms for each following turn.'
             % (c(1000), c(50)),
             'Temps de réponse : %s ms pour le premier tour, %s ms pour les suivants.' % (c(1000), c(50))),
           t('%s turns, %s players (2 teams of 2).' % (c(100), c(4)),
             '%s tours, %s joueurs (2 équipes de 2).' % (c(100), c(4)))]))


def statement():
    return '''<div class="statement-body">
%s
%s
%s
%s
%s
%s
</div>
''' % (league_alert(), goal(), roles_section(), rules_section(), victory(), technical())


def welcome():
    if L == 2:
        return '''<div style="text-align: center">
  <h2>%s</h2>
  %s<br>
  %s<br>
  <div class="small"><img src="wall.png" style="width:60px;max-width:100%%"> <img src="tp.png" style="width:60px;max-width:100%%"></div>
  <div class="small">%s</div>
</div>
''' % (t('Welcome to league 2!', 'Bienvenue en ligue 2 !'),
       t('<b>Attackers</b> now have <b>BOMB</b> (rolling bombs that paint a T-shaped cone and stun) and <b>SWAP</b> '
         '(swap places with your painter).',
         'Les <b>attaquants</b> disposent maintenant de <b>BOMB</b> (bombes roulantes qui peignent un cône en T et '
         'étourdissent) et de <b>SWAP</b> (échanger sa place avec votre peintre).'),
       t('Maps come in <b>6 styles</b>, are bigger, and <b>portals</b> may teleport your robots!',
         'Les cartes existent en <b>6 styles</b>, sont plus grandes, et des <b>portails</b> peuvent téléporter vos '
         'robots !'),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour les détails.'))
    return '''<div style="text-align: center">
  <h2>%s</h2>
  %s<br>
  <div class="small">%s</div>
</div>
''' % (t('Welcome to league 3!', 'Bienvenue en ligue 3 !'),
       t('Every player now commands <b>2 robots</b>: 8 robots on even bigger maps. Spread them out!',
         'Chaque joueur commande maintenant <b>2 robots</b> : 8 robots sur des cartes encore plus grandes. '
         'Répartissez-les !'),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour les détails.'))


# ---------------------------------------------------------------- stubs

def stub_text(width, level):
    out_painter = 'WAIT | MOVE UP|DOWN|LEFT|RIGHT | MOVE x y'
    out_attacker = out_painter + ' | DASH UP|DOWN|LEFT|RIGHT'
    if level >= 2:
        out_painter += ' | DASH UP|DOWN|LEFT|RIGHT'
        out_attacker = out_painter
    if level >= 2:
        out_attacker += ' | BOMB UP|DOWN|LEFT|RIGHT [fuse] | SWAP'
    zero = ' (always 0 in this league)' if level == 1 else ''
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
Paint more squares than the enemy team in 100 turns! Each team has a PAINTER (paints by walking) and an ATTACKER (tackles%s).

INPUT
myId: your player id (0 to 3), your team is myId %% 2 and your ally is player myId xor 2
myRole: 0 if you are a PAINTER (players 0 and 1), 1 if you are an ATTACKER (players 2 and 3)
width: number of columns of the map
height: number of rows of the map
robotsPerPlayer: number of robots each player controls
portalCount: number of portals%s
portalX: x of a portal
portalY: y of a portal
linkedX: x of the portal it leads to
linkedY: y of the portal it leads to
turn: turn number (1 to 100)
myTeamScore: number of squares painted by your team
opponentTeamScore: number of squares painted by the enemy team
row: one row of the map, from y=0: '#' wall, '.' neutral, '0' painted by your team, '1' painted by the enemy team
robotCount: number of robots on the map
robotId: id of the robot
owner: 0 you, 1 your ally, 2 the enemy with your role, 3 the other enemy
robotX: x of the robot (0 is the left column)
robotY: y of the robot (0 is the top row)
stun: number of turns the robot still ignores its commands
bombCooldown: ATTACKER only, turns before the robot can launch a bomb (0 = ready)
dashCooldown: turns before the robot can dash (0 = ready; a PAINTER can only dash from league 2)
swapCooldown: ATTACKER only, turns before the robot can swap (0 = ready)
bombCount: number of bombs rolling on the map%s
bombId: id of the bomb
bombOwner: same as owner
bombX: x of the bomb
bombY: y of the bomb
bombDirection: U, D, L or R
fuse: number of squares the bomb can still roll before exploding, -1 if it has no fuse or belongs to the other team

OUTPUT
One line per robot you own, in increasing id. PAINTER: %s. ATTACKER: %s. Text after the command is displayed.
''' % (width, ', dashes' if level == 1 else ', dashes, bombs' , zero, zero, out_painter, out_attacker)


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


for L in LEAGUES:
    d = os.path.join(ROOT, 'config', 'level%d' % L)
    for lang in ('en', 'fr'):
        write(os.path.join(d, 'statement_%s.html' % lang), statement())
        if L >= 2:
            write(os.path.join(d, 'welcome_%s.html' % lang), welcome())
    write(os.path.join(d, 'stub.txt'), stub_text(WIDTHS[L][1], L))
write(os.path.join(ROOT, 'config', 'stub.txt'), stub_text(WIDTHS[3][1], 3))

# purge assets no longer produced
if os.path.isdir(ASSETS_DIR):
    for fn in os.listdir(ASSETS_DIR):
        if fn.endswith('.png') and fn not in _written:
            os.remove(os.path.join(ASSETS_DIR, fn))
