#!/usr/bin/env python3
"""Generates config/levelN/statement_{en,fr}.html for Painted 2.0."""
import sys
import os

ROOT = sys.argv[1]

ROBOTS = {1: 1, 2: 2, 3: 2, 4: 3}
SIZES = {1: (11, 13, 7, 9), 2: (17, 23, 11, 15), 3: (17, 23, 11, 15), 4: (21, 27, 13, 17)}
H3 = '<h3 style="font-size: 16px; font-weight: 700; padding-top: 20px; color: #838891; padding-bottom: 15px;">%s</h3>'

lang = 'en'
L = 1


def t(en, fr):
    return en if lang == 'en' else fr


def c(v):
    return '<const>%s</const>' % v


def new(intro, html):
    """Highlights rules that are new in this league."""
    if L == intro:
        return '<div class="statement-new-league-rule">\n%s\n</div>' % html
    return html


# ---------------------------------------------------------------- grids

BLUE = '#3a7bd5'
ORANGE = '#f0892a'
NEUTRAL = '#e9e9e9'
WALL = '#3d3d3d'
CAPTURED = '#8fb8ef'

CELLS = {
    '.': (NEUTRAL, ''),
    '#': (WALL, ''),
    'b': (BLUE, ''),
    'o': (ORANGE, ''),
    'B': (BLUE, '&#9679;'),
    'O': (ORANGE, '&#9679;'),
    'S': (ORANGE, '&#9679;'),  # stunned enemy robot
    '+': (CAPTURED, '+'),
    '*': (NEUTRAL, '&#10033;'),
}


# CodinGame's statement sanitizer drops the CSS `display` property (inline-table, inline-block, flex),
# so tables would stack as blocks. Everything that must sit side by side is laid out in the cells of
# one table row, and tables are centred with `margin: auto`.

LAYOUT = '<table style="border-collapse: collapse; margin: %s;"><tr>%s</tr>%s</table>'
LAYOUT_TD = '<td style="padding: %s; vertical-align: middle; border: none;%s">%s</td>'


def cell(ch):
    bg, txt = CELLS[ch]
    color = '#222' if ch in '.*' else '#fff'
    if ch == 'S':
        txt = '&#9679;&#8902;'
    return ('<td style="width: 18px; height: 18px; padding: 0; border: 1px solid #777; background: %s; '
            'color: %s; text-align: center; font-size: 11px; font-weight: 700; line-height: 18px;">%s</td>'
            % (bg, color, txt))


def grid(rows):
    return ('<table style="border-collapse: collapse; margin: 0;">%s</table>'
            % ''.join('<tr>%s</tr>' % ''.join(cell(ch) for ch in row) for row in rows))


def example(before, after, caption):
    cells = (LAYOUT_TD % ('0', '', grid(before))
             + LAYOUT_TD % ('0 14px', ' font-size: 22px;', '&rarr;')
             + LAYOUT_TD % ('0', '', grid(after)))
    return ('%s<div style="text-align: center; font-size: 13px; font-style: italic; margin: 4px 0 10px;">%s</div>'
            % (LAYOUT % ('10px auto 0', cells, ''), caption))


def legend():
    def sw(*chs):
        return LAYOUT_TD % ('0 4px 0 12px', '', grid([''.join(chs)]))

    def label(text):
        return LAYOUT_TD % ('3px 0', ' font-size: 13px; text-align: left;', text)
    items = [(('b',), t('your paint', 'votre peinture')), (('o',), t('opponent paint', 'peinture adverse')),
             (('.',), t('neutral', 'neutre')), (('#',), t('wall', 'mur')),
             (('B', 'O'), t('robots', 'robots')), (('+',), t('captured', 'capturée'))]
    rows = [''.join(sw(*chs) + label(text) for chs, text in items[i:i + 3]) for i in (0, 3)]
    return LAYOUT % ('6px auto', rows[0], '<tr>%s</tr>' % rows[1])


# ---------------------------------------------------------------- sections

def league_alert():
    if L == 4:
        return ''
    news = {
        1: t('In this first league you control a <b>single robot</b> on a small arena: move, paint and '
             '<b>capture</b>. Mazes, portals, shots and paint bombs are waiting in the next leagues.',
             'Dans cette première ligue, vous contrôlez <b>un seul robot</b> dans une petite arène : déplacez-vous, '
             'peignez et <b>capturez</b>. Labyrinthes, portails, tirs et bombes de peinture vous attendent dans '
             'les ligues suivantes.'),
        2: t('New in this league: <b>2 robots</b> per player, bigger maps with <b>6 map styles</b>, and '
             '<b>portals</b>.',
             'Nouveau dans cette ligue : <b>2 robots</b> par joueur, des cartes plus grandes avec <b>6 styles de '
             'carte</b>, et des <b>portails</b>.'),
        3: t('New in this league: the <action>SHOOT</action> command (stun, cooldown) and <b>paint bombs</b>.',
             'Nouveau dans cette ligue : la commande <action>SHOOT</action> (étourdissement, recharge) et les '
             '<b>bombes de peinture</b>.'),
    }[L]
    return '''<!-- LEAGUE ALERT -->
<div style="color: #7cc576; background-color: rgba(124, 197, 118, .1); padding: 20px; margin-right: 15px; margin-left: 15px; margin-bottom: 10px; text-align: left;">
<p style="text-align: center; font-weight: 700; margin-bottom: 6px;">%s</p>
<span class="statement-league-alert-content">
%s
%s
</span>
</div>
''' % (t('This is a <b>league based</b> game.', 'Ce jeu se déroule en <b>ligues</b>.'),
       t('The first leagues are a tutorial: new rules are unlocked each time you beat a league boss.',
         'Les premières ligues servent de tutoriel : de nouvelles règles se débloquent à chaque boss vaincu.'),
       news)


def goal():
    return '''<!-- GOAL -->
<div class="statement-section statement-goal">
<h1><span class="icon icon-goal">&nbsp;</span> <span>%s</span></h1>
<div class="statement-goal-content">
%s
</div>
</div>
''' % (t('Goal', 'Objectif'),
       t('Own more painted squares than your opponent after %s turns. Your robots paint where they walk, '
         'and <b>closing a loop</b> of paint <b>captures</b> everything inside it at once!' % c(100),
         'Possédez plus de cases peintes que votre adversaire au bout de %s tours. Vos robots peignent là où '
         'ils passent, et <b>fermer une boucle</b> de peinture <b>capture</b> d\'un coup tout ce qu\'elle '
         'entoure !' % c(100)))


def rules_intro():
    k = ROBOTS[L]
    if k == 1:
        robots = t('one robot', 'un robot')
    else:
        robots = t('%s robots' % c(k), '%s robots' % c(k))
    s = t('The game is played by %s players on a rectangular grid of squares. Each player controls %s. '
          'Every turn, each robot paints the square it stands on with its owner\'s colour.' % (c(2), robots),
          'Le jeu se joue à %s joueurs sur une grille rectangulaire de cases. Chaque joueur contrôle %s. '
          'À chaque tour, chaque robot peint la case sur laquelle il se trouve avec la couleur de son '
          'propriétaire.' % (c(2), robots))
    if L == 4:
        s = new(4, t('You now control <b>%s robots</b> on <b>bigger maps</b>.' % c(3),
                     'Vous contrôlez désormais <b>%s robots</b> sur des <b>cartes plus grandes</b>.' % c(3))) + '\n' + s
    return s


def board_section():
    w1, w2, h1, h2 = SIZES[L]
    out = [H3 % t('The map', 'La carte'), '<ul>']
    if L == 1:
        out.append(t('<li>The map is a small arena of %s or %s columns and %s to %s rows, with a few walls.</li>'
                     % (c(11), c(13), c(7), c(9)),
                     '<li>La carte est une petite arène de %s ou %s colonnes et de %s à %s lignes, avec '
                     'quelques murs.</li>' % (c(11), c(13), c(7), c(9))))
    else:
        out.append(t('<li>The map is %s to %s squares wide (always an odd number) and %s to %s squares high.</li>'
                     % (c(w1), c(w2), c(h1), c(h2)),
                     '<li>La carte fait de %s à %s cases de large (toujours un nombre impair) et de %s à %s '
                     'cases de haut.</li>' % (c(w1), c(w2), c(h1), c(h2))))
    out.append(t('<li>(%s,%s) is the upper-left square. <var>x</var> increases to the right and <var>y</var> '
                 'increases downwards.</li>' % (c(0), c(0)),
                 '<li>(%s,%s) est la case en haut à gauche. <var>x</var> augmente vers la droite et <var>y</var> '
                 'vers le bas.</li>' % (c(0), c(0))))
    out.append(t('<li><b>Walls</b> cannot be crossed nor painted. Every other square is <b>neutral</b> or '
                 'painted by a player, and every non-wall square can be reached on foot.</li>',
                 '<li>Les <b>murs</b> ne peuvent être ni traversés ni peints. Toutes les autres cases sont '
                 '<b>neutres</b> ou peintes par un joueur, et chaque case hors mur est accessible à pied.</li>'))
    out.append(t('<li>The map is <b>symmetric</b> (mirrored left/right or rotated by 180&deg;): your robots start '
                 'on one side, the opponent\'s on the symmetric squares. The starting squares are already '
                 'painted.</li>',
                 '<li>La carte est <b>symétrique</b> (miroir gauche/droite ou rotation de 180&deg;) : vos robots '
                 'démarrent d\'un côté, ceux de l\'adversaire sur les cases symétriques. Les cases de départ '
                 'sont déjà peintes.</li>'))
    out.append('</ul>')
    if L >= 2:
        out.append(new(2, '<p>' + t(
            'A new map is generated for every game, in one of <const>6</const> <b>map styles</b> (its name is '
            'shown in the viewer): <b>Arena</b> (open field with pillars), <b>Maze</b> (wide braided maze), '
            '<b>Caves</b> (organic caves), <b>Rooms</b> (rooms linked by doors), <b>Lanes</b> (long lanes, easy '
            'to cut) and <b>Islands</b> (wall islands). Between <const>8</const>% and <const>35</const>% of the '
            'squares are walls.',
            'Une nouvelle carte est générée à chaque partie, dans l\'un des <const>6</const> <b>styles de '
            'carte</b> (son nom est affiché dans le viewer) : <b>Arena</b> (terrain ouvert avec des piliers), '
            '<b>Maze</b> (large labyrinthe à boucles), <b>Caves</b> (grottes organiques), <b>Rooms</b> (salles '
            'reliées par des portes), <b>Lanes</b> (longs couloirs, faciles à couper) et <b>Islands</b> (îlots '
            'de murs). Entre <const>8</const> % et <const>35</const> % des cases sont des murs.') + '</p>'))
        out.append(new(2, '<div style="margin-top: 10px;">' + portals_text()))
    return '\n'.join(out)


def portals_text():
    return t(
        '<b>Portals.</b> About half of the maps have %s or %s pairs of portals. Each portal is linked to '
        'another one, its symmetric image.\n<ul>\n'
        '<li>A robot that <b>walks onto</b> a portal is immediately transported to the linked portal, in the '
        'same turn. It paints the exit square, not the entrance.</li>\n'
        '<li>The jump fails, and the robot stays on the entrance, if a robot stands on the exit after the '
        'movement, or if another robot is transported to the same exit in the same turn.</li>\n'
        '<li>A robot arriving through a portal does not jump again. To use a portal again, step off it and '
        'back on.</li>\n'
        '<li>Portal squares are ordinary squares otherwise: they can be painted, captured and they count in '
        'the score.</li>\n</ul></div>' % (c(1), c(2)),
        '<b>Portails.</b> Environ la moitié des cartes ont %s ou %s paires de portails. Chaque portail est '
        'relié à un autre, son image symétrique.\n<ul>\n'
        '<li>Un robot qui <b>entre</b> sur un portail en marchant est immédiatement transporté sur le portail '
        'relié, dans le même tour. Il peint la case de sortie, pas celle d\'entrée.</li>\n'
        '<li>Le saut échoue, et le robot reste sur l\'entrée, si un robot se trouve sur la sortie après les '
        'déplacements, ou si un autre robot est transporté vers la même sortie au même tour.</li>\n'
        '<li>Un robot qui arrive par un portail ne saute pas à nouveau. Pour réutiliser un portail, sortez-en '
        'puis revenez dessus.</li>\n'
        '<li>À part cela, les portails sont des cases normales : elles se peignent, se capturent et comptent '
        'dans le score.</li>\n</ul></div>' % (c(1), c(2)))


def robots_section():
    k = ROBOTS[L]
    out = [H3 % t('Robots and commands', 'Robots et commandes'), '<ul>']
    if k == 1:
        out.append(t('<li>Player %s owns robot %s, player %s owns robot %s.</li>' % (c(0), c(0), c(1), c(1)),
                     '<li>Le joueur %s possède le robot %s, le joueur %s le robot %s.</li>' % (c(0), c(0), c(1), c(1))))
    else:
        out.append(t('<li>Player %s owns robots %s to %s, player %s owns robots %s to %s.</li>'
                     % (c(0), c(0), c(k - 1), c(1), c(k), c(2 * k - 1)),
                     '<li>Le joueur %s possède les robots %s à %s, le joueur %s les robots %s à %s.</li>'
                     % (c(0), c(0), c(k - 1), c(1), c(k), c(2 * k - 1))))
    out.append(t('<li>A square never holds more than one robot. Robots cannot enter walls nor leave the map.</li>',
                 '<li>Une case ne contient jamais plus d\'un robot. Les robots ne peuvent ni entrer dans un mur ni '
                 'sortir de la carte.</li>'))
    out.append('</ul>')
    if k == 1:
        out.append(t('Every turn, give one command to your robot:', 'À chaque tour, donnez une commande à votre robot :'))
    else:
        out.append(t('Every turn, give one command to each of your robots:',
                     'À chaque tour, donnez une commande à chacun de vos robots :'))
    out.append('<ul>')
    out.append(t('<li><action>WAIT</action>: the robot stays where it is.</li>',
                 '<li><action>WAIT</action> : le robot reste sur place.</li>'))
    out.append(t('<li><action>MOVE</action> <var>direction</var>, with <action>UP</action> (<var>y</var> - 1), '
                 '<action>DOWN</action> (<var>y</var> + 1), <action>LEFT</action> (<var>x</var> - 1) or '
                 '<action>RIGHT</action> (<var>x</var> + 1): the robot moves one square. If that square is a wall '
                 'or outside the map, the robot stays.</li>',
                 '<li><action>MOVE</action> <var>direction</var>, avec <action>UP</action> (<var>y</var> - 1), '
                 '<action>DOWN</action> (<var>y</var> + 1), <action>LEFT</action> (<var>x</var> - 1) ou '
                 '<action>RIGHT</action> (<var>x</var> + 1) : le robot avance d\'une case. Si cette case est un '
                 'mur ou hors de la carte, le robot reste sur place.</li>'))
    portal_part = t(' and portals are used' if L >= 2 else '', ' et les portails sont utilisés' if L >= 2 else '')
    out.append(t('<li><action>MOVE</action> <var>x</var> <var>y</var>: the robot moves <b>one square</b> along a '
                 'shortest path to (<var>x</var>,<var>y</var>). Walls are obstacles, robots are ignored%s. If the '
                 'target is a wall, outside the map, unreachable or the robot\'s own square, the robot stays.</li>'
                 % portal_part,
                 '<li><action>MOVE</action> <var>x</var> <var>y</var> : le robot avance d\'<b>une case</b> le long '
                 'd\'un plus court chemin vers (<var>x</var>,<var>y</var>). Les murs sont des obstacles, les '
                 'robots sont ignorés%s. Si la cible est un mur, hors de la carte, inaccessible ou la case du '
                 'robot, il reste sur place.</li>' % portal_part))
    out.append('</ul>')
    if L >= 3:
        out.append(new(3, t('<ul><li><action>SHOOT</action> <var>direction</var>: the robot shoots paint in that '
                            'direction (see <b>Shots</b> below).</li></ul>',
                            '<ul><li><action>SHOOT</action> <var>direction</var> : le robot tire de la peinture '
                            'dans cette direction (voir <b>Tirs</b> plus bas).</li></ul>')))
    return '\n'.join(out)


def movement_section():
    out = [H3 % t('Simultaneous movement', 'Déplacements simultanés')]
    out.append(t('All robots move <b>at the same time</b>. A robot that cannot move stays on its square (it '
                 'bumps):', 'Tous les robots bougent <b>en même temps</b>. Un robot qui ne peut pas bouger reste '
                 'sur sa case (il cogne) :'))
    out.append('<ul>')
    out.append(t('<li>If several robots want to enter the same square, <b>none</b> of them moves.</li>',
                 '<li>Si plusieurs robots veulent entrer sur la même case, <b>aucun</b> ne bouge.</li>'))
    out.append(t('<li>Two robots cannot swap their squares: neither moves.</li>',
                 '<li>Deux robots ne peuvent pas échanger leurs cases : aucun ne bouge.</li>'))
    out.append(t('<li>A robot cannot enter a square whose robot stays there (because it does not move, or because '
                 'its own move failed). Robots moving in a line, one following the other, all move.</li>',
                 '<li>Un robot ne peut pas entrer sur une case dont le robot reste en place (parce qu\'il ne bouge '
                 'pas, ou parce que son propre déplacement a échoué). Des robots qui se suivent en file avancent '
                 'tous.</li>'))
    out.append('</ul>')
    out.append(t('Example: a robot at (%s,%s) does <action>MOVE RIGHT</action> and a robot at (%s,%s) does '
                 '<action>MOVE LEFT</action>: both want (%s,%s), so both stay.' % (c(2), c(1), c(4), c(1), c(3), c(1)),
                 'Exemple : un robot en (%s,%s) fait <action>MOVE RIGHT</action> et un robot en (%s,%s) fait '
                 '<action>MOVE LEFT</action> : les deux veulent aller en (%s,%s), donc aucun ne bouge.'
                 % (c(2), c(1), c(4), c(1), c(3), c(1))))
    return '\n'.join(out)


def painting_section():
    out = [H3 % t('Painting', 'Peinture')]
    out.append(t('After the movement, every robot paints the square it stands on with its colour, even a square '
                 'painted by the opponent: painting over enemy paint steals the square.',
                 'Après les déplacements, chaque robot peint la case sur laquelle il se trouve avec sa couleur, '
                 'même une case peinte par l\'adversaire : repeindre une case adverse la lui vole.'))
    return '\n'.join(out)


def capture_section():
    out = [H3 % t('Capture', 'Capture')]
    out.append(t('Capture is the heart of the game. <b>Your paint, the walls and the edges of the map are '
                 'borders.</b> When an area is completely surrounded by borders, contains <b>no enemy robot</b> '
                 'and has <b>at most %s squares</b>, it is captured: every square in it, neutral or painted by the '
                 'opponent, takes your colour.' % c(25),
                 'La capture est le cœur du jeu. <b>Votre peinture, les murs et les bords de la carte sont des '
                 'frontières.</b> Quand une zone est entièrement entourée de frontières, ne contient <b>aucun robot '
                 'adverse</b> et fait <b>au plus %s cases</b>, elle est capturée : toutes ses cases, neutres ou '
                 'adverses, prennent votre couleur.' % c(25)))
    out.append(legend())
    out.append(example(
        ['......O.', '.bbbb...', '.b.ob...', '.b..b...', '.bb.B...', '........'],
        ['......O.', '.bbbb...', '.b++b...', '.b++b...', '.bbBb...', '........'],
        t('Your robot does <action>MOVE LEFT</action> and closes the loop: the %s squares inside are captured, '
          'including the orange one. +%s squares this turn!' % (c(4), c(5)),
          'Votre robot fait <action>MOVE LEFT</action> et ferme la boucle : les %s cases intérieures sont '
          'capturées, y compris la case orange. +%s cases ce tour-ci !' % (c(4), c(5)))))
    out.append(example(
        ['........', '.bbbb...', '.bO.b...', '.b..b...', '.bb.B...', '........'],
        ['........', '.bbbb...', '.bO.b...', '.b..b...', '.bbBb...', '........'],
        t('Same move, but an enemy robot is inside: nothing is captured. The outside is not captured either: '
          'it has more than %s squares.' % c(25),
          'Même coup, mais un robot adverse est à l\'intérieur : rien n\'est capturé. L\'extérieur non plus : '
          'il fait plus de %s cases.' % c(25))))
    out.append(example(
        ['...#....', '...#....', 'bB......', '........', '........', '......O.'],
        ['+++#....', '+++#....', 'bbB.....', '........', '........', '......O.'],
        t('Walls and the edges of the map are free borders: a line of %s squares cuts off a corner of %s squares.'
          % (c(3), c(6)),
          'Les murs et les bords de la carte sont des frontières gratuites : une ligne de %s cases coupe un coin '
          'de %s cases.' % (c(3), c(6)))))
    out.append(t('Precisely, after painting: for each player, consider the groups of connected squares '
                 '(up, down, left, right) that are neither walls nor painted by this player. Each group with no '
                 'robot of the opponent and at most %s squares is captured by the player.' % c(25),
                 'Précisément, après la peinture : pour chaque joueur, on considère les groupes de cases connexes '
                 '(haut, bas, gauche, droite) qui ne sont ni des murs ni peintes par ce joueur. Chaque groupe sans '
                 'robot adverse et d\'au plus %s cases est capturé par ce joueur.' % c(25)))
    out.append('<ul>')
    out.append(t('<li>Your own robots inside an area do not prevent you from capturing it.</li>',
                 '<li>Vos propres robots à l\'intérieur d\'une zone ne vous empêchent pas de la capturer.</li>'))
    out.append(t('<li>An area of more than %s squares is never captured: split it into smaller pieces.</li>' % c(25),
                 '<li>Une zone de plus de %s cases n\'est jamais capturée : découpez-la en morceaux plus petits.</li>'
                 % c(25)))
    out.append(t('<li>Both players can capture during the same turn. A square captured by both keeps its '
                 'colour.</li>',
                 '<li>Les deux joueurs peuvent capturer pendant le même tour. Une case capturée par les deux garde '
                 'sa couleur.</li>'))
    out.append(t('<li>The opponent captures your squares the same way: a robot standing in an area protects '
                 'it.</li>',
                 '<li>L\'adversaire capture vos cases de la même façon : un robot présent dans une zone la '
                 'protège.</li>'))
    out.append('</ul>')
    return '\n'.join(out)


def shots_section():
    out = [H3 % t('Shots', 'Tirs')]
    body = []
    body.append(t('<action>SHOOT</action> <var>direction</var> paints with your colour the squares in that '
                  'direction, starting next to the robot, up to %s squares. The shot stops before a wall or the '
                  'edge of the map. If it reaches a square holding a robot, it paints that square and stops there.'
                  % c(4),
                  '<action>SHOOT</action> <var>direction</var> peint avec votre couleur les cases dans cette '
                  'direction, en commençant à côté du robot, jusqu\'à %s cases. Le tir s\'arrête avant un mur ou le '
                  'bord de la carte. S\'il atteint une case occupée par un robot, il peint cette case et s\'arrête.'
                  % c(4)))
    body.append(example(
        ['B.o.O.'], ['Bbbb' + 'S.'],
        t('<action>SHOOT RIGHT</action>: %s squares painted, the enemy robot is hit and stunned. Its own '
          'square stays orange: it repaints it during the painting step.' % c(3),
          '<action>SHOOT RIGHT</action> : %s cases peintes, le robot adverse est touché et étourdi. Sa case '
          'reste orange : il la repeint pendant la peinture.' % c(3))))
    body.append('<ul>')
    body.append(t('<li>Shots are fired <b>after the movement</b>, from the new positions, all at the same time. '
                  'A square painted by both players\' shots in the same turn keeps its colour.</li>',
                  '<li>Les tirs ont lieu <b>après les déplacements</b>, depuis les nouvelles positions, tous en même '
                  'temps. Une case peinte par les tirs des deux joueurs au même tour garde sa couleur.</li>'))
    body.append(t('<li>An <b>enemy</b> robot hit is <b>stunned</b> for %s turns: it ignores its commands during the '
                  '%s next turns (but still paints its square and still protects its area). Hitting a stunned '
                  'robot again sets its stun back to %s. Your own robots are never stunned.</li>' % (c(2), c(2), c(2)),
                  '<li>Un robot <b>adverse</b> touché est <b>étourdi</b> pendant %s tours : il ignore ses commandes '
                  'pendant les %s tours suivants (mais il peint toujours sa case et protège toujours sa zone). '
                  'Toucher à nouveau un robot étourdi remet son étourdissement à %s. Vos propres robots ne sont '
                  'jamais étourdis.</li>' % (c(2), c(2), c(2))))
    body.append(t('<li>After shooting, a robot must <b>recharge</b>: its <var>cooldown</var> is %s on the next turn, '
                  'then decreases by %s each turn. It can shoot again when <var>cooldown</var> is %s, i.e. %s turns '
                  'after its last shot. A <action>SHOOT</action> while the cooldown is not %s, or while stunned, '
                  'does nothing.</li>' % (c(5), c(1), c(0), c(6), c(0)),
                  '<li>Après un tir, le robot doit <b>recharger</b> : sa <var>cooldown</var> vaut %s au tour suivant, '
                  'puis diminue de %s à chaque tour. Il peut tirer à nouveau quand <var>cooldown</var> vaut %s, '
                  'soit %s tours après son dernier tir. Un <action>SHOOT</action> alors que la recharge n\'est pas à '
                  '%s, ou en étant étourdi, ne fait rien.</li>' % (c(5), c(1), c(0), c(6), c(0))))
    body.append(t('<li>A robot that shoots does not move this turn. Shot paint counts for captures in the same '
                  'turn: you can close a loop from a distance!</li>',
                  '<li>Un robot qui tire ne bouge pas ce tour-ci. La peinture du tir compte pour les captures du '
                  'même tour : vous pouvez fermer une boucle à distance !</li>'))
    body.append('</ul>')
    out.append(new(3, '\n'.join(body)))
    return '\n'.join(out)


def bombs_section():
    out = [H3 % t('Paint bombs', 'Bombes de peinture')]
    body = []
    body.append('<p>' + t('Every %s turns (at the end of turns %s, %s, %s...), if at most %s bombs are on the map, a pair '
                  'of paint bombs appears on random symmetric squares without wall, robot, bomb or portal (possibly '
                  'painted squares). They are in the input from the next turn.'
                  % (c(8), c(8), c(16), c(24), c(2)),
                  'Tous les %s tours (à la fin des tours %s, %s, %s...), s\'il y a au plus %s bombes sur la carte, '
                  'une paire de bombes de peinture apparaît sur des cases symétriques au hasard, sans mur, robot, '
                  'bombe ni portail (éventuellement déjà peintes). Elles apparaissent dans les entrées dès le tour '
                  'suivant.' % (c(8), c(8), c(16), c(24), c(2))) + '</p>')
    body.append('<p>' + t('A robot that steps on a bomb picks it up: <b>every non-wall square</b> at a distance of at most '
                  '%s (|dx| + |dy| &le; %s, walls do not block the blast) takes its colour, up to %s squares. '
                  'If both players\' bombs reach a square in the same turn, it keeps its colour.' % (c(2), c(2), c(13)),
                  'Un robot qui marche sur une bombe la ramasse : <b>toutes les cases hors mur</b> à une distance '
                  'd\'au plus %s (|dx| + |dy| &le; %s, les murs n\'arrêtent pas l\'explosion) prennent sa couleur, '
                  'jusqu\'à %s cases. Si les bombes des deux joueurs atteignent une case au même tour, elle garde '
                  'sa couleur.' % (c(2), c(2), c(13))) + '</p>')
    body.append(example(
        ['.......', '...#...', '..B*...', '.......', '.......'],
        ['...+...', '..+#+..', '.+bB++.', '..+++..', '...+...'],
        t('<action>MOVE RIGHT</action> onto the bomb: the blast paints %s squares around it, %s of them new, even '
          'behind the wall.' % (c(12), c(10)),
          '<action>MOVE RIGHT</action> sur la bombe : l\'explosion peint %s cases autour d\'elle, dont %s '
          'nouvelles, même derrière le mur.' % (c(12), c(10)))))
    out.append(new(3, '\n'.join(body)))
    return '\n'.join(out)


def turn_order():
    out = [H3 % t('Order of a turn', 'Déroulement d\'un tour')]
    steps = []
    if L >= 3:
        steps.append(new(3, t('Stunned robots ignore their command.', 'Les robots étourdis ignorent leur commande.')))
    steps.append(t('Movement (simultaneous).', 'Déplacements (simultanés).'))
    if L >= 2:
        steps.append(new(2, t('Portals: robots that walked onto a portal are transported.',
                              'Portails : les robots entrés sur un portail sont transportés.')))
    if L >= 3:
        steps.append(new(3, t('Shots (simultaneous), stunning the enemy robots hit.',
                              'Tirs (simultanés), qui étourdissent les robots adverses touchés.')))
    steps.append(t('Painting: every robot paints its square.', 'Peinture : chaque robot peint sa case.'))
    if L >= 3:
        steps.append(new(3, t('Bombs: robots standing on a bomb make it explode.',
                              'Bombes : les robots sur une bombe la font exploser.')))
    steps.append(t('Capture, for both players at the same time.', 'Capture, pour les deux joueurs en même temps.'))
    if L >= 3:
        steps.append(new(3, t('Bombs appear (every %s turns).' % c(8), 'Apparition des bombes (tous les %s tours).' % c(8))))
        steps.append(new(3, t('Timers: cooldowns and stuns decrease, shooters get <var>cooldown</var> = %s, robots '
                              'hit get <var>stun</var> = %s.' % (c(5), c(2)),
                              'Compteurs : les recharges et étourdissements diminuent, les tireurs reçoivent '
                              '<var>cooldown</var> = %s, les robots touchés <var>stun</var> = %s.' % (c(5), c(2)))))
    out.append('<ol>')
    out.extend('<li>%s</li>' % s for s in steps)
    out.append('</ol>')
    return '\n'.join(out)


def victory():
    return '''<!-- Victory conditions -->
<div class="statement-victory-conditions">
<div class="icon victory">&nbsp;</div>
<div class="blk">
<div class="title">%s</div>
<div class="text">
<ul style="padding-bottom: 0; margin-bottom: 0;">
<li>%s</li>
</ul>
</div>
</div>
</div>

<!-- Lose conditions -->
<div class="statement-lose-conditions">
<div class="icon lose">&nbsp;</div>
<div class="blk">
<div class="title">%s</div>
<div class="text">
<ul style="padding-bottom: 0; margin-bottom: 0;">
<li>%s</li>
<li>%s</li>
<li>%s</li>
</ul>
</div>
</div>
</div>
''' % (t('Victory conditions', 'Conditions de victoire'),
       t('After %s turns, you own more painted squares than your opponent. Equal scores make a draw.' % c(100),
         'Au bout de %s tours, vous possédez plus de cases peintes que votre adversaire. En cas d\'égalité, la '
         'partie est nulle.' % c(100)),
       t('Lose conditions', 'Conditions de défaite'),
       t('Your program does not answer in time, or crashes.', 'Votre programme ne répond pas à temps, ou plante.'),
       t('Your program outputs an invalid command.', 'Votre programme envoie une commande invalide.'),
       t('After %s turns, you own fewer painted squares than your opponent.' % c(100),
         'Au bout de %s tours, vous possédez moins de cases peintes que votre adversaire.' % c(100)))


def expert():
    items = [
        t('Commands are case insensitive and extra spaces are tolerated.',
          'Les commandes sont insensibles à la casse et les espaces en trop sont tolérés.'),
        t('Any text after the parameters of a command is a message displayed above the robot (at most %s '
          'characters). Example: <action>MOVE 3 4 Here I come!</action>' % c(40),
          'Tout texte après les paramètres d\'une commande est un message affiché au-dessus du robot (au plus %s '
          'caractères). Exemple : <action>MOVE 3 4 J\'arrive !</action>' % c(40)),
        t('A command that cannot be carried out (bumping into a wall or a robot, unreachable target%s) is not an '
          'error: the robot simply does nothing.' % (', shooting while recharging' if L >= 3 else ''),
          'Une commande impossible à exécuter (se cogner à un mur ou un robot, cible inaccessible%s) n\'est pas '
          'une erreur : le robot ne fait simplement rien.' % (', tir pendant la recharge' if L >= 3 else '')),
        t('An invalid command (unknown keyword, missing or invalid parameter%s) eliminates you.'
          % (', <action>SHOOT</action> before league 3' if L < 3 else ''),
          'Une commande invalide (mot-clé inconnu, paramètre manquant ou invalide%s) vous élimine.'
          % (', <action>SHOOT</action> avant la ligue 3' if L < 3 else '')),
        t('<action>MOVE</action> <var>x</var> <var>y</var> moves a single square per turn; the path is computed '
          'again every turn. It ignores robots, so it may bump into one.',
          '<action>MOVE</action> <var>x</var> <var>y</var> n\'avance que d\'une case par tour ; le chemin est '
          'recalculé à chaque tour. Il ignore les robots et peut donc se cogner à l\'un d\'eux.'),
    ]
    if L >= 3:
        items.append(t('A stunned robot still needs a valid command, which is ignored.',
                       'Un robot étourdi doit quand même recevoir une commande valide, qui est ignorée.'))
    items += [
        t('The score is the number of squares painted with your colour. If a player is eliminated, the game stops '
          'and that player gets %s.' % c(-1),
          'Le score est le nombre de cases peintes à votre couleur. Si un joueur est éliminé, la partie s\'arrête '
          'et il obtient %s.' % c(-1)),
        t('In the viewer, your colour is blue if you are player %s and orange if you are player %s. The options '
          'menu shows coordinates and robot ids (<b>DEBUG</b>) and toggles the robot messages (<b>ROBOT '
          'MESSAGES</b>). Hover over a robot%s to see its details.' % (c(0), c(1), ', a portal or a bomb' if L >= 3 else
                                                                         (' or a portal' if L == 2 else '')),
          'Dans le viewer, votre couleur est le bleu si vous êtes le joueur %s et l\'orange si vous êtes le joueur '
          '%s. Le menu des options affiche les coordonnées et les identifiants des robots (<b>DEBUG</b>) et les '
          'messages des robots (<b>ROBOT MESSAGES</b>). Survolez un robot%s pour voir ses détails.'
          % (c(0), c(1), ', un portail ou une bombe' if L >= 3 else (' ou un portail' if L == 2 else ''))),
        t('The source code of the game is available on '
          '<a href="https://github.com/mchabeaudy/CG_Painted" target="_blank" rel="nofollow noopener noreferrer">'
          'GitHub</a>.',
          'Le code source du jeu est disponible sur '
          '<a href="https://github.com/mchabeaudy/CG_Painted" target="_blank" rel="nofollow noopener noreferrer">'
          'GitHub</a>.'),
    ]
    return '''<!-- EXPERT RULES -->
<div class="statement-section statement-expertrules">
<h1><span class="icon icon-expertrules">&nbsp;</span> <span>%s</span></h1>
<div class="statement-expert-rules-content">
<ul>
%s
</ul>
</div>
</div>
''' % (t('Technical details', 'Détails techniques'), '\n'.join('<li>%s</li>' % i for i in items))


def lineno(text):
    return '<span class="statement-lineno">%s</span>' % text


def protocol():
    k = ROBOTS[L]
    w1, w2, h1, h2 = SIZES[L]
    zero_l1 = t(' (always %s in this league)' % c(0), ' (toujours %s dans cette ligue)' % c(0))
    init = []
    init.append(lineno(t('Line 1:', 'Ligne 1 :')) + ' ' + t(
        '<var>myId</var>: your player id, %s or %s.' % (c(0), c(1)),
        '<var>myId</var> : votre numéro de joueur, %s ou %s.' % (c(0), c(1))) + '<br>')
    init.append(lineno(t('Line 2:', 'Ligne 2 :')) + ' ' + t(
        '<var>width</var> <var>height</var>: the size of the map.',
        '<var>width</var> <var>height</var> : la taille de la carte.') + '<br>')
    init.append(lineno(t('Line 3:', 'Ligne 3 :')) + ' ' + t(
        '<var>robotsPerPlayer</var>: the number of robots each player controls.',
        '<var>robotsPerPlayer</var> : le nombre de robots de chaque joueur.') + '<br>')
    portal_lines = (lineno(t('Line 4:', 'Ligne 4 :')) + ' ' + t(
        '<var>portalCount</var>: the number of portals%s.' % (zero_l1 if L == 1 else ''),
        '<var>portalCount</var> : le nombre de portails%s.' % (zero_l1 if L == 1 else '')) + '<br>\n'
        + lineno(t('Next <var>portalCount</var> lines:', '<var>portalCount</var> lignes suivantes :')) + ' ' + t(
        '<var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var>: a portal at (<var>portalX</var>,<var>portalY</var>) '
        'leading to the portal at (<var>linkedX</var>,<var>linkedY</var>). Both ends of a pair are listed.',
        '<var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var> : un portail en (<var>portalX</var>,<var>portalY</var>) '
        'menant au portail en (<var>linkedX</var>,<var>linkedY</var>). Les deux extrémités d\'une paire sont '
        'listées.'))
    init.append(new(2, portal_lines))

    turn = []
    turn.append(lineno(t('Line 1:', 'Ligne 1 :')) + ' ' + t(
        '<var>turn</var>: the turn number, from %s to %s.' % (c(1), c(100)),
        '<var>turn</var> : le numéro du tour, de %s à %s.' % (c(1), c(100))) + '<br>')
    turn.append(lineno(t('Line 2:', 'Ligne 2 :')) + ' ' + t(
        '<var>myScore</var> <var>opponentScore</var>: the number of squares painted by you and by your opponent.',
        '<var>myScore</var> <var>opponentScore</var> : le nombre de cases peintes par vous et par votre '
        'adversaire.') + '<br>')
    turn.append(lineno(t('Next <var>height</var> lines:', '<var>height</var> lignes suivantes :')) + ' ' + t(
        'a row of the map, from <var>y</var> = %s, as a string of <var>width</var> characters:' % c(0),
        'une ligne de la carte, à partir de <var>y</var> = %s, sous forme d\'une chaîne de <var>width</var> '
        'caractères :' % c(0)))
    turn.append('<ul>')
    turn.append(t('<li>%s: a wall,</li>' % c('#'), '<li>%s : un mur,</li>' % c('#')))
    turn.append(t('<li>%s: a neutral square,</li>' % c('.'), '<li>%s : une case neutre,</li>' % c('.')))
    turn.append(t('<li>%s: a square painted by <b>you</b>,</li>' % c('0'),
                  '<li>%s : une case peinte par <b>vous</b>,</li>' % c('0')))
    turn.append(t('<li>%s: a square painted by your <b>opponent</b>.</li>' % c('1'),
                  '<li>%s : une case peinte par votre <b>adversaire</b>.</li>' % c('1')))
    turn.append('</ul>')
    turn.append(lineno(t('Next line:', 'Ligne suivante :')) + ' ' + t(
        '<var>robotCount</var>: the number of robots of both players.',
        '<var>robotCount</var> : le nombre de robots des deux joueurs.') + '<br>')
    turn.append(lineno(t('Next <var>robotCount</var> lines:', '<var>robotCount</var> lignes suivantes :')) + ' ' + t(
        '<var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> <var>cooldown</var>, by '
        'increasing id:', '<var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> '
        '<var>cooldown</var>, par identifiant croissant :'))
    turn.append('<ul>')
    turn.append(t('<li><var>owner</var>: %s for your robots, %s for the opponent\'s,</li>' % (c(0), c(1)),
                  '<li><var>owner</var> : %s pour vos robots, %s pour ceux de l\'adversaire,</li>' % (c(0), c(1))))
    turn.append(t('<li>(<var>robotX</var>,<var>robotY</var>): the position of the robot,</li>',
                  '<li>(<var>robotX</var>,<var>robotY</var>) : la position du robot,</li>'))
    stun = t('<var>stun</var>: the number of turns the robot will still ignore its commands, '
             '<var>cooldown</var>: the number of turns before it can shoot again%s.',
             '<var>stun</var> : le nombre de tours pendant lesquels le robot ignorera encore ses commandes, '
             '<var>cooldown</var> : le nombre de tours avant de pouvoir tirer à nouveau%s.')
    stun = stun % (zero_l1 if L < 3 else '')
    turn.append('<li>%s</li>' % stun)
    turn.append('</ul>')
    bombs = (lineno(t('Next line:', 'Ligne suivante :')) + ' ' + t(
        '<var>bombCount</var>: the number of paint bombs on the map%s.' % (zero_l1 if L < 3 else ''),
        '<var>bombCount</var> : le nombre de bombes de peinture sur la carte%s.' % (zero_l1 if L < 3 else ''))
        + '<br>\n' + lineno(t('Next <var>bombCount</var> lines:', '<var>bombCount</var> lignes suivantes :')) + ' '
        + t('<var>bombX</var> <var>bombY</var>: the position of a bomb.', '<var>bombX</var> <var>bombY</var> : la position d\'une '
            'bombe.'))
    turn.append(new(3, bombs))

    k_lines = t('%s line' % c(1) if k == 1 else '%s lines' % c(k), '%s ligne' % c(1) if k == 1 else '%s lignes' % c(k))
    cmds = '<action>WAIT</action>, <action>MOVE</action> <var>direction</var>, <action>MOVE</action> <var>x</var> <var>y</var>'
    if L >= 3:
        cmds += ', ' + '<action>SHOOT</action> <var>direction</var>'
    out_txt = t('%s: one command per robot, in increasing id order: %s. <var>direction</var> is <action>UP</action>, '
                '<action>DOWN</action>, <action>LEFT</action> or <action>RIGHT</action>. You may add a message after '
                'the command.' % (k_lines, cmds),
                '%s : une commande par robot, par identifiant croissant : %s. <var>direction</var> vaut '
                '<action>UP</action>, <action>DOWN</action>, <action>LEFT</action> ou <action>RIGHT</action>. Vous '
                'pouvez ajouter un message après la commande.' % (k_lines, cmds))

    if L == 1:
        wtxt = '<var>width</var> = %s %s %s<br>\n%s &le; <var>height</var> &le; %s<br>' % (
            c(11), t('or', 'ou'), c(13), c(7), c(9))
    else:
        wtxt = '%s &le; <var>width</var> &le; %s %s<br>\n%s &le; <var>height</var> &le; %s<br>' % (
            c(w1), c(w2), t('(odd)', '(impair)'), c(h1), c(h2))
    constraints = wtxt + '\n'
    constraints += '<var>robotsPerPlayer</var> = %s<br>\n' % c(k)
    constraints += ('<var>portalCount</var> = %s<br>\n' % c(0)) if L == 1 else \
        ('<var>portalCount</var> = %s, %s %s %s<br>\n' % (c(0), c(2), t('or', 'ou'), c(4)))
    constraints += ('<var>bombCount</var> = %s<br>\n' % c(0)) if L < 3 else \
        ('%s &le; <var>bombCount</var> &le; %s<br>\n' % (c(0), c(4)))
    constraints += t('Response time for the first turn &le; %s ms<br>\nResponse time per turn &le; %s ms'
                     % (c(1000), c(50)),
                     'Temps de réponse pour le premier tour &le; %s ms<br>\nTemps de réponse par tour &le; %s ms'
                     % (c(1000), c(50)))

    return '''<!-- PROTOCOL -->
<div class="statement-section statement-protocol">
<h1><span class="icon icon-protocol">&nbsp;</span> <span>%s</span></h1>

<!-- Protocol block -->
<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>

<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>

<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>

<div class="blk">
<div class="title">%s</div>
<div class="text">
%s
</div>
</div>
</div>
''' % (t('Game Input', 'Protocole de jeu'),
       t('Initialization input', 'Entrées d\'initialisation'), '\n'.join(init),
       t('Input for one game turn', 'Entrées pour un tour de jeu'),
       t('<b>Ownership is relative to you:</b> %s always means you, %s your opponent.<br>\n' % (c(0), c(1)),
         '<b>La propriété est relative à vous :</b> %s désigne toujours vous, %s votre adversaire.<br>\n' % (c(0), c(1)))
       + '\n'.join(turn),
       t('Output for one game turn', 'Sortie pour un tour de jeu'), out_txt,
       t('Constraints', 'Contraintes'), constraints)


def tips():
    items = [
        t('Painting one square per turn is slow; a capture can win up to %s squares at once. Draw lines and close '
          'loops!' % c(25),
          'Peindre une case par tour, c\'est lent ; une capture peut rapporter jusqu\'à %s cases d\'un coup. '
          'Tracez des lignes et fermez des boucles !' % c(25)),
        t('Walls and edges are free borders: cutting off a corner or a dead end is cheap.',
          'Les murs et les bords sont des frontières gratuites : couper un coin ou un cul-de-sac coûte peu.'),
        t('Keep your loops small (at most %s squares inside), for example %s&times;%s, and close them before the '
          'opponent steps in.' % (c(25), c(5), c(5)),
          'Gardez des boucles petites (au plus %s cases à l\'intérieur), par exemple %s&times;%s, et fermez-les '
          'avant que l\'adversaire n\'y entre.' % (c(25), c(5), c(5))),
        t('Defend: an area holding one of your robots cannot be captured. Stepping into an enemy loop that is '
          'about to close ruins it, and your robot paints its way through their line.',
          'Défendez : une zone qui contient un de vos robots ne peut pas être capturée. Entrer dans une boucle '
          'adverse presque fermée la ruine, et votre robot repeint leur ligne au passage.'),
        t('Simulate: a flood fill on the squares not painted by you finds every area you would capture. Try each '
          'move and keep the best one.',
          'Simulez : un remplissage (flood fill) sur les cases que vous n\'avez pas peintes trouve toutes les zones '
          'que vous captureriez. Testez chaque coup et gardez le meilleur.'),
    ]
    if L >= 2:
        items.append(new(2, t('With %s robots, give them roles: one draws loops while the other guards your '
                              'territory or cuts the opponent\'s corridors. In Lanes and Maze maps, one square can '
                              'cut a corridor. Portals are great shortcuts to the enemy side.' % c(2),
                              'Avec %s robots, donnez-leur des rôles : l\'un trace des boucles pendant que l\'autre '
                              'garde votre territoire ou coupe les couloirs adverses. Sur les cartes Lanes et Maze, '
                              'une seule case suffit à couper un couloir. Les portails sont d\'excellents raccourcis '
                              'vers le camp adverse.' % c(2))))
    if L >= 3:
        items.append(new(3, t('Shoot an enemy robot about to close a loop: stunned for %s turns, it cannot finish '
                              'it. A shot paints %s squares at once and can close your own loop from a distance. '
                              'With a recharge of %s turns, do not waste it!' % (c(2), c(4), c(5)),
                              'Tirez sur un robot adverse sur le point de fermer une boucle : étourdi %s tours, il '
                              'ne peut pas la finir. Un tir peint %s cases d\'un coup et peut fermer votre propre '
                              'boucle à distance. Avec une recharge de %s tours, ne le gaspillez pas !'
                              % (c(2), c(4), c(5)))))
        items.append(new(3, t('Grab the bombs: up to %s squares, through walls, often enough to complete a capture.'
                              % c(13),
                              'Ramassez les bombes : jusqu\'à %s cases, à travers les murs, souvent de quoi terminer '
                              'une capture.' % c(13))))
    if L >= 4:
        items.append(new(4, t('Three robots: try an attacker, a defender and a bomb hunter.',
                              'Trois robots : essayez un attaquant, un défenseur et un chasseur de bombes.')))
    return '''<!-- HINTS -->
<div class="statement-section statement-expertrules">
<h1><span class="icon icon-expertrules">&nbsp;</span> <span>%s</span></h1>
<div class="statement-expert-rules-content">
<ul>
%s
</ul>
</div>
</div>
''' % (t('Starter tips', 'Conseils pour débuter'), '\n'.join('<li>%s</li>' % i for i in items))


def statement():
    rules = [rules_intro(), board_section(), robots_section(), movement_section(), painting_section(),
             capture_section()]
    if L >= 3:
        rules += [shots_section(), bombs_section()]
    rules.append(turn_order())
    return '''<div class="statement-body">
%s
%s
<!-- RULES -->
<div class="statement-section statement-rules">
<h1><span class="icon icon-rules">&nbsp;</span> <span>%s</span></h1>
<div>
<div class="statement-rules-content">
%s

%s
</div>
</div>
</div>

%s
%s
%s
</div>
''' % (league_alert(), goal(), t('Rules', 'Règles'), '\n\n'.join(rules), victory(), expert(), protocol(), tips())


for L in range(1, 5):
    for lang in ('en', 'fr'):
        path = os.path.join(ROOT, 'config', 'level%d' % L, 'statement_%s.html' % lang)
        with open(path, 'w', encoding='utf-8') as f:
            f.write(statement())
        print('wrote', path)
