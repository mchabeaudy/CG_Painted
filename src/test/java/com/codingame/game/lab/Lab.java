package com.codingame.game.lab;

import com.codingame.game.BossArena;
import com.codingame.game.GameSetup;
import com.codingame.game.League;
import com.codingame.game.action.ActionParser;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.map.MapSpec;
import com.codingame.game.model.Cell;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.SquareChange;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Balance lab: in-process 2 vs 2 games between scripted bots (same maps and seeds as {@link BossArena}),
 * with design metrics. The results of the experiments that shaped the rules are in docs/lab.
 *
 * <pre>
 * Usage:
 *   Lab rr level seeds bot,bot,...     round robin, every pair on every seed, both sides
 *   Lab mirror level seeds bot,...     identical bots on both teams: side fairness and game shape
 *   Lab vs level seeds ref,bot,...     the first bot against each of the others, both sides
 *   Lab bots                           list the bot names
 * Bots: boss1, boss2, boss3 (the generated bosses of config/level*, run in-process), random, R-&lt;strong|weak painter&gt;-&lt;boss|hunter|terr|guard|weak|idle attacker&gt;[-nodash|-noswap|-nobomb|-nofuse]
 *   (see {@link RoleBot}), idle (WAIT only), minimal ({@link MinimalLabBot}). A team name "A+B" gives bot A to the painter seat and bot B to the attacker
 *   seat (e.g. boss3+idle, boss1+boss3).
 *   -Dlab.matrix=true also prints the win rate of every pairing. The last line is the seat fairness (team 0 win rate).
 * -Dlab.threads=N, -Dlab.width=a-b -Dlab.height=a-b override the map size range of the league.
 * </pre>
 */
public final class Lab {

    static final String[] ALL = {"boss1", "boss2", "boss3", "random", "R-strong-boss", "R-strong-hunter", "R-strong-terr", "R-strong-guard",
            "R-strong-weak", "R-strong-idle", "R-weak-boss", "R-strong-boss-nodash", "R-strong-boss-noswap"};

    private Lab() {
    }

    /** A new bot of the given name for one player of one game. */
    static LabBot bot(String name, int level, long seed) {
        if (name.equals("idle")) {
            return new IdleLabBot();
        }
        if (name.equals("minimal")) {
            return new MinimalLabBot(level);
        }
        if (name.equals("random")) {
            return new RandomLabBot(seed, level);
        }
        if (name.matches("boss[1-3]")) {
            return new BossLabBot(name.charAt(4) - '0');
        }
        String[] p = name.split("-");
        if (p.length < 3 || !p[0].equals("R")) {
            throw new IllegalArgumentException("unknown bot " + name);
        }
        return new RoleBot(p[1], p[2], new HashSet<>(Arrays.asList(p).subList(3, p.length)), level, seed);
    }

    // ------------------------------------------------------------------ one game

    /** Metrics of one game, per team. */
    static final class Game {

        String[] names = new String[2];
        int[] scores = new int[2];
        int paintable;
        int leadChanges;
        /** Sign of the score difference (team 0 - team 1) at turn 90. */
        int leaderAt90;
        int[] gains = new int[2];
        int[] steals = new int[2];
        /** New squares of the team painted by its painter (the rest by its attacker's bombs). */
        int[] painterGains = new int[2];
        int[] bombs = new int[2];
        int[] tackles = new int[2];
        int[] swaps = new int[2];
        int[] enemyStuns = new int[2];
        /** Turns the team's painter robots could not paint (stunned at the start or knocked out). */
        int[] painterLost = new int[2];
        int[] painterTurns = new int[2];
        int[] dashes = new int[2];
        /** Painter dashes, and squares newly painted by their trail (not the arrival square). */
        int[] pdashes = new int[2];
        int[] pdashSquares = new int[2];
        /** Tackles of enemy painter robots (tackles counts every enemy robot). */
        int[] painterTackles = new int[2];
        /** Bomb hits on enemy painter robots. */
        int[] painterBombHits = new int[2];
        int[] fuseBombs = new int[2];
        /** Longest run of consecutive turns a painter robot of the team could not paint, and number of runs. */
        int[] painterMaxStreak = new int[2];
        int[] painterEpisodes = new int[2];
        /** Time spent in the bots of the team (nanoseconds, both players) and the slowest single turn. */
        long[] nanos = new long[2];
        long[] maxNanos = new long[2];
        int[] streak = new int[64];
        /** Bomb moves through a portal. */
        int bombJumps;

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
        Game g = new Game();
        g.names[0] = name0;
        g.names[1] = name1;
        g.paintable = state.getBoard().paintableCount();
        LabBot[] bots = new LabBot[Rules.PLAYER_COUNT];
        for (int p = 0; p < Rules.PLAYER_COUNT; p++) {
            bots[p] = bot(seatBot(Rules.team(p) == 0 ? name0 : name1, p), level, seed * 31 + p);
            bots[p].init(GameSetup.initialInput(state, p, k));
        }
        int leader = 0;
        for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
            for (int p = 0; p < Rules.PLAYER_COUNT; p++) {
                List<String> in = GameSetup.turnInput(state, p, turn);
                long t0 = System.nanoTime();
                List<String> out = bots[p].turn(in);
                long dt = System.nanoTime() - t0;
                g.nanos[Rules.team(p)] += dt;
                g.maxNanos[Rules.team(p)] = Math.max(g.maxNanos[Rules.team(p)], turn > 1 ? dt : 0);
                List<Robot> mine = state.robotsOf(p);
                for (int i = 0; i < k; i++) {
                    try {
                        mine.get(i).setAction(ActionParser.parse(out.get(i), level, Role.of(p)));
                    } catch (Exception e) {
                        throw new IllegalStateException(g.names[p % 2] + ": " + out.get(i), e);
                    }
                }
            }
            TurnResult r = state.playTurn(turn);
            record(g, state, r);
            int newLeader = Integer.signum(state.teamScore(0) - state.teamScore(1));
            if (newLeader != 0 && newLeader != leader) {
                g.leadChanges += leader != 0 ? 1 : 0;
                leader = newLeader;
            }
            if (turn == 90) {
                g.leaderAt90 = newLeader;
            }
        }
        g.scores[0] = state.teamScore(0);
        g.scores[1] = state.teamScore(1);
        return g;
    }

    /** Bot of a seat: a team name "A+B" gives A to the painter seat and B to the attacker seat. */
    static String seatBot(String teamName, int player) {
        int plus = teamName.indexOf('+');
        if (plus < 0) {
            return teamName;
        }
        return Role.of(player) == Role.PAINTER ? teamName.substring(0, plus) : teamName.substring(plus + 1);
    }

    private static void record(Game g, GameState state, TurnResult r) {
        for (Robot robot : state.getRobots()) {
            if (robot.isPainter()) {
                g.painterTurns[robot.getTeam()]++;
            }
        }
        java.util.Set<Integer> painted = new HashSet<>();
        r.getPaints().forEach(p -> painted.add(p.getRobotId()));
        for (Robot robot : state.getRobots()) {
            if (!robot.isPainter()) {
                continue;
            }
            int team = robot.getTeam();
            if (!painted.contains(robot.getId())) {
                g.painterLost[team]++;
                if (g.streak[robot.getId()]++ == 0) {
                    g.painterEpisodes[team]++;
                }
                g.painterMaxStreak[team] = Math.max(g.painterMaxStreak[team], g.streak[robot.getId()]);
            } else {
                g.streak[robot.getId()] = 0;
            }
        }
        r.getLaunches().forEach(l -> {
            g.bombs[Rules.team(l.getPlayer())]++;
            g.fuseBombs[Rules.team(l.getPlayer())] += l.getFuse() > 0 ? 1 : 0;
        });
        r.getBombMoves().forEach(m -> g.bombJumps += m.isPortalJump() ? 1 : 0);
        r.getSwaps().forEach(s -> g.swaps[state.getRobot(s.getAttackerRobotId()).getTeam()]++);
        r.getDashes().forEach(d -> {
            Robot dasher = state.getRobot(d.getRobotId());
            if (!dasher.isPainter()) {
                g.dashes[dasher.getTeam()]++;
            } else {
                g.pdashes[dasher.getTeam()]++;
                r.getPaints().forEach(pe -> g.pdashSquares[dasher.getTeam()] +=
                        pe.getRobotId() == dasher.getId() && pe.isPainted() && !pe.getPoint().equals(d.getTo()) ? 1 : 0);
            }
        });
        r.getTackledRobotIds().forEach(id -> {
            g.tackles[1 - state.getRobot(id).getTeam()]++;
            g.painterTackles[1 - state.getRobot(id).getTeam()] += state.getRobot(id).isPainter() ? 1 : 0;
        });
        for (Explosion e : r.getExplosions()) {
            for (int id : e.getStunnedRobotIds()) {
                if (!Rules.sameTeam(state.getRobot(id).getOwner(), e.getPlayer())) {
                    g.enemyStuns[Rules.team(e.getPlayer())]++;
                    g.painterBombHits[Rules.team(e.getPlayer())] += state.getRobot(id).isPainter() ? 1 : 0;
                }
            }
        }
        for (SquareChange c : r.getChanges()) {
            Cell after = c.getAfter();
            Cell before = c.getBefore();
            if (after.getOwner() < 0 || before.getOwner() >= 0 && before.getTeam() == after.getTeam()) {
                continue;
            }
            int team = after.getTeam();
            g.gains[team]++;
            g.steals[team] += before.getOwner() >= 0 ? 1 : 0;
            g.painterGains[team] += Role.of(after.getOwner()) == Role.PAINTER ? 1 : 0;
        }
    }

    // ------------------------------------------------------------------ aggregates

    /** Sums of the metrics of one bot over its games (seen from its team). */
    static final class Agg {

        double games, wins, absMargin, close, coverage, leadChanges, leader90Wins, leader90Games, gains, steals,
                painterGains, bombs, tackles, swaps, enemyStuns, painterLost, painterTurns, dashes, painterTackles,
                painterBombHits, fuseBombs, pdashes, pdashSquares, maxStreak, episodes, enemyLost, enemyTurns, ms, maxMs, team0Games, team0Wins;

        void add(Game g, int team) {
            int o = 1 - team;
            int outcome = team == 0 ? g.winner() : -g.winner();
            games++;
            wins += outcome > 0 ? 1 : outcome == 0 ? 0.5 : 0;
            double m = (g.scores[team] - g.scores[o]) / (double) g.paintable;
            absMargin += Math.abs(m);
            close += Math.abs(m) <= 0.05 ? 1 : 0;
            coverage += (g.scores[0] + g.scores[1]) / (double) g.paintable;
            leadChanges += g.leadChanges;
            if (g.leaderAt90 != 0) {
                leader90Games++;
                leader90Wins += g.leaderAt90 == g.winner() ? 1 : 0;
            }
            gains += g.gains[team];
            steals += g.steals[team];
            painterGains += g.painterGains[team];
            bombs += g.bombs[team];
            tackles += g.tackles[team];
            swaps += g.swaps[team];
            enemyStuns += g.enemyStuns[team];
            painterLost += g.painterLost[team];
            painterTurns += g.painterTurns[team];
            dashes += g.dashes[team];
            pdashes += g.pdashes[team];
            pdashSquares += g.pdashSquares[team];
            painterTackles += g.painterTackles[team];
            painterBombHits += g.painterBombHits[team];
            fuseBombs += g.fuseBombs[team];
            maxStreak += g.painterMaxStreak[team];
            episodes += g.painterEpisodes[team];
            enemyLost += g.painterLost[o];
            enemyTurns += g.painterTurns[o];
            ms += g.nanos[team] / 1e6 / 2 / Rules.MAX_TURNS;
            maxMs = Math.max(maxMs, g.maxNanos[team] / 1e6);
        }

        /** Second line: action usage, painter downtime and bot timing. */
        String line2() {
            double n = Math.max(1, games);
            return String.format(Locale.ROOT,
                    "    pdash %4.1f (+%4.1f sq) dashes %4.1f (tackle %3.0f%%, on painter %4.1f) bombs %4.1f (fuse %3.0f%%, %4.2f sq/bomb, hit painter %4.2f)"
                            + " | own painter down %4.1f%% maxStreak %4.2f episodes %4.1f | enemy painter down %4.1f%% | bot %5.2f ms/turn max %4.0f ms",
                    pdashes / n, pdashSquares / n, dashes / n, 100 * tackles / Math.max(1, dashes), painterTackles / n, bombs / n,
                    100 * fuseBombs / Math.max(1, bombs), (gains - painterGains) / Math.max(1, bombs), painterBombHits / n,
                    100 * painterLost / Math.max(1, painterTurns), maxStreak / n, episodes / n,
                    100 * enemyLost / Math.max(1, enemyTurns), ms / n, maxMs);
        }

        String line() {
            double n = Math.max(1, games);
            return String.format(Locale.ROOT,
                    "win %5.1f%% |margin| %4.1f%% close %4.1f%% cov %4.1f%% lch %4.1f leader@90 wins %4.1f%%"
                            + " | steals %4.1f%% painterShare %4.1f%% | /game bombs %4.1f tackles %4.1f swaps %4.1f"
                            + " stuns %4.2f | painter lost %4.1f%% of turns",
                    100 * wins / n, 100 * absMargin / n, 100 * close / n, 100 * coverage / n, leadChanges / n,
                    100 * leader90Wins / Math.max(1, leader90Games), 100 * steals / Math.max(1, gains),
                    100 * painterGains / Math.max(1, gains), bombs / n, tackles / n, swaps / n, enemyStuns / n,
                    100 * painterLost / Math.max(1, painterTurns));
        }
    }

    // ------------------------------------------------------------------ runs

    /** Plays every pair on every seed, both sides. */
    static List<Game> run(int level, int seeds, List<String[]> pairs) throws Exception {
        int threads = Integer.getInteger("lab.threads", Runtime.getRuntime().availableProcessors());
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Game>> futures = new ArrayList<>();
            for (String[] pair : pairs) {
                for (int n = 0; n < seeds; n++) {
                    long seed = BossArena.seed(level, n);
                    futures.add(pool.submit(() -> play(level, seed, pair[0], pair[1])));
                    if (!pair[0].equals(pair[1])) {
                        futures.add(pool.submit(() -> play(level, seed, pair[1], pair[0])));
                    }
                }
            }
            List<Game> games = new ArrayList<>();
            for (Future<Game> f : futures) {
                games.add(f.get());
            }
            return games;
        } finally {
            pool.shutdown();
        }
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "bots";
        if (mode.equals("bots") || args.length < 4) {
            System.out.println("bots: " + String.join(", ", ALL) + " (R-<painter>-<attacker>[-mods], see RoleBot)");
            return;
        }
        int level = Integer.parseInt(args[1]);
        int seeds = Integer.parseInt(args[2]);
        List<String> names = Arrays.asList(args[3].split(","));
        List<String[]> pairs = new ArrayList<>();
        if (mode.equals("mirror")) {
            names.forEach(n -> pairs.add(new String[] {n, n}));
        } else if (mode.equals("rr")) {
            for (int i = 0; i < names.size(); i++) {
                for (int j = i + 1; j < names.size(); j++) {
                    pairs.add(new String[] {names.get(i), names.get(j)});
                }
            }
        } else if (mode.equals("vs")) {
            names.subList(1, names.size()).forEach(n -> pairs.add(new String[] {names.get(0), n}));
        } else {
            throw new IllegalArgumentException("unknown mode " + mode);
        }
        Map<String, Agg> byBot = new LinkedHashMap<>();
        Map<String, Agg> team0 = new LinkedHashMap<>();
        Map<String, double[]> matrix = new LinkedHashMap<>();
        double[] seat = new double[3];
        List<Game> games = run(level, seeds, pairs);
        System.out.printf("bomb portal jumps per game: %.2f (%d games)%n", games.stream().mapToInt(x -> x.bombJumps).sum() / (double) games.size(), games.size());
        for (Game g : games) {
            seat[0]++;
            seat[1] += g.winner() > 0 ? 1 : g.winner() == 0 ? 0.5 : 0;
            seat[2] += g.winner() == 0 ? 1 : 0;
            for (int team = 0; team < 2; team++) {
                double[] cell = matrix.computeIfAbsent(g.names[team] + " vs " + g.names[1 - team], x -> new double[2]);
                cell[0]++;
                int outcome = team == 0 ? g.winner() : -g.winner();
                cell[1] += outcome > 0 ? 1 : outcome == 0 ? 0.5 : 0;
            }
            for (int team = 0; team < 2; team++) {
                byBot.computeIfAbsent(g.names[team], x -> new Agg()).add(g, team);
            }
            if (g.names[0].equals(g.names[1])) {
                team0.computeIfAbsent(g.names[0], x -> new Agg()).add(g, 0);
            }
        }
        if (mode.equals("mirror")) {
            team0.forEach((n, a) -> System.out.printf(Locale.ROOT, "L%d mirror %-24s team 0: %s%n%s%n", level, n, a.line(),
                    a.line2()));
        } else {
            byBot.forEach((n, a) -> System.out.printf(Locale.ROOT, "L%d %-24s %s%n%s%n", level, n, a.line(), a.line2()));
            if (Boolean.getBoolean("lab.matrix")) {
                matrix.forEach((k, c) -> System.out.printf(Locale.ROOT, "L%d   %-40s %5.1f%%%n", level, k, 100 * c[1] / c[0]));
            }
        }
        System.out.printf(Locale.ROOT, "L%d seat: team 0 wins %.1f%% of %d games (draws %.1f%%)%n", level,
                100 * seat[1] / seat[0], (int) seat[0], 100 * seat[2] / seat[0]);
    }
}
