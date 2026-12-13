package com.codingame.game.lab;

import com.codingame.game.BossArena;
import com.codingame.game.GameSetup;
import com.codingame.game.League;
import com.codingame.game.action.ActionParser;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.map.MapSpec;
import com.codingame.game.model.Board;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.WakeUp;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/**
 * Balance lab: in-process 2 vs 2 games between a pool of scripted bots (same maps and seeds as
 * {@link BossArena}), with design metrics: win rates, margins, lead changes, when the game is
 * decided, steals, bombs, stuns, relays, duo paints, wake-ups, bomb efficiency, corridor use.
 *
 * <pre>
 * Usage:
 *   Lab rr level seeds bot,bot,...     round robin, every pair on every seed, both sides
 *   Lab mirror level seeds bot,...     identical bots on both teams: side fairness and game shape
 *   Lab validate level seeds           ParamBot.boss(level) plays exactly like config/levelN/Boss.java
 *   Lab bots                           list the bot names
 * -Dlab.mirrorTeam1=true: team 1 bots see the board through the map symmetry (engine fairness probe).
 * -Dlab.threads=N, -Dlab.width=a-b -Dlab.height=a-b override the map size range of the league.
 * -Damp=v1|v2 [-Damp.shape=square] [-Damp.stack=true] [-Damp.cooldown=N]: amplifier rule variant (RuleOptions,
 *   docs/lab/exp3_amplifier.txt); bot mods noamp, ampteam, aw=, ampwalk, nostay, noaim, trust=; bots ampteam, cannon.
 * -Droles=pa|pb [-Dattpaint=true] [-Dkit=dash,barrier,swap|none] [-Dcd.dash=N -Dcd.barrier=N -Dcd.swap=N
 *   -Dbarrier.turns=N -Ddash.range=N -Ddash.stun=N -Ddash.cancel=true]: roles variant (RuleOptions.Roles,
 *   docs/lab/exp4_roles.txt); bots R-&lt;strong|weak&gt;-&lt;boss|hunter|terr|guard|weak|idle&gt;[-nodash|-nobarrier|-noswap|-nobomb].
 * -Dcrates=N [-Dcrate.hp=3 -Dcrate.push=false -Dcrate.connected=0.85 -Dcrate.mouth=false -Dcrate.detour=N] (with -Droles, and
 *   normally -Dkit=dash,swap): crates variant (RuleOptions.Roles.Crates, CratePlacer, docs/lab/exp5_crates.txt); bots
 *   R-...-nocrate (ignores crates) and R-...-cplus (values crates 3x); crate positions go to the bots as 3 trailing
 *   lines per turn (count, then "x y hp").
 * </pre>
 */
public final class Lab {

    static final String[] ALL = {"boss1", "boss2", "boss3", "painter", "bomber", "hunter", "sniper", "relay",
            "pair", "pairbomb", "camper", "wake", "random", "ampteam", "cannon", "R-strong-boss"};

    private Lab() {
    }

    /** Bot factory; bomb features are switched off in league 1 (no BOMB command). */
    static Supplier<LabBot> bot(String fullName, int level, long seed) {
        String[] mods = fullName.split("\\+");
        String name = mods[0];
        if (mods.length > 1) { // name+mod+mod...: knobs on top of a ParamBot style
            ParamBot base = (ParamBot) bot(name, level, seed).get();
            ParamBot.Config c = base.cfg.copy();
            for (int i = 1; i < mods.length; i++) {
                String[] kv = mods[i].split("=");
                double x = kv.length > 1 ? Double.parseDouble(kv[1]) : 0;
                switch (kv[0]) {
                    case "duo": c.duo = true; break;
                    case "noduo": c.duo = false; break;
                    case "team": c.teamwork = true; break;
                    case "noteam": c.teamwork = false; break;
                    case "relay": c.relay = level >= 2; break;
                    case "norelay": c.relay = false; break;
                    case "pass": c.pass = level >= 2; c.relay = level >= 2; break;
                    case "wake": c.wake = true; break;
                    case "hunter": c.hunter = level >= 2; break;
                    case "nobomb": c.bombs = false; break;
                    case "bmin": c.bombMin = x; break;
                    case "hit": c.hitScale = x; break;
                    case "ev": c.enemyValue = x; break;
                    case "fr": c.foreignRegion = x; break;
                    case "half": c.enemyHalf = x; break;
                    case "local": c.localBomb = true; break;
                    case "noamp": c.amp = false; c.ampTeam = false; break;
                    case "amp": c.amp = LabRules.AMP; break;
                    case "ampteam": c.amp = LabRules.AMP; c.ampTeam = LabRules.AMP; break;
                    case "aw": c.ampWeight = x; break;
                    case "ampwalk": c.ampWalk = LabRules.AMP; break;
                    case "nostay": c.ampStay = false; break;
                    case "trust": c.ampTrust = x; break;
                    case "noaim": c.ampAim = false; break;
                    case "lvl": c.level = (int) x; break;
                    default: throw new IllegalArgumentException(mods[i]);
                }
            }
            return () -> new ParamBot(c);
        }
        if (fullName.startsWith("R-")) { // R-<painter strong|weak>-<attacker style>[-mod...]
            String[] p = fullName.split("-");
            ParamBot.Config rc = ParamBot.bossConfig(Math.min(level, 2));
            rc.seed = seed;
            rc.relay = false;
            java.util.Set<String> m = new java.util.HashSet<>(java.util.Arrays.asList(p).subList(3, p.length));
            return () -> new RoleBot(rc.copy(), p[1], p[2], m);
        }
        boolean bombs = level >= 2;
        ParamBot.Config base = ParamBot.bossConfig(Math.min(level, 2));
        base.bombs &= bombs;
        base.seed = seed;
        ParamBot.Config c = base.copy();
        if (name.startsWith("pair-")) { // pair-R-min[-b]: rendezvous distance, duo threshold, b = with bombs
            String[] p = name.split("-");
            ParamBot.Config pc = base.copy();
            pc.bombs = bombs && p.length > 3;
            pc.enemyValue = 2;
            return () -> new PairBot(pc, Integer.parseInt(p[1]), Double.parseDouble(p[2]));
        }
        switch (name) {
            case "boss1":
            case "boss2":
            case "boss3": {
                ParamBot.Config b = ParamBot.bossConfig(name.charAt(4) - '0');
                b.bombs &= bombs;
                b.relay &= bombs;
                return () -> new ParamBot(b);
            }
            case "painter": // boss engine, never bombs (still dodges)
                c.bombs = false;
                break;
            case "bomber": // boss + fires at any enemy in line asap
                c.hunter = bombs;
                break;
            case "hunter": // only bombs at enemy robots, never paint bombs
                c.hunter = bombs;
                c.onlyHits = true;
                break;
            case "sniper": // fuse cones on paint, never aims at robots
                c.hitScale = 0;
                c.bombMin = 2.0;
                break;
            case "relay": // boss3 teamwork + relays + deliberate passes to allies
                c = ParamBot.bossConfig(3);
                c.bombs &= bombs;
                c.relay = bombs;
                c.pass = bombs;
                break;
            case "teamwork": // boss3 config without the passes
                c = ParamBot.bossConfig(3);
                c.bombs &= bombs;
                c.relay &= bombs;
                break;
            case "pair": { // duo sweeping pair, no bombs
                ParamBot.Config p = base.copy();
                p.bombs = false;
                return () -> new PairBot(p, 8, 2.0);
            }
            case "pairbomb": { // duo sweeping pair with the boss bombs as fallback
                ParamBot.Config p = base.copy();
                return () -> new PairBot(p, 8, 2.0);
            }
            case "camper": // stays home, shoots at intruders
                c.enemyHalf = 0;
                c.hunter = bombs;
                break;
            case "wake": // boss + walks to stunned allies
                c.wake = true;
                break;
            case "noisy": // boss with 20% random moves
                c.noise = 0.2;
                break;
            case "random":
                return () -> new RandomLabBot(seed, bombs);
            case "ampteam": { // deliberate amplifier team: boss of the level + walks into ally lanes
                ParamBot.Config a = ParamBot.bossConfig(Math.min(level, 3));
                a.bombs &= bombs;
                a.relay &= bombs;
                a.amp = LabRules.AMP;
                a.ampTeam = LabRules.AMP;
                return () -> new ParamBot(a);
            }
            case "cannon": { // amplifier spot weighted far above painting (parked amplifier cannon)
                ParamBot.Config a = ParamBot.bossConfig(Math.min(level, 3));
                a.bombs &= bombs;
                a.relay &= bombs;
                a.amp = LabRules.AMP;
                a.ampTeam = LabRules.AMP;
                a.ampWeight = 2.0;
                return () -> new ParamBot(a);
            }
            default:
                throw new IllegalArgumentException("unknown bot " + name);
        }
        ParamBot.Config f = c;
        f.seed = seed;
        return () -> new ParamBot(f);
    }

    // ------------------------------------------------------------------ one game

    /** Metrics of one game, per team. */
    static final class Game {

        String[] names = new String[2];
        int[] scores = new int[2];
        int paintable;
        int leadChanges;
        int decidedTurn;
        /** Sign of the score difference (team 0 - team 1) at turns 25, 50, 75, 90. */
        int[] leaderAt = new int[4];
        int[] steals = new int[2];
        int[] gains = new int[2];
        int[] bombs = new int[2];
        int[] relays = new int[2];
        int[] enemyStuns = new int[2];
        int[] friendlyStuns = new int[2];
        int[] wakeUps = new int[2];
        int[] duoSquares = new int[2];
        int[] paintCommands = new int[2];
        int[] paintCells = new int[2];
        int[] bombCells = new int[2];
        int[] stunnedTurns = new int[2];
        int[] corridorTurns = new int[2];
        /** Amplifier variant: teammate passes, charged explosions, squares painted by charged bombs, passes by a
         * robot standing on a square where it already amplified (parked cannon). */
        int[] amps = new int[2];
        int[] chargedBlasts = new int[2];
        int[] chargedCells = new int[2];
        int[] repeatAmps = new int[2];
        int[] robotTurns = new int[2];
        double corridorShare;
        String map;
        /** Roles variant: per team metrics, see Agg.XN names. */
        double[][] x = new double[2][Agg.XN.length];
        int[] playerScore = new int[4];
        int[] playerGains = new int[4];

        int winner() {
            return Integer.compare(scores[0], scores[1]);
        }
    }

    static MapSpec spec(int level) {
        MapSpec s = League.of(level).getMapSpec();
        int[] w = range(System.getProperty("lab.width"), s.minWidth, s.maxWidth);
        int[] h = range(System.getProperty("lab.height"), s.minHeight, s.maxHeight);
        return new MapSpec(w[0], w[1], h[0], h[1], s.robotsPerPlayer, s.portals, s.styles);
    }

    static int[] range(String value, int min, int max) {
        if (value == null) {
            return new int[] {min, max};
        }
        String[] p = value.split("-");
        return new int[] {Integer.parseInt(p[0]), Integer.parseInt(p[p.length - 1])};
    }

    static Game play(int level, long seed, String name0, String name1) {
        MapSpec spec = spec(level);
        GeneratedMap map = MapGenerator.generate(new Random(seed), spec);
        int k = spec.robotsPerPlayer;
        GameState state = GameSetup.createState(map, k);
        state.setOptions(LabRules.options());
        Board board = state.getBoard();
        Game g = new Game();
        Map<Integer, com.codingame.game.model.Bomb> bombById = new java.util.HashMap<>();
        java.util.Set<Long> ampSquares = new java.util.HashSet<>();
        g.names[0] = name0;
        g.names[1] = name1;
        g.paintable = board.paintableCount();
        g.map = map.getStyle() + " " + map.getWidth() + "x" + map.getHeight();
        boolean[][] corridor = new boolean[board.getHeight()][board.getWidth()];
        int corridors = 0;
        for (Point p : board.points()) {
            if (!board.isWalkable(p)) {
                continue;
            }
            int n = 0;
            for (Direction d : Direction.values()) {
                n += board.isWalkable(p.add(d)) ? 1 : 0;
            }
            if (n <= 2) {
                corridor[p.getY()][p.getX()] = true;
                corridors++;
            }
        }
        g.corridorShare = corridors / (double) g.paintable;
        if (LabRules.CRATES > 0) {
            CratePlacer.place(state, map, LabRules.CRATES, LabRules.CRATE_HP, seed);
        }
        LabBot[] bots = new LabBot[Rules.PLAYER_COUNT];
        for (int p = 0; p < Rules.PLAYER_COUNT; p++) {
            bots[p] = bot(Rules.team(p) == 0 ? name0 : name1, level, seed * 31 + p).get();
            if (Boolean.getBoolean("lab.mirrorTeam1") && Rules.team(p) == 1) {
                bots[p] = new MirrorBot(bots[p], map.getSymmetry() == com.codingame.game.map.Symmetry.ROTATE_180);
            }
            List<String> initLines = new ArrayList<>(GameSetup.initialInput(state, p, k));
            if (LabRules.ROLES_ON) {
                initLines.add("ROLE " + (p < 2 ? 0 : 1));
            }
            bots[p].init(initLines);
        }
        RoleStats rs = LabRules.ROLES_ON ? new RoleStats(state, g, k) : null;
        int leader = 0;
        for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
            for (int p = 0; p < Rules.PLAYER_COUNT; p++) {
                List<String> out = bots[p].turn(withCrates(state, withRoles(state, withCharges(state, GameSetup.turnInput(state, p, turn)))));
                List<Robot> mine = state.robotsOf(p);
                for (int i = 0; i < k; i++) {
                    try {
                        mine.get(i).setAction(ActionParser.parse(out.get(i), LabRules.ROLES_ON ? 99 : level));
                    } catch (Exception e) {
                        throw new IllegalStateException(g.names[p % 2] + ": " + out.get(i), e);
                    }
                }
            }
            for (Robot robot : state.getRobots()) {
                int team = robot.getTeam();
                g.robotTurns[team]++;
                if (robot.isStunned()) {
                    g.stunnedTurns[team]++;
                }
                Point pos = robot.getPosition();
                if (corridor[pos.getY()][pos.getX()]) {
                    g.corridorTurns[team]++;
                }
            }
            if (rs != null) {
                rs.beforeTurn(state);
            }
            state.getBombs().forEach(b -> bombById.put(b.getId(), b));
            Map<Integer, Integer> passesBefore = new java.util.HashMap<>();
            state.getBombs().forEach(b -> passesBefore.put(b.getId(), b.getPasses()));
            TurnResult r = state.playTurn(turn);
            if (rs != null) {
                rs.afterTurn(state, r, turn);
            }
            if (LabRules.AMP) {
                for (com.codingame.game.model.event.BombMove m : r.getBombMoves()) {
                    com.codingame.game.model.Bomb b = bombById.get(m.getBombId());
                    Optional<Robot> on = state.robotAt(m.getTo());
                    if (b != null && on.isPresent() && on.get().getTeam() == b.getTeam()) {
                        boolean exploded = r.getExplosions().stream().anyMatch(
                                e -> e.getBombId() == b.getId() && e.getImpact().equals(m.getTo())
                                        && e.getSubStep() == m.getSubStep() && e.getCause() != Explosion.Cause.FUSE);
                        if (!exploded) {
                            g.amps[b.getTeam()]++;
                            long key = on.get().getId() * 100000L + m.getTo().getY() * 1000L + m.getTo().getX();
                            if (!ampSquares.add(key)) {
                                g.repeatAmps[b.getTeam()]++;
                            }
                        }
                    }
                }
            }
            for (Explosion e : r.getExplosions()) {
                int team = Rules.team(e.getPlayer());
                g.bombCells[team] += e.getPainted().size();
                com.codingame.game.model.Bomb eb = bombById.get(e.getBombId());
                if (eb != null && eb.getCharge() > 0) {
                    g.chargedBlasts[team]++;
                    g.chargedCells[team] += e.getPainted().size();
                }
                for (int id : e.getStunnedRobotIds()) {
                    if (Rules.sameTeam(state.getRobot(id).getOwner(), e.getPlayer())) {
                        g.friendlyStuns[team]++;
                    } else {
                        g.enemyStuns[team]++;
                    }
                }
            }
            r.getLaunches().forEach(l -> g.bombs[Rules.team(l.getPlayer())]++);
            r.getRelays().forEach(l -> g.relays[Rules.team(l.getNewOwner())]++);
            for (WakeUp w : r.getWakeUps()) {
                g.wakeUps[state.getRobot(w.getRobotId()).getTeam()]++;
            }
            for (PaintEvent e : r.getPaints()) {
                int team = Rules.team(e.getPlayer());
                if (e.isDuo()) {
                    g.duoSquares[team] += e.isPainted() ? 1 : 0;
                } else {
                    g.paintCommands[team]++;
                }
                g.paintCells[team] += e.isPainted() ? 1 : 0;
            }
            for (SquareChange c : r.getChanges()) {
                Cell after = c.getAfter();
                Cell before = c.getBefore();
                if (!after.isPaintable() || after.getOwner() < 0) {
                    continue;
                }
                int team = after.getTeam();
                if (before.getOwner() >= 0 && before.getTeam() == team) {
                    continue;
                }
                g.gains[team]++;
                g.playerGains[after.getOwner()]++;
                if (before.getOwner() >= 0) {
                    g.steals[team]++;
                }
            }
            int diff = state.teamScore(0) - state.teamScore(1);
            int newLeader = Integer.signum(diff);
            if (newLeader != 0 && newLeader != leader) {
                if (leader != 0) {
                    g.leadChanges++;
                }
                leader = newLeader;
                g.decidedTurn = turn;
            }
            int idx = turn == 25 ? 0 : turn == 50 ? 1 : turn == 75 ? 2 : turn == 90 ? 3 : -1;
            if (idx >= 0) {
                g.leaderAt[idx] = Integer.signum(diff);
            }
        }
        state.clearBarriers();
        if (rs != null) {
            rs.finish(state);
        }
        for (int p = 0; p < 4; p++) {
            g.playerScore[p] = state.score(p);
        }
        g.scores[0] = state.teamScore(0);
        g.scores[1] = state.teamScore(1);
        return g;
    }

    /** Roles variant: appends role and kit cooldowns (dash barrier swap) to each robot line. */
    static List<String> withRoles(GameState state, List<String> lines) {
        if (!LabRules.ROLES_ON) {
            return lines;
        }
        List<String> out = new ArrayList<>(lines);
        int start = 2 + state.getBoard().getHeight() + 1;
        List<Robot> rl = state.getRobots();
        for (int i = 0; i < rl.size(); i++) {
            Robot rb = rl.get(i);
            out.set(start + i, out.get(start + i) + " " + rb.getDashCooldown() + " " + rb.getBarrierCooldown() + " "
                    + rb.getSwapCooldown());
        }
        return out;
    }

    /** Crates variant (lab protocol): appends "n" then n lines "x y hp" after the bomb lines. */
    static List<String> withCrates(GameState state, List<String> lines) {
        if (LabRules.CRATES <= 0) {
            return lines;
        }
        List<String> out = new ArrayList<>(lines);
        List<int[]> crates = state.crates();
        out.add(Integer.toString(crates.size()));
        crates.forEach(c -> out.add(c[0] + " " + c[1] + " " + c[2]));
        return out;
    }

    /** Amplifier variant: appends each bomb's charge to its input line (the protocol of the variant). */
    static List<String> withCharges(GameState state, List<String> lines) {
        if (!LabRules.AMP || state.getBombs().isEmpty()) {
            return lines;
        }
        List<String> out = new ArrayList<>(lines);
        int n = state.getBombs().size();
        int start = out.size() - n;
        for (int i = 0; i < n; i++) {
            out.set(start + i, out.get(start + i) + " " + state.getBombs().get(i).getCharge());
        }
        return out;
    }

    // ------------------------------------------------------------------ aggregates

    /** Sums of the metrics of one bot over its games (seen from its team). */
    static final class Agg {

        double games, wins, margin, absMargin, steals, gains, bombs, relays, enemyStuns, friendlyStuns, wakeUps,
                duo, paintCommands, paintCells, bombCells, stunnedTurns, corridorTurns, robotTurns, corridorShare,
                coverage, leadChanges, decided, close, amps, chargedBlasts, chargedCells, repeatAmps, lead90, lead90n;
        double[] leaderRight = new double[4];

        static final String[] XN = {"pTurns", "pStunTurns", "episodes", "maxStun", "lock", "pStunBomb", "pStunDash",
                "aStunBomb", "aStunDash", "dash", "tackle", "barrier", "swap", "boxed", "boxedBar", "camp", "pPaints",
                "pWasted", "aTurns", "aStunTurns",
                "push", "hit", "dmgHit", "dmgBomb", "dmgDash", "destroyed", "crateEnd", "confP", "split", "boxedCrate",
                "wastedHit", "crateTurns"};
        static final int PTURNS = 0, PSTUN_TURNS = 1, EPIS = 2, MAXSTUN = 3, LOCK = 4, PSTUN_BOMB = 5, PSTUN_DASH = 6,
                ASTUN_BOMB = 7, ASTUN_DASH = 8, DASH = 9, TACKLE = 10, BARRIER = 11, SWAP = 12, BOXED = 13,
                BOXED_BAR = 14, CAMP = 15, PPAINTS = 16, PWASTED = 17, ATURNS = 18, ASTUN_TURNS = 19,
                PUSH = 20, HIT = 21, DMG_HIT = 22, DMG_BOMB = 23, DMG_DASH = 24, DESTROYED = 25, CRATE_END = 26,
                CONF_P = 27, SPLIT = 28, BOXED_CRATE = 29, WASTED_HIT = 30, CRATE_TURNS = 31;
        double[] x = new double[XN.length];
        double painterCells, attackerCells, painterGains, attackerGains;

        String crateLine() {
            double n = games;
            return String.format(Locale.ROOT,
                    "CRATES/game pushes %5.2f dmg: hit %4.2f bomb %4.2f dash %4.2f destroyed %4.2f left@end %4.2f wastedHit %4.2f"
                            + " | mapSplit %4.1f%% of turns, painterConfined(<60%% of map) %4.1f%% of painter turns, boxedPainter(crate) %5.2f turns/game",
                    x[PUSH] / n, x[DMG_HIT] / n, x[DMG_BOMB] / n, x[DMG_DASH] / n, x[DESTROYED] / n, x[CRATE_END] / n,
                    x[WASTED_HIT] / n, 100 * x[SPLIT] / Math.max(1, x[CRATE_TURNS]),
                    100 * x[CONF_P] / Math.max(1, x[PTURNS]), x[BOXED_CRATE] / n);
        }

        String roleLine() {
            double n = games;
            double tc = Math.max(1, painterCells + attackerCells);
            return String.format(Locale.ROOT,
                    "ROLES cells painter %4.1f%% attacker %4.1f%% | new-cell gains painter %4.1f%% | stunsOnPainter/game bomb %4.2f dash %4.2f"
                            + " | stunsOnAttacker bomb %4.2f dash %4.2f | painterStunned %4.1f%% of turns, episodes/game %4.2f avgLen %4.2f"
                            + " avgMaxStreak %4.2f lockGames(>=6) %4.1f%% | kit/game dash %4.2f tackles %4.2f barrier %4.2f swap %4.2f"
                            + " | boxedPainterTurns %4.2f (withBarrier %4.2f) | campTurns %4.2f | painterWasted %4.1f%% | aStunned %4.1f%%",
                    100 * painterCells / tc, 100 * attackerCells / tc,
                    100 * painterGains / Math.max(1, painterGains + attackerGains), x[PSTUN_BOMB] / n, x[PSTUN_DASH] / n,
                    x[ASTUN_BOMB] / n, x[ASTUN_DASH] / n, 100 * x[PSTUN_TURNS] / Math.max(1, x[PTURNS]), x[EPIS] / n,
                    x[PSTUN_TURNS] / Math.max(1, x[EPIS]), x[MAXSTUN] / n, 100 * x[LOCK] / n, x[DASH] / n, x[TACKLE] / n,
                    x[BARRIER] / n, x[SWAP] / n, x[BOXED] / n, x[BOXED_BAR] / n, x[CAMP] / n,
                    100 * x[PWASTED] / Math.max(1, x[PPAINTS]), 100 * x[ASTUN_TURNS] / Math.max(1, x[ATURNS]));
        }

        void add(Game g, int team) {
            int o = 1 - team;
            int outcome = team == 0 ? g.winner() : -g.winner();
            games++;
            wins += outcome > 0 ? 1 : outcome == 0 ? 0.5 : 0;
            double m = (g.scores[team] - g.scores[o]) / (double) g.paintable;
            margin += m;
            absMargin += Math.abs(m);
            close += Math.abs(m) <= 0.05 ? 1 : 0;
            steals += g.steals[team];
            gains += g.gains[team];
            bombs += g.bombs[team];
            relays += g.relays[team];
            enemyStuns += g.enemyStuns[team];
            friendlyStuns += g.friendlyStuns[team];
            wakeUps += g.wakeUps[team];
            duo += g.duoSquares[team];
            paintCommands += g.paintCommands[team];
            paintCells += g.paintCells[team];
            bombCells += g.bombCells[team];
            stunnedTurns += g.stunnedTurns[team];
            corridorTurns += g.corridorTurns[team];
            robotTurns += g.robotTurns[team];
            corridorShare += g.corridorShare;
            coverage += (g.scores[0] + g.scores[1]) / (double) g.paintable;
            leadChanges += g.leadChanges;
            decided += g.decidedTurn;
            for (int i = 0; i < 4; i++) {
                leaderRight[i] += g.winner() != 0 && g.leaderAt[i] == g.winner() ? 1 : 0;
            }
            for (int i = 0; i < XN.length; i++) {
                x[i] += g.x[team][i];
            }
            painterCells += g.playerScore[team];
            attackerCells += g.playerScore[team + 2];
            painterGains += g.playerGains[team];
            attackerGains += g.playerGains[team + 2];
            amps += g.amps[team];
            chargedBlasts += g.chargedBlasts[team];
            chargedCells += g.chargedCells[team];
            repeatAmps += g.repeatAmps[team];
            if (g.leaderAt[3] != 0) { // who leads at 90 wins, among games with a leader at 90
                lead90n++;
                lead90 += g.winner() == g.leaderAt[3] ? 1 : 0;
            }
        }

        String ampLine() {
            double n = games;
            return String.format(Locale.ROOT,
                    "amp/game %4.2f chargedBlasts/game %4.2f chargedPaint %4.1f%% of team paint (%4.1f%% of bomb paint)"
                            + " repeatAmp %4.1f%% lead90wins %4.1f%% paintShare %4.1f%%",
                    amps / n, chargedBlasts / n, 100 * chargedCells / Math.max(1, paintCells + bombCells),
                    100 * chargedCells / Math.max(1, bombCells), 100 * repeatAmps / Math.max(1, amps),
                    100 * lead90 / Math.max(1, lead90n), 100 * paintCells / Math.max(1, paintCells + bombCells));
        }

        String line(String name) {
            double n = games;
            return String.format(Locale.ROOT,
                    "%-9s win %5.1f%% marg %+5.1f%% |m| %4.1f%% close %3.0f%% | steal %4.1f%% bombs %4.1f stunE %4.1f"
                            + " stunF %3.1f relay %4.1f wake %4.1f duo %5.1f | PAINTs %4.1f cells/PAINT %4.2f cells/bomb %4.2f"
                            + " bombShare %4.1f%% | stunned %4.1f%% corr %4.1f%% (map %4.1f%%) | cov %4.1f%% leadCh %4.1f"
                            + " decided t%4.1f lead@25/50/75/90 %3.0f/%3.0f/%3.0f/%3.0f%%",
                    name, 100 * wins / n, 100 * margin / n, 100 * absMargin / n, 100 * close / n,
                    100 * steals / Math.max(1, gains), bombs / n, enemyStuns / n, friendlyStuns / n, relays / n,
                    wakeUps / n, duo / n, paintCommands / n, paintCells / Math.max(1, paintCommands), bombCells / Math.max(1, bombs),
                    100 * bombCells / Math.max(1, bombCells + paintCells), 100 * stunnedTurns / robotTurns,
                    100 * corridorTurns / robotTurns, 100 * corridorShare / n, 100 * coverage / n, leadChanges / n,
                    decided / n, 100 * leaderRight[0] / n, 100 * leaderRight[1] / n, 100 * leaderRight[2] / n,
                    100 * leaderRight[3] / n);
        }
    }

    static List<Game> run(int level, int seeds, List<String[]> pairs) throws Exception {
        int threads = Integer.getInteger("lab.threads", Runtime.getRuntime().availableProcessors());
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Game>> futures = new ArrayList<>();
        for (String[] pair : pairs) {
            for (int n = 0; n < seeds; n++) {
                long seed = BossArena.seed(level, n);
                futures.add(pool.submit(() -> play(level, seed, pair[0], pair[1])));
                if (!pair[0].equals(pair[1]) || Boolean.getBoolean("lab.bothSides")) {
                    futures.add(pool.submit(() -> play(level, seed, pair[1], pair[0])));
                }
            }
        }
        List<Game> games = new ArrayList<>();
        for (Future<Game> f : futures) {
            games.add(f.get());
        }
        pool.shutdown();
        return games;
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "bots";
        switch (mode) {
            case "rr": {
                int level = Integer.parseInt(args[1]);
                int seeds = Integer.parseInt(args[2]);
                String[] names = args[3].split(",");
                List<String[]> pairs = new ArrayList<>();
                for (int i = 0; i < names.length; i++) {
                    for (int j = i + 1; j < names.length; j++) {
                        pairs.add(new String[] {names[i], names[j]});
                    }
                }
                List<Game> games = run(level, seeds, pairs);
                Map<String, Agg> per = new LinkedHashMap<>();
                double[][] wins = new double[names.length][names.length];
                double[][] count = new double[names.length][names.length];
                List<String> order = List.of(names);
                for (String n : names) {
                    per.put(n, new Agg());
                }
                for (Game g : games) {
                    for (int t = 0; t < 2; t++) {
                        per.get(g.names[t]).add(g, t);
                        int i = order.indexOf(g.names[t]), j = order.indexOf(g.names[1 - t]);
                        int outcome = t == 0 ? g.winner() : -g.winner();
                        wins[i][j] += outcome > 0 ? 1 : outcome == 0 ? 0.5 : 0;
                        count[i][j]++;
                    }
                }
                System.out.printf("league %d, %d seeds x 2 sides per pair (row win %% vs column) [%s]%n", level, seeds,
                        LabRules.describe());
                StringBuilder head = new StringBuilder(String.format("%-9s", ""));
                for (String n : names) {
                    head.append(String.format("%9s", n));
                }
                System.out.println(head.append("      avg"));
                for (int i = 0; i < names.length; i++) {
                    StringBuilder row = new StringBuilder(String.format("%-9s", names[i]));
                    double sum = 0;
                    for (int j = 0; j < names.length; j++) {
                        if (i == j) {
                            row.append(String.format("%9s", "-"));
                        } else {
                            double w = 100 * wins[i][j] / count[i][j];
                            sum += w;
                            row.append(String.format(Locale.ROOT, "%9.0f", w));
                        }
                    }
                    System.out.println(row.append(String.format(Locale.ROOT, "%9.1f", sum / (names.length - 1))));
                }
                per.forEach((n, a) -> System.out.println(a.line(n) + "\n          " + a.ampLine()
                        + (LabRules.ROLES_ON ? "\n          " + a.roleLine() : "")
                        + (LabRules.CRATES > 0 ? "\n          " + a.crateLine() : "")));
                break;
            }
            case "mirror": {
                int level = Integer.parseInt(args[1]);
                int seeds = Integer.parseInt(args[2]);
                for (String n : args[3].split(",")) {
                    List<Game> games = run(level, seeds, List.<String[]>of(new String[] {n, n}));
                    Agg team0 = new Agg();
                    Agg all = new Agg();
                    int draws = 0;
                    for (Game g : games) {
                        team0.add(g, 0);
                        all.add(g, 0);
                        all.add(g, 1);
                        draws += g.winner() == 0 ? 1 : 0;
                    }
                    System.out.printf(Locale.ROOT, "L%d mirror %-9s team0 win %.1f%% (draws %d/%d) [%s]%n", level, n,
                            100 * team0.wins / team0.games, draws, games.size(), LabRules.describe());
                    System.out.println("   " + all.line(n));
                    System.out.println("   " + all.ampLine());
                    if (LabRules.ROLES_ON) {
                        System.out.println("   " + all.roleLine());
                    }
                    if (LabRules.CRATES > 0) {
                        System.out.println("   " + all.crateLine());
                    }
                }
                break;
            }
            case "validate":
                validate(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
                break;
            default:
                System.out.println(String.join(" ", ALL) + " teamwork noisy");
        }
    }

    /** Plays games with ParamBot.boss(level) and compares every answer of player 0 with the real boss. */
    static void validate(int level, int seeds) throws Exception {
        Path work = Files.createTempDirectory("labvalidate");
        List<String> command = BossArena.compile(Paths.get("config", "level" + level, "Boss.java"), work);
        int mismatches = 0;
        int answers = 0;
        for (int n = 0; n < seeds; n++) {
            long seed = BossArena.seed(level, n);
            MapSpec spec = League.of(level).getMapSpec();
            GeneratedMap map = MapGenerator.generate(new Random(seed), spec);
            int k = spec.robotsPerPlayer;
            GameState state = GameSetup.createState(map, k);
            LabBot[] bots = new LabBot[4];
            Process process = new ProcessBuilder(command).start();
            PrintWriter out = new PrintWriter(process.getOutputStream());
            BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()));
            for (int p = 0; p < 4; p++) {
                bots[p] = ParamBot.boss(level);
                bots[p].init(GameSetup.initialInput(state, p, k));
            }
            GameSetup.initialInput(state, 0, k).forEach(out::println);
            for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
                for (int p = 0; p < 4; p++) {
                    List<String> input = GameSetup.turnInput(state, p, turn);
                    List<String> answer = bots[p].turn(input);
                    if (p == 0) {
                        input.forEach(out::println);
                        out.flush();
                        for (int i = 0; i < k; i++) {
                            String real = in.readLine();
                            answers++;
                            if (!real.trim().equals(answer.get(i))) {
                                mismatches++;
                                if (mismatches < 5) {
                                    System.out.println("seed " + n + " turn " + turn + ": boss '" + real + "' lab '"
                                            + answer.get(i) + "'");
                                }
                            }
                        }
                    }
                    List<Robot> mine = state.robotsOf(p);
                    for (int i = 0; i < k; i++) {
                        mine.get(i).setAction(ActionParser.parse(answer.get(i), level));
                    }
                }
                state.playTurn(turn);
            }
            process.destroyForcibly();
        }
        System.out.println("level " + level + ": " + mismatches + " mismatches out of " + answers + " answers");
    }
}
