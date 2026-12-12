#!/usr/bin/env python3
"""Generates config/levelN/{statement,welcome}_{en,fr}.html and the stubs for Painted (2 vs 2).

Source of truth for the rules: docs/DESIGN.md. Usage: python3 tools/statements/gen.py .
"""
import sys
import os

ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'

LEAGUES = (1, 2, 3)
ROBOTS = {1: 1, 2: 1, 3: 2}                       # robots per player
WIDTHS = {1: (11, 13), 2: (11, 13), 3: (15, 19)}  # odd widths
HEIGHTS = {1: (7, 9), 2: (7, 9), 3: (11, 13)}
MAX_BOMBS = {2: 8, 3: 16}
H3 = '<h3 style="font-size: 16px; font-weight: 700; padding-top: 20px; color: #838891; padding-bottom: 15px;">%s</h3>'

lang = 'en'
L = 1


def t(en, fr):
    return en if lang == 'en' else fr


def c(v):
    return '<const>%s</const>' % v


def new(intro, html):
    """Highlights rules that are new in this league."""
    if L == intro and L > 1:
        return '<div class="statement-new-league-rule">\n%s\n</div>' % html
    return html


def ul(items):
    return '<ul>\n%s\n</ul>' % '\n'.join('<li>%s</li>' % i for i in items)


# ---------------------------------------------------------------- grids

BLUE = '#3a7bd5'
ORANGE = '#f0892a'
NEUTRAL = '#e9e9e9'
WALL = '#3d3d3d'

CELLS = {
    '.': (NEUTRAL, ''),
    '#': (WALL, ''),
    'b': (BLUE, ''),
    'o': (ORANGE, ''),
    'B': (BLUE, '&#9679;'),
    'O': (ORANGE, '&#9679;'),
    'K': (NEUTRAL, '&#9679;'),   # rolling bomb
    'X': (BLUE, '&#10033;'),     # impact square of an explosion
}


def grid(rows):
    out = ['<table style="border-collapse: collapse; display: inline-table; margin: 6px 10px; vertical-align: middle;">']
    for row in rows:
        out.append('<tr>')
        for ch in row:
            bg, txt = CELLS[ch]
            color = '#222' if ch in '.K' else '#fff'
            out.append('<td style="width: 18px; height: 18px; padding: 0; border: 1px solid #777; background: %s; '
                       'color: %s; text-align: center; font-size: 11px; font-weight: 700; line-height: 18px;">%s</td>'
                       % (bg, color, txt))
        out.append('</tr>')
    out.append('</table>')
    return ''.join(out)


def example(before, after, caption):
    arrow = '<span style="font-size: 22px; vertical-align: middle;">&rarr;</span>'
    return ('<div style="text-align: center; margin: 10px 0;">%s%s%s'
            '<div style="font-size: 13px; font-style: italic; margin-top: 2px;">%s</div></div>'
            % (grid(before), arrow, grid(after), caption))


def legend():
    def sw(ch):
        return grid([ch]).replace('margin: 6px 10px', 'margin: 0 4px')
    return ('<div style="text-align: center; font-size: 13px;">%s %s &nbsp; %s %s &nbsp; %s %s &nbsp; %s %s &nbsp; '
            '%s %s</div>'
            % (sw('b'), t('your team\'s paint', 'peinture de votre équipe'),
               sw('o'), t('opposing team\'s paint', 'peinture adverse'),
               sw('.'), t('neutral', 'neutre'), sw('#'), t('wall', 'mur'),
               sw('B') + sw('O'), t('robots', 'robots')))


# ---------------------------------------------------------------- sections

def league_alert():
    news = {
        1: t('In this first league each player controls <b>a single robot</b> on a small arena: move, paint, and '
             'paint side by side with your ally (<b>duo paint</b>). Rolling bombs, portals, more map styles and more '
             'robots are waiting in the next leagues.',
             'Dans cette première ligue, chaque joueur contrôle <b>un seul robot</b> dans une petite arène : '
             'déplacez-vous, peignez, et peignez côte à côte avec votre allié (<b>peinture en duo</b>). Bombes '
             'roulantes, portails, plus de styles de carte et plus de robots vous attendent dans les ligues suivantes.'),
        2: t('New in this league: the <action>BOMB</action> command (<b>rolling bombs</b>, explosions, stun, '
             'cooldown, fuse and <b>relay</b>), <b>6 map styles</b> and <b>portals</b>.',
             'Nouveau dans cette ligue : la commande <action>BOMB</action> (<b>bombes roulantes</b>, explosions, '
             'étourdissement, recharge, mèche et <b>relais</b>), <b>6 styles</b> de carte et des '
             '<b>portails</b>.'),
        3: t('New in this league: <b>2 robots</b> per player (8 robots on the map) and even bigger maps.',
             'Nouveau dans cette ligue : <b>2 robots</b> par joueur (8 robots sur la carte) et des cartes encore '
             'plus grandes.'),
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
       t('You and your ally form a <b>team</b> of two painters against another team. Paint more squares than the '
         'opposing team after %s turns!' % c(100),
         'Vous et votre allié formez une <b>équipe</b> de deux peintres face à une autre équipe. Peignez plus de '
         'cases que l\'équipe adverse au bout de %s tours !' % c(100)))


def rules_section():
    k = ROBOTS[L]
    robots_txt = t('Each player controls <b>%s robot%s</b>' % (k, 's' if k > 1 else ''),
                   'Chaque joueur contrôle <b>%s robot%s</b>' % (k, 's' if k > 1 else ''))
    intro = t('The game is played by %s players split in <b>2 teams of 2</b> on a rectangular grid of squares: '
              'players %s and %s form team %s, players %s and %s form team %s. You are player <var>myId</var>, your '
              'ally is player <var>myId</var> xor %s (%s&harr;%s, %s&harr;%s). %s (%s robots on the map). Every turn '
              'each player gives one command per robot and all the commands are carried out '
              '<b>simultaneously</b>.'
              % (c(4), c(0), c(2), c(0), c(1), c(3), c(1), c(2), c(0), c(2), c(1), c(3), robots_txt, c(4 * k)),
              'La partie oppose %s joueurs répartis en <b>2 équipes de 2</b> sur une grille rectangulaire : les '
              'joueurs %s et %s forment l\'équipe %s, les joueurs %s et %s forment l\'équipe %s. Vous êtes le joueur '
              '<var>myId</var>, votre allié est le joueur <var>myId</var> xor %s (%s&harr;%s, %s&harr;%s). %s (%s '
              'robots sur la carte). À chaque tour, chaque joueur donne une commande par robot et toutes les '
              'commandes sont exécutées <b>simultanément</b>.'
              % (c(4), c(0), c(2), c(0), c(1), c(3), c(1), c(2), c(0), c(2), c(1), c(3), robots_txt, c(4 * k)))

    w1, w2 = WIDTHS[L]
    h1, h2 = HEIGHTS[L]
    map_items = [
        t('The map is %s to %s squares wide (always an odd number) and %s to %s squares high. Team %s starts on the '
          'left part of the map, team %s on the right part. The map is <b>symmetric</b> (mirror or half-turn) so the '
          'two teams are treated fairly: the spawn squares of the enemy player number <var>myId</var> xor %s mirror '
          'yours.' % (c(w1), c(w2), c(h1), c(h2), c(0), c(1), c(1)),
          'La carte fait de %s à %s cases de large (toujours un nombre impair) et de %s à %s cases de haut. '
          'L\'équipe %s démarre sur la partie gauche de la carte, l\'équipe %s sur la partie droite. La carte est '
          '<b>symétrique</b> (miroir ou demi-tour) pour que les deux équipes soient traitées équitablement : les '
          'cases de départ du joueur adverse numéro <var>myId</var> xor %s sont le reflet des vôtres.'
          % (c(w1), c(w2), c(h1), c(h2), c(0), c(1), c(1))),
        t('(%s,%s) is the upper-left square. <var>x</var> increases to the right and <var>y</var> increases '
          'downwards.' % (c(0), c(0)),
          '(%s,%s) est la case en haut à gauche. <var>x</var> augmente vers la droite et <var>y</var> augmente vers '
          'le bas.' % (c(0), c(0))),
        t('<b>Walls</b> cannot be crossed by robots nor by bombs. The outside of the map acts like a wall.',
          'Les <b>murs</b> ne peuvent être franchis ni par les robots ni par les bombes. L\'extérieur de la carte '
          'se comporte comme un mur.'),
        t('Every other square is neutral or painted with the colour of one of the players. The squares where the '
          'robots start are already painted.',
          'Toute autre case est neutre ou peinte à la couleur d\'un des joueurs. Les cases de départ des robots '
          'sont déjà peintes.'),
        t('Two robots can never stand on the same square.', 'Deux robots ne peuvent jamais occuper la même case.'),
    ]
    if L == 1:
        map_items.append(t('League 1 is played on a small open <b>Arena</b>.',
                           'La ligue 1 se joue sur une petite <b>Arène</b> ouverte.'))
    else:
        map_items.append(new(2, t('The map style varies: <b>Arena</b>, <b>Maze</b>, <b>Caves</b>, <b>Rooms</b>, '
                                  '<b>Lanes</b> or <b>Islands</b>. There is always at least one long straight '
                                  'corridor to roll bombs along.',
                                  'Le style de carte varie : <b>Arène</b>, <b>Labyrinthe</b>, <b>Grottes</b>, '
                                  '<b>Salles</b>, <b>Couloirs</b> ou <b>Îlots</b>. Il y a toujours au moins un long '
                                  'couloir droit pour faire rouler des bombes.')))
        map_items.append(new(2, t('<b>Portals</b> (on about half of the maps): a robot that steps on a portal '
                                  'square is instantly transported to the linked portal square (the map lists '
                                  'them as pairs of coordinates); it does not jump again on arrival. If another '
                                  'robot stands on the exit, or another robot is transported to the same exit '
                                  'this turn, the robot stays on the entrance square. Bombs roll over portals '
                                  'without using them.',
                                  'Les <b>portails</b> (sur environ la moitié des cartes) : un robot qui marche sur '
                                  'une case portail est instantanément téléporté sur le portail lié (les paires '
                                  'de coordonnées sont données en entrée) ; il ne saute pas à nouveau en '
                                  'arrivant. Si un autre robot se trouve sur la sortie, ou si un autre robot est '
                                  'téléporté sur la même sortie ce tour-ci, le robot reste sur la case d\'entrée. '
                                  'Les bombes roulent sur les portails sans les utiliser.')))

    cmds = [
        t('<action>WAIT</action>: do nothing.', '<action>WAIT</action> : ne rien faire.'),
        t('<action>MOVE</action> <var>direction</var> with <var>direction</var> = <action>UP</action>, '
          '<action>DOWN</action>, <action>LEFT</action> or <action>RIGHT</action>: move one square.',
          '<action>MOVE</action> <var>direction</var> avec <var>direction</var> = <action>UP</action>, '
          '<action>DOWN</action>, <action>LEFT</action> ou <action>RIGHT</action> : se déplacer d\'une case.'),
        t('<action>MOVE</action> <var>x</var> <var>y</var>: one step along a shortest path to square (<var>x</var>, '
          '<var>y</var>) (walls are obstacles, robots are ignored, portals are used). Nothing happens if the target '
          'is a wall, outside the map, unreachable or the robot\'s own square.',
          '<action>MOVE</action> <var>x</var> <var>y</var> : un pas le long d\'un plus court chemin vers la case '
          '(<var>x</var>, <var>y</var>) (les murs sont des obstacles, les robots sont ignorés, les portails sont '
          'utilisés). Rien ne se passe si la cible est un mur, est hors de la carte, est inaccessible ou est la case du robot.'),
        t('<action>PAINT</action>: paint the square the robot stands on with your colour. Painting takes the '
          '<b>whole turn</b>: a moving robot does not paint.',
          '<action>PAINT</action> : peindre la case du robot à votre couleur. Peindre prend <b>tout le tour</b> : un '
          'robot qui se déplace ne peint pas.'),
    ]
    if L >= 2:
        cmds.append(new(2, t('<action>BOMB</action> <var>direction</var> [<var>fuse</var>]: launch a rolling bomb '
                             '(whole turn, the robot does not move), or relay a bomb of your team (see below). The '
                             'optional <var>fuse</var> (an integer &ge; %s) makes the bomb explode after rolling '
                             '<var>fuse</var> squares.' % c(1),
                             '<action>BOMB</action> <var>direction</var> [<var>mèche</var>] : lancer une bombe '
                             'roulante (tout le tour, le robot ne bouge pas), ou relayer une bombe de votre équipe '
                             '(voir plus bas). La <var>mèche</var> optionnelle (un entier &ge; %s) fait exploser '
                             'la bombe après <var>mèche</var> cases parcourues.' % c(1))))
    commands = ('<h3 style="font-size: 16px; font-weight: 700; padding-top: 20px; color: #838891; padding-bottom: '
                '15px;">%s</h3>\n<p>%s</p>\n%s' % (
                    t('The robots', 'Les robots'),
                    t('Each turn, every robot receives exactly one command:',
                      'À chaque tour, chaque robot reçoit exactement une commande :'),
                    ul(cmds)))
    cmd_notes = ul([
        t('A <action>MOVE</action> towards a wall, or towards a square where a robot stays or wants to go as well, '
          'fails: the robot does not move (see <b>Technical details</b>).',
          'Un <action>MOVE</action> vers un mur, ou vers une case où un robot reste ou veut aussi aller, échoue : le '
          'robot ne bouge pas (voir les <b>Détails techniques</b>).'),
        t('Moving does not paint, painting does not move: the usual rhythm of a robot is move, paint, move, paint...',
          'Se déplacer ne peint pas, peindre ne déplace pas : le rythme habituel d\'un robot est déplacement, '
          'peinture, déplacement, peinture...'),
    ])

    painting = H3 % t('Painting and score', 'Peinture et score') + '\n' + ul([
        t('<action>PAINT</action> gives the square to the robot\'s player, replacing any previous paint, enemy or '
          'allied. Each player has its own colour (allies have close shades).',
          '<action>PAINT</action> donne la case au joueur du robot, en remplaçant toute peinture précédente, '
          'adverse ou alliée. Chaque joueur a sa propre couleur (les alliés ont des teintes proches).'),
        t('If both teams paint the same square during the same turn, the square <b>keeps its previous colour</b>. '
          'If two allies paint it during the same turn, the lowest player number gets it.',
          'Si les deux équipes peignent la même case pendant le même tour, la case <b>garde sa couleur '
          'précédente</b>. Si deux alliés la peignent pendant le même tour, c\'est le joueur au plus petit numéro '
          'qui l\'obtient.'),
        t('The <b>team score</b> is the number of squares painted by the two players of the team. Both players of a '
          'team get the team score.',
          'Le <b>score d\'équipe</b> est le nombre de cases peintes par les deux joueurs de l\'équipe. Les deux '
          'joueurs d\'une équipe obtiennent le score d\'équipe.'),
    ])
    duo = H3 % t('Duo paint', 'Peinture en duo') + '\n' + '<p>%s</p>\n' % t(
        'If two robots of <b>allied players</b> (same team, different players; two robots of the same player do '
        'not count) are orthogonally adjacent and both use <action>PAINT</action> during the same turn, each of '
        'them also paints the square on its far side, so the pair paints a line of %s squares in a single turn. '
        'Walls and squares outside of the map are skipped. A robot next to several partners applies each pair.'
        % c(4),
        'Si deux robots de <b>joueurs alliés</b> (même équipe, joueurs différents ; deux robots du même joueur ne '
        'comptent pas) sont adjacents orthogonalement et utilisent tous les deux <action>PAINT</action> pendant le '
        'même tour, chacun peint aussi la case située de son côté extérieur : la paire peint donc une ligne de %s '
        'cases en un seul tour. Les murs et les cases hors de la carte sont ignorés. Un robot à côté de plusieurs '
        'partenaires applique chaque paire.' % c(4))
    duo += example(['..BB..'], ['.bBBb.'], t('Duo paint: two allies side by side paint %s squares at once.'
                                             % '4', 'Peinture en duo : deux alliés côte à côte peignent 4 cases '
                                                     'd\'un coup.'))

    parts = [intro, H3 % t('The map', 'La carte') + '\n' + ul(map_items), legend(), commands, cmd_notes, painting, duo]
    if L >= 2:
        parts.append(bombs_section())
    parts.append(turn_order())
    return '''<!-- RULES -->
<div class="statement-section statement-rules">
<h1><span class="icon icon-rules">&nbsp;</span> <span>%s</span></h1>
<div>
<div class="statement-rules-content">
%s
</div>
</div>
</div>
''' % (t('Rules', 'Règles'), '\n\n'.join(parts))


def bombs_section():
    items = [
        t('<action>BOMB</action> <var>direction</var> creates a bomb on the robot\'s square that rolls in a straight '
          'line, <b>%s squares per turn</b>. The new bomb stays on its square until the end of the turn (you see it '
          'in your next input) and <b>starts rolling on the next turn</b>. A robot that launches a '
          'bomb then has a <b>cooldown of %s turns</b> (its <var>cooldown</var> reads %s the next turn, down to %s, '
          'and it can launch again when it reads %s). <action>BOMB</action> while on cooldown or stunned is valid and '
          'does nothing.' % (c(2), c(5), c(5), c(1), c(0)),
          '<action>BOMB</action> <var>direction</var> crée sur la case du robot une bombe qui roule en ligne droite, '
          '<b>%s cases par tour</b>. La nouvelle bombe reste sur sa case jusqu\'à la fin du tour (vous la voyez dans '
          'votre entrée suivante) et <b>commence à rouler au tour suivant</b>. Un robot qui lance une bombe a '
          'ensuite une '
          '<b>recharge de %s tours</b> (son <var>cooldown</var> vaut %s au tour suivant, puis diminue jusqu\'à %s, '
          'et il peut relancer quand il vaut %s). <action>BOMB</action> pendant la recharge ou l\'étourdissement est '
          'valide et ne fait rien.' % (c(2), c(5), c(5), c(1), c(0))),
        t('A bomb <b>explodes</b> when it is about to enter a wall (it explodes on the square where it is: a bomb '
          'launched against a wall explodes on its launch square on the next turn, on its launcher if it is still '
          'there), when its <var>fuse</var> reaches %s (a bomb launched '
          'with a fuse of <var>n</var> explodes on the <var>n</var>-th square it enters; the input shows the '
          'remaining fuse, %s if none), or when it enters a square holding a robot (see relay).'
          % (c(0), c(-1)),
          'Une bombe <b>explose</b> quand elle est sur le point d\'entrer dans un mur (elle explose sur la case où '
          'elle se trouve : une bombe lancée contre un mur explose sur sa case de lancer au tour suivant, sur son '
          'lanceur s\'il y est encore), quand sa <var>mèche</var> '
          'arrive à %s (une bombe lancée avec une mèche de <var>n</var> explose sur la <var>n</var>-ième case où '
          'elle entre ; l\'entrée indique la mèche restante, %s s\'il n\'y en a pas), ou quand elle entre sur une '
          'case occupée par un robot (voir le relais).' % (c(0), c(-1))),
        t('The <b>explosion</b> paints, with the colour of the bomb\'s owner, a T-shaped cone of up to %s squares '
          'that points back towards the thrower: the impact square, the square just before it (on the thrower\'s side) and the two squares beside '
          'that one (walls and the outside of the map are skipped). Paint of any colour is replaced.' % c(4),
          'L\'<b>explosion</b> peint, à la couleur du propriétaire de la bombe, un cône en T d\'au plus %s cases '
          'tourné vers le lanceur : la case d\'impact, la case juste avant elle (côté lanceur) et les deux cases à côté de celle-ci '
          '(les murs et l\'extérieur de la carte sont ignorés). Toute peinture, de toute couleur, est remplacée.'
          % c(4)),
    ]
    cone = example(['....#', 'K...#', '....#'], ['..b.#', '..bX#', '..b.#'],
                   t('A bomb rolling to the right explodes against the wall: the impact square (&#10033;) and the '
                     'T behind it are painted.',
                     'Une bombe roulant vers la droite explose contre le mur : la case d\'impact (&#10033;) et le T '
                     'derrière elle sont peints.'))
    items2 = [
        t('<b>Stun</b>: every robot standing on the impact square (enemy, ally or your own!) is stunned: it ignores '
          'its commands during the next %s turns (its <var>stun</var> value tells how many are left). A stunned '
          'robot still has to output a valid command. It keeps blocking its square. The stun starts on the turn after the hit: '
          'a robot hit during a turn still carries out its <action>MOVE</action> or <action>PAINT</action> that turn, '
          'but its <action>BOMB</action> does nothing (it neither launches nor relays).' % c(2),
          '<b>Étourdissement</b> : tout robot sur la case d\'impact (adverse, allié ou le vôtre !) est étourdi : il '
          'ignore ses commandes pendant les %s tours suivants (sa valeur <var>stun</var> indique combien il en '
          'reste). Un robot étourdi doit tout de même envoyer une commande valide. Il continue de bloquer sa '
          'case. L\'étourdissement commence au tour suivant le coup : un robot touché pendant un tour exécute quand '
          'même son <action>MOVE</action> ou son <action>PAINT</action> ce tour-là, mais son <action>BOMB</action> '
          'ne fait rien (il ne lance ni ne relaie).' % c(2)),
        t('<b>Wake-up</b>: at the end of a turn, a stunned robot that is orthogonally next to a robot of its team '
          'that is not stunned recovers one turn faster. A teammate standing beside it can cut the stun to %s turn.'
          % c(1),
          '<b>Réveil</b> : à la fin d\'un tour, un robot étourdi orthogonalement adjacent à un robot de son équipe '
          'non étourdi récupère un tour plus vite. Un coéquipier à côté de lui peut réduire l\'étourdissement à %s tour.'
          % c(1)),
        t('<b>Collisions</b>: bombs that cross each other, enter the same square, or enter the square of a bomb '
          'that stays there (it explodes in place, or it was stopped by a relay), all explode. A robot of the '
          '<b>other team</b> that walks onto a bomb makes it explode there. A bomb resting on the square of a robot '
          'of its owner\'s team (its launcher, its relayer) does not explode.',
          '<b>Collisions</b> : des bombes qui se croisent, entrent sur la même case, ou entrent sur la case d\'une '
          'bombe qui y reste (elle explose sur place, ou elle a été arrêtée par un relais), explosent toutes. Un '
          'robot de l\'<b>autre équipe</b> qui marche sur une bombe la fait exploser sur place. Une bombe posée sur '
          'la case d\'un robot de l\'équipe de son propriétaire (son lanceur, son relayeur) n\'explose pas.'),
        t('<b>Relay</b>: when a bomb of <b>your team</b> (yours or your ally\'s) enters the square of a robot of your '
          'team that outputs <action>BOMB</action> <var>direction</var> [<var>fuse</var>] and is not stunned, the '
          'bomb <b>stops</b> on that square: no explosion, no stun. It now belongs to the relaying robot\'s player '
          'and starts rolling on the next turn in the new direction, with the new fuse (none if omitted). The '
          'relaying robot does not launch a bomb of its own, and its cooldown is untouched (it can relay while on '
          'cooldown). A robot already hit by an explosion earlier in the same turn cannot relay (the bomb '
          'explodes on it), and a robot relays at most once per turn. Relay your ally\'s bomb to turn a corner!',
          '<b>Relais</b> : quand une bombe de <b>votre équipe</b> (la vôtre ou celle de votre allié) entre sur la '
          'case d\'un robot de votre équipe qui envoie <action>BOMB</action> <var>direction</var> '
          '[<var>mèche</var>] et n\'est pas étourdi, la bombe <b>s\'arrête</b> sur cette case : pas d\'explosion, '
          'pas d\'étourdissement. Elle appartient désormais au joueur du robot relayeur et commence à rouler au tour '
          'suivant dans la nouvelle direction, avec la nouvelle mèche (aucune si omise). Le robot relayeur ne lance '
          'pas de bombe à lui et sa recharge n\'est pas touchée (il peut relayer pendant la recharge). Un robot '
          'déjà touché par une explosion plus tôt dans le même tour ne peut pas relayer (la bombe explose sur lui), et un robot relaie au plus une fois par tour. '
          'Relayez la bombe de votre allié pour tourner au coin d\'un couloir !'),
        t('A bomb of the enemy team that enters a robot\'s square always explodes there.',
          'Une bombe de l\'équipe adverse qui entre sur la case d\'un robot explose toujours à cet endroit.'),
    ]
    return H3 % t('Rolling bombs', 'Bombes roulantes') + '\n' + new(2, ul(items) + '\n' + cone + '\n' + ul(items2))


def turn_order():
    steps = [
        t('Players that crashed are removed (see below), then the stunned robots ignore their command.',
          'Les joueurs qui ont planté sont retirés (voir plus bas), puis les robots étourdis ignorent leur '
          'commande.'),
        t('All <action>MOVE</action> are resolved <b>simultaneously</b>%s.' % (', then the portals' if L >= 2 else ''),
          'Tous les <action>MOVE</action> sont résolus <b>simultanément</b>%s.' % (', puis les portails'
                                                                                    if L >= 2 else '')),
        t('The squares painted with <action>PAINT</action>, duo paint included, are collected.',
          'Les cases peintes avec <action>PAINT</action>, peinture en duo comprise, sont collectées.'),
    ]
    if L >= 2:
        steps.append(t('The bombs on the map roll %s squares one by one, are relayed, collide and explode; then the '
                       '<action>BOMB</action> commands not used for a relay launch new bombs. The cones of the '
                       'explosions are collected.' % c(2),
                       'Les bombes sur la carte roulent de %s cases une par une, sont relayées, entrent en collision '
                       'et explosent ; puis les commandes <action>BOMB</action> qui n\'ont pas servi à un relais '
                       'lancent de nouvelles bombes. Les cônes des explosions sont collectés.' % c(2)))
    steps.append(t('All the collected paint is applied at once.', 'Toute la peinture collectée est appliquée '
                                                                  'd\'un coup.'))
    if L >= 2:
        steps.append(t('Cooldowns and stuns are updated (then the wake-ups).',
                       'Les recharges et les étourdissements sont mis à jour (puis les réveils).'))
    return H3 % t('Order of a turn', 'Déroulement d\'un tour') + '\n<ol>\n%s\n</ol>' % '\n'.join(
        '<li>%s</li>' % s for s in steps)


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
</ul>
</div>
</div>
</div>
''' % (t('Victory conditions', 'Conditions de victoire'),
       t('After %s turns, your team owns more painted squares than the opposing team. Equal scores make a draw.'
         % c(100),
         'Au bout de %s tours, votre équipe possède plus de cases peintes que l\'équipe adverse. En cas d\'égalité, '
         'la partie est nulle.' % c(100)),
       t('Lose conditions', 'Conditions de défaite'),
       t('After %s turns, your team owns fewer painted squares than the opposing team.' % c(100),
         'Au bout de %s tours, votre équipe possède moins de cases peintes que l\'équipe adverse.' % c(100)),
       t('Both players of your team crashed (they did not answer in time, or output an invalid command).',
         'Les deux joueurs de votre équipe ont planté (ils n\'ont pas répondu à temps, ou ont envoyé une commande '
         'invalide).'))


def expert():
    items = [
        t('<b>Crash</b>: a player who times out or outputs an invalid command (unknown keyword, missing or invalid '
          'parameter%s) crashes. Its robots are <b>removed from the board</b> (they are no longer obstacles), but its '
          'paint stays and still counts for its team%s. The game goes on with the other players. It stops '
          'early only when both players of a team have crashed: that team gets the score %s and the other team its '
          'team score.'
          % (', <action>BOMB</action> before league 2' if L < 2 else '',
             ', and its bombs keep rolling' if L >= 2 else '', c(-1)),
          '<b>Plantage</b> : un joueur qui dépasse le temps de réponse ou envoie une commande invalide (mot-clé '
          'inconnu, paramètre manquant ou invalide%s) plante. Ses robots sont <b>retirés de la carte</b> (ils ne '
          'sont plus des obstacles), mais sa peinture reste et compte toujours pour son équipe%s. La partie '
          'continue avec les autres joueurs. Elle ne s\'arrête plus tôt que si les deux joueurs d\'une '
          'équipe ont planté : cette équipe obtient le score %s et l\'autre équipe son score d\'équipe.'
          % (', <action>BOMB</action> avant la ligue 2' if L < 2 else '',
             ', et ses bombes continuent de rouler' if L >= 2 else '', c(-1))),
        t('Commands are case insensitive and extra spaces are tolerated. Any text after the parameters of a command '
          'is a message displayed above the robot (at most %s characters). Example: <action>MOVE 3 4 Let\'s '
          'go</action>' % c(40),
          'Les commandes sont insensibles à la casse et les espaces en trop sont tolérés. Tout texte après les '
          'paramètres d\'une commande est un message affiché au-dessus du robot (au plus %s caractères). Exemple : '
          '<action>MOVE 3 4 On y va</action>' % c(40)),
        t('<b>Movement</b>: a robot cannot move outside of the map nor into a wall. If several robots want the '
          'same square, none of them moves. Two robots cannot swap their squares. A robot cannot enter a square '
          'occupied by a robot that stays (a robot whose move failed becomes an obstacle for the others), but a '
          'train of robots following each other works. Robots that do not move because they are stunned or paint '
          'are obstacles.',
          '<b>Déplacement</b> : un robot ne peut pas sortir de la carte ni entrer dans un mur. Si plusieurs robots '
          'veulent la même case, aucun ne bouge. Deux robots ne peuvent pas échanger leurs cases. Un robot ne peut '
          'pas entrer sur une case occupée par un robot qui reste (un robot dont le déplacement a échoué devient un '
          'obstacle pour les autres), mais un train de robots qui se suivent fonctionne. Les robots qui ne bougent '
          'pas, car étourdis ou en train de peindre, sont des obstacles.'),
        t('<action>MOVE</action> <var>x</var> <var>y</var> moves a single square per turn; the path is computed '
          'again every turn. It ignores robots, so the move may fail.',
          '<action>MOVE</action> <var>x</var> <var>y</var> n\'avance que d\'une case par tour ; le chemin est '
          'recalculé à chaque tour. Il ignore les robots : le déplacement peut donc échouer.'),
        t('Ties between shortest paths of <action>MOVE</action> <var>x</var> <var>y</var> are broken by the order '
          'in which neighbours are explored: <action>LEFT</action>, <action>RIGHT</action>, <action>UP</action>, '
          '<action>DOWN</action> for team 0, and the mirror image of that order for team 1 (the map is symmetric: '
          '<action>RIGHT</action>, <action>LEFT</action>, <action>UP</action>, <action>DOWN</action> if it is '
          'mirrored left/right, <action>RIGHT</action>, <action>LEFT</action>, <action>DOWN</action>, '
          '<action>UP</action> if it is rotated by half a turn).',
          'Les égalités entre plus courts chemins de <action>MOVE</action> <var>x</var> <var>y</var> sont départagées '
          'par l\'ordre d\'exploration des voisins : <action>LEFT</action>, <action>RIGHT</action>, '
          '<action>UP</action>, <action>DOWN</action> pour l\'équipe 0, et l\'image miroir de cet ordre pour '
          'l\'équipe 1 (la carte est symétrique : <action>RIGHT</action>, <action>LEFT</action>, '
          '<action>UP</action>, <action>DOWN</action> si elle est en miroir gauche/droite, <action>RIGHT</action>, '
          '<action>LEFT</action>, <action>DOWN</action>, <action>UP</action> si elle est tournée d\'un demi-tour).'),
    ]
    if L >= 2:
        items += [
            t('<b>Bombs in detail</b>: first, a bomb on the square of a robot of the other team (it walked onto it) '
              'explodes. Then the bombs on the map roll their %s squares in two sub-steps. In each sub-step: bombs '
              'about to enter a wall explode where they are; bombs that cross, enter the same square, or enter the '
              'square of a bomb that stays there explode; the others roll one square; a bomb that entered a robot\'s '
              'square is relayed by it (if the robot is not stunned, was not hit by an explosion this turn and has not already relayed this turn) or explodes there; a bomb whose fuse is spent explodes on its new square. '
              'Last, the <action>BOMB</action> commands that did not relay a bomb launch new bombs (if the cooldown '
              'is %s and the robot was not hit by an explosion this turn). Launched and relayed bombs start rolling on the next turn.' % (c(2), c(0)),
              '<b>Les bombes en détail</b> : d\'abord, une bombe sur la case d\'un robot de l\'autre équipe (il a '
              'marché dessus) explose. Puis les bombes sur la carte parcourent leurs %s cases en deux sous-étapes. À '
              'chaque sous-étape : les bombes sur le point d\'entrer dans un mur explosent là où elles sont ; les '
              'bombes qui se croisent, entrent sur la même case, ou entrent sur la case d\'une bombe qui y reste '
              'explosent ; les autres roulent d\'une case ; une bombe entrée sur la case d\'un robot est relayée par '
              'lui (s\'il n\'est pas étourdi, n\'a pas été touché par une explosion ce tour-ci et n\'a pas déjà relayé ce tour-ci) ou y explose ; une bombe dont la mèche est épuisée explose sur sa nouvelle case. Enfin, les '
              'commandes <action>BOMB</action> qui n\'ont pas relayé de bombe lancent de nouvelles bombes (si la '
              'recharge vaut %s et que le robot n\'a pas été touché par une explosion ce tour-ci). Les bombes lancées et relayées commencent à rouler au tour suivant.'
              % (c(2), c(0))),
            t('A <action>BOMB</action> command is never both a relay and a launch. The fuse is the third word of '
              '<action>BOMB</action> when it starts like a number; it must then be an integer &ge; %s '
              '(<action>BOMB UP 0</action> is invalid). Otherwise that word starts the message.' % c(1),
              'Une commande <action>BOMB</action> n\'est jamais à la fois un relais et un lancer. La mèche est le '
              'troisième mot de <action>BOMB</action> s\'il commence comme un nombre ; c\'est alors un entier '
              '&ge; %s (<action>BOMB UP 0</action> est invalide). Sinon ce mot commence le message.' % c(1)),
            t('Squares claimed by two players of the same team during the same turn go to the lowest player '
              'number; squares claimed by both teams keep their previous colour.',
              'Les cases revendiquées par deux joueurs d\'une même équipe pendant le même tour vont au plus petit '
              'numéro de joueur ; les cases revendiquées par les deux équipes gardent leur couleur précédente.'),
        ]
    items += [
        t('In the viewer, team %s is blue and team %s is orange (allies have close shades). The options menu shows '
          'coordinates and robot ids (<b>DEBUG</b>) and toggles the robot messages (<b>ROBOT MESSAGES</b>). Hover '
          'over a robot%s to see its details.' % (c(0), c(1), ', a portal or a bomb' if L >= 2 else ''),
          'Dans le viewer, l\'équipe %s est bleue et l\'équipe %s est orange (les alliés ont des teintes proches). '
          'Le menu des options affiche les coordonnées et les identifiants des robots (<b>DEBUG</b>) et les '
          'messages des robots (<b>ROBOT MESSAGES</b>). Survolez un robot%s pour voir ses détails.'
          % (c(0), c(1), ', un portail ou une bombe' if L >= 2 else '')),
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


# ---------------------------------------------------------------- protocol (statement and stubs)

def lineno(text):
    return '<span class="statement-lineno">%s</span>' % text


def protocol():
    k = ROBOTS[L]
    w1, w2 = WIDTHS[L]
    init = [
        '%s <var>myId</var>: %s' % (lineno(t('Line 1:', 'Ligne 1 :')),
                                    t('your player id (%s to %s). Your team is <var>myId</var> %% 2 and your ally '
                                      'is player <var>myId</var> xor %s.' % (c(0), c(3), c(2)),
                                      'votre identifiant de joueur (%s à %s). Votre équipe est <var>myId</var> %% 2 '
                                      'et votre allié est le joueur <var>myId</var> xor %s.' % (c(0), c(3), c(2)))),
        '%s <var>width</var> <var>height</var>: %s' % (lineno(t('Line 2:', 'Ligne 2 :')),
                                                        t('the number of columns and rows of the map.',
                                                          'le nombre de colonnes et de lignes de la carte.')),
        '%s <var>robotsPerPlayer</var>: %s' % (lineno(t('Line 3:', 'Ligne 3 :')),
                                               t('the number of robots each player controls (%s in this league).'
                                                 % c(k),
                                                 'le nombre de robots que contrôle chaque joueur (%s dans cette '
                                                 'ligue).' % c(k))),
        '%s <var>portalCount</var>: %s' % (lineno(t('Line 4:', 'Ligne 4 :')),
                                           t('the number of portals%s.' % ('' if L > 1 else ' (always %s in this '
                                                                                            'league)' % c(0)),
                                             'le nombre de portails%s.' % ('' if L > 1 else ' (toujours %s dans '
                                                                                            'cette ligue)' % c(0)))),
        '%s <var>portalX</var> <var>portalY</var> <var>linkedX</var> <var>linkedY</var>: %s' % (
            lineno(t('Next <var>portalCount</var> lines:', 'Les <var>portalCount</var> lignes suivantes :')),
            t('a portal and the portal it leads to (every portal is listed, so each pair appears twice).',
              'un portail et le portail vers lequel il mène (tous les portails sont listés, chaque paire '
              'apparaît donc deux fois).')),
    ]
    rows = ('%s <var>turn</var>: %s' % (lineno(t('Line 1:', 'Ligne 1 :')),
                                        t('the turn number (%s to %s).' % (c(1), c(100)),
                                          'le numéro du tour (%s à %s).' % (c(1), c(100)))))
    turn = [
        rows,
        '%s <var>myTeamScore</var> <var>opponentTeamScore</var>: %s' % (
            lineno(t('Line 2:', 'Ligne 2 :')),
            t('the number of squares painted by your team, and by the opposing team.',
              'le nombre de cases peintes par votre équipe, et par l\'équipe adverse.')),
        None,
        '%s <var>robotCount</var>: %s' % (lineno(t('Next line:', 'Ligne suivante :')),
                                          t('the number of robots on the map (robots of crashed players are '
                                            'removed).', 'le nombre de robots sur la carte (les robots des joueurs '
                                                         'qui ont planté sont retirés).')),
        '%s <var>robotId</var> <var>owner</var> <var>robotX</var> <var>robotY</var> <var>stun</var> <var>cooldown</var>' % (
            lineno(t('Next <var>robotCount</var> lines:', 'Les <var>robotCount</var> lignes suivantes :'))),
        '%s <var>bombCount</var>: %s' % (lineno(t('Next line:', 'Ligne suivante :')),
                                         t('the number of bombs rolling on the map%s.' % (
                                             ' (always %s in this league)' % c(0) if L == 1 else ''),
                                           'le nombre de bombes qui roulent sur la carte%s.' % (
                                               ' (toujours %s dans cette ligue)' % c(0) if L == 1 else ''))),
        '%s <var>bombId</var> <var>bombOwner</var> <var>bombX</var> <var>bombY</var> <var>bombDirection</var> <var>fuse</var>' % (
            lineno(t('Next <var>bombCount</var> lines:', 'Les <var>bombCount</var> lignes suivantes :'))),
    ]
    turn[2] = '%s <var>height</var> %s: %s' % (
        lineno(t('Next', 'Les')), t('lines', 'lignes suivantes'),
        t('each one is a row of <var>width</var> characters, from y=%s: <b>#</b> wall, <b>.</b> neutral square, '
          '<b>0</b> square painted by your team (you or your ally), <b>1</b> square painted by the opposing team.'
          % c(0),
          'chacune est une ligne de <var>width</var> caractères, à partir de y=%s : <b>#</b> mur, <b>.</b> case '
          'neutre, <b>0</b> case peinte par votre équipe (vous ou votre allié), <b>1</b> case peinte par l\'équipe '
          'adverse.' % c(0)))
    details = ul([
        t('<var>owner</var> is <b>relative to you</b>: %s = you, %s = your ally, %s = the enemy whose spawn squares '
          'mirror yours (player <var>myId</var> xor %s), %s = the other enemy. The same goes for <var>bombOwner</var>.'
          % (c(0), c(1), c(2), c(1), c(3)),
          '<var>owner</var> est <b>relatif à vous</b> : %s = vous, %s = votre allié, %s = l\'adversaire dont les '
          'cases de départ sont le reflet des vôtres (joueur <var>myId</var> xor %s), %s = l\'autre adversaire. '
          'Il en va de même pour <var>bombOwner</var>.' % (c(0), c(1), c(2), c(1), c(3))),
        t('<var>robotId</var>: the robots of player <var>p</var> are numbered <var>p</var>&times;'
          '<var>robotsPerPlayer</var> to <var>p</var>&times;<var>robotsPerPlayer</var> + <var>robotsPerPlayer</var> '
          '- 1. <var>robotX</var>, <var>robotY</var>: the position of the robot (%s,%s is the upper-left square).'
          % (c(0), c(0)),
          '<var>robotId</var> : les robots du joueur <var>p</var> sont numérotés de <var>p</var>&times;'
          '<var>robotsPerPlayer</var> à <var>p</var>&times;<var>robotsPerPlayer</var> + <var>robotsPerPlayer</var> '
          '- 1. <var>robotX</var>, <var>robotY</var> : la position du robot (%s,%s est la case en haut à gauche).'
          % (c(0), c(0))),
        t('<var>stun</var>: the number of turns the robot still ignores its commands%s. <var>cooldown</var>: the '
          'number of turns before the robot can launch a bomb again%s.'
          % (' (always %s in this league)' % c(0) if L == 1 else '', ' (always %s in this league)' % c(0)
             if L == 1 else ''),
          '<var>stun</var> : le nombre de tours pendant lesquels le robot ignore encore ses commandes%s. '
          '<var>cooldown</var> : le nombre de tours avant que le robot puisse relancer une bombe%s.'
          % (' (toujours %s dans cette ligue)' % c(0) if L == 1 else '', ' (toujours %s dans cette ligue)' % c(0)
             if L == 1 else '')),
        t('<var>bombId</var>: bombs are numbered in launch order. <var>bombX</var>, <var>bombY</var>: the position of the bomb. <var>bombDirection</var>: <b>U</b>, <b>D</b>, <b>L</b> '
          'or <b>R</b>, the way the bomb rolls. <var>fuse</var>: the squares the bomb can still roll before '
          'exploding, %s if it has no fuse.' % c(-1),
          '<var>bombId</var> : les bombes sont numérotées dans l\'ordre de lancement. <var>bombX</var>, <var>bombY</var> : la position de la bombe. <var>bombDirection</var> : '
          '<b>U</b>, <b>D</b>, <b>L</b> ou <b>R</b>, le sens de roulement de la bombe. <var>fuse</var> : le '
          'nombre de cases que la bombe peut encore parcourir avant d\'exploser, %s si elle n\'a pas de mèche.'
          % c(-1)),
    ])
    out_cmds = ['<action>WAIT</action>', '<action>MOVE</action> <var>direction</var>',
                '<action>MOVE</action> <var>x</var> <var>y</var>', '<action>PAINT</action>']
    if L >= 2:
        out_cmds.append('<action>BOMB</action> <var>direction</var> [<var>fuse</var>]')
    out_txt = t('<var>robotsPerPlayer</var> line%s (%s), one command per robot you own, in increasing robot id '
                'order, among:<br>\n%s<br>\nText after a command is displayed above the robot.'
                % ('' if k == 1 else 's', c(k), ' | '.join(out_cmds)),
                '<var>robotsPerPlayer</var> ligne%s (%s), une commande par robot que vous possédez, dans l\'ordre '
                'croissant des identifiants de robot, parmi :<br>\n%s<br>\nTout texte après une commande est '
                'affiché au-dessus du robot.' % ('' if k == 1 else 's', c(k), ' | '.join(out_cmds)))

    wtxt = '%s &le; <var>width</var> &le; %s (%s)<br>\n%s &le; <var>height</var> &le; %s<br>' % (
        c(w1), c(w2), t('odd', 'impair'), c(HEIGHTS[L][0]), c(HEIGHTS[L][1]))
    constraints = wtxt + '\n'
    constraints += '<var>robotsPerPlayer</var> = %s<br>\n' % c(k)
    constraints += ('<var>portalCount</var> = %s<br>\n' % c(0)) if L == 1 else \
        ('<var>portalCount</var> = %s, %s %s %s<br>\n' % (c(0), c(2), t('or', 'ou'), c(4)))
    constraints += ('<var>bombCount</var> = %s<br>\n' % c(0)) if L == 1 else \
        ('%s &le; <var>bombCount</var><br>\n' % c(0))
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
       t('Initialization input', 'Entrées d\'initialisation'), '<br>\n'.join(init),
       t('Input for one game turn', 'Entrées pour un tour de jeu'), '<br>\n'.join(turn) + '\n' + details,
       t('Output for one game turn', 'Sortie pour un tour de jeu'), out_txt,
       t('Constraints', 'Contraintes'), constraints)


def tips():
    items = [
        t('Painting costs a whole turn: a robot that walks and paints covers one new square every two turns. '
          'Walk straight over neutral or enemy squares and avoid painting squares that are already yours.',
          'Peindre coûte un tour entier : un robot qui marche et peint couvre une nouvelle case tous les deux tours. '
          'Avancez en ligne droite sur des cases neutres ou adverses et évitez de repeindre vos propres cases.'),
        t('Do not chase the same squares as your ally: split the map between you, and leave the squares that your '
          'ally is closer to.',
          'Ne courez pas après les mêmes cases que votre allié : partagez la carte et laissez les cases dont votre '
          'allié est plus proche.'),
        t('Duo paint is worth it when the two far squares are still free: two allies side by side paint %s squares '
          'per turn instead of %s. Both of them have to use <action>PAINT</action> the same turn!' % (c(4), c(2)),
          'La peinture en duo vaut le coup quand les deux cases extérieures sont libres : deux alliés côte à côte '
          'peignent %s cases par tour au lieu de %s. Il faut que les deux utilisent <action>PAINT</action> le même '
          'tour !' % (c(4), c(2))),
    ]
    if L >= 2:
        items += [
            t('A bomb paints %s squares at once and has a long reach: find a long straight corridor and use the '
              'fuse to choose where the cone lands. Aim at enemy paint: it is worth two squares in the difference '
              'of scores.' % c(4),
              'Une bombe peint %s cases d\'un coup et porte loin : trouvez un long couloir droit et utilisez la '
              'mèche pour choisir où atterrit le cône. Visez la peinture adverse : elle compte double dans la '
              'différence de score.' % c(4)),
            t('Do not launch a bomb against a wall right next to you (it explodes on your square on the next turn and '
              'stuns you if you stay), do not walk in front of your own new bomb (it starts rolling on the next turn), '
              'and keep away from the line of a rolling bomb, even an allied one: a bomb that reaches a robot '
              'explodes on it unless it relays.',
              'Ne lancez pas de bombe contre un mur juste à côté de vous (elle explose sur votre case au tour '
              'suivant et vous étourdit si vous y restez), ne marchez pas devant votre nouvelle bombe (elle commence '
              'à rouler au tour suivant) et restez hors de la ligne d\'une bombe qui roule, même alliée : une bombe '
              'qui atteint un robot explose dessus, sauf s\'il la relaie.'),
            t('The cooldown is %s turns: paint while waiting for it to end. A stunned enemy is an easy target, and '
              'cannot dodge.' % c(5),
              'La recharge dure %s tours : peignez en l\'attendant. Un adversaire étourdi est une cible facile, et '
              'ne peut pas esquiver.' % c(5)),
            t('Relay: stand on the path of your ally\'s bomb and send <action>BOMB</action> to send it somewhere '
              'else for free.',
              'Relais : placez-vous sur la trajectoire de la bombe de votre allié et envoyez <action>BOMB</action> '
              'pour l\'envoyer ailleurs gratuitement.'),
        ]
    if L >= 3:
        items.append(new(3, t('With two robots per player, give them roles (for example one robot on each side of '
                              'the map, or a robot that follows your ally to paint in duo) and keep them away from '
                              'each other\'s bombs.',
                              'Avec deux robots par joueur, donnez-leur des rôles (par exemple un robot de chaque '
                              'côté de la carte, ou un robot qui suit votre allié pour peindre en duo) et tenez-les '
                              'à l\'écart des bombes l\'un de l\'autre.')))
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
    return '''<div class="statement-body">
%s
%s
%s

%s
%s
%s
%s
</div>
''' % (league_alert(), goal(), rules_section(), victory(), expert(), protocol(), tips())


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
       t('You can now roll <b>bombs</b> with <b>BOMB</b>: they paint a T-shaped cone, stun the robots they hit and '
         'can be <b>relayed</b> by your ally.',
         'Vous pouvez maintenant faire rouler des <b>bombes</b> avec <b>BOMB</b> : elles peignent un cône en T, '
         'étourdissent les robots touchés et peuvent être <b>relayées</b> par votre allié.'),
       t('The maps keep the same size but come in <b>6 styles</b>, and <b>portals</b> may beam your robots across the map!',
         'Les cartes gardent la même taille mais existent en <b>6 styles</b>, et des <b>portails</b> peuvent téléporter vos robots '
         'd\'un bout à l\'autre de la carte !'),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour les détails.'))
    return '''<div style="text-align: center">
  <h2>%s</h2>
  %s<br>
  %s<br>
  <div class="small">%s</div>
</div>
''' % (t('Welcome to league 3!', 'Bienvenue en ligue 3 !'),
       t('Each player now commands <b>2 robots</b>: 8 painters on the map!',
         'Chaque joueur commande maintenant <b>2 robots</b> : 8 peintres sur la carte !'),
       t('The maps are even bigger. Spread your robots, relay your ally\'s bombs and keep an eye on every lane.',
         'Les cartes sont encore plus grandes. Répartissez vos robots, relayez les bombes de votre allié et '
         'surveillez tous les couloirs.'),
       t('See the updated statement for details.', 'Consultez l\'énoncé mis à jour pour les détails.'))


# ---------------------------------------------------------------- stubs

def stub_text(width, level):
    lines = '''read myId:int
read width:int height:int
read robotsPerPlayer:int
read portalCount:int
loop portalCount read portalX:int portalY:int linkedX:int linkedY:int
gameloop
read turn:int
read myTeamScore:int opponentTeamScore:int
loop height read row:word(%d)
read robotCount:int
loop robotCount read robotId:int owner:int robotX:int robotY:int stun:int cooldown:int
read bombCount:int
loop bombCount read bombId:int bombOwner:int bombX:int bombY:int bombDirection:word(1) fuse:int
loop robotsPerPlayer write WAIT

STATEMENT
Paint more squares than the opposing team in 100 turns! You and your ally against two enemies.

INPUT
myId: your player id (0 to 3), your team is myId %% 2 and your ally is player myId xor 2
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
opponentTeamScore: number of squares painted by the opposing team
row: one row of the map, from y=0: '#' wall, '.' neutral, '0' painted by your team, '1' painted by the opposing team
robotCount: number of robots on the map
robotId: id of the robot
owner: 0 for your robot, 1 for your ally's robot, 2 and 3 for the enemies' robots
robotX: x of the robot (0 is the left column)
robotY: y of the robot (0 is the top row)
stun: number of turns the robot still ignores its commands%s
cooldown: number of turns before the robot can launch a bomb again%s
bombCount: number of bombs rolling on the map%s
bombId: id of the bomb
bombOwner: 0 for your bomb, 1 for your ally's, 2 and 3 for the enemies'
bombX: x of the bomb
bombY: y of the bomb
bombDirection: U, D, L or R
fuse: number of squares the bomb can still roll before exploding, -1 if it has no fuse

OUTPUT
%s (one line per robot you own, increasing id; text after the command is displayed)
''' % (width,
       ' (always 0 in this league)' if level == 1 else '',
       ' (always 0 in this league)' if level == 1 else '',
       ' (always 0 in this league)' if level == 1 else '',
       ' (always 0 in this league)' if level == 1 else '',
       'WAIT | MOVE UP|DOWN|LEFT|RIGHT | MOVE x y | PAINT' + (' | BOMB UP|DOWN|LEFT|RIGHT [fuse]' if level >= 2 else ''))
    return lines


def frtypo(text):
    """French typography on text nodes only: no-break spaces before : ; ! ? and inside guillemets, curly apostrophes."""
    import re
    parts = re.split(r'(<[^>]+>)', text)
    for i in range(0, len(parts), 2):
        x = parts[i]
        x = re.sub(r' ([:;!?\u00bb])', '&nbsp;\\1', x)
        x = re.sub(r'(?<=[\w)]): ', '&nbsp;: ', x)
        x = re.sub(r'^([:;!?])', '&nbsp;\\1', x)
        x = re.sub(r'\u00ab ', '\u00ab&nbsp;', x).replace("'", '\u2019')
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
