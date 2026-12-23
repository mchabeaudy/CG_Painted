package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.codingame.game.model.Rules;
import com.codingame.gameengine.runner.MultiplayerGameRunner;
import com.codingame.gameengine.runner.simulate.GameResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Plays complete 2 vs 2 games with the league bosses (config/levelN/Boss.java), each player in its
 * own JVM like on CodinGame: every boss compiles, plays clean games and answers in time; crashes
 * remove a player without ending the game. The win rates use {@link BossArena}, a light referee
 * much faster than the CodinGame runner (checked against it by {@link #arenaPlaysLikeTheReferee()}).
 *
 * <p>The bosses are kept out of the public repository (they are the hidden opponents of the leagues):
 * without them this class is skipped. The private repository runs it.
 */
class SimulationTest {

    @TempDir
    static Path workDir;

    private static final String JAVA = Paths.get(System.getProperty("java.home"), "bin", "java").toString();

    @BeforeAll
    static void compileBossesAndTestBots() throws IOException {
        assumeTrue(Files.exists(Paths.get("config", "level1", "Boss.java")),
                "league bosses not present (public repository): boss games skipped");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        for (int level = 1; level <= League.LEAGUE_COUNT; level++) {
            compile(compiler, Paths.get("config", "level" + level, "Boss.java"), "boss" + level);
        }
        // reads the protocol of docs/DESIGN.md and gives the command of its arguments to every robot
        Files.writeString(workDir.resolve("Fixed.java"),
                "import java.util.*; class Player { public static void main(String[] a) {"
                        + " Scanner in = new Scanner(System.in); in.nextInt(); in.nextInt(); in.nextInt();"
                        + " int h = in.nextInt(); int k = in.nextInt(); int portals = in.nextInt();"
                        + " for (int i = 0; i < portals * 4; i++) in.nextInt();"
                        + " while (true) { in.nextInt(); in.nextInt(); in.nextInt();"
                        + " for (int i = 0; i < h; i++) in.next();"
                        + " int robots = in.nextInt(); for (int i = 0; i < robots * 8; i++) in.nextInt();"
                        + " int bombs = in.nextInt(); for (int i = 0; i < bombs * 6; i++) in.next();"
                        + " for (int i = 0; i < k; i++) System.out.println(String.join(\" \", a)); } } }");
        compile(compiler, workDir.resolve("Fixed.java"), "fixed");
        compile(compiler, Paths.get("src", "test", "resources", "bots", "Beginner.java"), "beginner");
        compile(compiler, Paths.get("src", "test", "resources", "bots", "RandomBot.java"), "random");
    }

    private static void compile(JavaCompiler compiler, Path source, String name) throws IOException {
        Path out = Files.createDirectories(workDir.resolve(name));
        int status = compiler.run(null, null, null, "-proc:none", "-d", out.toString(), source.toString());
        assertEquals(0, status, source + " does not compile");
    }

    private static String[] agent(String name) {
        String[] parts = name.split(" ");
        String[] command = {JAVA, "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-cp",
                workDir.resolve(parts[0]).toString(), "Player"};
        String[] withArgs = Arrays.copyOf(command, command.length + parts.length - 1);
        System.arraycopy(parts, 1, withArgs, command.length, parts.length - 1);
        return withArgs;
    }

    /** One agent per player 0 to 3 (team 0 = players 0 and 2). */
    private static GameResult play(int level, long seed, String... agents) {
        // The SDK runner sometimes loses the referee's view output under CPU load ("Error reading Referee VIEW
        // command", then a game without scores). That is a test harness glitch, not a referee failure: retry once.
        GameResult result = playOnce(level, seed, agents);
        return result.scores.isEmpty() ? playOnce(level, seed, agents) : result;
    }

    private static GameResult playOnce(int level, long seed, String... agents) {
        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(level);
        runner.setSeed(seed);
        for (int i = 0; i < agents.length; i++) {
            runner.addAgent(agent(agents[i]), agents[i] + " " + i);
        }
        return runner.simulate();
    }

    /** Team 0 plays agent0 on both its seats, team 1 plays agent1. */
    private static GameResult teams(int level, long seed, String agent0, String agent1) {
        return play(level, seed, agent0, agent1, agent0, agent1);
    }

    private static boolean summaryContains(GameResult result, String text) {
        return result.summaries.stream().anyMatch(s -> s != null && s.contains(text));
    }

    private static void assertCleanGame(GameResult result) {
        assertNull(result.failCause, "referee failure: " + result.failCause);
        assertEquals(Rules.PLAYER_COUNT, result.scores.size());
        for (Map.Entry<Integer, Integer> score : result.scores.entrySet()) {
            assertTrue(score.getValue() > 0, "player " + score.getKey() + " scored " + score.getValue() + ": "
                    + result.summaries);
        }
        assertEquals(result.scores.get(0), result.scores.get(2), "allies get the same score");
        assertEquals(result.scores.get(1), result.scores.get(3), "allies get the same score");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void bossesPlayAFullGameWithoutErrors(int level) {
        String boss = "boss" + level;
        GameResult result = teams(level, 1234L + level, boss, boss);
        assertCleanGame(result);
        assertTrue(result.views.size() > Rules.MAX_TURNS, "the game should last " + Rules.MAX_TURNS + " turns");
        assertTrue(summaryContains(result, "Map: "), "the map style is in the summary");
    }

    /** Seeds per pairing in the win rate tests, each played from both sides. */
    private static final int SEEDS = 10;

    private static BossArena.Series arenaSeries(int level, String bot, String opponent) throws Exception {
        return BossArena.series(level, SEEDS, Arrays.asList(agent(bot)), Arrays.asList(agent(opponent)),
                Math.max(1, Runtime.getRuntime().availableProcessors() / 4));
    }

    private static void assertBeats(int level, String bot, String opponent, double minWinRate) throws Exception {
        BossArena.Series s = arenaSeries(level, bot, opponent);
        String stats = String.format("league %d: %s vs %s: %d wins, %d draws, %d losses, errors %s", level, bot,
                opponent, s.wins, s.draws, s.losses, s.errorMessages);
        System.out.println(stats);
        assertEquals(0, s.errors, stats);
        assertTrue(s.winRate() >= minWinRate, stats);
    }

    @Test
    void league2BossBeatsTheLeague1Boss() throws Exception {
        assertBeats(2, "boss2", "boss1", 0.8);
    }

    @Test
    void league1BossBeatsRandomAndIdleBots() throws Exception {
        assertBeats(1, "boss1", "random", 0.95);
        assertBeats(1, "boss1", "fixed WAIT", 1.0);
        // the beginner bot of the statement plays clean games (it should beat the final league 1 boss)
        assertEquals(0, arenaSeries(1, "beginner", "boss1").errors);
    }

    /**
     * Wall-clock check, only with {@code -Dpainted.perf=true} (GitHub CI): on a loaded build machine,
     * such as CodinGame's own build, timings are meaningless and would fail the build.
     */
    @Test
    void lastLeagueBossAnswersQuickly() {
        assumeTrue(Boolean.getBoolean("painted.perf"), "timing check disabled (run with -Dpainted.perf=true)");
        // biggest maps, one game at a time; the limit is 50 ms, keep a safety margin
        double max = BossArena.maxTurnTime(2, Arrays.asList(agent("boss" + League.LEAGUE_COUNT)));
        System.out.println("last league boss max turn time: " + max + " ms");
        assertTrue(max < 45, "max turn time " + max + " ms");
    }

    @Test
    void arenaPlaysLikeTheReferee() {
        long seed = 99L;
        GameResult referee = teams(3, seed, "boss3", "boss2");
        BossArena.Result arena = BossArena.play(3, seed, Arrays.asList(agent("boss3")), Arrays.asList(agent("boss2")));
        assertEquals(referee.scores.get(0), arena.scores[0]);
        assertEquals(referee.scores.get(1), arena.scores[1]);
    }

    @Test
    void bossBeatsAnIdleTeam() {
        GameResult result = teams(2, 7L, "boss2", "fixed WAIT");
        assertNull(result.failCause);
        assertTrue(result.scores.get(0) > result.scores.get(1) * 5, "scores " + result.scores);
    }

    @Test
    void aCrashedPlayerLeavesTheGameButItsTeamGoesOn() {
        GameResult result = play(2, 3L, "boss2", "boss2", "fixed DANCE", "boss2");
        assertNull(result.failCause);
        assertTrue(summaryContains(result, "Unknown command 'DANCE'"),
                "the error message should explain what is wrong");
        assertTrue(result.views.size() > Rules.MAX_TURNS, "the game goes on");
        assertTrue(result.scores.get(0) > 0);
        assertEquals(result.scores.get(0), result.scores.get(2), "the crashed player keeps its team score");
        assertEquals(result.scores.get(1), result.scores.get(3));
    }

    @Test
    void theGameEndsWhenAWholeTeamIsOut() {
        GameResult result = teams(2, 3L, "boss2", "fixed DANCE");
        assertNull(result.failCause);
        assertEquals(-1, result.scores.get(1));
        assertEquals(-1, result.scores.get(3));
        assertTrue(result.scores.get(0) > 0);
        assertTrue(result.views.size() < 10, "game should end at once, got " + result.views.size() + " views");
    }

    @Test
    void bombIsInvalidInLeague1() {
        GameResult result = teams(1, 5L, "fixed BOMB UP", "boss1");
        assertEquals(-1, result.scores.get(0));
        assertTrue(summaryContains(result, "BOMB is not available in this league"), result.summaries.toString());
    }

    @Test
    void attackerCommandsAreValidFromLeague2() {
        assertCleanGame(play(2, 5L, "fixed WAIT", "boss2", "fixed BOMB UP", "boss2"));
        assertCleanGame(play(3, 5L, "fixed MOVE LEFT", "boss3", "fixed SWAP 0", "boss3"));
        assertCleanGame(play(1, 5L, "fixed WAIT", "boss1", "fixed DASH UP", "boss1"));
    }

    @Test
    void paintersCannotDashInLeague1() {
        GameResult result = play(1, 5L, "fixed DASH UP", "boss1", "fixed DASH UP", "boss1");
        assertNull(result.failCause);
        assertTrue(summaryContains(result, "DASH is not available in this league"), result.summaries.toString());
        assertTrue(result.views.size() > Rules.MAX_TURNS, "the attacker of the team plays on");
        assertEquals(result.scores.get(0), result.scores.get(2));
    }

    @Test
    void sameSeedGivesTheSameGame() {
        GameResult a = teams(3, 2024L, "boss3", "boss2");
        GameResult b = teams(3, 2024L, "boss3", "boss2");
        assertEquals(a.scores, b.scores);
        assertEquals(a.summaries, b.summaries);
    }
}
