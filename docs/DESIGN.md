# Painted 2.0 — game design (source of truth)

Same idea as before — robots paint the squares they walk on, the biggest territory wins — but
built around **tension and big swings**: enclosing an area captures it at once, robots can shoot
paint and stun each other, paint bombs pop up on the map, and every game is played on a
different kind of map.

Design goals: understandable in 10 seconds from a replay, spectacular replays (captures, shots,
explosions), real decisions every turn (expand vs. cut vs. attack), fair (symmetric maps,
simultaneous moves), a smooth league progression.

## 1. Overview

- 1 vs 1 in every league. Player 0 and player 1.
- Each player controls 1 to 3 robots on a W×H grid. Squares are walls, neutral or painted by a
  player.
- Every turn both players give one command per robot. Commands are resolved simultaneously.
- After **100 turns** the player with the most painted squares wins (equal = draw).

## 2. Leagues

| League | Robots / player | Map | New in this league |
|---|---|---|---|
| 1 | 1 | small arena, W 11–13, H 7–9, few obstacles | `MOVE`, `WAIT`, painting, **capture** |
| 2 | 2 | all map styles, W 17–23, H 11–15 | walls/map styles, **portals** |
| 3 | 2 | all map styles, W 17–23, H 11–15 | **`SHOOT`** (stun), **paint bombs** |
| 4 | 3 | all map styles, W 21–27, H 13–17 | 3 robots, bigger maps |

Widths are odd so the map has a central column. Exact values live in `League.java`.

## 3. Turn resolution

Constants (in `League`/`Rules`): `MAX_TURNS = 100`, `SHOOT_RANGE = 4`, `SHOOT_COOLDOWN = 5`,
`STUN_DURATION = 2`, `BOMB_RADIUS = 2`, `BOMB_INTERVAL = 8`, `MAX_BOMBS = 4`.

Each turn, in this order:

1. **Stunned robots** (`stun > 0` at the start of the turn) ignore their command.
2. **Movement** (simultaneous). Each `MOVE` gives a wanted destination (adjacent square).
   - The destination must be inside the board and not a wall, otherwise the robot stays.
   - If several robots want the same square, none of them moves.
   - Two robots cannot swap squares: neither moves.
   - A robot cannot enter a square occupied by a robot that does not leave it (repeat until
     stable: a robot whose move fails becomes an obstacle for the others). Moving in a train
     (A follows B) works.
3. **Portals.** A robot that entered a portal square this turn is transported to the linked
   portal, unless a robot stands there or another robot is transported to the same portal (then
   it stays on the entrance). Arriving through a portal never triggers another jump, and only
   the square where the robot ends up is painted.
4. **Shots** (simultaneous, from the positions after movement). `SHOOT dir` paints, with the
   shooter's colour, the squares in that direction starting next to the shooter, up to
   `SHOOT_RANGE` squares. It stops before a wall or the edge. If the shot reaches a square
   holding a robot it paints that square and stops; an **enemy** robot hit is **stunned** for
   `STUN_DURATION` turns. A square painted by both players' shots in the same turn keeps its
   previous colour. Shooting requires `cooldown == 0`; otherwise the command does nothing.
   (The square of a robot hit by an enemy shot is repainted by that robot at step 5.)
5. **Painting.** Every robot (stunned or not) paints the square it stands on.
6. **Bombs.** A robot standing on a bomb picks it up: every non-wall square at Manhattan
   distance ≤ `BOMB_RADIUS` gets the robot owner's colour. A square reached by both players'
   bombs the same turn keeps its previous colour. Picked up bombs disappear.
7. **Capture.** For each player P, consider the connected areas (4-neighbourhood) of non-wall
   squares that are **not** painted by P. An area containing **no robot of the opponent** and of
   at most `MAX_CAPTURE_SIZE = 25` squares is captured: all its squares get P's colour. Areas captured by both players the same turn keep
   their colours. (The area holding the opponent's robots is never captured, so you must cut
   areas off: your paint, walls and the board edges are the borders.)
8. **Bomb spawn** (league 3+). At the end of every `BOMB_INTERVAL`-th turn (turns 8, 16, ...),
   if a new pair keeps the board at `MAX_BOMBS` bombs or fewer (i.e. at most 2 bombs are on the
   board), a symmetric pair of bombs appears on random non-wall squares without robot, bomb or
   portal (the second is the mirror image of the first by the map symmetry; squares that are
   their own mirror image are excluded). Bombs can appear on painted squares. Players first see
   them in the input of the next turn (turn 9, 17, ...).
9. **Timers.** A robot that shot this turn gets `cooldown = SHOOT_COOLDOWN`, others
   `cooldown = max(0, cooldown - 1)`. A robot that was stunned at the start of the turn gets
   `stun - 1`. Robots hit this turn get `stun = STUN_DURATION`.

So after shooting on turn t, `cooldown` reads 5 on turn t+1 ... 1 on turn t+5 and 0 on t+6 (can
shoot again). A robot hit on turn t ignores its commands on turns t+1 and t+2.

**End of game:** after `MAX_TURNS` turns, or when a player is eliminated (timeout, crash,
invalid command): the eliminated player scores -1 and the game stops.

### Balancing notes (BalanceLab, 150 games per league, bots of equal strength)

| Capture rule | L1 margin | L2–L4 margin | biggest capture | lead changes |
|---|---|---|---|---|
| unlimited | 80% | 43–60% | 31–60% of the board | 1.7–3.4 |
| neutral squares only | 43% | 14–21% | 15–46% | 1.3–3.1 |
| **max 25 squares** | 14% | 21–25% | 10–12% | 1.6–4.3 |

Unlimited captures made one paint wall across the map decide the game. The 25 squares limit
keeps captures frequent and spectacular while games stay close and skill still dominates (a
strong bot beats a weak one 86–99% of the time). League 1 maps were shrunk to 11–13 × 7–9 so a
single robot can cover the board.

## 4. Commands

One line per robot owned, in increasing robot id order. Keywords are case insensitive, extra
spaces are tolerated, any text after the parameters is a message displayed above the robot
(40 characters max).

| Command | League | Effect |
|---|---|---|
| `WAIT` | 1 | nothing |
| `MOVE UP\|DOWN\|LEFT\|RIGHT` | 1 | move one square |
| `MOVE x y` | 1 | one step along a shortest path to (x,y). Walls are obstacles, robots are ignored, portals are used. If (x,y) is a wall, outside the board, unreachable or the robot's square: no move |
| `SHOOT UP\|DOWN\|LEFT\|RIGHT` | 3 | shoot paint (see above). Accepted in earlier leagues? **No**: it is an invalid command before league 3 |

Invalid commands (unknown keyword, missing/invalid parameter, command not available in the
league) eliminate the player with a clear message. `SHOOT` while on cooldown or stunned is
valid and does nothing.

## 5. Protocol

Ownership in the map and robot lists is **relative to the reader**: `0` = you, `1` = opponent.

**Initialization input**

```
myId                         0 or 1
width height
robotsPerPlayer
portalCount                  0, 2 or 4
portalCount lines: x y linkedX linkedY
```

**Input for one turn**

```
turn                         1..100
myScore opponentScore        painted squares
height lines of width chars  '#' wall, '.' neutral, '0' your paint, '1' opponent paint
robotCount                   both players
robotCount lines: robotId owner x y stun cooldown     owner: 0 you, 1 opponent
bombCount
bombCount lines: x y
```

Robot ids: player 0 owns `0 .. k-1`, player 1 owns `k .. 2k-1` (k = robots per player).

**Output for one turn:** `robotsPerPlayer` lines.

Time: 1000 ms first turn, 50 ms per turn.

## 6. Maps

Generated by `map/MapGenerator` from the game seed. Every map is **symmetric** (either mirrored
left/right or rotated 180°), fully connected (every non-wall square reachable on foot), with
spawns of player 1 mirroring those of player 0 on the opposite side. Map styles (each game picks
one, shown in the viewer and the game summary):

- **Arena** — open field with scattered pillars.
- **Maze** — braided maze with wide corridors and many loops.
- **Caves** — organic cellular-automata caves.
- **Rooms** — rooms linked by doors and corridors.
- **Lanes** — long horizontal/vertical lanes with gaps, good for cutting.
- **Islands** — wall islands of random shapes.

League 1 only uses Arena. Wall density 8–35%. Portals (league 2+, ~50% of maps): 1 or 2 pairs,
each pair links a square to its mirror image (so the map stays symmetric).

## 7. Viewer

1920×1080. Board centred in the frame of the background artwork, HUD under it (territory bar,
turn counter, map style name). Player 0 is blue, player 1 orange (matching the robot artwork).
Effects: eased moves, paint splash, capture wave (squares flip in a wave from the border with a
"+N" popup), shot projectile and splatter, stun stars/blink, bomb pick-up explosion, portal
swirl, bump when blocked. Options: DEBUG (coordinates, ids), ROBOT MESSAGES. Tooltips on robots,
bombs, portals.
