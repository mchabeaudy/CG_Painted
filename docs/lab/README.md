# Game-design lab — results

> The roles variant of experiment 4 (BOMB + DASH + SWAP, no BARRIER, no crates) is now the real game:
> see docs/DESIGN.md. The variant options (`RuleOptions`, amplifier, crates, barrier) were removed from the
> engine; the lab code was reduced to `Lab rr / mirror` with `RoleBot` on the real rules, so the commands
> quoted in the files below (`-Droles=...`, `Lab validate`, the ParamBot bot names) no longer exist.

Measurements made with the in-process lab (`src/test/java/com/codingame/game/lab/`, entry point `Lab.java`,
modes `rr` / `mirror` / `validate`). Raw numbers are in the `exp*.txt` files next to this one. Win rates count
draws as half; "mirror" runs give team 1 the symmetric image of team 0 (fairness probe).

| # | Experiment | Verdict |
|---|---|---|
| 1–2 | Baseline 2v2 (cooldown 5, stun 2): bot pool, fairness, bomb vs PAINT, ally mechanics, map coverage | Engine fair; bomb dominant; relay / duo / wake-up unused |
| 3 | Automatic relay + charged bomb ("amplifier") | Rejected |
| 4 | Roles: painter (auto-paint, no bomb) + attacker (BOMB, DASH, BARRIER, SWAP) | **Adopted** (BOMB + DASH + SWAP) |
| 5 | Destructible / pushable crates (replacing BARRIER) | Rejected |

## 1–2. Baseline (exp1.txt, exp2.txt)
- Engine fairness: perfect (900 mirror games, 900 draws) once `MOVE x y` ties were made team-relative.
- Bomb ≈ 3 squares per use vs 1 for PAINT; bombs made 64–85% of the paint; a pure painter wins ~4%.
- Stealing is the heart of the game (55–80% of gained squares are taken from the enemy).
- Relay 0.2–1 / game, wake-up 0.1–0.9 / game, duo 0.5–2 squares / game: no measurable gain; deliberate duo loses.
- No degenerate strategy (stun-lock, camping, spawn-kill). Clear skill ladder (random 3.5%, boss1 28%, boss2 78%).
- Owner decisions after this: bomb cooldown 5 → 7, stun 2 → 3; bosses bomb from their own square.

## 3. Amplifier (exp3_amplifier.txt) — rejected
A team bomb passes through allies and becomes charged (bigger cone). Triggers often (5 / game in L2, 13 in L3)
but mostly by accident; exploiting it gives 48–55%; deliberate amplification teams lose (28–53%); leader at
turn 90 wins more often (71% → 82%): less suspense.

## 4. Roles (exp4_roles.txt) — adopted
Players 0/1 = painters (auto-paint their square every turn, no bomb), players 2/3 = attackers (no paint).
Final tuning "T3": BOMB cooldown 7; DASH cooldown 3, range 4, stun 1 turn, a tackled painter does not paint
that turn; SWAP cooldown 6; BARRIER cooldown 6 / 8 turns.
- Both roles matter: an idle attacker loses 96–98%; paint share painter 60% / attacker (bombs) 40%.
- Skill in both roles: strong vs weak painter 82–90%, strong vs weak attacker 67–72%.
- No stun-lock: a painter cannot paint 2–4% of its turns, episodes ≈ 1.2 turns.
- DASH is the only kit action with real interaction (3–6 tackles / game); SWAP small gain; BARRIER ≈ 0 → dropped.
- Known weakness: the pure territory-bomber attacker style dominates hunter / bodyguard styles.
- Maps for 70–80% coverage: about 13–15 × 8–10 (L2) and 17–21 × 12–14 (L3) (odd widths).

## 5. Crates (exp5_crates.txt) — rejected
HP 3, pushable by attackers, `HIT`, bombs and DASH damage them. Used < 1 time per game, 50% win rate when used
(no gain), attacker style spread unchanged, costs 4–8 points of coverage. No degenerate use either.
