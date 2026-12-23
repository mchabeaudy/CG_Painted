# Design lab

The lab is how the rules of Painted were chosen: scripted bots play thousands of in-process games on the
same maps as the real referee and the design metrics (win rates, paint share, stuns, lead changes...) are
compared between rule variants. This page summarises every experiment; the raw outputs were removed from the
repository and remain in the git history (`git show 9b269e3:docs/lab/<file>`).

**What is current.** The game as it is today is described in [`../DESIGN.md`](../DESIGN.md). Experiments 1 to 5
tested rule variants that were removed from the engine afterwards (`RuleOptions`, relay, wake-up, duo, amplifier,
crates, barrier), so their command lines and bot names no longer exist: read them as history only. Experiments 6
to 8 were measured with the real rules and can be reproduced with the commands below.

## Index

| # | Raw results (git history) | Question | Verdict |
|---|---|---|---|
| 1-2 | `exp1.txt`, `exp2.txt` | Baseline 2v2 (cooldown 5, stun 2): bot pool, fairness, bomb vs PAINT, ally mechanics, map coverage | Engine fair; bomb dominant; relay / duo / wake-up unused |
| 3 | `exp3_amplifier.txt` | Automatic relay + charged bomb ("amplifier") | Rejected |
| 4 | `exp4_roles.txt` | Roles: painter (auto-paint, no bomb) + attacker (BOMB, DASH, BARRIER, SWAP) | **Adopted** (BOMB + DASH + SWAP) |
| 5 | `exp5_crates.txt` | Destructible / pushable crates (replacing BARRIER) | Rejected |
| 6 | `exp6_balance_complexity.txt` | Balance review of the real game + complexity evaluation | BOMB cooldown 7 -> 8, DASH cooldown 3 -> 2 **adopted** |
| 7 | `exp7_painter_dash.txt` | Painter dash (league 2+, range 2, cooldown 5, no tackle, paints its trail) | **Adopted** |
| 8 | table below | Painter dash that jumps over an adjacent wall, cooldown 5, 6 or 7 | **Adopted** with cooldown 7 |

Win rates count draws as half; "mirror" runs give team 1 the symmetric image of team 0 (fairness probe).

## Running the lab (current code)

In-process games between scripted bots on the same maps and seeds as `BossArena`, with design metrics
(`src/test/java/com/codingame/game/lab/`, after `mvn -q test-compile`):

```bash
CP=target/classes:target/test-classes
java -cp $CP com.codingame.game.lab.Lab bots                       # list the bot names
java -cp $CP com.codingame.game.lab.Lab rr 2 100 boss1,boss2,minimal   # round robin, level 2, 100 seeds x both sides
java -cp $CP com.codingame.game.lab.Lab vs 1 100 boss1,minimal,random  # first bot against each other bot
java -cp $CP com.codingame.game.lab.Lab mirror 3 100 boss3,R-strong-boss   # same bot both teams: seat fairness
```

Bots: `boss1-3` (generated bosses, `BossLabBot`), `random`, `idle` (WAIT), `minimal` (`MinimalLabBot`, what a
beginner writes in the first hour), `R-<strong|weak>-<boss|hunter|terr|guard|weak|idle>[-nodash|-noswap|-nobomb|-nofuse|-nopdash|-nojump]`
(`RoleBot`: painter quality and attacker style, kit actions removable). `A+B` gives bot A the painter seat
and bot B the attacker seat. `-Dlab.matrix=true` prints every pairing, `-Dlab.threads=N`,
`-Dlab.width=a-b`, `-Dlab.height=a-b` override the run settings.

## Summaries

### 1–2. Baseline (exp1.txt, exp2.txt)
- Engine fairness: perfect (900 mirror games, 900 draws) once `MOVE x y` ties were made team-relative.
- Bomb ≈ 3 squares per use vs 1 for PAINT; bombs made 64–85% of the paint; a pure painter wins ~4%.
- Stealing is the heart of the game (55–80% of gained squares are taken from the enemy).
- Relay 0.2–1 / game, wake-up 0.1–0.9 / game, duo 0.5–2 squares / game: no measurable gain; deliberate duo loses.
- No degenerate strategy (stun-lock, camping, spawn-kill). Clear skill ladder (random 3.5%, boss1 28%, boss2 78%).
- Owner decisions after this: bomb cooldown 5 → 7, stun 2 → 3; bosses bomb from their own square.

### 3. Amplifier (exp3_amplifier.txt) — rejected
A team bomb passes through allies and becomes charged (bigger cone). Triggers often (5 / game in L2, 13 in L3)
but mostly by accident; exploiting it gives 48–55%; deliberate amplification teams lose (28–53%); leader at
turn 90 wins more often (71% → 82%): less suspense.

### 4. Roles (exp4_roles.txt) — adopted
Players 0/1 = painters (auto-paint their square every turn, no bomb), players 2/3 = attackers (no paint).
Final tuning "T3": BOMB cooldown 7; DASH cooldown 3, range 4, stun 1 turn, a tackled painter does not paint
that turn; SWAP cooldown 6; BARRIER cooldown 6 / 8 turns.
- Both roles matter: an idle attacker loses 96–98%; paint share painter 60% / attacker (bombs) 40%.
- Skill in both roles: strong vs weak painter 82–90%, strong vs weak attacker 67–72%.
- No stun-lock: a painter cannot paint 2–4% of its turns, episodes ≈ 1.2 turns.
- DASH is the only kit action with real interaction (3–6 tackles / game); SWAP small gain; BARRIER ≈ 0 → dropped.
- Known weakness: the pure territory-bomber attacker style dominates hunter / bodyguard styles.
- Maps for 70–80% coverage: about 13–15 × 8–10 (L2) and 17–21 × 12–14 (L3) (odd widths).

### 5. Crates (exp5_crates.txt) — rejected
HP 3, pushable by attackers, `HIT`, bombs and DASH damage them. Used < 1 time per game, 50% win rate when used
(no gain), attacker style spread unchanged, costs 4–8 points of coverage. No degenerate use either.

### 6. Balance review and complexity (exp6_balance_complexity.txt)
Real rules, bosses boss1-3 + RoleBot styles + a "first hour" `MinimalLabBot`, 100-200 seeds × both sides, L1-L3.
- Healthy: seat fairness 46.5-50.8%; both seats matter (idle painter loses 100%, idle attacker 95-100% in L2/L3);
  skill in both seats (weak painter 11-23%, weak attacker 22%); no stun-lock (painter downtime 4-8%, streaks ≤ 3);
  coverage L2 70-73%, L3 75-78%; boss ladder progressive; bots ≤ 2 ms / turn.
- Kit value (boss style without it vs with it): BOMB essential (2%), fuse 33-42%, SWAP 43-45% (rare but
  decisive), DASH 44-48% before / 33-34% after the tweak.
- Territory bombing dominated (terr 79-81%, hunter 55-57%, guard 39-41%). Sweep of every constant plus
  push-back and tackle-splash rules: only BOMB_COOLDOWN and DASH_COOLDOWN move it. **Adopted 8 / 2**: style
  spread 43 → 27 points (L2), 51 → 40 (L3), hunter vs terr 29 → 44% / 24 → 39%, league 1 idle attacker 31 → 21%;
  costs 11% fewer bombs, painter downtime +2 points. Proposal (not applied): a tackled painter's + of 5
  squares takes the tackler's colour → hunter = terr (46%). The bodyguard style stays weak (no tool).
- League 1: least suspense (1-1.5 lead changes, leader at 90 wins 90-95%), coverage 63-66% between strong bots,
  not fixed by map size; a natural first bot beats boss1 only 12% (its painter walks into tackles).
- Complexity: 17 concepts (L1 9, L2 +7, L3 +1); statements 1383 / 1720 / 1741 words (long for a wood league,
  normal for L2/L3). Verdict: L1 slightly too complex (statement + boss), L2 right, L3 right. Top
  simplifications: trim L1 (knock-out, tie order, turn order → L2), drop bomb-vs-bomb collisions, drop the trap.

Follow-up applied after exp6 (no rule change): the league 1 statement lost the knock-out, MOVE tie-break and turn-order
paragraphs (1392 -> 1158 words, they appear from league 2), and boss1's attacker was softened (dash reach 4 -> 3, hunts
an enemy painter only within 3 squares): `minimal` beats boss1 38% of the time (was 12-13%, 300 seeds x both sides),
boss1 still wins 100% against random and idle, boss2 and boss3 beat it and boss3 beats boss2 as before, mirror games draw.

### 7. Painter dash (exp7_painter_dash.txt)
`DASH dir` for painters from league 2 (2 squares, no tackle, paints every square crossed, cooldown 5), 200 seeds × both sides, L2-L3,
vs origin/main rerun with the same seeds. Used 13.7 (L2) / 28 (L3) times per game, +11 / +23 squares; a strong painter bot without it wins
only 16-17% against one with it (must-use). Painter share 68 → 72%, painter downtime 5.3 → 4.4%, coverage +2-3 points (L2 72.6, L3 77.7),
close games 20 → 16%, seats and boss ladder unchanged, style spread smaller (terr 79 → 71, guard 45 → 50) but hunter vs terr 44.7 → 34.5%
(L2), 39.3 → 33.4% (L3) (hunting stays viable, ~58-60% vs the group). Range 3 rejected (coverage 78-82%), cooldown 4 too strong, 6 ≈ 5.
Adopted: PAINTER_DASH_RANGE 2, PAINTER_DASH_COOLDOWN 5.

### 8. Painter dash over walls — adopted (cooldown 5 → 7)
`R-strong-boss` against the same bot without the jump (`-nojump`) and without painter dash (`-nopdash`), win rate over
the whole pool, 200 seeds x both sides in league 2 and 60 in league 3:

| Cooldown | L2 jump | L2 no jump | L2 no dash | L3 jump | L3 no jump | L3 no dash | boss3 vs boss2 (L3) |
|---|---|---|---|---|---|---|---|
| 5 | 74.5% | 39.8% | 11.3% | 76.0% | 39.2% | 8.8% | 61.7% |
| 6 | 71.4% | 40.9% | 16.3% | 77.3% | 35.8% | 9.6% | 65.8% |
| 7 | 70.8% | 42.0% | 16.4% | 67.9% | 50.8% | 13.3% | 69.2% |

The jump is a skill worth learning; 7 keeps it from dominating and spreads the bosses best. Coverage (74% L2, 79% L3)
and painter downtime (6-7%) do not change.
