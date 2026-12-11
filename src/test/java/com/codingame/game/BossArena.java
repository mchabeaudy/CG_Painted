package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.map.MapSpec;
import com.codingame.game.model.Board;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Dev tool: plays games between bots running in their own JVM (like on CodinGame), with an
 * in-memory referee built on {@link GameState} that speaks the protocol of docs/DESIGN.md. Much
 * faster than the CodinGame runner and it measures the response time of every turn.
 *
 * <pre>
 * Usage:
 *   BossArena matrix [seeds per pair]          win rates of every boss against every other boss
 *   BossArena timing [games]                   max turn time of the league 4 boss on the biggest maps
 *   BossArena duel level bot0 bot1 [seeds]     bots are boss1..boss4 or paths to Player .java files
 * </pre>
 */
public final class BossArena {

    private static final String JAVA = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
    /** Generous limit so that a slow machine does not end games: turn times are reported instead. */
    static final long TIMEOUT_MS = 2000;

    /** Result of one game. */
    public static final class Result {

        public final int[] scores = new int[2];
        /** Max response time in ms after the first turn, per player. */
        public final double[] maxTurnMs = new double[2];
        public final double[] firstTurnMs = new double[2];
        /** Why a player was eliminated, null if not. */
        public final String[] errors = new String[2];
        public final int[] captures = new int[2];
        public final int[] biggestCapture = new int[2];
        public final int[] stuns = new int[2];
        public final int[] shots = new int[2];
        public final int[] bombs = new int[2];
        /** Squares captured, and among them squares taken from the opponent. */
        public final int[] capturedSquares = new int[2];
        public final int[] stolenSquares = new int[2];
        public String map;

        /** 1 if player 0 wins, 0 for a draw, -1 if player 1 wins. */
        public int winner() {
            return Integer.compare(scores[0], scores[1]);
        }
    }

    /** A bot process. */
    private static final class Bot implements AutoCloseable {

        final Process process;
        final PrintWriter out;
        final BlockingQueue<String> lines = new LinkedBlockingQueue<>();

        Bot(List<String> command) throws IOException {
            process = new ProcessBuilder(command).redirectError(System.getenv("ARENA_DEBUG") != null
                    ? ProcessBuilder.Redirect.INHERIT : ProcessBuilder.Redirect.DISCARD).start();
            out = new PrintWriter(process.getOutputStream(), false);
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        lines.add(line);
                    }
                } catch (IOException e) {
                    // process ended
                }
            });
            reader.setDaemon(true);
            reader.start();
        }

        String read(long deadlineNanos) throws InterruptedException {
            long wait = deadlineNanos - System.nanoTime();
            return wait <= 0 ? lines.poll() : lines.poll(wait, TimeUnit.NANOSECONDS);
        }

        @Override
        public void close() {
            process.destroyForcibly();
        }
    }

    private BossArena() {
    }

    // ------------------------------------------------------------------ bots

    /** Compiles a single file bot (class Player) and returns the command running it. */
    public static List<String> compile(Path source, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        int status = compiler.run(null, null, null, "-proc:none", "-d", outDir.toString(), source.toString());
        if (status != 0) {
            throw new IllegalStateException(source + " does not compile");
        }
        return command(outDir);
    }

    public static List<String> command(Path classDir) {
        return List.of(JAVA, "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xss16m", "-cp", classDir.toString(),
                "Player");
    }

    // ------------------------------------------------------------------ game

    /** Plays a game like the referee does (same map, bombs and rules for a given seed). */
    public static Result play(int level, long seed, List<String> command0, List<String> command1) {
        return play(level, League.of(level).getMapSpec(), seed, command0, command1);
    }

    /** Same with another map size range (e.g. only the biggest maps). */
    public static Result play(int level, MapSpec spec, long seed, List<String> command0, List<String> command1) {
        League league = League.of(level);
        Random random = new Random(seed);
        GeneratedMap map = MapGenerator.generate(random, spec);
        int k = spec.robotsPerPlayer;
        List<Robot> robots = new ArrayList<>();
        for (int player = 0; player < 2; player++) {
            for (int i = 0; i < k; i++) {
                robots.add(new Robot(player * k + i, player, map.getSpawns().get(player).get(i),
                        player == 0 ? Direction.RIGHT : Direction.LEFT));
            }
        }
        List<Portal> portals = new ArrayList<>();
        for (Point[] pair : map.getPortalPairs()) {
            portals.add(new Portal(pair[0], pair[1]));
            portals.add(new Portal(pair[1], pair[0]));
        }
        GameState state = new GameState(new Board(map.getWalls()), robots, portals, map::mirror, league.hasBombs(),
                random);
        state.paintSpawns();

        Result result = new Result();
        result.map = map.getStyle() + " " + map.getWidth() + "x" + map.getHeight();
        Bot[] bots = new Bot[2];
        try {
            bots[0] = new Bot(command0);
            bots[1] = new Bot(command1);
            for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
                for (int p = 0; p < 2; p++) {
                    long start = System.nanoTime();
                    if (turn == 1) {
                        sendInit(bots[p].out, p, map, k, state);
                    }
                    sendTurn(bots[p].out, p, turn, state);
                    bots[p].out.flush();
                    long deadline = start + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS * (turn == 1 ? 5 : 1));
                    List<Robot> mine = state.robotsOf(p);
                    for (int i = 0; i < k && result.errors[p] == null; i++) {
                        String line = bots[p].read(deadline);
                        if (line == null) {
                            result.errors[p] = "timeout at turn " + turn;
                            break;
                        }
                        try {
                            Action action = Action.parse(line, level);
                            mine.get(i).setAction(action);
                            if (action.getType() == com.codingame.game.action.ActionType.SHOOT
                                    && mine.get(i).getCooldown() == 0 && !mine.get(i).isStunned()) {
                                result.shots[p]++;
                            }
                        } catch (InvalidAction e) {
                            result.errors[p] = "turn " + turn + ": '" + line + "' " + e.getMessage();
                        }
                    }
                    double ms = (System.nanoTime() - start) / 1e6;
                    if (System.getenv("ARENA_DEBUG") != null && turn > 1 && ms > 8) {
                        System.err.printf("player %d turn %d: %.1f ms%n", p, turn, ms);
                    }
                    if (turn == 1) {
                        result.firstTurnMs[p] = ms;
                    } else {
                        result.maxTurnMs[p] = Math.max(result.maxTurnMs[p], ms);
                    }
                }
                if (result.errors[0] != null || result.errors[1] != null) {
                    for (int p = 0; p < 2; p++) {
                        result.scores[p] = result.errors[p] != null ? -1 : state.score(p);
                    }
                    return result;
                }
                TurnResult turnResult = state.playTurn(turn);
                if (System.getenv("ARENA_DUMP") != null) {
                    dump(state, turn, turnResult);
                }
                for (int p = 0; p < 2; p++) {
                    int captured = turnResult.capturedBy(p);
                    if (captured > 0) {
                        result.captures[p]++;
                        result.biggestCapture[p] = Math.max(result.biggestCapture[p], captured);
                    }
                }
                java.util.Map<Point, com.codingame.game.model.Cell> before = new java.util.HashMap<>();
                turnResult.getChanges().forEach(c -> before.put(c.getPoint(), c.getBefore()));
                for (com.codingame.game.model.event.Capture capture : turnResult.getCaptures()) {
                    int p = capture.getPlayer();
                    for (List<Point> wave : capture.getWaves()) {
                        for (Point q : wave) {
                            result.capturedSquares[p]++;
                            if (before.get(q) != null && before.get(q).isOwnedBy(1 - p)) {
                                result.stolenSquares[p]++;
                            }
                        }
                    }
                }
                turnResult.getShots().stream().filter(s -> s.isStun()).forEach(s -> result.stuns[s.getPlayer()]++);
                turnResult.getExplosions().forEach(e -> result.bombs[e.getPlayer()]++);
            }
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        } finally {
            for (Bot bot : bots) {
                if (bot != null) {
                    bot.close();
                }
            }
        }
        result.scores[0] = state.score(0);
        result.scores[1] = state.score(1);
        return result;
    }

    /** League 4 maps of the biggest size. */
    public static final MapSpec BIGGEST_MAPS = new MapSpec(27, 27, 17, 17, 3, true,
            List.of(com.codingame.game.map.MapStyle.values()));

    private static void dump(GameState state, int turn, TurnResult r) {
        StringBuilder sb = new StringBuilder("turn " + turn + " scores " + state.score(0) + " " + state.score(1)
                + " captured " + r.capturedBy(0) + " " + r.capturedBy(1) + "\n");
        Board board = state.getBoard();
        for (int y = 0; y < board.getHeight(); y++) {
            for (int x = 0; x < board.getWidth(); x++) {
                Point p = Point.of(x, y);
                Robot robot = state.robotAt(p).orElse(null);
                char c = board.get(p).toInputChar(0);
                sb.append(robot != null ? (char) ((robot.getOwner() == 0 ? 'A' : 'a') + robot.getId() % 3)
                        : c == '0' ? 'o' : c == '1' ? 'x' : c == '#' ? '#' : '.');
            }
            sb.append('\n');
        }
        System.out.print(sb);
    }

    private static void sendInit(PrintWriter out, int me, GeneratedMap map, int k, GameState state) {
        out.println(me);
        out.println(map.getWidth() + " " + map.getHeight());
        out.println(k);
        out.println(state.getPortals().size());
        state.getPortals().forEach(portal -> out.println(portal.toInputLine()));
    }

    private static void sendTurn(PrintWriter out, int me, int turn, GameState state) {
        out.println(turn);
        out.println(state.score(me) + " " + state.score(Rules.opponent(me)));
        for (int y = 0; y < state.getBoard().getHeight(); y++) {
            out.println(state.getBoard().rowFor(me, y));
        }
        out.println(state.getRobots().size());
        state.getRobots().forEach(r -> out.println(r.toInputLine(me)));
        out.println(state.getBombs().size());
        state.getBombs().forEach(b -> out.println(b.getPosition()));
    }

    // ------------------------------------------------------------------ tools

    /** Seed of the n-th game of a series, the same for every pair of bots. */
    public static long seed(int level, int n) {
        return new Random(n * 7919L + level * 104729L).nextLong();
    }

    /** Statistics of a series of games between two bots, each playing both sides of every seed. */
    public static final class Series {

        public int wins;
        public int draws;
        public int losses;
        public int errors;
        public double maxTurnMs;
        public double margin;
        public int captures;
        public int biggestCapture;
        public int stuns;
        public int bombs;
        public int capturedSquares;
        public int stolenSquares;
        public int lostSquares;
        public List<String> errorMessages = new ArrayList<>();
        public List<String> lostGames = new ArrayList<>();

        public int games() {
            return wins + draws + losses;
        }

        public double winRate() {
            return (wins + 0.5 * draws) / games();
        }
    }

    /** Bot a against bot b, seeds × both sides, in parallel. */
    public static Series series(int level, int seeds, List<String> a, List<String> b, int threads) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Result>> games = new ArrayList<>();
        List<Integer> sides = new ArrayList<>();
        for (int n = 0; n < seeds; n++) {
            long seed = seed(level, n);
            games.add(pool.submit(() -> play(level, seed, a, b)));
            sides.add(0);
            games.add(pool.submit(() -> play(level, seed, b, a)));
            sides.add(1);
        }
        Series series = new Series();
        for (int i = 0; i < games.size(); i++) {
            Result r = games.get(i).get();
            int side = sides.get(i);
            int outcome = side == 0 ? r.winner() : -r.winner();
            if (outcome > 0) {
                series.wins++;
            } else if (outcome < 0) {
                series.losses++;
                series.lostGames.add("seed " + i / 2 + " side " + side + " " + r.map + " " + r.scores[side] + "-"
                        + r.scores[1 - side]);
            } else {
                series.draws++;
            }
            if (r.errors[0] != null || r.errors[1] != null) {
                series.errors++;
                series.errorMessages.add(r.map + " p0=" + r.errors[0] + " p1=" + r.errors[1]);
            }
            series.maxTurnMs = Math.max(series.maxTurnMs, r.maxTurnMs[side]);
            series.margin += (r.scores[side] - r.scores[1 - side]) / (double) Math.max(1, r.scores[0] + r.scores[1]);
            series.captures += r.captures[side];
            series.biggestCapture = Math.max(series.biggestCapture, r.biggestCapture[side]);
            series.stuns += r.stuns[side];
            series.bombs += r.bombs[side];
            series.capturedSquares += r.capturedSquares[side];
            series.stolenSquares += r.stolenSquares[side];
            series.lostSquares += r.stolenSquares[1 - side];
        }
        pool.shutdown();
        return series;
    }

    public static void main(String[] args) throws Exception {
        Path work = Files.createTempDirectory("arena");
        String mode = args.length > 0 ? args[0] : "matrix";
        int threads = System.getenv("ARENA_THREADS") != null ? Integer.parseInt(System.getenv("ARENA_THREADS"))
                : Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        switch (mode) {
            case "matrix": {
                int seeds = args.length > 1 ? Integer.parseInt(args[1]) : 10;
                List<List<String>> bosses = new ArrayList<>();
                for (int level = 1; level <= 4; level++) {
                    bosses.add(compile(Paths.get("config", "level" + level, "Boss.java"), work.resolve("boss" + level)));
                }
                for (int i = 0; i < 4; i++) {
                    for (int j = i + 1; j < 4; j++) {
                        int level = j + 1;
                        Series s = series(level, seeds, bosses.get(j), bosses.get(i), threads);
                        System.out.printf(Locale.ROOT,
                                "league %d: boss%d vs boss%d  W %d D %d L %d (%.0f%%)  margin %+.0f%%  "
                                        + "errors %d  max turn %.1f ms%n",
                                level, j + 1, i + 1, s.wins, s.draws, s.losses, 100 * s.winRate(),
                                100 * s.margin / s.games(), s.errors, s.maxTurnMs);
                        s.errorMessages.forEach(m -> System.out.println("   " + m));
                    }
                }
                break;
            }
            case "duel": {
                int level = Integer.parseInt(args[1]);
                List<String> a = bot(args[2], work);
                List<String> b = bot(args[3], work);
                int seeds = args.length > 4 ? Integer.parseInt(args[4]) : 10;
                Series s = series(level, seeds, a, b, threads);
                System.out.printf(Locale.ROOT,
                        "league %d: %s vs %s  W %d D %d L %d (%.0f%%)  margin %+.1f%%  errors %d  max turn %.1f ms"
                                + "  captures/game %.1f (biggest %d, squares %.0f, stolen %.0f, lost %.0f)"
                                + "  stuns/game %.1f  bombs/game %.1f%n",
                        level, args[2], args[3], s.wins, s.draws, s.losses, 100 * s.winRate(),
                        100 * s.margin / s.games(), s.errors, s.maxTurnMs, s.captures / (double) s.games(),
                        s.biggestCapture, s.capturedSquares / (double) s.games(), s.stolenSquares / (double) s.games(),
                        s.lostSquares / (double) s.games(), s.stuns / (double) s.games(),
                        s.bombs / (double) s.games());
                s.errorMessages.forEach(m -> System.out.println("   " + m));
                if (System.getenv("ARENA_LOSSES") != null) {
                    s.lostGames.forEach(m -> System.out.println("   lost: " + m));
                }
                break;
            }
            case "one": {
                int level = Integer.parseInt(args[1]);
                Result r = play(level, seed(level, Integer.parseInt(args[2])), bot(args[3], work), bot(args[4], work));
                System.out.println(r.map + " scores " + r.scores[0] + " " + r.scores[1]);
                break;
            }
            case "timing": {
                int games = args.length > 1 ? Integer.parseInt(args[1]) : 6;
                System.out.println("max turn time (league 4, biggest maps): "
                        + (args.length > 2 ? maxTurnTime(games, bot(args[2], work)) : maxTurnTime(games, work)) + " ms");
                break;
            }
            default:
                throw new IllegalArgumentException(mode);
        }
    }

    private static List<String> bot(String name, Path work) throws IOException {
        if (name.matches("boss[1-4]")) {
            return compile(Paths.get("config", "level" + name.charAt(4), "Boss.java"), work.resolve(name));
        }
        Path source = Paths.get(name);
        return compile(source, work.resolve("bot" + Math.abs(source.toAbsolutePath().toString().hashCode())));
    }

    /**
     * Plays the league 4 boss against itself, one game at a time (no other load), and returns
     * the max response time of a turn after the first one, in ms.
     */
    public static double maxTurnTime(int games, Path work) throws IOException {
        return maxTurnTime(games, compile(Paths.get("config", "level4", "Boss.java"), work.resolve("boss4timing")));
    }

    static double maxTurnTime(int games, List<String> boss) {
        double max = 0;
        for (int n = 0; n < games; n++) {
            Result r = play(4, BIGGEST_MAPS, seed(4, 1000 + n), boss, boss);
            System.out.printf(Locale.ROOT, "  %-16s first turn %.0f / %.0f ms, max turn %.1f / %.1f ms%n", r.map,
                    r.firstTurnMs[0], r.firstTurnMs[1], r.maxTurnMs[0], r.maxTurnMs[1]);
            max = Math.max(max, Math.max(r.maxTurnMs[0], r.maxTurnMs[1]));
        }
        return max;
    }
}
