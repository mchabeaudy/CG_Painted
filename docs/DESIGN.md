# Painted 2v2 — game design (source of truth)

Four robots, two teams, two roles. In each team the **painter** paints every square it walks on and
the **attacker** never paints: it tackles enemy robots (`DASH`), rolls **bombs** that splash paint
and stun whoever they hit, and swaps places with its painter (`SWAP`). After 100 turns the team with
the most painted squares wins.

Design goals: understandable in 10 seconds from a replay, spectacular replays (dashes, rolling bombs,
explosions), real decisions every turn, team play with two clearly different jobs, fair
(team-symmetric maps, simultaneous moves), a smooth league progression. The roles come from the
design lab (docs/lab, experiment 4): with one painter and one attacker per team both seats matter
(an idle attacker loses ~97% of its games, painters make ~60% of the paint), and the earlier
"everybody paints and bombs" game made bombs dominant and the ally mechanics useless.

## 1. Overview

- Always **4 players**: team 0 = players 0 and 2, team 1 = players 1 and 3.
- **Roles by seat**: players 0 and 1 are **painters**, players 2 and 3 **attackers** (`model/Role`),
  so each team has one of each and player p+1 mirrors player p. Every robot of a player has its role.
- Each player controls 1 or 2 robots on a W×H grid. Squares are walls, neutral or painted by one
  of the 4 players (each player has its own colour; allies have close shades).
- Every turn each player gives one command per robot. Commands are resolved simultaneously.
- **Score** = number of squares painted by the team (both players' squares). Both players of a
  team get the team score. After **100 turns** the team with the higher score wins (equal = draw).
- **Crash** (timeout, invalid command): the player's robots are removed from the board (they are
  no longer obstacles), its paint stays and still counts for its team, its rolling bombs keep
  rolling. The game goes on. It ends early only when **both players of a team** have crashed: that
  team scores -1 (both players), the other team its team score. A team out at the end of turn 100
  also scores -1.

## 2. Leagues

| League | Robots / player | Map | New in this league |
|---|---|---|---|
| 1 | 1 (4 robots) | Arena only, W 11–13, H 7–9, no portals | painters (auto-paint, `MOVE`, `WAIT`), attackers with `DASH` |
| 2 | 1 (4 robots) | all map styles, W 13–15, H 8–10, portals | attackers: `BOMB` (rolling bombs, stun, fuse), `SWAP`; painters: `DASH` (2 squares) |
| 3 | 2 (8 robots) | all map styles, W 17–21, H 12–14, portals | 2 robots per player |

Widths are odd so the map has a central column. Exact values live in `League.java`. The commands
of a league and of a role come from `ActionType` (`isAvailableFor(league, role)`, `isAllowedFor(role)`);
`League.hasBombs()` is derived from it. League 1 already has the whole role split: the painter
paints, the attacker can only hunt the enemy painter with `DASH` (a tackled painter loses its paint
and its next turn). League 2 gives the attacker its paint weapon (bombs) and the painter rescue
(swap) and a short `DASH` of its own (2 squares, no tackle, paints its trail); league 3 doubles the robots.

## 3. Turn resolution

Constants (`Rules`): `MAX_TURNS = 100`, `BOMB_COOLDOWN = 8`, `STUN_DURATION = 3`, `BOMB_SPEED = 2`
(squares per turn), `MIN_FUSE = 1`, `NO_FUSE = -1`, `DASH_COOLDOWN = 2`, `DASH_RANGE = 4`,
`TACKLE_STUN = 1`, `SWAP_COOLDOWN = 6`, `PAINTER_DASH_RANGE = 2`, `PAINTER_DASH_COOLDOWN = 5`. Bomb cooldown 8 and dash cooldown 2 (were 7 and 3) come from
docs/lab/exp6: they make painter hunting competitive with pure territory bombing.

Before the turn is resolved the referee sends its input to every player still in the game, reads
every output, and removes the robots of the players that crashed this turn. If a whole team is
out, the game ends there. Then, in this order (`GameState.playTurn`, one phase class per step):

1. **Stunned robots** (`stun > 0` at the start of the turn) ignore their command for the whole
   turn (`Orders`). A robot tackled or hit during the turn is *knocked out* (see below).
2. **Movement** (simultaneous, `MovementPhase`). Each `MOVE` gives a wanted destination (adjacent
   square).
   - The destination must be inside the board and not a wall, otherwise the robot stays.
   - If several robots want the same square, none of them moves.
   - Two robots cannot swap squares: neither moves.
   - A robot cannot enter a square occupied by a robot that does not leave it (repeat until
     stable: a robot whose move fails becomes an obstacle for the others). Moving in a train
     (A follows B) works.
   - Bombs are not obstacles for robots.
3. **Portals** (`PortalPhase`). A robot that walked into a portal square this turn is transported to
   the linked portal, unless a robot stands there or another robot is transported to the same
   portal (then it stays on the entrance). Arriving through a portal never triggers another jump.
4. **Dashes** (`DashPhase`). Every `DASH dir` with dash cooldown 0 slides its robot up to
   `DASH_RANGE` squares (a **painter**, league 2+: `PAINTER_DASH_RANGE`) in a straight line, one square per sub-step, all dashers at the same time.
   In each sub-step, with the positions at its start: a dasher whose next square is a wall or
   outside the board stops; a dasher whose next square holds a robot stops, and if that robot is
   an enemy it is **tackled**; several dashers entering the same square all stop; the others move
   one square. A dash ignores portals and bombs. Every obeyed dash uses the cooldown (`DASH_COOLDOWN`, painter: `PAINTER_DASH_COOLDOWN`), even if the
   robot could not move. A painter's dash **never tackles**: a robot (enemy or not) is just an obstacle. It is
   simultaneous with the attackers' dashes, so a painter can be tackled by a dash of the same turn: it still
   slides, but being knocked out it paints nothing (see step 7).
5. **Swaps** (`SwapPhase`). Every `SWAP` with swap cooldown 0, from a robot not tackled this turn,
   exchanges the robot's square with a painter robot of its team: in increasing robot id order,
   each attacker robot takes the closest painter robot of its team (Manhattan distance, ties:
   lowest id) not swapped yet this turn. Every obeyed swap uses the cooldown (even with no painter
   left to swap with). Robot ids of the two teams correspond through the map symmetry, so the tie
   rule is team-symmetric.
6. **Bombs** (league 2+, `BombPhase`), in this order:
   1. **Trap.** A bomb whose square holds a robot of the **other team** (it walked, jumped, dashed
      or swapped onto it) explodes there (sub-step 0). A bomb sharing its square with a robot of
      its owner's team (its launcher, or a teammate) does not explode.
   2. **Rolling.** The bombs roll one square per sub-step (sub-steps 1 and 2). In each sub-step:
      1. a bomb whose next square is a wall or outside the board explodes on its current square
         (a portal square is not a wall);
      2. two bombs crossing each other (each entering the other's square) both explode, each on
         its current square;
      3. a bomb entering the square of a bomb exploding in place (1–2), or the same square as
         another bomb, explodes on that square;
      4. the other bombs move one square (the fuse, if any, decreases by 1). A bomb that moves
         onto a portal square is moved at once to the linked portal square, keeping its direction
         (one square moved, fuse −1 once); rules 3, 5 and 6 then apply on the **exit** square, and
         the cone is computed there with the bomb's direction. In rules 2–3 a bomb's "next square"
         is that exit square. A bomb never jumps twice in a sub-step and does not jump back;

      5. a bomb that entered a square holding a robot explodes there (any robot: enemy, ally or
         own);
      6. a moving bomb whose fuse reached 0 explodes on its new square.
   3. **Launch.** Every `BOMB dir [n]` from a robot with bomb cooldown 0 that is not knocked out
      creates a bomb on the robot's square: owner = its player, direction `dir`, fuse `n` (or none).
   - A newly launched bomb stays on its square for the rest of the turn and starts rolling on the
     **next** turn, so players see it in their input before it moves. A bomb launched against a
     wall therefore explodes on its launch square during sub-step 1 of the next turn (stunning the
     launcher if it stayed there).
   - **Bombs and portals.** A bomb teleports only when it *moves onto* a portal square during a
     rolling sub-step: a bomb launched from, or resting on, a portal square (including an exit it
     just arrived on) does not teleport and rolls away normally. Dashes still ignore portals.
   - **Explosion** of a bomb travelling in direction d with impact square p: a T-shaped cone
     pointing back toward the thrower — p, p−d, and the two squares beside p−d (walls and squares
     outside the board skipped) — is claimed with the bomb owner's colour. Every robot on p is hit.
7. **Painters** (`PaintPhase`). Every painter robot claims the square it stands on, and every square it
   slid through during its dash (after moves,
   portals, dashes and swaps), unless it was stunned at the start of the turn or is knocked out.
8. **Painting** (`PaintBatch`). Every claim of steps 6 and 7 is applied at once: a square claimed
   by **both teams** keeps its previous colour; a square claimed by two players of the **same
   team** takes the colour of the lowest player index; otherwise it takes the claimer's colour
   (replacing any paint, enemy or allied).
9. **Timers** (`TimerPhase`). A robot that launched a bomb, dashed or swapped gets the cooldown of
   that action; its other cooldowns (and all cooldowns of the other robots) lose 1, down to 0. A
   robot stunned at the start of the turn gets `stun - 1`. Then robots hit by an explosion get
   `stun = STUN_DURATION` and tackled robots `stun = max(stun, TACKLE_STUN)`.

**Knocked out**: a robot tackled (step 4) or hit by an explosion (step 6) is knocked out for the
rest of the turn: it does not swap, launch or paint. A cooldown c set on turn t reads c on turn t+1
and 0 on turn t+c+1 (bomb every 9 turns, dash every 3, swap every 7). A robot hit by a bomb on turn
t ignores its commands on turns t+1 to t+3, a tackled robot on turn t+1.

**Team play.** The only ally action is `SWAP` (rescue a stunned painter from a bomb path, or move it
to an unpainted area). Painters paint automatically and attackers never do, so there is no paint
command and no duo paint; a bomb explodes on any robot it reaches (no relay, no wake-up).

## 4. Commands

One line per robot owned, in increasing robot id order. Keywords are case insensitive, extra
spaces are tolerated, any text after the parameters is a message displayed above the robot
(40 characters max).

| Command | Who | League | Effect |
|---|---|---|---|
| `WAIT` | all | 1 | nothing |
| `MOVE UP\|DOWN\|LEFT\|RIGHT` | all | 1 | move one square |
| `MOVE x y` | all | 1 | one step along a shortest path to (x,y). Walls are obstacles, robots are ignored, portals are used. If (x,y) is a wall, outside the board, unreachable or the robot's square: no move |
| `DASH UP\|DOWN\|LEFT\|RIGHT` | attackers | 1 | slide up to 4 squares, tackle the enemy robot it stops against (cooldown 2) |
| `BOMB UP\|DOWN\|LEFT\|RIGHT [n]` | attackers | 2 | launch a rolling bomb (whole turn, no move; cooldown 8). Optional fuse n ≥ 1: the bomb explodes after rolling n squares |
| `DASH UP\|DOWN\|LEFT\|RIGHT` | painters | 2 | slide up to 2 squares, paint every square crossed and the arrival square, never tackle (cooldown 5) |
| `SWAP` | attackers | 2 | exchange squares with the closest painter robot of the team (cooldown 6) |

Painters paint automatically: there is no paint command. Ties between shortest paths of `MOVE x y`
are broken by the order in which the neighbours are explored: LEFT, RIGHT, UP, DOWN for team 0,
and the mirror image of that order by the map symmetry for team 1 (RIGHT, LEFT, UP, DOWN on a
left/right mirrored map, RIGHT, LEFT, DOWN, UP on a half-turn map; players can tell the symmetry
from the spawns of player `myId xor 1`). A robot of team 1 thus takes exactly the mirror image of
the path a team 0 robot takes toward the mirrored target (`TeamSymmetryTest` plays mirrored random
commands for both teams and checks that the game stays symmetric).

The fuse is the third word when it starts like a number (a digit, or `+`/`-` followed by a
digit); it must then be an integer ≥ 1 (`BOMB UP 0`, `BOMB UP -2`, `BOMB UP 1.5` are invalid).
Otherwise the third word starts the message (`BOMB UP go` has no fuse).

Invalid commands (unknown keyword, missing/invalid parameter, command not available in the league,
attacker command from a painter: "a PAINTER cannot use BOMB"; `DASH` from a painter in league 1: "not available in this league") crash the player with a clear
message. A command on cooldown, or from a stunned robot, is valid and does nothing.

## 5. Protocol

Ownership is **relative to the reader**. Grid: `0` = your team, `1` = the opposing team. Robots
and bombs: owner `0` = you, `1` = your ally, `2` = the enemy whose spawns mirror yours (player
`myId xor 1`, same role as you), `3` = the other enemy (your ally's role). So owners 0 and 2 have
your role, owners 1 and 3 the other one.

**Initialization input**

```
myId                         0 to 3 (team = myId % 2, ally = myId xor 2)
myRole                       0 painter (players 0 and 1), 1 attacker (players 2 and 3)
width height
robotsPerPlayer
portalCount                  0, 2 or 4
portalCount lines: x y linkedX linkedY
```

**Input for one turn**

```
turn                         1..100
myTeamScore opponentTeamScore
height lines of width chars  '#' wall, '.' neutral, '0' your team's paint, '1' opposing team's paint
robotCount                   robots on the board (crashed players' robots are removed)
robotCount lines: robotId owner x y stun bombCooldown dashCooldown swapCooldown
bombCount
bombCount lines: bombId owner x y direction fuse      direction U/D/L/R, fuse -1 if none or enemy bomb (enemy fuses are hidden)
```

Robot ids: player p owns `p*k .. p*k+k-1` (k = robots per player). Cooldowns are 0 when the action
is ready; a painter's bomb and swap cooldowns are always 0 (its dash cooldown too in league 1). Bomb ids increase in launch order. A bomb launched on the
previous turn is listed on its launcher's square, before it moves.

**Output for one turn:** `robotsPerPlayer` lines.

Time: 1000 ms first turn, 50 ms per turn.

## 6. Maps

Generated by `map/MapGenerator` from the game seed. Every map is **team-symmetric** (mirrored
left/right or rotated 180°) and fully connected. Team 0 spawns on the left part; player 1's
spawns are the mirror images of player 0's and player 3's those of player 2's (allies are not
symmetric to each other: spawns are placed one per horizontal band, alternating between player 0
and player 2). Spawn squares are painted at the start (attackers' too). Map styles (shown in the
viewer and the game summary): Arena, Maze, Caves, Rooms, Lanes, Islands. League 1 only uses Arena.
Portals (league 2+, ~50% of maps): 1 or 2 pairs, each linking a square of team 0's half to its mirror
image. They are placed for rolling bombs (`SpawnPlacer.portalScore`): never on the outer ring, centrality weighs heavily, far from
spawns and from other portals, walking distance to the mirror >= 3w/5, and bomb lines on both sides: for
some direction d, a free run >= 3 behind the entrance (bomb rolled in along d) and >= 3 ahead of the exit
(the bomb keeps d). Score = run lengths + bonus when the exit run ends nearer the centre + corridor
bonus (2 opposite free neighbours) + centrality; one of the 4 best squares is drawn from the seeded
Random. With no such square the pair is not placed (maps then have fewer portals).

Sizes (odd width, `League.java`), from the lab (exp4: with one painting robot per team, maps of
13–15 × 8–10 and 17–21 × 12–14 give 70–80% coverage at turn 100 with strong bots; league 1 keeps
the small arenas). Width 9 does not leave room for the bomb lanes and the spawn spread, so 11 is
the smallest width. Spawns of a team must span at least height / 3 rows (`SpawnPlacer` rejects the
draft otherwise).

Bomb lanes (`map/Lanes`): bombs roll straight, so every map must contain a straight run of free
squares at least half the board wide (min 6) and at least 2 runs of 5+ squares; drafts without are
rejected. On 40% of the drafts one very long lane is carved on purpose (a free row or column
across the whole board, minus at most one square on each end, stopping on a wall or the edge),
before the usual connectivity and dead-end repairs. The generator tries up to 200 drafts; the
empty-board fallback is never used (tests check 500 seeds per league and the smallest boards of
every style).

## 7. Viewer

1920×1080. Board centred in the frame of the background artwork, one side panel per team, HUD
under the board (team territory bar, turn counter, map style name). Team 0 in blues, team 1 in
oranges (ally shades close). Effects: eased moves, paint splash under the painters, bombs (a new
bomb drops on its launcher's square, wears an arrow for its direction and its fuse, and rolls
square by square from the next turn), explosion rings and shake, stun stars, portal swirl, bump
when blocked, crashed robots disintegrating (pixels and a big "BUG" text, the player's card greyed
out). A robot stunned at the start of the turn shows neither its ignored message nor its ignored
action. Roles are readable at a glance: each role has its own robot sprite, tinted in the player's
colour (painter: round body with a paint roller, on a round disc; attacker: armoured body with a bomb
launcher, on a spiked ring), and each player card in the side panel shows the role and
its actions (cooldowns). Dashes (slide, tackle hit effect, stun), swaps (the two robots trade
squares) and painter paint are animated in turn order. Continuous motion stays fluid across turns:
a robot that only walks keeps walking until the end of the frame (constant speed when it keeps its
direction, short acceleration otherwise), and a bomb already rolling travels at constant speed
without pausing between its two sub-steps (it has arrived when it explodes); the phases are
only the moments of the events. Options: DEBUG (coordinates, ids), ROBOT
MESSAGES. Tooltips on robots (role, cooldowns), bombs, portals.

The model exposes for the viewer (`TurnResult`, events in `model/event`): crashes (player, removed
robots and their last squares), robots stunned at the start of the turn, moves, portal jumps,
dashes (`DashEvent`: robot, from, to, direction, tackled robot or -1; `getTackledRobotIds()`),
swaps (`SwapEvent`: attacker, painter, their squares before the swap), bomb launches (the bomb
appears on the launcher's square and does not move that turn), bomb moves per sub-step (a move through a portal also carries its entry square), explosions
(sub-step 0 = trap, 1 or 2; cause WALL/ROBOT/BOMB/FUSE, impact, cone, painted squares, stunned
robots), painter claims (`PaintEvent`: robot, square, whether it changed colour) and the square
colour changes.

## 8. Code map

| Where | What |
|---|---|
| `Referee` | CodinGame entry point: protocol loop, crashes, game summary, end screen, scores |
| `League` | per-league settings (map spec, robots per player, bombs) |
| `GameSetup` | initial `GameState` from a generated map, input lines of the protocol |
| `Player` | engine player, its role, parses its output lines into `Action`s |
| `action/Action`, `ActionType`, `ActionParser`, `InvalidAction` | parsed command model (keyword, direction / target, fuse, message), keyword availability per league and role, parsing (`ActionParser.parse(line, league, role)`) and error messages |
| `model/Rules`, `model/Role` | rule constants and team helpers (`team`, `relativeOwner`...); role of a seat |
| `model/GameState` | board, robots, portals, bombs; `playTurn` is the pipeline of section 3 |
| `model/Orders` | step 1: which robots obey their command this turn |
| `model/MovementPhase`, `PathFinder` | step 2: simultaneous moves, shortest path for `MOVE x y` |
| `model/PortalPhase` | step 3 |
| `model/DashPhase` | step 4: dashes and tackles |
| `model/SwapPhase` | step 5 |
| `model/BombPhase` | step 6: trap (sub-step 0), rolling sub-steps 1–2 (moves, fuse), launches, cones |
| `model/BombRoll` | step 6, one rolling sub-step: which bombs collide before moving (rules 1–3) (a bomb entering a portal is checked at the exit square), as `Impact`s |
| `model/PaintPhase` | step 7: painter claims |
| `model/PaintBatch` | step 8: simultaneous painting and conflicts |
| `model/TimerPhase` | step 9: cooldowns and stuns |
| `model/TurnResult`, `model/event/*` | what happened during a turn, for the viewer and the summary |
| `model/Board`, `Cell`, `Robot`, `Bomb`, `Portal`, `Point`, `Direction` | state and value types |
| `map/*` | map generation (section 6) |
| `view/*` | viewer (section 7) |
| `tools/bosses` | `Boss.template.java` → `config/levelN/Boss.java` (`gen_bosses.py`). One engine, three levels, each boss plays both roles: boss1 (greedy painter, DASH attacker that reacts only within 3 squares), boss2 (+ 4-turn lookahead painter, BOMB with fuse, SWAP, bomb dodging), boss3 (6-turn lookahead, painters split the board, attackers split bombing / hunting). Seat-neutral: team 1 maps grid, robots, bombs, portals and commands through the map symmetry detected at turn 1, and robots / bombs are sorted by relative owner (a boss against itself draws every game). The lab runs them in-process (`Lab rr 3 50 boss1,boss2,boss3`, `lab/BossLabBot`) |
| `tools/statements` | `gen.py` writes every statement, welcome page and stub from one source |
| `src/test/.../lab` | balance lab (`Lab rr / mirror / vs`, team names `A+B` per seat, generated bosses via `BossLabBot`, `RoleBot`, `MinimalLabBot`, `IdleLabBot`, `RandomLabBot`); results of past experiments in docs/lab |

To add a rule: add its constant to `Rules`, put the logic in the phase class of its step (or a new
phase called from `GameState.playTurn`), report what happened through an event in `TurnResult`,
and update this document and `tools/statements/gen.py`. To add a command: add an `ActionType`
(with its first league, whether painters may use it, and its syntax), parse it in `ActionParser`,
and resolve it in a phase.
