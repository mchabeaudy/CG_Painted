# Painted 2.0 — a CodinGame multiplayer game

[![CI](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml/badge.svg)](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml)

*Paint, enclose, capture.* Two players drive painting robots on a grid: every robot paints the
square it stands on, and **closing a loop of paint captures everything inside at once**. Shots
stun the enemy, paint bombs splash whole areas, portals jump across the map. After 100 turns the
player with the most painted squares wins.

Built with the [CodinGame Game Engine SDK](https://github.com/CodinGame/codingame-game-engine) 4.7.8.
The full rules (source of truth) are in [`docs/DESIGN.md`](docs/DESIGN.md); the player
statements are in `config/levelN/statement_{en,fr}.html`.

## Rules in a nutshell

- 1 vs 1, simultaneous turns, 100 turns. Score = number of squares painted with your colour.
- Every robot paints its square after moving. Painting over enemy paint steals the square.
- **Capture**: your paint, the walls and the edges of the map are borders. Any area enclosed by
  them that holds **no enemy robot** and has **at most 25 squares** becomes yours (neutral and
  enemy squares alike). A robot inside an area protects it.
- **Movement** is simultaneous: robots wanting the same square do not move, swaps are forbidden,
  a robot cannot enter a square whose robot stays; trains of robots move.
- **Portals** (league 2+): walking onto a portal transports the robot to the linked portal,
  unless the exit is occupied or contested.
- **Shots** (league 3+): `SHOOT dir` paints up to 4 squares in a line, stopping before walls and on
  the first robot; an enemy robot hit is stunned for 2 turns. Cooldown: 5 turns.
- **Paint bombs** (league 3+): a symmetric pair appears every 8 turns (at most 4 on the map);
  picking one up paints every non-wall square within Manhattan distance 2.

Turn order: stunned robots skip, movement, portals, shots, painting, bombs, capture, bomb spawn,
timers.

## Leagues

| League | Robots / player | Map | New |
|--------|-----------------|-----|-----|
| 1 | 1 | Arena only, 11–13 × 7–9 | `MOVE`, `WAIT`, painting, capture |
| 2 | 2 | all styles, 17–23 × 11–15 | map styles, walls, portals |
| 3 | 2 | all styles, 17–23 × 11–15 | `SHOOT` (stun, cooldown), paint bombs |
| 4 | 3 | all styles, 21–27 × 13–17 | 3 robots, bigger maps |

Widths are always odd. Each league has a boss (`config/levelN/Boss.java`).

## Commands

One line per robot, in increasing robot id order. Keywords are case insensitive and any text
after the parameters is displayed above the robot (40 characters max). An invalid command
eliminates the player.

```
WAIT
MOVE UP|DOWN|LEFT|RIGHT
MOVE x y                  one step along a shortest path (walls block, robots ignored, portals used)
SHOOT UP|DOWN|LEFT|RIGHT  league 3+
```

## Protocol

Ownership is relative to the reader: `0` = you, `1` = opponent.

```
init:  myId | width height | robotsPerPlayer | portalCount | portalCount × "x y linkedX linkedY"
turn:  turn | myScore opponentScore | height rows ('#' wall, '.' neutral, '0' you, '1' opponent)
       robotCount | robotCount × "robotId owner x y stun cooldown" | bombCount | bombCount × "x y"
```

1000 ms for the first turn, 50 ms per turn.

## Map styles

Maps are generated from the game seed, symmetric (mirrored left/right or rotated 180°), fully
connected, with 8–35% walls and no long dead ends:

- **Arena** — open field with scattered pillars (the only style in league 1)
- **Maze** — braided maze with wide corridors and loops
- **Caves** — organic cellular-automata caves
- **Rooms** — rooms linked by doors and corridors
- **Lanes** — long lanes with gaps, easy to cut
- **Islands** — wall islands of random shapes

About half the maps of league 2+ have 1 or 2 pairs of portals, each linking a square to its
mirror image.

## Project layout

```
config/                       statements (EN/FR), stubs, bosses and settings of each league
docs/DESIGN.md                game design: rules, leagues, protocol, maps, viewer
src/main/java/com/codingame/game
├── Referee.java              game loop: inputs, outputs, game summary, end screen
├── League.java               everything that differs between leagues
├── Player.java
├── action/                   parsing of player commands
├── model/                    pure game model and rules (GameState, Rules, captures, movement,
│                             shots, bombs, portals), no engine dependency
├── map/                      procedural map generator (symmetry, connectivity, spawns, portals)
│   └── style/                the six map styles
└── view/                     viewer (GraphicEntityModule), layout of the artwork
src/main/resources/view       config.js (modules, toggles), demo replay and assets
src/test/java
├── Main.java                 local launcher with the viewer
├── DemoExporter.java         regenerates the demo replay of the game page
└── com/codingame/game
    ├── BalanceLab.java       plays thousands of in-memory games to measure balance
    ├── SimulationTest.java   full games between bosses
    ├── action/, model/       unit tests of the rules
    └── map/                  map generator tests and MapPreview (ASCII / PNG contact sheet)
```

## Build, test and run

Requires Java 17 and Maven.

```bash
mvn verify                  # unit tests, map checks, full games between bosses
```

To watch a game, run `src/test/java/Main.java` from your IDE (test classpath) with the arguments
`[league] [seed]` (e.g. `3 7`) from the project root: the league boss plays both seats and the
replay is served at <http://localhost:8888/test.html>. `-Dtalk=true` makes the robots talk.

Dev tools (after `mvn -q test-compile`):

```bash
java -cp target/classes:target/test-classes com.codingame.game.BalanceLab 150      # balance statistics per league
java -cp target/classes:target/test-classes com.codingame.game.map.MapPreview out 42   # map previews
```

The viewer has two options: **DEBUG** (coordinates and robot ids) and **ROBOT MESSAGES**.
Hovering robots, portals and bombs shows tooltips.

## Continuous integration

GitHub Actions (`.github/workflows/ci.yml`) compiles every boss and runs `mvn verify` on each
push and pull request.
