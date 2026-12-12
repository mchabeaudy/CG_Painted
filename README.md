# Painted 2.0 — a CodinGame multiplayer game

[![CI](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml/badge.svg)](https://github.com/mchabeaudy/CG_Painted/actions/workflows/ci.yml)

*Paint, bomb, team up.* Four players in two teams drive painting robots on a grid: `PAINT`
colours the robot's square, rolling bombs splash paint and stun whoever they hit, allies paint
side by side, relay bombs and wake each other up. After 100 turns the team with the most painted
squares wins.

Built with the [CodinGame Game Engine SDK](https://github.com/CodinGame/codingame-game-engine) 4.7.8.
The full rules (source of truth) are in [`docs/DESIGN.md`](docs/DESIGN.md); the player
statements are in `config/levelN/statement_{en,fr}.html`.

## Rules in a nutshell

- 2 vs 2 (players 0 and 2 against 1 and 3), simultaneous turns, 100 turns. Score = squares
  painted by the team.
- Commands: `WAIT`, `MOVE dir`, `MOVE x y`, `PAINT` (league 1+), `BOMB dir [fuse]` (league 2+).
- Bombs roll 2 squares per turn and explode on walls, robots, other bombs or when the fuse runs
  out: a T-shaped cone of paint pointing back, robots on the impact square stunned 2 turns.
  Cooldown 5 turns.
- A crashed player's robots disappear, its paint stays; the game ends early only if a whole team
  is out.

See [`docs/DESIGN.md`](docs/DESIGN.md) for the exact turn order, the leagues and the protocol.

## Project layout

```
config/                       statements (EN/FR), stubs, bosses and settings of each league
docs/DESIGN.md                game design: rules, leagues, protocol, maps, viewer
src/main/java/com/codingame/game
├── Referee.java              game loop: inputs, outputs, game summary, end screen
├── League.java               everything that differs between leagues
├── Player.java
├── action/                   parsing of player commands
├── model/                    pure game model and rules (GameState, Rules, movement, painting,
│                             rolling bombs, portals), no engine dependency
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
`[league] [seed]` (e.g. `3 7`) from the project root: the league boss plays the 4 seats and the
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
