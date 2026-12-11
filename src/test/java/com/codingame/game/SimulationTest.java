package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.gameengine.runner.MultiplayerGameRunner;
import com.codingame.gameengine.runner.simulate.GameResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
 * on CodinGame. Also makes sure every boss compiles.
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
        Files.writeString(workDir.resolve("Crash.java"),
                "class Player { public static void main(String[] a) { while (true) System.out.println(\"DANCE\"); } }");
        compile(compiler, workDir.resolve("Crash.java"), "crash");
        Files.writeString(workDir.resolve("Idle.java"),
                "import java.util.*; class Player { public static void main(String[] a) {"
                        + " Scanner in = new Scanner(System.in); in.nextInt(); in.nextInt(); in.nextInt();"
                        + " int h = in.nextInt(); int tp = in.nextInt(); int box = in.nextInt(); int rc = in.nextInt();"
                        + " int rpp = in.nextInt(); for (int i = 0; i < tp * 3; i++) in.nextInt();"
                        + " while (true) { for (int i = 0; i < h; i++) in.next();"
                        + " for (int i = 0; i < rc * 6 + box * 2; i++) in.nextInt();"
                        + " for (int i = 0; i < rpp; i++) System.out.println(\"WAIT\"); } } }");
        compile(compiler, workDir.resolve("Idle.java"), "idle");
    }

    private static void compile(JavaCompiler compiler, Path source, String name) throws IOException {
        Path out = Files.createDirectories(workDir.resolve(name));
        int status = compiler.run(null, null, null, "-d", out.toString(), source.toString());
        assertEquals(0, status, source + " does not compile");
    }

    private static String[] agent(String name) {
        return new String[]{JAVA, "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-cp",
                workDir.resolve(name).toString(), "Player"};
    }

    private static GameResult play(int level, long seed, String... agents) {
        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(level);
        runner.setSeed(seed);
        for (int i = 0; i < agents.length; i++) {
            runner.addAgent(agent(agents[i]), agents[i] + "_" + i);
        }
        return runner.simulate();
    }

    private static void assertCleanGame(GameResult result) {
        assertNull(result.failCause, "referee failure: " + result.failCause);
        for (Map.Entry<Integer, Integer> score : result.scores.entrySet()) {
            assertTrue(score.getValue() > 0, "player " + score.getKey() + " was eliminated: " + result.summaries);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void bossesPlayAFullDuelWithoutErrors(int level) {
        String boss = "boss" + level;
        GameResult result = play(level, 1234L + level, boss, boss);
        assertCleanGame(result);
        assertEquals(2, result.scores.size());
    }

    @Test
    void league4IsATwoVersusTwo() {
        GameResult result = play(4, 99L, "boss4", "boss4", "boss4", "boss4");
        assertCleanGame(result);
        assertEquals(result.scores.get(0), result.scores.get(1), "teammates share the team score");
        assertEquals(result.scores.get(2), result.scores.get(3), "teammates share the team score");
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void eachBossBeatsThePreviousOne(int level) {
        int wins = 0;
        int games = 4;
        for (int seed = 0; seed < games; seed++) {
            String previous = "boss" + (level - 1);
            String current = "boss" + level;
            GameResult result = level == 4
                    ? play(level, seed, current, current, previous, previous)
                    : play(level, seed, current, previous);
            assertCleanGame(result);
            wins += result.scores.get(0) > result.scores.get(result.scores.size() - 1) ? 1 : 0;
        }
        assertTrue(wins >= games - 1, "boss" + level + " should beat boss" + (level - 1) + ", won " + wins);
    }

    @Test
    void bossBeatsAnIdlePlayer() {
        GameResult result = play(2, 7L, "boss2", "idle");
        assertCleanGame(result);
        assertTrue(result.scores.get(0) > result.scores.get(1) * 5);
    }

    @Test
    void invalidOutputEliminatesThePlayerAndEndsTheGame() {
        GameResult result = play(2, 3L, "boss2", "crash");
        assertNull(result.failCause);
        assertEquals(-1, result.scores.get(1));
        assertTrue(result.scores.get(0) > 0);
        List<String> summaries = result.summaries;
        assertTrue(summaries.stream().anyMatch(s -> s != null && s.contains("Unknown instruction 'DANCE'")),
                "the error message should explain what is wrong");
        // the game stops as soon as one team has no player left
        assertTrue(result.views.size() < 20, "game should end early, got " + result.views.size() + " views");
    }

    @Test
    void sameSeedGivesTheSameGame() {
        GameResult a = play(3, 2024L, "boss3", "boss3");
        GameResult b = play(3, 2024L, "boss3", "boss3");
        assertEquals(a.scores, b.scores);
    }
}
