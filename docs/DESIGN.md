# Painted 2v2 — game design (source of truth)

Four robot painters, two teams. Robots walk on a grid, **paint** the square they stand on (it takes
the whole turn) and roll **bombs** that splash paint and stun whoever they hit. Allies can paint
side by side, relay each other's bombs and wake each other up. After 100 turns the team with the
most painted squares wins.

Design goals: understandable in 10 seconds from a replay, spectacular replays (rolling bombs,
explosions, relays), real decisions every turn (move vs. paint vs. bomb), team play, fair
(team-symmetric maps, simultaneous moves), a smooth league progression.

## 1. Overview

- Always **4 players**: team 0 = players 0 and 2, team 1 = players 1 and 3.
- Each player controls 1 or 2 robots on a W×H grid. Squares are walls, neutral or painted by one
  of the 4 players (each player has its own colour; allies have close shades).
- Every turn each player gives one command per robot. Commands are resolved simultaneously.
- **Score** = number of squares painted by the team (both players' squares). Both players of a
  team get the team score. After **100 turns** the team with the higher score wins (equal =
  draw).
- **Crash** (timeout, invalid command): the player's robots are removed from the board (they are
  no longer obstacles), its paint stays and still counts for its team, its rolling bombs keep
  rolling. The game goes on. It ends early only when **both players of a team** have crashed: that
  team scores -1 (both players), the other team its team score. A team out at the end of turn 100
  also scores -1.

## 2. Leagues

| League | Robots / player | Map | New in this league |
|---|---|---|---|
| 1 | 1 (4 robots) | small arena, W 11–13, H 7–9 | `MOVE`, `PAINT`, `WAIT`, duo paint |
| 2 | 1 (4 robots) | all map styles, W 11–13, H 7–9, portals | `BOMB` (rolling bombs, stun, relay, fuse), wake-up |
| 3 | 2 (8 robots) | all map styles, W 15–19, H 11–13, portals | 2 robots per player |

Widths are odd so the map has a central column. Exact values live in `League.java`. The commands
of a league come from `ActionType` (`isAvailableIn(league)`); `League.hasBombs()` is derived
from it. Wake-up is applied by the engine in every league, but without bombs nobody is ever
stunned, so it only matters from league 2 (where the statements introduce it).

## 3. Turn resolution

Constants (`Rules`): `MAX_TURNS = 100`, `BOMB_COOLDOWN = 7`, `STUN_DURATION = 3`,
`BOMB_SPEED = 2` (squares per turn), `MIN_FUSE = 1`, `NO_FUSE = -1`.

Before the turn is resolved the referee sends its input to every player still in the game, reads
every output, and removes the robots of the players that crashed this turn. If a whole team is
out, the game ends there. Then, in this order (`GameState.playTurn`, one phase class per step):

1. **Stunned robots** (`stun > 0` at the start of the turn) ignore their command for the whole
   turn (`Orders`). A robot hit during the turn still carries out its command: the stun starts on
   the next turn.
2. **Movement** (simultaneous, `MovementPhase`). Each `MOVE` gives a wanted destination (adjacent
   square).
   - The destination must be inside the board and not a wall, otherwise the robot stays.
   - If several robots want the same square, none of them moves.
   - Two robots cannot swap squares: neither moves.
   - A robot cannot enter a square occupied by a robot that does not leave it (repeat until
     stable: a robot whose move fails becomes an obstacle for the others). Moving in a train
     (A follows B) works.
   - Moving does **not** paint. Bombs are not obstacles for robots.
3. **Portals** (`PortalPhase`). A robot that entered a portal square this turn is transported to
   the linked portal, unless a robot stands there or another robot is transported to the same
   portal (then it stays on the entrance). Arriving through a portal never triggers another jump.
4. **Paint claims** (`PaintPhase`). `PAINT` claims the robot's square with its player's colour.
   **Duo paint:** if two robots of **allied players** (same team, different players — not two
   robots of the same player) are orthogonally adjacent and both `PAINT` (neither is stunned),
   each one also claims the square on its far side: for A at p and B at p+d, A claims p−d and B
   claims p+2d (walls and squares outside the board are skipped), extending the pair into a line
   of 4. A robot with several partners applies each pair. Claims are only applied at step 6.
5. **Bombs** (league 2+, `BombPhase`), in this order:
   1. **Trap.** A bomb whose square holds a robot of the **other team** (it walked or jumped onto
      it) explodes there (sub-step 0). A bomb sharing its square with a robot of its owner's team
      (its launcher, its relayer, or a teammate that walked onto it) does not explode.
   2. **Rolling.** The bombs already on the board roll, one square per sub-step (sub-steps 1 and
      2). In each sub-step, every bomb that is not stopped (see relay) is resolved in this order:
      1. a bomb whose next square is a wall or outside the board explodes on its current square;
      2. two bombs crossing each other (each entering the other's square) both explode, each on
         its current square;
      3. a bomb entering the square of a bomb that stays there (exploding in place by 1–2, or
         stopped by a relay), or entering the same square as another bomb, explodes on that
         square; a stopped bomb entered this way explodes too (bomb-bomb collision);
      4. the other bombs move one square (the fuse, if any, decreases by 1);
      5. a bomb that entered a square holding a robot is **relayed** if the robot belongs to the
         bomb owner's **team** (ally or another robot of the owner), obeys `BOMB dir [n]` (not
         stunned), has not relayed yet this turn and was not hit by an explosion earlier in the
         same turn (a robot hit this turn launches nothing and relays nothing): the bomb **stops** on that square for the
         rest of the turn and takes direction `dir`, fuse `n` (none if omitted) and the relayer's
         player as new owner. No explosion, no stun, the relayer's cooldown is untouched (relaying
         works on cooldown). Otherwise the bomb explodes on that square (including on a robot
         already hit by an earlier explosion of the turn);
      6. a moving bomb whose fuse reached 0 (and was not relayed) explodes on its new square.
   3. **Launch.** Every `BOMB dir [n]` command not used by a relay, from a robot that is not
      stunned and has `cooldown == 0`, creates a bomb on the robot's square: owner = its player,
      direction `dir`, fuse `n` (or none). A robot hit by an explosion during this turn (steps 1–2)
      launches nothing. A `BOMB` command is never both a relay and a launch.
   - A newly launched or relayed bomb stays on its square for the rest of the turn and starts
     rolling on the **next** turn, so players see it in their input before it moves. A bomb
     launched against a wall therefore explodes on its launch square during sub-step 1 of the next
     turn (stunning the launcher if it stayed there).
   - Two bombs reaching a relayer during the same sub-step collide (rule 3) and both explode on
     it: no relay, the relayer is hit and launches nothing.
   - A bomb ignores portals (it rolls over them).
   - **Explosion** of a bomb travelling in direction d with impact square p: a T-shaped cone
     pointing back toward the thrower — p, p−d, and the two squares beside p−d (walls and
     squares outside the board skipped) — is claimed with the bomb owner's colour. Every robot
     on p (enemy, ally or own) is hit.
6. **Painting** (`PaintBatch`). Every claim of steps 4 and 5 is applied at once: a square claimed
   by **both teams** keeps its previous colour; a square claimed by two players of the **same
   team** takes the colour of the lowest player index; otherwise it takes the claimer's colour
   (replacing any paint, enemy or allied).
7. **Timers** (`TimerPhase`). A robot that launched a bomb gets `cooldown = BOMB_COOLDOWN`, others
   `cooldown = max(0, cooldown - 1)`. A robot that was stunned at the start of the turn gets
   `stun - 1`. Robots hit this turn get `stun = STUN_DURATION`.
8. **Wake-up** (`TimerPhase`). Every robot still stunned that is orthogonally adjacent to a robot
   of its team that is not stunned (values after step 7, all checked simultaneously) gets
   `stun - 1`.

So after launching on turn t, `cooldown` reads 5 on turn t+1 ... 1 on turn t+5 and 0 on t+6 (can
launch again). A robot hit on turn t ignores its commands on turns t+1 and t+2 (only t+1 if an
active ally stands next to it at the end of turn t).

## 4. Commands

One line per robot owned, in increasing robot id order. Keywords are case insensitive, extra
spaces are tolerated, any text after the parameters is a message displayed above the robot
(40 characters max).

| Command | League | Effect |
|---|---|---|
| `WAIT` | 1 | nothing |
| `MOVE UP\|DOWN\|LEFT\|RIGHT` | 1 | move one square |
| `MOVE x y` | 1 | one step along a shortest path to (x,y). Walls are obstacles, robots are ignored, portals are used. If (x,y) is a wall, outside the board, unreachable or the robot's square: no move |
| `PAINT` | 1 | paint the robot's square (whole turn, no move) |
| `BOMB UP\|DOWN\|LEFT\|RIGHT [n]` | 2 | relay a bomb of the team arriving on the robot this turn, otherwise launch a rolling bomb (whole turn, no move). Optional fuse n ≥ 1: the bomb explodes after rolling n squares |

Ties between shortest paths of `MOVE x y` are broken by the order in which the neighbours are
explored: LEFT, RIGHT, UP, DOWN for team 0, and the mirror image of that order by the map symmetry
for team 1 (RIGHT, LEFT, UP, DOWN on a left/right mirrored map, RIGHT, LEFT, DOWN, UP on a
half-turn map; players can tell the symmetry from the spawns of player `myId xor 1`). A robot of
team 1 thus takes exactly the mirror image of the path a team 0 robot takes toward the mirrored
target: a single absolute order would favour one side (`TeamSymmetryTest` plays mirrored random
commands for both teams and checks that the game stays symmetric).

The fuse is the third word when it starts like a number (a digit, or `+`/`-` followed by a
digit); it must then be an integer ≥ 1 (`BOMB UP 0`, `BOMB UP -2`, `BOMB UP 1.5` are invalid).
Otherwise the third word starts the message (`BOMB UP go` has no fuse).

Invalid commands (unknown keyword, missing/invalid parameter, command not available in the
league) crash the player with a clear message. `BOMB` while on cooldown (and not relaying) or
stunned is valid and does nothing.

## 5. Protocol

Ownership is **relative to the reader**. Grid: `0` = your team, `1` = the opposing team. Robots
and bombs: owner `0` = you, `1` = your ally, `2` = the enemy whose spawns mirror yours (player
`myId xor 1`), `3` = the other enemy.

**Initialization input**

```
myId                         0 to 3 (team = myId % 2, ally = myId xor 2)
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
robotCount lines: robotId owner x y stun cooldown
bombCount
bombCount lines: bombId owner x y direction fuse      direction U/D/L/R, fuse -1 if none
```

Robot ids: player p owns `p*k .. p*k+k-1` (k = robots per player). Bomb ids increase in launch
order. A bomb launched or relayed on the previous turn is listed on its launcher's / relayer's
square with its new direction and fuse, before it moves.

**Output for one turn:** `robotsPerPlayer` lines.

Time: 1000 ms first turn, 50 ms per turn.

## 6. Maps

Generated by `map/MapGenerator` from the game seed. Every map is **team-symmetric** (mirrored
left/right or rotated 180°) and fully connected. Team 0 spawns on the left part; player 1's
spawns are the mirror images of player 0's and player 3's those of player 2's (allies are not
symmetric to each other: spawns are placed one per horizontal band, alternating between player 0
and player 2). Spawn squares are painted at the start. Map styles (shown in the viewer and the
game summary): Arena, Maze, Caves, Rooms, Lanes, Islands. League 1 only uses Arena. Portals
(league 2+, ~50% of maps): 1 or 2 pairs, each linking a square to its mirror image.

Sizes (odd width, `League.java`), tuned so that strong bots cover roughly 70-80% of the squares
by turn 100 (painting costs a whole turn): league 1 11-13 x 7-9, league 2 11-13 x 7-9,
league 3 15-19 x 11-13 (8 robots). Measured final coverage with the boss bots (`BossArena duel`,
boss_n vs boss_n, 50 seeds, bomb cooldown 7, stun 3): 73% / 81% / 91%. Width 9 does not leave room for the bomb lanes and
the spawn spread, so 11 is the smallest width. Spawns of a team must span at least height / 3 rows
(`SpawnPlacer` rejects the draft otherwise).

Bomb lanes (`map/Lanes`): bombs roll straight, so every map must contain a straight run of free
squares at least half the board wide (min 6) and at least 2 runs of 5+ squares; drafts without are
rejected. On 40% of the drafts one very long lane is carved on purpose (a free row or column
across the whole board, minus at most one square on each end, stopping on a wall or the edge),
before the usual connectivity and dead-end repairs. The generator tries up to 80 drafts; the
empty-board fallback is never used (tests check 500 seeds per league and the smallest boards of
every style).

## 7. Viewer

1920×1080. Board centred in the frame of the background artwork, one side panel per team, HUD
under the board (team territory bar, turn counter, map style name). Team 0 in blues, team 1 in
oranges (ally shades close). Effects: eased moves, paint splash, bombs (a new bomb drops on its
launcher's square, wears an arrow for its direction and its fuse, and rolls square by square from the
next turn; a relayed bomb stops on the relayer with its new colour and arrow), explosion rings and shake, stun stars, portal swirl, bump when blocked,
crashed robots disintegrating (pixels and a big "BUG" text, the player's card greyed out). A robot
stunned at the start of the turn shows neither its ignored message nor its ignored action. Options: DEBUG (coordinates, ids), ROBOT MESSAGES. Tooltips on
robots, bombs, portals.

The model exposes for the viewer (`TurnResult`, events in `model/event`): crashes (player, removed
robots and their last squares), stunned robots, moves, portal jumps, paint claims (`PaintEvent`,
duo squares flagged with the partner), bomb launches (the bomb appears on the launcher's square and
does not move that turn), bomb moves per sub-step, relays (sub-step, new owner, direction, fuse;
the bomb stops there), explosions (sub-step 0 = trap, 1 or 2; cause WALL/ROBOT/BOMB/FUSE, impact,
cone, painted squares, stunned robots), wake-ups and the square colour changes.

## 8. Code map

| Where | What |
|---|---|
| `Referee` | CodinGame entry point: protocol loop, crashes, game summary, end screen, scores |
| `League` | per-league settings (map spec, robots per player, bombs) |
| `GameSetup` | initial `GameState` from a generated map, input lines of the protocol |
| `Player` | engine player, parses its output lines into `Action`s |
| `action/Action`, `ActionType`, `ActionParser`, `InvalidAction` | parsed command model (keyword, direction / target, fuse, message), keyword availability per league, parsing (`ActionParser.parse`) and error messages |
| `model/Rules` | rule constants (including `NO_FUSE`) and team helpers (`team`, `relativeOwner`...) |
| `model/GameState` | board, robots, portals, bombs; `playTurn` is the pipeline of section 3 |
| `model/Orders` | step 1: which robots obey their command this turn |
| `model/MovementPhase`, `PathFinder` | step 2: simultaneous moves, shortest path for `MOVE x y` |
| `model/PortalPhase` | step 3 |
| `model/PaintPhase` | step 4: `PAINT` and duo paint claims |
| `model/BombPhase` | step 5: trap (sub-step 0), rolling sub-steps 1–2 (moves, relays, fuse), launches, cones |
| `model/BombRoll` | step 5, one rolling sub-step: which bombs collide before moving (rules 1–3), as `Impact`s |
| `model/PaintBatch` | step 6: simultaneous painting and conflicts |
| `model/TimerPhase` | steps 7–8: cooldowns, stuns, wake-up |
| `model/TurnResult`, `model/event/*` | what happened during a turn, for the viewer and the summary |
| `model/Board`, `Cell`, `Robot`, `Bomb`, `Portal`, `Point`, `Direction` | state and value types |
| `map/*` | map generation (section 6) |
| `view/*` | viewer (section 7) |
| `tools/bosses` | `Boss.template.java` → `config/levelN/Boss.java` (`gen_bosses.py`); measured with `BossArena matrix`. Team 1 detects the map symmetry at turn 1 (walls and spawns) and plays in the mirrored frame, mapping its commands back, so that boss vs boss is seat-neutral (200 seeds: 0 wins, 400 draws per league). All bosses value enemy paint 2; bosses 2 and 3 only bomb from the square they stand on (no walking to a bomb spot, `LOCAL_BOMB`), which the lab found far stronger (docs/lab) |
| `tools/statements` | `gen.py` writes every statement, welcome page and stub from one source |

To add a rule: add its constant to `Rules`, put the logic in the phase class of its step (or a new
phase called from `GameState.playTurn`), report what happened through an event in `TurnResult`,
and update this document and `tools/statements/gen.py`. To add a command: add an `ActionType`
(with its first league and syntax), parse it in `ActionParser`, and resolve it in a phase.
