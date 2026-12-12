# Painted 2v2 — refactor spec (validated with the game owner)

This file is the brief for the refactor. Once done, `docs/DESIGN.md` must be rewritten to match it and this file deleted.

## Players & teams
- Always exactly 4 players (`min_players=4`, `max_players=4`, every league).
- Teams: players 0 & 2 (team A) vs players 1 & 3 (team B).
- Each player has its own colour; allies have very close shades (e.g. two blues vs two oranges).
- Score = number of cells painted by the team (sum of both players' cells). The team with the higher score wins (both players of a team get the same score); a draw is possible.
- Input protocol is relative to the reader:
  - grid: `#` wall, `.` neutral, `0` painted by my team, `1` painted by the opposing team;
  - robot lines: `robotId owner x y stun cooldown` where owner: 0 = me, 1 = ally, 2 / 3 = enemies;
  - scores: `myTeamScore opponentTeamScore`.
- Crash / timeout / invalid command: that player's robots disintegrate (viewer: disintegration animation + a big "BUG" text), they are removed from the board (no longer obstacles), their paint stays and still counts for their team. The game goes on. The game ends early only if a whole team is out.

## Robots & leagues
- League 1: 1 robot per player, small Arena maps, actions MOVE / PAINT / WAIT.
- League 2: 1 robot per player, all map styles, portals, BOMB.
- League 3 (final): 2 robots per player (8 robots on the map).
- Keep 100 turns unless balancing says otherwise.

## Painting
- No more automatic painting. No more enclosure/area capture (remove AreaFinder capture rule entirely).
- `PAINT`: takes the whole turn (the robot does not move). It paints the robot's current cell with the player's colour, replacing whatever was there (enemy paint is replaced directly).
- Spawn cells may stay painted at start (keep `paintSpawns`).
- Paint conflicts in the same turn between opposing teams: the cell keeps its previous colour (existing PaintBatch rule). Between allies: pick any deterministic rule (e.g. stays/one of them; the team count is the same).
- Removed: SHOOT/laser action (code, events, viewer, assets usage, tests), old pick-up paint bombs (`Bomb` spawning every 8 turns).

## Rolling bomb (`BOMB UP|DOWN|LEFT|RIGHT`)
- Cooldown 5 turns (same timing semantics as the old SHOOT cooldown). It takes the whole turn (no move).
- Creates a rolling-bomb entity with `id`, `owner` (player), position, direction. It starts on the launcher's cell and moves 2 cells per turn, cell by cell (two sub-steps), straight ahead.
- Sent to players each turn: `bombCount`, then `bombId owner x y direction fuse` (owner relative as robots; direction U/D/L/R; fuse = cells left before forced explosion, -1 if none).
- Fuse (optional): `BOMB dir n` with integer n ≥ 1 = number of cells the bomb rolls before exploding (counted cell by cell, so it can explode mid-turn after its 1st sub-step: odd n is meaningful). When it has rolled n cells it explodes on that cell (normal cone/stun rules). Without n it rolls until it hits something. Obstacles/robots/bombs met earlier still make it explode earlier. n < 1 or not an integer → invalid command. The remaining fuse is sent to players (−1 if none). On a relay, the relayer may give a new fuse (`BOMB dir n`), otherwise the relaunched bomb has no fuse.
- It explodes when:
  - its next cell is a wall / map edge: it explodes on its current cell;
  - it enters a cell with a robot (enemy OR ally, except the relay case below): it explodes on that cell;
  - it meets another bomb (same cell, or crossing/swapping): both explode at the meeting point.
- Explosion = T-shaped splash cone pointing back toward the thrower. For impact cell p and travel direction d, with perp ⟂ d: cells p, p−d, p−d+perp, p−d−perp (up to 4 cells, walls/out-of-map skipped). These take the owner's colour. Conflicts between opposing explosions on the same cell in the same turn: the cell keeps its previous colour.
- Stun: every robot on the impact cell is STUNNED for 2 turns (ignores its commands). Same timing semantics as the old stun.
- Relay (ally interaction A): if the bomb hits a robot of the owner's TEAM (ally or own other robot) and that robot outputs `BOMB dir` on this turn while not stunned, the bomb does not explode. It is relaunched from that cell in `dir` (owner becomes the relayer), the relayer is not stunned, and the relay does NOT consume the relayer's cooldown (it does not launch a second bomb either). Otherwise it explodes normally (stun included).
- Wake-up (ally interaction C): at the end of a turn, a stunned robot orthogonally adjacent to an ally robot (same team, not stunned) has its stun reduced by 1 extra.
- Duo paint (ally interaction B): if two robots of ALLIED players (same team, different players — not two robots of the same player) are orthogonally adjacent and both do PAINT on the same turn (both not stunned), each one also paints the cell on its far side, extending the pair into a line of 4 (for A at p and B at p+d: cells p−d and p+2d are painted too, walls/out-of-map skipped). If a robot qualifies with several partners, apply each pair. Bonus cells use each robot's own colour and follow the normal conflict rule.
- Portals: a rolling bomb ignores portals (rolls over them) — the implementer may choose to teleport it if simpler, but document it.

## Maps
- Smaller maps, sized for 4 to 8 robots over 100 turns, given that painting costs a full turn. Tune with BalanceLab (target: a good bot covers a large share but not all of the map).
- Only one symmetry: team symmetry. Player 1 is the symmetric image of player 0 and player 3 the image of player 2 (MIRROR_X or ROTATE_180). Allies need not be symmetric to each other.
- Add interesting corridors to roll bombs along: straight lanes ending on a wall, a few very long ones. Keep connectivity and no long dead ends.

## Revision 2 — launch & relay rule (replaces the previous relay/launch timing)
Bomb phase, in this order:
1. Bombs already on the board roll (2 sub-steps, same collision rules as before).
2. Relay: when a bomb enters the cell of a robot of its owner's TEAM (ally or own other robot) that output `BOMB dir [n]` this turn and is not stunned, the bomb STOPS on that cell. It takes direction `dir`, fuse `n` (none if omitted) and that robot's player as new owner. No explosion, no stun, cooldown untouched. Without such a command, it explodes as usual (stun included).
3. Launch: every `BOMB` command not used for a relay creates a new bomb on the launcher's cell if its cooldown is 0 (then cooldown 5).
4. A newly launched or relayed bomb stays on that cell for the rest of the turn and starts rolling on the NEXT turn, so players see it in their input before it moves. A bomb resting on the cell of a robot of its owner's team does not explode; an enemy robot moving onto it makes it explode; another bomb entering its cell is a bomb-bomb collision.
Consequence: a `BOMB` command is never both a launch and a relay; no re-simulation anywhere.

## Code quality requirement
Code must be human-readable, maintainable and easy to extend: small focused classes, clear names, explicit turn phases (e.g. one class/method per phase), abstractions where they pay off (commands, phases, bomb resolution, events), no duplicated logic, comments explaining the rules rather than the code.
