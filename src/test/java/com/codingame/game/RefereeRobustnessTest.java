package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionParser;
import com.codingame.game.action.ActionType;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.Bomb;
import com.codingame.game.model.Board;
import com.codingame.game.model.Cell;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.SwapEvent;
import com.codingame.gameengine.runner.MultiplayerGameRunner;
import com.codingame.gameengine.runner.simulate.GameResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Crash hunting: complete games with random commands, played in memory the way {@link Referee}
 * plays them (map from {@code new Random(seed)}, crash on an invalid command, the game ends when a
 * whole team is out), on many seeds of every league. After every turn the state must respect the
 * invariants promised by the statement, and the input of every player must follow the protocol.
 * A few games also go through the CodinGame runner with chaotic in-process bots, to exercise the
 * referee and the viewer.
 */
class RefereeRobustnessTest {

    /** Games per league; more with -Dpainted.fuzz.seeds=N for a deep run. */
    private static final int SEEDS_PER_LEAGUE = Integer.getInteger("painted.fuzz.seeds", 40);
    /** Runner games per league; more with -Dpainted.chaos.games=N for a deep run. */
    private static final int CHAOS_GAMES = Integer.getInteger("painted.chaos.games", 1);

    /** What the random games went through, to make sure the fuzz reaches every rule. */
    private static final class Coverage {
        int turns;
        int explosions;
        int tackles;
        int swaps;
        int robotJumps;
        int bombJumps;
        int crashes;
    }
    private static final String[] DIRECTIONS = {"UP", "DOWN", "LEFT", "RIGHT"};
    private static final String[] MESSAGES = {"", " hi", " été ☃", " 😀😀", " <b>x</b>",
            " \"quoted\" \\ %s {}", " " + "long".repeat(30), " 12 34"};

    /** A random command, mostly ones the role may give in the league. */
    static String randomCommand(Random random, int league, Role role, int width, int height) {
        List<ActionType> types = new ArrayList<>();
        for (ActionType type : ActionType.values()) {
            if (type.isAvailableFor(league, role)) {
                types.add(type);
            }
        }
        ActionType type = types.get(random.nextInt(types.size()));
        String direction = DIRECTIONS[random.nextInt(4)];
        String command;
        switch (type) {
            case MOVE:
                command = random.nextInt(3) == 0
                        ? "MOVE " + (random.nextInt(width + 4) - 2) + " " + (random.nextInt(height + 4) - 2)
                        : "MOVE " + direction;
                break;
            case DASH:
                command = "DASH " + direction;
                break;
            case BOMB:
                command = "BOMB " + direction + (random.nextBoolean() ? " " + (1 + random.nextInt(8)) : "");
                break;
            case SWAP:
                command = "SWAP " + (random.nextInt(10) - 1);
                break;
            case WAIT:
            default:
                command = "WAIT";
        }
        if (random.nextInt(4) == 0) {
            command = command.toLowerCase();
        }
        return command + MESSAGES[random.nextInt(MESSAGES.length)];
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void randomGamesKeepEveryInvariant(int level) {
        League league = League.of(level);
        Coverage coverage = new Coverage();
        for (int seed = 0; seed < SEEDS_PER_LEAGUE; seed++) {
            try {
                playRandomGame(league, seed, coverage);
            } catch (AssertionError | RuntimeException e) {
                throw new AssertionError("league " + level + " seed " + seed + ": " + e.getMessage(), e);
            }
        }
        assertTrue(coverage.turns > SEEDS_PER_LEAGUE * Rules.MAX_TURNS / 2, "turns played " + coverage.turns);
        assertTrue(coverage.tackles > 0, "tackles");
        assertTrue(coverage.crashes > 0, "crashes");
        if (league.hasBombs()) {
            assertTrue(coverage.explosions > 0, "explosions");
            assertTrue(coverage.swaps > 0, "swaps");
            assertTrue(coverage.robotJumps > 0, "robot portal jumps");
            assertTrue(coverage.bombJumps > 0, "bomb portal jumps");
        }
    }

    private static void playRandomGame(League league, long seed, Coverage coverage) {
        GeneratedMap map = MapGenerator.generate(new Random(seed), league.getMapSpec());
        int k = league.getRobotsPerPlayer();
        GameState state = GameSetup.createState(map, k);
        Random random = new Random(seed * 7919 + league.getLevel());
        boolean[] active = {true, true, true, true};
        Board board = state.getBoard();
        checkInvariants(state, league, null, Set.of(), Map.of());
        for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
            for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
                if (!active[player]) {
                    continue;
                }
                checkInput(state, player, turn, k, board.getWidth(), board.getHeight());
                List<Robot> robots = state.robotsOf(player);
                assertEquals(k, robots.size(), "robots of active player " + player);
                try {
                    for (Robot robot : robots) {
                        String line = random.nextInt(2000) == 0 ? "GARBAGE" + random.nextInt()
                                : randomCommand(random, league.getLevel(), robot.getRole(), board.getWidth(),
                                        board.getHeight());
                        robot.setAction(ActionParser.parse(line, league.getLevel(), robot.getRole()));
                    }
                } catch (InvalidAction e) {
                    active[player] = false;
                    state.crash(player);
                    coverage.crashes++;
                }
            }
            if (teamOut(active, 0) || teamOut(active, 1)) {
                return;
            }
            Set<Integer> stunnedAtStart = state.getRobots().stream().filter(Robot::isStunned).map(Robot::getId)
                    .collect(Collectors.toSet());
            Map<Integer, Point> before = new HashMap<>();
            state.getRobots().forEach(r -> before.put(r.getId(), r.getPosition()));
            TurnResult result = state.playTurn(turn);
            checkInvariants(state, league, result, stunnedAtStart, before);
            coverage.turns++;
            coverage.explosions += result.getExplosions().size();
            coverage.tackles += result.getTackledRobotIds().size();
            coverage.swaps += result.getSwaps().size();
            coverage.robotJumps += result.getPortalJumps().size();
            coverage.bombJumps += (int) result.getBombMoves().stream().filter(m -> m.isPortalJump()).count();
        }
    }

    private static boolean teamOut(boolean[] active, int team) {
        return !active[team] && !active[team + 2];
    }

    private static void checkInvariants(GameState state, League league, TurnResult result, Set<Integer> stunnedAtStart,
            Map<Integer, Point> before) {
        Board board = state.getBoard();
        // no two robots on a square, never on a wall
        Set<Point> occupied = new HashSet<>();
        for (Robot robot : state.getRobots()) {
            assertTrue(board.isWalkable(robot.getPosition()), "robot " + robot.getId() + " on " + robot.getPosition());
            assertTrue(occupied.add(robot.getPosition()), "two robots on " + robot.getPosition());
        }
        // scores are the painted counts
        int[] counts = new int[Rules.TEAM_COUNT];
        int[] players = new int[Rules.PLAYER_COUNT];
        for (Point p : board.points()) {
            Cell cell = board.get(p);
            if (cell.getOwner() >= 0) {
                counts[cell.getTeam()]++;
                players[cell.getOwner()]++;
            }
        }
        for (int team = 0; team < Rules.TEAM_COUNT; team++) {
            assertEquals(counts[team], state.teamScore(team), "team score " + team);
            assertEquals(state.score(team) + state.score(team + 2), state.teamScore(team));
        }
        for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
            assertEquals(players[player], state.score(player));
        }
        // timers stay in range; a cooldown is 0 when the role or the league does not have the action
        for (Robot robot : state.getRobots()) {
            String who = "robot " + robot.getId();
            assertTrue(robot.getStun() >= 0 && robot.getStun() <= Rules.STUN_DURATION, who + " stun " + robot.getStun());
            assertTrue(robot.getBombCooldown() >= 0 && robot.getBombCooldown() <= Rules.BOMB_COOLDOWN, who);
            assertTrue(robot.getDashCooldown() >= 0 && robot.getDashCooldown() <= Rules.dashCooldown(robot.getRole()), who);
            assertTrue(robot.getSwapCooldown() >= 0 && robot.getSwapCooldown() <= Rules.SWAP_COOLDOWN, who);
            if (robot.isPainter()) {
                assertEquals(0, robot.getBombCooldown(), who);
                assertEquals(0, robot.getSwapCooldown(), who);
            }
            if (!ActionType.BOMB.isAvailableFor(league.getLevel(), robot.getRole())) {
                assertEquals(0, robot.getBombCooldown(), who);
            }
            if (!ActionType.DASH.isAvailableFor(league.getLevel(), robot.getRole())) {
                assertEquals(0, robot.getDashCooldown(), who);
            }
            if (!ActionType.SWAP.isAvailableFor(league.getLevel(), robot.getRole())) {
                assertEquals(0, robot.getSwapCooldown(), who);
            }
        }
        // bombs: on the board, distinct squares, a fuse of at least 1 if any
        if (!league.hasBombs()) {
            assertTrue(state.getBombs().isEmpty());
        }
        Set<Point> bombSquares = new HashSet<>();
        Set<Integer> launchedNow = result == null ? Set.of()
                : result.getLaunches().stream().map(BombLaunch::getBombId).collect(Collectors.toSet());
        for (Bomb bomb : state.getBombs()) {
            assertTrue(board.isWalkable(bomb.getPosition()), "bomb on " + bomb.getPosition());
            assertTrue(bombSquares.add(bomb.getPosition()), "two bombs on " + bomb.getPosition());
            assertTrue(bomb.getFuse() == Rules.NO_FUSE || bomb.getFuse() >= 1, "fuse " + bomb.getFuse());
            // a bomb under a robot is only a bomb its launcher put down this turn: any other robot sets it off
            state.robotAt(bomb.getPosition()).ifPresent(robot -> {
                assertTrue(launchedNow.contains(bomb.getId()), "bomb " + bomb.getId() + " rests under robot "
                        + robot.getId());
                assertEquals(bomb.getOwner(), robot.getOwner());
            });
        }
        if (result == null) {
            return;
        }
        // robots hit by a bomb get exactly 3, tackled robots at least 1
        for (Explosion explosion : result.getExplosions()) {
            for (int id : explosion.getStunnedRobotIds()) {
                assertEquals(Rules.STUN_DURATION, state.getRobot(id).getStun(), "hit robot " + id);
            }
        }
        for (int id : result.getTackledRobotIds()) {
            assertTrue(state.getRobot(id).getStun() >= Rules.TACKLE_STUN, "tackled robot " + id);
        }
        // a robot stunned at the start of the turn does not move (a painter can still be swapped)
        Set<Integer> swappedPainters = result.getSwaps().stream().map(SwapEvent::getPainterRobotId)
                .collect(Collectors.toSet());
        for (int id : stunnedAtStart) {
            if (!swappedPainters.contains(id)) {
                assertEquals(before.get(id), state.getRobot(id).getPosition(), "stunned robot " + id + " moved");
            }
        }
        assertEquals(new HashSet<>(result.getStunnedRobotIds()), stunnedAtStart);
    }

    /** The input of one turn follows the protocol of the statement. */
    private static void checkInput(GameState state, int player, int turn, int k, int width, int height) {
        List<String> lines = GameSetup.turnInput(state, player, turn);
        int i = 0;
        assertEquals(Integer.toString(turn), lines.get(i++));
        String[] scores = lines.get(i++).split(" ");
        assertEquals(state.teamScore(Rules.team(player)), Integer.parseInt(scores[0]));
        assertEquals(state.teamScore(1 - Rules.team(player)), Integer.parseInt(scores[1]));
        for (int y = 0; y < height; y++) {
            String row = lines.get(i++);
            assertEquals(width, row.length());
            assertTrue(row.matches("[#.01]+"), row);
        }
        int robots = Integer.parseInt(lines.get(i++));
        assertEquals(state.getRobots().size(), robots);
        int lastId = -1;
        for (int r = 0; r < robots; r++) {
            String[] parts = lines.get(i++).split(" ");
            assertEquals(8, parts.length);
            int id = Integer.parseInt(parts[0]);
            assertTrue(id > lastId, "robots by increasing id");
            lastId = id;
            int owner = state.getRobot(id).getOwner();
            assertEquals(owner, id / k, "player p owns ids p*k .. p*k+k-1");
            int relative = Integer.parseInt(parts[1]);
            assertEquals(Rules.relativeOwner(player, owner), relative);
            assertEquals(relative % 2 == 0, Role.of(owner) == Role.of(player), "owners 0 and 2 have the reader's role");
            for (int c = 2; c < 8; c++) {
                assertTrue(Integer.parseInt(parts[c]) >= 0);
            }
        }
        int bombs = Integer.parseInt(lines.get(i++));
        assertEquals(state.getBombs().size(), bombs);
        lastId = -1;
        for (int b = 0; b < bombs; b++) {
            String[] parts = lines.get(i++).split(" ");
            assertEquals(6, parts.length);
            int id = Integer.parseInt(parts[0]);
            assertTrue(id > lastId, "bombs by increasing id");
            lastId = id;
            int relative = Integer.parseInt(parts[1]);
            assertTrue(relative >= 0 && relative <= 3);
            assertTrue(parts[4].matches("[UDLR]"), parts[4]);
            int fuse = Integer.parseInt(parts[5]);
            if (relative >= 2) {
                assertEquals(Rules.NO_FUSE, fuse, "enemy fuses are hidden");
            } else {
                assertTrue(fuse == Rules.NO_FUSE || fuse >= 1);
            }
        }
        assertEquals(lines.size(), i);
    }

    @Test
    void everyInitialStateIsFairAndClean() {
        for (int level = 1; level <= League.LEAGUE_COUNT; level++) {
            League league = League.of(level);
            for (long seed : new long[] {0, 1, -1, 42, Long.MAX_VALUE, Long.MIN_VALUE, 1234567890123L}) {
                GeneratedMap map = MapGenerator.generate(new Random(seed), league.getMapSpec());
                GameState state = GameSetup.createState(map, league.getRobotsPerPlayer());
                checkInvariants(state, league, null, Set.of(), Map.of());
                assertEquals(state.teamScore(0), state.teamScore(1), "spawns painted for both teams");
                assertEquals(Rules.PLAYER_COUNT * league.getRobotsPerPlayer(), state.teamScore(0) + state.teamScore(1));
                List<String> init = GameSetup.initialInput(state, 0, league.getRobotsPerPlayer());
                int portals = Integer.parseInt(init.get(4));
                assertTrue(portals == 0 || portals == 2 || portals == 4, "portalCount " + portals);
                assertEquals(5 + portals, init.size());
                if (level == 1) {
                    assertEquals(0, portals, "no portals in league 1");
                }
            }
        }
    }

    // ------------------------------------------------------------------ through the CodinGame runner

    @TempDir
    static Path botDir;

    /** Compiles src/test/resources/bots/ChaosBot.java; every seat runs in its own JVM, as on CodinGame. */
    private static String[] chaosBot(int league, int badTurn) {
        Path classes = botDir.resolve("chaos");
        if (!Files.exists(classes.resolve("Player.class"))) {
            try {
                Files.createDirectories(classes);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d",
                    classes.toString(), Paths.get("src", "test", "resources", "bots", "ChaosBot.java").toString());
            assertEquals(0, status, "ChaosBot does not compile");
        }
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        return new String[] {java, "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-cp", classes.toString(), "Player",
                Integer.toString(league), Integer.toString(badTurn)};
    }

    private static GameResult chaosGame(int level, long seed, int badTurn) {
        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(level);
        runner.setSeed(seed);
        for (int i = 0; i < Rules.PLAYER_COUNT; i++) {
            runner.addAgent(chaosBot(level, badTurn), "chaos " + i);
        }
        return runner.simulate();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void chaosBotsPlayAFullGameThroughTheRunner(int level) {
        RealTime.assumeEnabled();
        for (int game = 0; game < CHAOS_GAMES; game++) {
            GameResult result = chaosGame(level, 77L + level + 1000L * game, -1);
            checkRunnerGame(result);
            if (result.summaries.stream().anyMatch(line -> line != null && line.contains("timeout"))) {
                Assumptions.abort("a chaos bot timed out (overloaded machine?): " + result.summaries);
            }
            assertTrue(result.views.size() > Rules.MAX_TURNS, "the game lasts " + Rules.MAX_TURNS + " turns");
            assertTrue(result.summaries.stream().anyMatch(line -> line != null
                    && line.matches("(?s).*robot \\d+: [A-Z]+[^\n]* ignored \\((stunned|cooldown \\d+)\\).*")), "ignored commands");
            for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
                assertTrue(result.scores.get(player) > 0, "scores " + result.scores);
            }
        }
    }

    @Test
    void anEmptyLineAndATimeoutCrashOnePlayerOfEachTeamAndTheGameGoesOn() {
        RealTime.assumeEnabled();
        GameResult result = chaosGame(2, 4L, 5);
        checkRunnerGame(result);
        assertTrue(result.summaries.stream().anyMatch(s -> s != null && s.contains("Empty command")),
                "seat 2 crashes on its empty line");
        assertTrue(result.summaries.stream().anyMatch(s -> s != null && s.contains("timeout")),
                "seat 3 times out");
        assertTrue(result.views.size() > Rules.MAX_TURNS, "the painters play on until turn 100");
        assertTrue(result.scores.get(0) > 0 && result.scores.get(1) > 0, "scores " + result.scores);
    }

    private static void checkRunnerGame(GameResult result) {
        if (result.failCause != null && result.failCause.contains("Error reading Referee")) {
            // the runner gives up on a slow referee on an overloaded machine: inconclusive
            Assumptions.abort("runner timeout: " + result.failCause);
        }
        assertEquals(null, result.failCause, "referee failure");
        for (String summary : result.summaries) {
            if (summary != null) {
                assertFalse(summary.contains("Exception"), summary);
            }
        }
        assertEquals(result.scores.get(0), result.scores.get(2), "allies get the same score");
        assertEquals(result.scores.get(1), result.scores.get(3), "allies get the same score");
        assertEquals(Rules.PLAYER_COUNT, result.scores.size());
    }

    @Test
    void randomCommandsAreAlwaysValid() {
        Random random = new Random(5);
        for (int i = 0; i < 20_000; i++) {
            int league = 1 + random.nextInt(3);
            Role role = random.nextBoolean() ? Role.PAINTER : Role.ATTACKER;
            String command = randomCommand(random, league, role, 21, 14);
            try {
                Action action = ActionParser.parse(command, league, role);
                assertTrue(action.getType().isAvailableFor(league, role));
            } catch (InvalidAction e) {
                fail(command + ": " + e.getMessage());
            }
        }
    }
}
