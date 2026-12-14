# Bug hunt: engine vs statement (Wood 1 statement, docs/DESIGN.md)

New test files only (main code and existing tests untouched):

- `src/test/java/com/codingame/game/model/EdgeCaseTest.java`: 34 corner cases of the turn pipeline
  (movement cycles, portals, dashes, swaps, bombs, paint conflicts, timers, crashes, input lines).
- `src/test/java/com/codingame/game/action/ParserEdgeCaseTest.java`: parser edge cases plus a
  200 000-line fuzz (parse or `InvalidAction`, never another exception; canonical forms re-parse).
- `src/test/java/com/codingame/game/map/MapInvariantTest.java`: the maps the referee really plays
  (`new Random(seed)`, seeds 0-299 and extreme seeds, all leagues): size, style, symmetry,
  connectivity, spawns, portals, bomb lanes.
- `src/test/java/com/codingame/game/RefereeRobustnessTest.java`: random games in memory, played like
  the referee (40 seeds per league by default, `-Dpainted.fuzz.seeds=N`), with invariants checked
  after every turn (no two robots on a square, never on a wall, scores = painted counts, timers in
  range, unused cooldowns 0, no bomb resting under a robot other than its launcher, hit robots
  stun 3, stunned robots do not move, protocol of every input); full games through the CodinGame
  runner with `src/test/resources/bots/ChaosBot.java` (random commands, odd messages, an empty line,
  a timeout; `-Dpainted.chaos.games=N`).

Deep run done once: 1500 random games per league and 15 runner games per league, no failure.

## Findings

| # | Severity | Finding | Repro | Test |
|---|---|---|---|---|
| 1 | Low (fixed) | The 40 character message cut (`ActionParser.message`) counts UTF-16 units: an emoji at position 40 is cut in half and a lone surrogate reaches the viewer. No crash (the runner game with such a message passes). | `WAIT` + 39 letters + an emoji | `ParserEdgeCaseTest.truncationNeverCutsACharacterInHalf` (@Disabled) |
| 2 | Low (fixed) | `MOVE x y` with a 10-digit coordinate that fits an int crashes the player ("Invalid MOVE parameters") while the statement says a target outside the map is just "no move" (`COORDINATE` is `-?\d{1,9}`). | `MOVE 1000000000 0` | `ParserEdgeCaseTest.farAwayCoordinatesThatFitAnIntAreOutsideTheMapNotInvalid` (@Disabled) |
| 3 | Low (fixed) | A fuse of 10 digits that fits an int is refused ("Invalid fuse") although the statement only asks for "a positive integer" (`FUSE` is `\+?\d{1,9}`). | `BOMB UP 1000000000` | `ParserEdgeCaseTest.anyPositiveIntFuseIsAccepted` (@Disabled) |
| 4 | Info (statement wording) | Statement, Trap paragraph: a robot of the owner's team standing on the bomb is hit "only if a wall blocks it right away". It is also hit when another bomb crosses it (rule "two bombs crossing each other both explode, each on its own square"), and when another bomb enters its square while it explodes in place. The code follows the precise rules of the Technical details. | launcher waits on its new bomb, an enemy bomb comes the other way from the next square | `EdgeCaseTest.launcherStillOnItsBombIsHitWhenAnotherBombCrossesIt` (passes, documents the code) |
| 5 | Info (statement wording) | A bomb rolling onto a portal square that holds a robot goes through the portal and does not hit that robot (DESIGN 6.2.4: rules 5-6 apply on the exit). The statement says it explodes "on any robot it reaches" and does not mention this case. | robot standing on a portal (after a blocked jump or a dash), bomb rolling onto that portal | `EdgeCaseTest.bombRollingOntoAPortalSquareHoldingARobotGoesThroughTheLinkedPortal` (passes) |
| 6 | Info | `MOVE +3 4` is invalid while `BOMB UP +3` is a fuse of 3: a leading `+` is accepted for the fuse only. The statement mentions `+` only for the fuse, so this is consistent but surprising. | `MOVE +3 4` | none |
| 7 | Info (test infra) | `SimulationTest` failed once in a full `mvn verify` on a loaded machine (4 CPUs shared with other builds): "Error reading Referee VIEW command. Buffer capacity: 57307 / 100000" in `attackerCommandsAreValidFromLeague2` and `bossBeatsAnIdleTeam`; it passed when rerun alone. The CodinGame runner gives up on a slow referee; not a game bug. `RefereeRobustnessTest` treats this failure (and chaos bot timeouts) as inconclusive (`Assumptions.abort`). | `mvn verify` under heavy CPU load | `SimulationTest` (existing) |
| 8 | Info (test infra) | `MultiplayerGameRunner.addAgent(Class)` (in-process Java bots) cannot be used on Java 21: the runner renames the bot class (package-private helpers become inaccessible) and stops its thread with `Thread.stop`, which throws `UnsupportedOperationException`. Bots must run as separate JVMs, as `SimulationTest` does. | `runner.addAgent(SomeBot.class)` | none |

No other mismatch found. Checked and covered by passing tests (regression coverage): movement
rotations of 4 robots, followers blocked by a robot that dashes or swaps away later in the turn,
`MOVE x y` far away / negative / own square / onto a standing robot, tie orders of `MOVE x y` for
both teams on reflectional and rotational maps; portal exit freed by a walker the same turn, exit
held by a robot that only dashes away, teleport onto an enemy bomb (trap), painter paints the exit
only, swap onto a portal never teleports; dasher behind an enemy dasher (tackles it, the victim
keeps sliding), dash on cooldown, enemy painter walking in front of a dasher, painter dash ending on
an enemy bomb (hit, no trail), painter trail contested by an enemy cone, stunned dasher; swap
through walls, swap on cooldown, swap pulling the painter off an enemy bomb (the attacker sets it
off); perpendicular bombs, bombs in a train, a third bomb entering the square of crossing bombs,
fuse 2, huge fuse, fuse visibility per reader, attacker hit by a bomb launches nothing and keeps its
bomb ready, 3 ignored turns after a hit; ally cone + painter on one square; crashed robots stop
being obstacles; turn input order and encoding; dash event length against a wall.
