Thank you very much for this thorough review! Everything is addressed in EN and FR, in all three leagues (statements, welcome pages and stubs).

**Leagues**
- League 1/2/3 renamed Wood 3/2/1 (Bois 3/2/1 in French) everywhere players can see it. Done.
- Commands use `<action>` instead of `<b>` (statements and welcome pages). Done.

**Two roles**
- "The robots you control have the same role." added to the introductory paragraph. I added it in every league, since Wood 1 relied on the sentence removed from the role boxes. Done.
- "Each of your robots has this role." removed. Done.
- "it steps on becomes its owner's" and "an ally painter" (twice). Done.
- BOMB: the optional `fuse` is a positive integer. Done.

**The map**
- "(UP = y - 1)" and "(nothing crosses them, nor the map edge)" removed, "reflectional or rotational". Done.
- Portals: "jump" just meant teleport, and the statement now says "teleported". Portals come in linked pairs and work in both directions. A robot that *walks* (MOVE) onto a portal square is moved to the other portal of the pair in the same turn, unless a robot stands on that exit or another robot is teleported there (then it stays on the entrance). Arriving on a portal does not trigger another teleport, and a DASH or a SWAP never teleports. Example (now in the statement): portals on (2,3) and (10,3). A robot on (1,3) sending `MOVE RIGHT` ends its turn on (10,3). A robot on (11,3) sending `MOVE LEFT` ends on (2,3). A robot that has just arrived on (10,3) stays there if it sends WAIT. To go back, it must step off and walk on again. A rolling bomb entering a portal comes out of the linked one in the same direction, and that counts as one square of its roll. The "(each pair is listed twice)" note is removed from the input, and the two directions are stated under "The map".

**Movement and collisions**
- The MOVE x y tie-break sentence is added, with the exact mirrored order (RIGHT, LEFT, UP, DOWN on a reflectional map; RIGHT, LEFT, DOWN, UP on a rotational map). The MOVE x y explanation that was in the Output section moved here. Done.

**DASH and tackle**
- The cooldown is now in the first point. Done.
- Dasher vs dasher: all dashers slide at the same time, one square per sub-step, using the robots' positions at the start of the sub-step. A dasher stops if its next square holds a robot, even one that is leaving it during that sub-step. If that robot is an enemy and the dasher is an attacker, it is tackled, even though it keeps dashing. Dashers trying to enter the same empty square all stop in front of it, and nobody is tackled. So two enemy attackers dashing at each other tackle each other if they become adjacent. If they reach the two sides of the same empty square, they both just stop. This is now written in the statement.

**BOMB and stun**
- "on the last traversable square", "regardless of ownership", impact square defined as the square where the bomb explodes. Done.
- T-shaped cone defined in the text as the impact square plus the 3 squares immediately behind it (walls and outside squares skipped). Caption says "the bomb owner's colour". Done.
- A dasher entering a bomb square: dashes ignore bombs, so sliding over a bomb in a sub-step has no effect. Only where the dash ends matters. If a robot of the other team ends its dash (or move, teleport, swap) on a bomb, the bomb explodes there at the start of the bomb phase, before the bombs roll (a "trap"). That robot is stunned and the cone is painted. A robot of the bomb owner's team can stand on it: the bomb rolls away. Now in the statement.

**SWAP**
- "the attacker and its ally painter" (Wood 1: "its closest ally painter"). Done.

**Stunned and knocked out**
- *Stunned* means `stun > 0` at the start of the turn: the whole command is ignored (no move, dash, bomb or swap) and a painter does not paint. *Knocked out* means tackled or hit by an explosion *during* the current turn. What the robot did earlier in that turn stands: its move, its own dash, and, for a bomb hit, its swap. It does nothing later in the turn: a tackled robot does not swap, and a knocked-out robot launches no bomb and does not paint. It is stunned from the next turn.
- Combining: stuns never add up. A bomb hit sets the stun to exactly 3, even if the robot was already stunned or is hit by several bombs in the same turn. A tackle sets it to 1 unless the remaining stun is longer. Tackled and bombed in the same turn gives 3. Now in the statement.
- Cooldowns moved to their own "Cooldowns" section. Done.

**Technical details**
- Inputs, output and constraints are grouped under a new "Game Protocol" section (`icon-protocol`). "Technical details" uses `icon-expertrules`. Done.
- Referee link added: https://github.com/mchabeaudy/CG_Painted/tree/main/src/main/java (the league bosses are not in that folder). Done.

**Turn order**
- "see *Movement and collisions*". Dashes are explicitly for both painters and attackers. "two" attackers. Done.
- Knocked out by a bomb vs SWAP: you were right, the old wording was wrong. Swaps are resolved before bombs, so a robot hit by a bomb has already swapped. Only a *tackled* robot cannot swap. Fixed in the rules and in the turn order.
- Bombs: the step is now written out. (a) *traps*: a bomb whose square holds a robot of the other team (it just walked, was teleported, dashed or swapped onto it) explodes there. (b) *rolling*: two sub-steps of one square each, resolved in this order. A bomb facing a wall or the edge explodes where it is. Two bombs crossing each other both explode, each on its own square. A bomb entering the same square as another bomb, or the square of a bomb exploding in place, explodes there. The other bombs move one square (through a portal if they enter one, and the fuse goes down by 1). A bomb that entered a robot's square explodes there. A bomb whose fuse reaches 0 explodes on its new square. (c) *launches*.
- Painter vs bomb paint in the same turn: explosion cones are claims applied at the same time as the painters' claims, and a square claimed by both teams keeps its colour. So a painter standing on, or moving onto, a square of an *enemy* cone that same turn does not get it, and neither does the enemy. With an *ally* bomb, the square becomes the team's. A painter on the impact square is hit and claims nothing. On later turns, it claims a bomb-painted square like any other. Now in the statement.

**Inputs**
- Format and types on every line, no bullet before line-numbered lines, robot variables listed under "Next robotCount lines" and bomb variables under "Next bombCount lines", "number of" everywhere it applies, "mod", "lines" inside the span, `<const>` for # . 0 1 U D L R, "excluded", the robotId wording for Wood 3 and Wood 2, and a separate point for the cooldowns. Done.

**Output**
- The intro is "1 line, one command of your robot:" in Wood 3 and Wood 2 (Wood 1: "2 lines, one command per robot of yours, in increasing robot id order:"). The section now only keeps the command list (name and parameters), "Keywords are case-insensitive." and the text after the command. The rest moved to the rules: MOVE x y to "Movement and collisions", and the fuse parsing to "BOMB". Done.

**Errors / Constraints**
- "This includes an unknown…". "a command not yet available in this league" removed from Wood 2 (kept in Wood 3, where a painter's DASH is not available yet). `<const>-1</const>`. "100 turns maximum." "4 players (2 teams of 2)" is now a separate point. Done.

Not done here: setting the status to WIP and the credits section. I will handle those myself on the contribution page.

Unit tests were added for the behaviours above (chasing dashers, dash over or onto a bomb, swap then bomb hit, stun combining, painter vs cone, portals in both directions, dash onto a portal).
