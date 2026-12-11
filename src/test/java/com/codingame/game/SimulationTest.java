package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * Plays complete games with the league bosses (config/levelN/Boss.java), each in its own JVM like
 * on CodinGame: every boss compiles, plays clean games, beats the boss of the previous league and
 * answers in time. The win rates use {@link BossArena}, a light referee much faster than the
 * CodinGame runner (checked against it by {@link #arenaPlaysLikeTheReferee()}).
 */
class SimulationTest {

    @TempDir
    static Path workDir;

    private static final String JAVA = Paths.get(System.getProperty("java.home"), "bin", "java").toString();

    @BeforeAll
    static void compileBossesAndTestBots() throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        for (int level = 1; level <= 4; level++) {
            compile(compiler, Paths.get("config", "level" + level, "Boss.java"), "boss" + level);
        }
        // reads the protocol of docs/DESIGN.md and gives the command of its arguments to every robot
        Files.writeString(workDir.resolve("Fixed.java"),
                "import java.util.*; class Player { public static void main(String[] a) {"
                        + " Scanner in = new Scanner(System.in); in.nextInt(); in.nextInt(); int h = in.nextInt();"
                        + " int k = in.nextInt(); int portals = in.nextInt();"
                        + " for (int i = 0; i < portals * 4; i++) in.nextInt();"
                        + " while (true) { in.nextInt(); in.nextInt(); in.nextInt();"
                        + " for (int i = 0; i < h; i++) in.next();"
                        + " int robots = in.nextInt(); for (int i = 0; i < robots * 6; i++) in.nextInt();"
                        + " int bombs = in.nextInt(); for (int i = 0; i < bombs * 2; i++) in.nextInt();"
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

    private static GameResult play(int level, long seed, String agent0, String agent1) {
        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(level);
        runner.setSeed(seed);
        runner.addAgent(agent(agent0), agent0 + " 0");
        runner.addAgent(agent(agent1), agent1 + " 1");
        return runner.simulate();
    }

    private static boolean summaryContains(GameResult result, String text) {
        return result.summaries.stream().anyMatch(s -> s != null && s.contains(text));
    }

    private static void assertCleanGame(GameResult result) {
        assertNull(result.failCause, "referee failure: " + result.failCause);
        for (Map.Entry<Integer, Integer> score : result.scores.entrySet()) {
            assertTrue(score.getValue() > 0, "player " + score.getKey() + " was eliminated: " + result.summaries);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void bossesPlayAFullGameWithoutErrors(int level) {
        String boss = "boss" + level;
        GameResult result = play(level, 1234L + level, boss, boss);
        assertCleanGame(result);
        assertEquals(2, result.scores.size());
        assertTrue(result.views.size() > Rules.MAX_TURNS, "the game should last " + Rules.MAX_TURNS + " turns");
        assertTrue(summaryContains(result, "Map: "), "the map style is in the summary");
    }

    /** Seeds per pairing in the win rate tests, each played from both sides. */
    private static final int SEEDS = 10;

    private static BossArena.Series arenaSeries(int level, String bot, String opponent) throws Exception {
        return BossArena.series(level, SEEDS, Arrays.asList(agent(bot)), Arrays.asList(agent(opponent)),
                Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
    }

    private static void assertBeats(int level, String bot, String opponent, double minWinRate) throws Exception {
        BossArena.Series s = arenaSeries(level, bot, opponent);
        String stats = String.format("league %d: %s vs %s: %d wins, %d draws, %d losses, errors %s", level, bot,
                opponent, s.wins, s.draws, s.losses, s.errorMessages);
        System.out.println(stats);
        assertEquals(0, s.errors, stats);
        assertTrue(s.winRate() >= minWinRate, stats);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void eachBossBeatsTheBossOfThePreviousLeague(int level) throws Exception {
        assertBeats(level, "boss" + level, "boss" + (level - 1), 0.8);
    }

    @Test
    void league1BossBeatsRandomAndIdleBotsButNotABeginner() throws Exception {
        assertBeats(1, "boss1", "random", 0.95);
        assertBeats(1, "boss1", "fixed WAIT", 1.0);
        // the simple "go to the nearest neutral square" bot of the statement must beat it
        assertBeats(1, "beginner", "boss1", 0.7);
    }

    @Test
    void league4BossAnswersQuickly() {
        // biggest maps, one game at a time; the limit is 50 ms, keep a safety margin
        double max = BossArena.maxTurnTime(3, Arrays.asList(agent("boss4")));
        System.out.println("league 4 boss max turn time: " + max + " ms");
        assertTrue(max < 30, "max turn time " + max + " ms");
    }

    @Test
    void arenaPlaysLikeTheReferee() {
        long seed = 99L;
        GameResult referee = play(3, seed, "boss3", "boss2");
        BossArena.Result arena = BossArena.play(3, seed, Arrays.asList(agent("boss3")), Arrays.asList(agent("boss2")));
        assertEquals(referee.scores.get(0), arena.scores[0]);
        assertEquals(referee.scores.get(1), arena.scores[1]);
    }

    @Test
    void bossBeatsAnIdlePlayer() {
        GameResult result = play(2, 7L, "boss2", "fixed WAIT");
        assertCleanGame(result);
        assertTrue(result.scores.get(0) > result.scores.get(1) * 5, "scores " + result.scores);
    }

    @Test
    void invalidOutputEliminatesThePlayerAndEndsTheGame() {
        GameResult result = play(2, 3L, "boss2", "fixed DANCE");
        assertNull(result.failCause);
        assertEquals(-1, result.scores.get(1));
        assertTrue(result.scores.get(0) > 0);
        assertTrue(summaryContains(result, "Unknown command 'DANCE'"),
                "the error message should explain what is wrong");
        assertTrue(result.views.size() < 5, "game should end at once, got " + result.views.size() + " views");
    }

    @Test
    void shootIsInvalidInLeague1() {
        GameResult result = play(1, 5L, "fixed SHOOT UP", "boss1");
        assertEquals(-1, result.scores.get(0));
        assertTrue(summaryContains(result, "SHOOT is not available in this league"), result.summaries.toString());
    }

    @Test
    void shootIsValidFromLeague3() {
        GameResult result = play(3, 5L, "fixed SHOOT UP", "boss3");
        assertCleanGame(result);
    }

    @Test
    void sameSeedGivesTheSameGame() {
        GameResult a = play(3, 2024L, "boss3", "boss3");
        GameResult b = play(3, 2024L, "boss3", "boss3");
        assertEquals(a.scores, b.scores);
        assertEquals(a.summaries, b.summaries);
    }
}
