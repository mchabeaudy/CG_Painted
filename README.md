# Painted — a CodinGame multiplayer game

[![CI](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml/badge.svg)](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml)

*Paint or be painted.* Two teams of painting robots fight over a grid: every robot paints the
square it stands on, and after 100 turns the team with the most squares wins.

Built with the [CodinGame Game Engine SDK](https://github.com/CodinGame/codingame-game-engine) 4.7.8.

## Leagues

| League | Players | Robots / player | Board | New |
|--------|---------|-----------------|-------|-----|
| 1 | 1 vs 1 | 1 | 15×15, no walls | `MOVE`, `WAIT` |
| 2 | 1 vs 1 | 2 | 24×19 | random symmetrical walls |
| 3 | 1 vs 1 | 2 | 24×19 | teleports, boxes, `PUSH`, `PULL`, `TELEPORT` |
| 4 | 2 vs 2 | 2 | 24×19 | team play: players 0+1 against 2+3 |

Each league has a boss (`config/levelN/Boss.java`) that is stronger than the previous one.

## Commands

One line per robot, in increasing robot id order. Keywords are case insensitive and any text
after the parameters is displayed above the robot (40 characters max).

```
WAIT
MOVE UP|DOWN|LEFT|RIGHT
MOVE x y          one step along a shortest path to (x, y)
PUSH direction    push the adjacent box
PULL direction    move and drag the box behind the robot
TELEPORT          use the teleport the robot stands on
```

## Project layout

```
config/                     statements, stubs, bosses and settings of each league
src/main/java/com/codingame/game
├── Referee.java            game loop: inputs, outputs, turn resolution, end of game
├── League.java             everything that differs between leagues
├── Player.java
├── action/                 parsing of player commands
├── model/                  pure game model and rules (GameState), no engine dependency
├── map/                    random map generation (mirrored blocks, unreachable areas removed)
└── view/                   viewer (GraphicEntityModule), layout of the artwork
src/main/resources/view     config.js (modules, toggles) and assets
src/test/java               unit tests, map invariants, full game simulations, local launcher
```

## Build, test and run

Requires Java 17 and Maven.

```bash
mvn verify                  # unit tests + map checks over 500 seeds + full games between bosses
```

To watch a game, run `src/test/java/Main.java` from your IDE (or with the test classpath):
the SDK starts a local server and the replay is available at <http://localhost:8888/test.html>.

The viewer has two options: **DEBUG** (coordinates and robot ids) and **ROBOT MESSAGES**.
Hovering robots, boxes and teleports shows tooltips.

## Bosses

The four bosses share the same greedy algorithm (breadth first search towards the most valuable
square nearby, stealing the other team's squares is worth more) with different settings at the
top of each file: random move rate, enemy square bonus, use of teleports, coordination between
robots and look-ahead on surrounding squares. Simulation tests check that each boss beats the
previous one.

## Continuous integration

GitHub Actions (`.github/workflows/ci.yml`) compiles every boss and runs `mvn verify` on each
push and pull request.
