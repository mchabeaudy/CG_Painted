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
    }

    private static void compile(JavaCompiler compiler, Path source, String name) throws IOException {
        Path out = Files.createDirectories(workDir.resolve(name));
        int status = compiler.run(null, null, null, "-d", out.toString(), source.toString());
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

    // TODO check that each league boss beats the previous one once the real bosses are written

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
